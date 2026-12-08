package dev.patchbay.core.boot

import dev.patchbay.core.BuildInfo
import dev.patchbay.core.log.Redactor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BuildInfoTest {

    @Test
    fun theLabelNamesTheVersionAndTheCommit() {
        assertEquals("${BuildInfo.VERSION} (${BuildInfo.COMMIT})", BuildInfo.LABEL)
        assertTrue(Regex("""\d+\.\d+\.[0-9A-Za-z.+-]+""").matches(BuildInfo.VERSION), BuildInfo.VERSION)
        assertTrue(Regex("[0-9a-f]{7}|local").matches(BuildInfo.COMMIT), BuildInfo.COMMIT)
    }

    /** The label goes into the log's first line and the diagnostics header, both of which are redacted: it must come out whole, or nobody can tell which build sent a report. */
    @Test
    fun theLabelSurvivesRedaction() {
        for (label in listOf(BuildInfo.LABEL, "0.1.312 (a1b2c3d)", "0.1.0-dev (local)", "0.1.99999 (0123456)")) {
            assertEquals(label, Redactor.redact(label))
            assertEquals("patchbay $label starting on windows", Redactor.redact("patchbay $label starting on windows"))
        }
    }
}
