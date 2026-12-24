package dev.patchbay.core.adapter.tuya

import dev.patchbay.core.result.PatchbayResult
import dev.patchbay.core.result.getOrNull
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertSame
import kotlinx.serialization.json.JsonPrimitive

/** Announcements made by the tinytuya library's codec (tools/interop/tuya_vectors.py), then damaged ones, which are refused and never thrown. */
class TuyaAnnouncementTest {
    private fun bytes(h: String) = ByteArray(h.length / 2) { h.substring(it * 2, it * 2 + 2).toInt(16).toByte() }

    private val sealed33 = bytes(
        "000055aa00000000000000130000009c00000000d09766676f3369eb10b5e9f132fd802a09797cd385303df9330482dd74a4f25d052f824da28445effaf52d006616fe59f7fe8b1db0becc71f29384c0222ed481a483be81e77f2e71f4307bd81685095e7e6fd47351a96972bdc91a04690e1ee1409cbc81d29df0716db156e2b7413963cb844f4d2f93f65dc36b121a70d8d36a4b95ac1f0a68b021b552634baf99a3c57421b50e0000aa55",
    )
    private val sealed35 = bytes(
        "0000669900000000000000000013000000a9a0a1a2a3a4a5a6a7a8a9aaab31bd01963b7b1d93771a3a02ff4b5b1f92f606cb015ac26d644698b75d39d8753d5029a47310733f6a38055e23f92a300317963eb290f17bfa8cb0fbd6cf4b826ea769b121aaa4ac8377b4a29795fedfa075456ff57dcb3987ca0c9c75ffcf4dbda37f0dee2fb611f0e37d70dd27d175b004ed117e186db5859c05447f1dcf6450fff14bb14f525e0d0f5be163180797afd495571f048082eadeb9a24900009966",
    )
    private val question = bytes("00006699000000000000000000250000003ea0a1a2a3a4a5a6a7a8a9aaab4a9f67e42f3456d977416843e4555747d4ec12d81e56c0617952c7ee2573c87f3d4fa0315363b1f81205c686c297d3e6cbbc00009966")

    @Test
    fun readsWhatTheReferenceLibraryWrites() {
        for ((datagram, version) in listOf(sealed33 to "3.3", sealed35 to "3.5")) {
            val heard = TuyaAnnouncement.parse(datagram).getOrNull()!!
            assertEquals("bf1234567890abcdef12" to version, heard.deviceId to heard.version)
        }
        val plain = """{"ip":"10.0.0.9","gwId":"bf1234567890abcdef12","version":"3.1"}""".encodeToByteArray()
        assertEquals("3.1", TuyaAnnouncement.parse(plain).getOrNull()!!.version)
        assertEquals("bf1234567890abcdef12", TuyaAnnouncement.parse(TuyaProtocol.encode(0, 0x13, ByteArray(4) + plain)).getOrNull()!!.deviceId)
    }

    @Test
    fun asksExactlyAsTheReferenceLibraryDoesAndIgnoresSuchQuestions() {
        assertContentEquals(question, TuyaAnnouncement.question("192.168.1.20", bytes("a0a1a2a3a4a5a6a7a8a9aaab")))
        assertEquals(PatchbayResult.Ok(null), TuyaAnnouncement.parse(question))
    }

    @Test
    fun damagedAndRandomDatagramsAreRefusedNotThrown() {
        val r = Random(7)
        for (good in listOf(sealed33, sealed35)) {
            for (i in good.indices) assertIs<PatchbayResult.Err>(TuyaAnnouncement.parse(good.copyOf().also { it[i] = (it[i].toInt() xor 0x41).toByte() }), "byte $i")
            for (n in 0 until good.size) assertIs<PatchbayResult.Err>(TuyaAnnouncement.parse(good.copyOf(n)), "cut to $n")
        }
        repeat(20_000) {
            val b = r.nextBytes(r.nextInt(0, 300))
            if (b.size > 4) when (it % 4) { 0 -> bytes("000055aa").copyInto(b); 1 -> bytes("00006699").copyInto(b); 2 -> b[0] = '{'.code.toByte() }
            TuyaAnnouncement.parse(b)
        }
        for (bad in listOf("""{"gwId":"short"}""", """{"gwId":{"a":1},"version":"3.3"}""", "[1,2,3,4,5,6,7,8]", """{"gwId":"bf1234567890abcdef12/../"}""")) {
            assertIs<PatchbayResult.Err>(TuyaAnnouncement.parse(bad.encodeToByteArray().let { if (it.size < 16) it + ByteArray(16) else it }), bad)
        }
    }

    @Test
    fun onlyAClearLightIsTreatedAsOne() {
        fun of(vararg dps: Pair<String, Any>) = TuyaProfiles.recognise(dps.associate { (k, v) -> k to when (v) { is Boolean -> JsonPrimitive(v); is Int -> JsonPrimitive(v); else -> JsonPrimitive(v.toString()) } })
        assertSame(TuyaBulbProfile.V2, of("20" to true, "21" to "white", "22" to 500))
        assertSame(TuyaBulbProfile.V1, of("1" to true, "2" to "colour", "3" to 200, "4" to 10))
        assertSame(TuyaLearnProfile, of("1" to true, "9" to 0)) // a plug
        assertSame(TuyaLearnProfile, of("1" to true, "18" to 12, "20" to 2301)) // a plug that measures voltage
        assertSame(TuyaLearnProfile, of("1" to true, "2" to true, "3" to "smart", "5" to "cleaning")) // a vacuum
        assertSame(TuyaLearnProfile, of("1" to true, "2" to "white")) // not enough to be sure
        assertSame(TuyaLearnProfile, of())
        // Lights that lack something: colour only, white only, and one playing to music.
        assertSame(TuyaBulbProfile.V2, of("20" to true, "21" to "colour", "24" to "00b403e803e8"))
        assertSame(TuyaBulbProfile.V2, of("20" to false, "22" to 1000, "23" to 0))
        assertSame(TuyaBulbProfile.V2, of("20" to true, "21" to "music", "22" to 10))
        // Things that share a light's numbers and must never be written to: an electric fireplace, two alarms, an energy meter.
        assertSame(TuyaLearnProfile, of("20" to true, "22" to 3))
        assertSame(TuyaLearnProfile, of("20" to true, "21" to false, "22" to 2, "23" to "ready"))
        assertSame(TuyaLearnProfile, of("20" to false, "21" to true, "22" to 30))
        assertSame(TuyaLearnProfile, of("20" to false, "21" to 231, "22" to 4, "23" to 900, "24" to 5))
    }
}
