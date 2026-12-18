package lk.novalink.zerotrace.core

import java.io.InputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.security.SecureRandom
import kotlin.concurrent.thread

/**
 * Lets a TV receive a server link from a phone on the same Wi-Fi: the TV shows a QR code for a small
 * page served from here, the user pastes the link there. Runs only while the dialog is open, and only
 * answers on an unguessable path, since anything on the network can reach it.
 *
 * [onText] gets the pasted text and returns the message shown on the phone.
 */
class PhoneLinkServer(private val onText: (String) -> String) {
    private val token = ByteArray(8).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
    private val socket = ServerSocket(0)

    val port: Int get() = socket.localPort
    val path: String get() = "/$token"

    fun start() {
        thread(isDaemon = true, name = "phone-link") {
            while (!socket.isClosed) {
                val client = runCatching { socket.accept() }.getOrNull() ?: break
                // ponytail: one client at a time; the read timeout stops an idle one blocking the rest for long.
                runCatching { client.use { handle(it) } }
            }
        }
    }

    fun stop() { runCatching { socket.close() } }

    private fun handle(client: Socket) {
        client.soTimeout = 5_000
        val input = client.getInputStream().buffered()
        val request = readLine(input).split(" ")
        var length = 0
        while (true) {
            val header = readLine(input)
            if (header.isEmpty()) break
            if (header.startsWith("Content-Length:", ignoreCase = true)) length = header.substringAfter(":").trim().toIntOrNull() ?: 0
        }
        val (status, body) = when {
            request.getOrNull(1) != path -> "404 Not Found" to "Not found"
            request[0] == "GET" -> "200 OK" to page(FORM)
            request[0] == "POST" && length in 1..MAX_BODY -> {
                val bytes = ByteArray(length)
                var read = 0
                while (read < length) {
                    val n = input.read(bytes, read, length - read)
                    if (n < 0) break
                    read += n
                }
                val form = String(bytes, 0, read, Charsets.UTF_8)
                val text = URLDecoder.decode(form.substringAfter("link=", ""), "UTF-8").trim()
                "200 OK" to page("<h1>${escape(onText(text))}</h1><p><a href=\"$path\">Send another</a></p>")
            }
            else -> "400 Bad Request" to "Bad request"
        }
        val bytes = body.toByteArray()
        client.getOutputStream().apply {
            write("HTTP/1.1 $status\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${bytes.size}\r\nCache-Control: no-store\r\nConnection: close\r\n\r\n".toByteArray())
            write(bytes)
            flush()
        }
    }

    private fun readLine(input: InputStream): String {
        val line = StringBuilder()
        while (line.length < MAX_LINE) {
            val c = input.read()
            if (c < 0 || c == '\n'.code) break
            if (c != '\r'.code) line.append(c.toChar())
        }
        return line.toString()
    }

    private fun escape(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

    private fun page(content: String) = """<!doctype html><html lang="en"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1"><title>ZeroTrace TV</title><style>
body{margin:0;padding:32px 20px;background:#08080a;color:#f4f4f6;font:16px/1.5 system-ui,sans-serif}
h1{font-size:22px;margin:0 0 8px}p{color:#8b8b95}a{color:#7c8bff}
textarea{width:100%;box-sizing:border-box;height:160px;margin:12px 0;padding:14px;border-radius:14px;border:1px solid #33333c;background:#141417;color:#f4f4f6;font:16px monospace}
button{width:100%;padding:16px;border:0;border-radius:14px;background:#5468ff;color:#fff;font:600 17px system-ui}</style></head><body>$content</body></html>"""

    companion object {
        private const val MAX_BODY = 256 * 1024
        private const val MAX_LINE = 8 * 1024
        private const val FORM = """<h1>Send a server to your TV</h1><p>Paste a server link or a subscription link.</p>
<form method="post"><textarea name="link" required autofocus placeholder="vless://..."></textarea><button>Send to TV</button></form>"""

        /** This device's Wi-Fi/Ethernet address. Skips the VPN's own interface, which the phone cannot reach. */
        fun lanAddress(): String? = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            .filter { it.isUp && !it.isLoopback && !it.isPointToPoint && !it.name.startsWith("tun") }
            .sortedBy { if (it.name.startsWith("wlan") || it.name.startsWith("eth")) 0 else 1 }
            .flatMap { it.inetAddresses.toList() }
            .firstOrNull { it is Inet4Address && it.isSiteLocalAddress }
            ?.hostAddress
    }
}
