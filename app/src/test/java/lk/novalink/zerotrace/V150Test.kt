package lk.novalink.zerotrace

import lk.novalink.zerotrace.core.PlanAlerts
import lk.novalink.zerotrace.core.SubscriptionImport
import lk.novalink.zerotrace.data.model.SubscriptionExpiry
import lk.novalink.zerotrace.data.model.SubscriptionInfo
import lk.novalink.zerotrace.data.model.SubscriptionUsage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V150Test {
    private fun sub(days: Long, total: Double, limit: Double, expired: Boolean = false, never: Boolean = false) = SubscriptionInfo(
        id = 1, status = if (expired) "expired" else "active", planName = "Pro", packageName = "", serverLocation = "", configUrl = "",
        expiry = SubscriptionExpiry("", days, expired, never),
        usage = SubscriptionUsage(total, 0.0, total, limit, 0.0)
    )

    @Test fun planAlertsWarnOnExpiryAndDataButNotOnExpiredOrHealthyPlans() {
        assertEquals(listOf("Pro expires in 2d"), PlanAlerts.alerts(listOf(sub(2, 10.0, 100.0))).map { it.text })
        assertEquals(listOf("Pro expires today"), PlanAlerts.alerts(listOf(sub(0, 10.0, 100.0))).map { it.text })
        assertEquals(listOf("Pro: 92% of data used"), PlanAlerts.alerts(listOf(sub(20, 46.0, 50.0))).map { it.text })
        assertTrue(PlanAlerts.alerts(listOf(sub(20, 10.0, 100.0))).isEmpty())
        assertTrue(PlanAlerts.alerts(listOf(sub(-5, 50.0, 50.0, expired = true))).isEmpty())
        assertTrue(PlanAlerts.alerts(listOf(sub(1, 0.0, 0.0, never = true))).isEmpty())
        assertNull(PlanAlerts.usagePercent(sub(5, 3.0, 0.0)))
    }

    @Test fun subscriptionBodyParsesPlainAndBase64Lists() {
        val links = "trojan://p@a.example.com:443#one\ntrojan://q@b.example.com:8443/?sni=x#two"
        val jvmDecode: (String) -> String? = { runCatching { String(java.util.Base64.getDecoder().decode(it)) }.getOrNull() }
        assertEquals(2, SubscriptionImport.parseBody(links, jvmDecode).size)
        val fromB64 = SubscriptionImport.parseBody(java.util.Base64.getEncoder().encodeToString(links.toByteArray()), jvmDecode)
        assertEquals(listOf(443, 8443), fromB64.map { it.port })
        assertTrue(SubscriptionImport.parseBody("<html>nope</html>", jvmDecode).isEmpty())
    }

    @Test fun subscriptionUrlDetection() {
        assertTrue(SubscriptionImport.isSubscriptionUrl("https://example.com/sub/abc"))
        assertFalse(SubscriptionImport.isSubscriptionUrl("vless://id@host:443"))
        assertFalse(SubscriptionImport.isSubscriptionUrl("https://a.com/x and more text"))
    }
}
