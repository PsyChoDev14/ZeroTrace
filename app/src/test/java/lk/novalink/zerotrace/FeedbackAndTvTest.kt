package lk.novalink.zerotrace

import lk.novalink.zerotrace.core.Feedback
import lk.novalink.zerotrace.core.PhoneLinkServer
import lk.novalink.zerotrace.core.RatePrompt.Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.HttpURLConnection
import java.net.Socket
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder

class FeedbackAndTvTest {
    private fun connect(vararg days: Long) = days.fold(Stats()) { s, d -> s.afterGoodConnection(d) }

    @Test fun ratingIsAskedOnlyAfterFiveGoodConnectionsOnThreeDays() {
        assertFalse(connect(1, 1, 1, 1, 1, 1, 1).shouldAsk(1))
        assertFalse(connect(1, 2, 3, 3).shouldAsk(3))
        assertTrue(connect(1, 1, 2, 2, 3).shouldAsk(3))
    }

    @Test fun laterWaitsThirtyDaysAndStopsAfterThreeAsks() {
        val ready = connect(1, 1, 2, 2, 3)
        val asked = ready.copy(asks = 1, lastAskDay = 3)
        assertFalse(asked.shouldAsk(32))
        assertTrue(asked.shouldAsk(33))
        assertFalse(ready.copy(asks = 3, lastAskDay = 3).shouldAsk(1000))
        assertFalse(ready.copy(finished = true).shouldAsk(3))
    }

    @Test fun whatsappMessageSurvivesEncodingAndIsTrimmed() {
        val message = Feedback.ratingMessage(4, "  fast & good + සිංහල  ", "Pixel")
        assertEquals("ZeroTrace rating: ★★★★☆ (4/5)\n\nfast & good + සිංහල\n\nPixel", message)
        val url = Feedback.whatsappUrl("https://wa.me/1", message)
        assertFalse(url.substringAfter("text=").contains('&'))
        assertEquals(message, URLDecoder.decode(url.substringAfter("text="), "UTF-8"))
        assertEquals("ZeroTrace feature request\n\nPixel", Feedback.featureMessage(" ", "Pixel"))
    }

    @Test fun phoneCanSendALinkToTheTvButOnlyOnTheSecretPath() {
        var received = ""
        val server = PhoneLinkServer { received = it; "Added <b>one</b>" }
        server.start()
        try {
            val base = "http://127.0.0.1:${server.port}"
            assertTrue(URL(base + server.path).readText().contains("<textarea"))
            assertEquals(404, (URL("$base/").openConnection() as HttpURLConnection).responseCode)

            Socket("127.0.0.1", server.port).close() // a dropped client must not stop the server

            val link = "vless://id@host:443/?sni=a+b&type=tcp#සිංහල"
            val conn = URL(base + server.path).openConnection() as HttpURLConnection
            conn.doOutput = true
            conn.outputStream.use { it.write("link=${URLEncoder.encode(link, "UTF-8")}".toByteArray()) }
            assertEquals(200, conn.responseCode)
            assertTrue(conn.inputStream.bufferedReader().readText().contains("Added &lt;b&gt;one"))
            assertEquals(link, received)
        } finally {
            server.stop()
        }
    }
}
