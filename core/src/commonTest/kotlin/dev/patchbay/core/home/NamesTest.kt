package dev.patchbay.core.home

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NamesTest {
    @Test
    fun namesPeopleActuallyUseAreKept() {
        for (n in listOf("Anna's lamp", "Anna’s lamp", "TV & console", "Bed 2.0", "Küche", "寝室", "Lamp-1")) assertEquals(n, Names.clean(n))
        assertEquals("Floor lamp", Names.clean("  Floor   lamp "))
    }

    @Test
    fun emptyLongControlAndFormulaNamesAreRefused() {
        for (n in listOf("", "   ", "x".repeat(33), "=cmd", "-1+1", "'quoted", "a,b", "a\"b", "a<b", "a|b", "a\u0000b")) assertNull(Names.clean(n), n)
        assertNull(Names.clean("x".repeat(25), Names.ROOM_MAX))
    }

    @Test
    fun whatAFieldKeepsWhileTypingIsNeverRefusedForItsCharacters() {
        val r = Random(7)
        repeat(20_000) {
            val typed = Names.typing(String(CharArray(r.nextInt(60)) { r.nextInt(0x3000).toChar() }))
            assertTrue(typed.length <= Names.MAX)
            Names.clean("a$typed", Names.MAX + 1).let { c -> assertEquals("a$typed".trim().replace(Regex("\\s+"), " "), c) }
        }
    }
}
