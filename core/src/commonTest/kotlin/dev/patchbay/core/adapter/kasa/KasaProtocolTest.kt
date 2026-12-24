package dev.patchbay.core.adapter.kasa

import dev.patchbay.core.result.PatchbayError
import dev.patchbay.core.result.PatchbayResult
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class KasaProtocolTest {

    private val device40 = "8006" + "0".repeat(36)

    private fun sysinfo(extra: String = "", relay: String = "1", type: String = "IOT.SMARTPLUGSWITCH", id: String = device40) =
        """{"system":{"get_sysinfo":{"err_code":0,"sw_ver":"1.5.6","model":"HS103(US)","type":"$type","alias":"Desk lamp","relay_state":$relay,"deviceId":"$id"$extra}}}"""
            .encodeToByteArray()

    @Test
    fun scrambleMatchesPublishedPrefixAndRoundTrips() {
        // First bytes of the well-known get_sysinfo query: 171^'{'=0xd0, 0xd0^'"'=0xf2, 0xf2^'s'=0x81.
        val wire = KasaProtocol.scramble(KasaProtocol.GET_SYSINFO.encodeToByteArray())
        assertEquals(listOf(0xd0, 0xf2, 0x81), wire.take(3).map { it.toInt() and 0xFF })
        assertContentEquals(KasaProtocol.GET_SYSINFO.encodeToByteArray(), KasaProtocol.unscramble(wire))
        assertContentEquals(wire, KasaProtocol.discoveryDatagram)
    }

    @Test
    fun framePrefixesBigEndianLength() {
        val f = KasaProtocol.frame(KasaProtocol.setRelay(true))
        val len = KasaProtocol.frameLength(f.copyOf(4))
        assertIs<PatchbayResult.Ok<Int>>(len)
        assertEquals(f.size - 4, len.value)
        assertEquals("""{"system":{"set_relay_state":{"state":1}}}""", KasaProtocol.unscramble(f.copyOfRange(4, f.size)).decodeToString())
    }

    @Test
    fun frameLengthRejectsBadHeaders() {
        assertIs<PatchbayResult.Err>(KasaProtocol.frameLength(byteArrayOf(0, 0, 0)))
        assertIs<PatchbayResult.Err>(KasaProtocol.frameLength(byteArrayOf(0, 0, 0, 0)))
        assertIs<PatchbayResult.Err>(KasaProtocol.frameLength(byteArrayOf(0x7f, 0, 0, 0)))
        assertIs<PatchbayResult.Err>(KasaProtocol.frameLength(byteArrayOf(0, 0, 0x10, 1))) // 4097
    }

    @Test
    fun parsesAPlug() {
        val r = KasaProtocol.parseSysinfo(sysinfo())
        assertIs<PatchbayResult.Ok<KasaProtocol.Sysinfo>>(r)
        assertEquals(KasaProtocol.Sysinfo(device40, "Desk lamp", "HS103(US)", "1.5.6", true), r.value)
        assertEquals(false, (KasaProtocol.parseSysinfo(sysinfo(relay = "0")) as PatchbayResult.Ok).value.relayOn)
    }

    @Test
    fun fallsBackToMacWhenDeviceIdIsMissingOrMalformed() {
        val r = KasaProtocol.parseSysinfo(sysinfo(id = "short", extra = ""","mac":"AA:BB:CC:00:11:22""""))
        assertEquals("aabbcc001122", (r as PatchbayResult.Ok).value.deviceKey)
    }

    @Test
    fun rejectsOutOfSpecValues() {
        listOf(
            sysinfo(relay = "2"),
            sysinfo(relay = "\"1\""),
            sysinfo(relay = "true"),
            sysinfo(relay = "1.5"),
            sysinfo(id = "zz".repeat(20)),
            "{}".encodeToByteArray(),
            "[]".encodeToByteArray(),
            "not json".encodeToByteArray(),
            ByteArray(KasaProtocol.MAX_MESSAGE_BYTES + 1) { 'a'.code.toByte() },
            sysinfo(extra = ""","alias2":"x"""").copyOf(5),
        ).forEach { assertIs<PatchbayResult.Err>(KasaProtocol.parseSysinfo(it)) }
    }

    @Test
    fun bulbsAreUnsupportedAndStripsAndDimmersAreRead() {
        val bulb = KasaProtocol.parseSysinfo(sysinfo(type = "IOT.SMARTBULB"))
        assertIs<PatchbayError.Unsupported>((bulb as PatchbayResult.Err).error)
        fun read(extra: String) = KasaProtocol.parseSysinfo(sysinfo(extra = extra))
        val strip = (read(""","children":[{"id":"8006AA00","alias":"Left","state":0},{"id":"8006AA01","alias":"Right","state":1}]""") as PatchbayResult.Ok).value
        assertEquals(listOf(KasaProtocol.Outlet("8006AA00", "Left", false), KasaProtocol.Outlet("8006AA01", "Right", true)), strip.outlets)
        assertEquals(true, strip.relayOn)
        for (bad in listOf("""{"id":"00"}""", """{"id":"0\"0","state":1}""", """{"state":1}""", "7", List(9) { """{"id":"$it","state":1}""" }.joinToString(","))) assertIs<PatchbayResult.Err>(read(""","children":[$bad]"""), bad)
        assertEquals(42, (read(""","brightness":42""") as PatchbayResult.Ok).value.brightness)
        assertEquals(null, (read(""","brightness":"lots"""") as PatchbayResult.Ok).value.brightness)
        assertEquals("""{"context":{"child_ids":["8006AA01"]},"system":{"set_relay_state":{"state":1}}}""", KasaProtocol.setRelay(true, "8006AA01"))
    }

    @Test
    fun deviceErrorCodeIsRejected() {
        val bad = """{"system":{"get_sysinfo":{"err_code":-1}}}""".encodeToByteArray()
        assertIs<PatchbayResult.Err>(KasaProtocol.parseSysinfo(bad))
    }

    @Test
    fun parsesSetRelayReplies() {
        assertIs<PatchbayResult.Ok<Unit>>(KasaProtocol.parseSetRelay("""{"system":{"set_relay_state":{"err_code":0}}}""".encodeToByteArray()))
        assertIs<PatchbayResult.Err>(KasaProtocol.parseSetRelay("""{"system":{"set_relay_state":{"err_code":-3}}}""".encodeToByteArray()))
        assertIs<PatchbayResult.Err>(KasaProtocol.parseSetRelay("""{"system":{"set_relay_state":{}}}""".encodeToByteArray()))
    }

    @Test
    fun mutatedInputNeverThrows() {
        val rnd = Random(0x4B415341)
        val seeds = listOf(sysinfo(), sysinfo(extra = ""","children":[]"""), """{"system":{"set_relay_state":{"err_code":0}}}""".encodeToByteArray())
        repeat(25_000) {
            val bytes = seeds[it % seeds.size].copyOf()
            repeat(1 + rnd.nextInt(4)) { _ -> bytes[rnd.nextInt(bytes.size)] = rnd.nextInt(256).toByte() }
            val cut = if (rnd.nextInt(4) == 0) bytes.copyOf(rnd.nextInt(bytes.size + 1)) else bytes
            KasaProtocol.parseSysinfo(cut)
            KasaProtocol.parseSetRelay(cut)
        }
        assertTrue(true)
    }

    @Test
    fun metersAreReadInBothUnitsAndNeverThrow() {
        fun read(body: String) = KasaProtocol.parseMeter("""{"emeter":{"get_realtime":{$body}}}""".encodeToByteArray())
        // Both as recorded from real HS110s (hardware 4.0 and 1.0).
        assertEquals(PatchbayResult.Ok(KasaProtocol.Energy(61.753, 16.323)), read(""""current_ma":451,"err_code":0,"power_mw":61753,"total_wh":16323,"voltage_mv":230837"""))
        assertEquals(PatchbayResult.Ok(KasaProtocol.Energy(0.928511, 55.139)), read(""""current":0.014937,"err_code":0,"power":0.928511,"total":55.139,"voltage":231.067823"""))
        assertEquals(0.0, (read(""""power_mw":-120""") as PatchbayResult.Ok).value.watts)
        assertIs<PatchbayError.Unsupported>((read(""""err_code":-1,"err_msg":"module not support"""") as PatchbayResult.Err).error)
        for (bad in listOf("", """"power":"12"""", """"power_mw":1e12""", """"power":-900""")) assertIs<PatchbayResult.Err>(read(bad), bad)
        val seed = """{"emeter":{"get_realtime":{"power_mw":61753,"total_wh":16323}}}""".encodeToByteArray(); val rnd = Random(7)
        repeat(20_000) { val b = seed.copyOf(rnd.nextInt(1, seed.size + 1)); repeat(rnd.nextInt(0, 4)) { b[rnd.nextInt(b.size)] = rnd.nextInt().toByte() }; KasaProtocol.parseMeter(b) }
    }
}
