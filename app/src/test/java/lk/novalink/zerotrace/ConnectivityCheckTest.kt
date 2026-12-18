package lk.novalink.zerotrace

import kotlinx.coroutines.runBlocking
import lk.novalink.zerotrace.core.ConnectivityCheck.probeWithin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ConnectivityCheckTest {
    // Regression: v1.5.0 reported "No response" for a probe that succeeded, so every working
    // connection showed the "no internet" warning.
    @Test fun aPassingProbeIsNotReportedAsAFailure() = runBlocking { assertNull(probeWithin(5) { null }) }

    @Test fun aFailingProbeKeepsItsReason() = runBlocking { assertEquals("HTTP 500", probeWithin(5) { "HTTP 500" }) }

    @Test fun aHangingProbeIsCutOff() = runBlocking {
        assertEquals("No response within 1s", probeWithin(1) { Thread.sleep(1500); null })
    }
}
