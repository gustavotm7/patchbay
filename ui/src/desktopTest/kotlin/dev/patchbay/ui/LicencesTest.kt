package dev.patchbay.ui

import dev.patchbay.ui.screens.Licence
import dev.patchbay.ui.screens.PARTS
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The licences shown in About cover everything docs/DEPENDENCIES.md says is shipped, under the same licence. */
class LicencesTest {
    private val shipped = File("../docs/DEPENDENCIES.md").readText().substringAfter("## Runtime (shipped)").substringBefore("\n## ")
        .lines().filter { it.startsWith("| ") && "| Dependency |" !in it }.map { row -> row.trim('|', ' ').split(" | ").map(String::trim) }

    @Test
    fun everyShippedDependencyIsCredited() {
        assertTrue(shipped.size > 15, "rows read: ${shipped.size}")
        for (row in shipped) {
            val name = row[0].trimStart('`')
            val part = PARTS.firstOrNull { p -> p.covers.any(name::startsWith) } ?: throw AssertionError("not credited in About: ${row[0]}")
            val expected = when { "OFL" in row[4] -> Licence.OFL; "Zetetic" in row[4] -> Licence.ZETETIC; else -> Licence.APACHE }
            assertEquals(expected, part.licence, row[0])
        }
    }

    @Test
    fun theTextsAreWholeAndTheRightOnes() {
        assertTrue("TERMS AND CONDITIONS FOR USE, REPRODUCTION, AND DISTRIBUTION" in Licence.APACHE.text && "END OF TERMS AND CONDITIONS" in Licence.APACHE.text)
        assertTrue("SIL OPEN FONT LICENSE Version 1.1" in Licence.OFL.text && "IBM Corp" in Licence.OFL.text)
        assertTrue("ZETETIC LLC" in Licence.ZETETIC.text && Licence.ZETETIC.text.trimEnd().endsWith("POSSIBILITY OF SUCH DAMAGE."))
        assertTrue("Google Inc." in Licence.SKIA.text && Licence.SKIA.text.trimEnd().endsWith("POSSIBILITY OF SUCH DAMAGE."))
    }
}
