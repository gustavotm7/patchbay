package dev.patchbay.core.adapter.tuya

import dev.patchbay.core.result.PatchbayResult
import dev.patchbay.core.result.errorOrNull
import dev.patchbay.core.result.getOrNull
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs

/** Key lists the owner pastes: the two layouts in use, junk between good entries, then damaged and random text, which is refused and never thrown. */
class TuyaKeysTest {
    private val a = "bf1234567890abcdef12"
    private val b = "ebf0123456789abcd0fasi"
    private val good = """[{"id":"$a","key":"0123456789abcdef","name":"Lamp"},{"id":"$b","local_key":"~!@#<>[]{}:;,.?1","name":"Desk","category":"dj","mapping":{"20":{}}}]"""

    @Test
    fun readsBothLayoutsAndSkipsWhatIsNotAKey() {
        assertEquals(listOf(Triple(a, "0123456789abcdef", "Lamp"), Triple(b, "~!@#<>[]{}:;,.?1", "Desk")), TuyaKeys.parse("  $good\n").getOrNull()!!.map { Triple(it.deviceId, it.key, it.name) })
        val junk = """[1,null,[],{},{"id":"$a"},{"id":"short","key":"0123456789abcdef"},{"id":"$a","key":""},{"id":"$a","key":1234567890123456},{"id":"$b","key":"0123456789abcdef"}]"""
        assertEquals(listOf(b to null), TuyaKeys.parse(junk).getOrNull()!!.map { it.deviceId to it.name })
    }

    @Test
    fun boundsAndErrorsNeverRepeatWhatWasPasted() {
        val many = (0 until 500).joinToString(",", "[", "]") { """{"id":"bf${it.toString().padStart(18, '0')}","key":"0123456789abcdef"}""" }
        assertEquals(TuyaKeys.MAX_KEYS, TuyaKeys.parse(many).getOrNull()!!.size)
        assertIs<PatchbayResult.Err>(TuyaKeys.parse(" ".repeat(TuyaKeys.MAX_CHARS + 1)))
        assertFalse("0123456789" in TuyaKeys.parse("""{"key":"0123456789abcdef"}""").errorOrNull()!!.message)
        assertFalse("0123456789" in TuyaKeys.parse(good).getOrNull()!!.toString())
        assertIs<PatchbayResult.Err>(TuyaKeys.parse("[".repeat(100_000)))
    }

    @Test
    fun damagedAndRandomTextNeverThrows() {
        val r = Random(11)
        for (n in good.indices) TuyaKeys.parse(good.take(n))
        repeat(20_000) {
            val t = StringBuilder(good)
            repeat(r.nextInt(1, 6)) { t[r.nextInt(t.length)] = r.nextInt(1, 0x3000).toChar() }
            TuyaKeys.parse(t.toString())
            TuyaKeys.parse(String(CharArray(r.nextInt(0, 80)) { r.nextInt(32, 127).toChar() }))
        }
    }
}
