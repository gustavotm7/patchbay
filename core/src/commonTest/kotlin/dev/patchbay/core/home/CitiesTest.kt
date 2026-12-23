package dev.patchbay.core.home

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CitiesTest {
    @Test
    fun everyRowIsReadableAndOnTheMap() {
        val all = Cities.all()
        assertTrue(all.size > 2_000)
        for (c in all) {
            assertTrue(c.latitude in -90.0..90.0 && c.longitude in -180.0..180.0, c.label)
            assertTrue(c.name.isNotBlank() && c.country.length > 2, c.label)
        }
    }

    @Test
    fun aTownIsFoundWithoutItsAccentsAndTheLargestComesFirst() {
        assertEquals("Zürich, Switzerland", Cities.search("zurich").first().label)
        assertEquals("São Paulo, Brazil", Cities.search("sao pau").first().label)
        assertEquals("London, United Kingdom", Cities.search("  LONDON ").first().label)
        assertTrue(Cities.search("york").any { it.name == "New York City" })
    }

    /** Known positions, so a shifted column in the generated data can't go unnoticed. */
    @Test
    fun knownTownsAreWhereTheyShouldBe() {
        for ((q, lat, lon) in listOf(Triple("Lisbon", 38.7, -9.1), Triple("Tokyo", 35.7, 139.7), Triple("Sydney", -33.9, 151.2), Triple("Reykjav", 64.1, -21.9), Triple("Nairobi", -1.3, 36.8))) {
            val c = Cities.search(q).first()
            assertTrue(abs(c.latitude - lat) < 0.3 && abs(c.longitude - lon) < 0.3, "${c.label} ${c.latitude} ${c.longitude}")
        }
    }

    @Test
    fun shortOrUnknownSearchesFindNothing() {
        for (q in listOf("", " ", "a", "qqqqq", "|", "=")) assertEquals(emptyList(), Cities.search(q))
        assertTrue(Cities.search("an").size <= 6)
    }
}
