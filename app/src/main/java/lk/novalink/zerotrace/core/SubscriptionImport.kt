package lk.novalink.zerotrace.core

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import lk.novalink.zerotrace.data.model.ProxyConfig
import lk.novalink.zerotrace.parser.ConfigParser
import java.net.HttpURLConnection
import java.net.URL

/** Import every server from a provider's subscription link (same behaviour as the desktop app). */
object SubscriptionImport {
    private val URL_REGEX = Regex("^https?://\\S+$", RegexOption.IGNORE_CASE)

    fun isSubscriptionUrl(text: String) = URL_REGEX.matches(text.trim())

    /** A subscription body is a list of links, plain or base64-encoded. `decode` is injectable for JVM tests. */
    fun parseBody(body: String, decode: (String) -> String? = ::decodeBase64): List<ProxyConfig> {
        val trimmed = body.trim()
        val text = if ("://" in trimmed) trimmed else decode(trimmed.filterNot { it.isWhitespace() }) ?: ""
        return ConfigParser.parseMultiple(text)
    }

    /** Fetches and parses the link. Returns the servers found, or a short user-facing error. */
    suspend fun fetch(url: String): Result<List<ProxyConfig>> = withContext(Dispatchers.IO) {
        runCatching {
            val conn = (URL(url.trim()).openConnection() as HttpURLConnection).apply {
                connectTimeout = 20_000
                readTimeout = 20_000
                setRequestProperty("User-Agent", "ZeroTrace-Android")
            }
            try {
                val code = conn.responseCode
                if (code !in 200..299) error("The link returned HTTP $code")
                val found = parseBody(conn.inputStream.bufferedReader().use { it.readText() })
                if (found.isEmpty()) error("No supported servers found at that link")
                found
            } finally {
                conn.disconnect()
            }
        }.recoverCatching { e ->
            throw IllegalStateException(
                if (e is IllegalStateException) e.message else "Could not reach the link: ${e.message ?: e.javaClass.simpleName}"
            )
        }
    }

    private fun decodeBase64(input: String): String? = try {
        val clean = input.replace('-', '+').replace('_', '/')
        String(Base64.decode(clean + "=".repeat((4 - clean.length % 4) % 4), Base64.DEFAULT), Charsets.UTF_8)
    } catch (e: Exception) {
        null
    }
}
