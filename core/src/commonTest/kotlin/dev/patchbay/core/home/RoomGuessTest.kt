package dev.patchbay.core.home

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class RoomGuessTest {
    @Test
    fun findsTheRoomInAName() {
        assertEquals("Living room", RoomGuess.of("Living Room lamp left", emptyList()))
        assertEquals("Kitchen", RoomGuess.of("lamp-kitchen_2", emptyList()))
        assertEquals("Guest bedroom", RoomGuess.of("Guest bedroom light 1", listOf("Bedroom", "Guest bedroom")))
        assertEquals("Oficina", RoomGuess.of("Luz oficina", listOf("Oficina")))
        assertEquals("Dining room", RoomGuess.of("Dining room light", listOf("Dining")))
    }

    @Test
    fun aRoomMustBeWholeWordsInOrder() {
        assertNull(RoomGuess.of("Officer lamp", emptyList()))
        assertNull(RoomGuess.of("Room living", emptyList()))
        assertNull(RoomGuess.of("Floor lamp", listOf("Living room")))
        assertNull(RoomGuess.of("", listOf("Kitchen")))
    }
}
