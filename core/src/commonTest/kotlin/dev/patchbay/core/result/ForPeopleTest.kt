package dev.patchbay.core.result

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class ForPeopleTest {
    @Test
    fun sentencesStayAndLogLinesBecomeAdvice() {
        val sentence = "The thermostat is busy. Wait a minute and try again."
        assertEquals(sentence, PatchbayError.Timeout(sentence).forPeople())
        assertEquals("2 of 5 devices didn't answer", PatchbayError.Unreachable("2 of 5 devices didn't answer").forPeople())
        assertEquals("This plug doesn't dim.", PatchbayError.Unsupported("this plug doesn't dim").forPeople())
        for (log in listOf("TLS to 192.168.1.20:3001 failed: SSLHandshakeException", "mqtt read timed out", "connect to 192.168.1.4:9999 failed", "Kasa connection failed: ConnectException"))
            assertEquals("No answer. Check that it is switched on and on this Wi-Fi.", PatchbayError.Unreachable(log).forPeople(), log)
        for (e in listOf(PatchbayError.ProtocolViolation("webos: unexpected pairing reply"), PatchbayError.Unsupported("couldn't start: IOException"), PatchbayError.NetGuardDenied("8.8.8.8", "8.8.8.8 is not on the LAN"), PatchbayError.Unauthorized("")))
            assertFalse(Regex("Exception|:|8\\.8").containsMatchIn(e.forPeople().ifEmpty { ":" }), e.forPeople())
    }
}
