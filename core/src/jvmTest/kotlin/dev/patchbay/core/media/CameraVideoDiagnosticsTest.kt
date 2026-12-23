package dev.patchbay.core.media

import dev.patchbay.core.adapter.StreamLease
import dev.patchbay.core.log.Redactor
import dev.patchbay.core.model.StreamProtocol
import dev.patchbay.core.net.NetGuard
import dev.patchbay.core.result.PatchbayResult
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

class CameraVideoDiagnosticsTest {
    @Test
    fun aMissingDecoderIsOnTheRecordWithoutTheCameraLogin(): Unit = runBlocking {
        val video = CameraVideo(NetGuard(), ffmpeg = null)
        val r = video.play(StreamLease("rtsp://user:s3cret!pw@192.168.1.20:554/live", StreamProtocol.RTSP)) {}
        assertTrue(r is PatchbayResult.Err)
        val text = video.diagnostics().joinToString("\n")
        assertTrue("ffmpeg found: false" in text && "problem: no ffmpeg found" in text, text)
        assertFalse("s3cret" in text || "192.168" in text)
    }

    @Test
    fun diagnosticsGiveTheDecodersChecksumAndItSurvivesRedaction(): Unit {
        val dir = Files.createTempDirectory("pbffmpeg").toFile()
        File(dir, "ffmpeg").apply { writeText("#!/bin/sh\n"); setExecutable(true) }
        val beside = CameraVideo(NetGuard(), ffmpeg = FfmpegLocator.find(listOf(dir), windows = false))
        val text = beside.diagnostics().joinToString("\n")
        // sha256("#!/bin/sh\n"), in groups of eight.
        val expected = "SHA-256 a8076d3d 28d21e02 012b20ea f7dbf754 09a62771 34439025 f282e368 e3305abf"
        assertTrue(expected in text && "ffmpeg: beside Patchbay (never taken from PATH)" in text && "ffmpeg found: true" in text, text)
        assertEquals(expected, Redactor.redact(expected), "the report's redaction must leave the checksum whole")
    }
}
