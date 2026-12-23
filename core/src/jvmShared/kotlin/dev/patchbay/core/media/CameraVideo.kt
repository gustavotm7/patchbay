package dev.patchbay.core.media

import dev.patchbay.core.adapter.RecentProblems
import dev.patchbay.core.adapter.StreamLease
import dev.patchbay.core.adapter.rtsp.MjpegSplitter
import dev.patchbay.core.adapter.rtsp.RtspStreamClient
import dev.patchbay.core.adapter.rtsp.VideoCodec
import dev.patchbay.core.net.NetGuard
import dev.patchbay.core.result.PatchbayError
import dev.patchbay.core.result.PatchbayResult
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.concurrent.thread

/**
 * Finds the `ffmpeg` executable (`ffmpeg.exe` on Windows) in the folders given (Patchbay's own folder and its data folder) or an `ffmpeg` folder inside them.
 * Never on PATH: whatever program of that name comes first there is not one the owner chose for Patchbay, and it would decode hostile camera data with the
 * owner's rights (review finding F-M8). Only a plain, executable file is accepted.
 */
public object FfmpegLocator {
    public fun find(dirs: List<File>, windows: Boolean = System.getProperty("os.name").orEmpty().startsWith("Windows")): File? {
        val names = if (windows) listOf("ffmpeg.exe") else listOf("ffmpeg")
        for (d in dirs + dirs.map { File(it, "ffmpeg") }) for (n in names) {
            val f = File(d, n)
            if (f.isFile && f.canExecute()) return f
        }
        return null
    }
}

/** The `ffmpeg` command line that decodes an Annex-B [codec] stream on standard input into JPEGs on standard output (and nothing else: no files, no network). */
internal fun ffmpegCommand(executable: String, codec: VideoCodec, maxWidth: Int, framesPerSecond: Int): List<String> = listOf(
    executable, "-hide_banner", "-loglevel", "error", "-fflags", "nobuffer", "-flags", "low_delay",
    // ffmpeg's default probing waits for 5 MB or 5 seconds of a raw stream before it shows anything (measured: about 4 s to the first picture of a live H.265 stream and none
    // within 4 s for H.264). The parameter sets are at the start of the stream we feed it (or arrive with the next keyframe), so a small probe is enough: about a second.
    "-probesize", "32768", "-analyzeduration", "0",
    "-protocol_whitelist", "pipe", "-f", if (codec == VideoCodec.H265) "hevc" else "h264", "-i", "pipe:0", "-an",
    "-vf", "scale='min($maxWidth,iw)':-2,fps=$framesPerSecond", "-q:v", "6", "-f", "image2pipe", "-c:v", "mjpeg", "pipe:1",
)

/**
 * Turns H.264 or H.265 into JPEG pictures by piping it through a local `ffmpeg` process (ADR 0012): `ffmpeg` reads **only** standard input
 * (`-protocol_whitelist pipe`), so it never opens a network connection; Patchbay's own guarded RTSP client does all the networking.
 * Frames come out of standard output and are split on JPEG markers.
 */
public class VideoDecoder private constructor(private val command: List<String>) : AutoCloseable {
    public constructor(ffmpeg: File, maxWidth: Int = 960, framesPerSecond: Int = 12, codec: VideoCodec = VideoCodec.H264) : this(
        ffmpegCommand(ffmpeg.absolutePath, codec, maxWidth, framesPerSecond),
    )

    public companion object {
        /** Any program that reads video on standard input and writes concatenated JPEGs to standard output (used by tests with a stand-in). */
        public fun withCommand(command: List<String>): VideoDecoder = VideoDecoder(command)
    }

    private var process: Process? = null
    private var stdin: OutputStream? = null
    @Volatile private var ended = false

    /** Starts the process; [onFrame] runs on a reader thread for each JPEG. */
    public fun start(onFrame: (ByteArray) -> Unit) {
        val p = ProcessBuilder(command).start()
        thread(isDaemon = true, name = "video-decoder-err") { try { p.errorStream.use { e -> val b = ByteArray(4096); while (e.read(b) >= 0) { } } } catch (_: IOException) {} }
        process = p; stdin = p.outputStream
        thread(isDaemon = true, name = "video-decoder-out") {
            val splitter = MjpegSplitter(onFrame)
            val buf = ByteArray(32 * 1024)
            try {
                p.inputStream.use { s -> while (true) { val n = s.read(buf); if (n < 0) break; splitter.push(buf, 0, n) } }
            } catch (_: IOException) {
            } finally { ended = true }
        }
    }

    /** Feeds Annex-B video; throws [IOException] once the decoder has exited. */
    public fun write(nal: ByteArray) {
        val out = stdin ?: throw IOException("decoder not started")
        if (ended) throw IOException("decoder exited")
        out.write(nal); out.flush()
    }

    override fun close() {
        ended = true
        try { stdin?.close() } catch (_: IOException) {}
        process?.destroy()
    }
}

/** Plays a camera [StreamLease] as a series of JPEG pictures: the guarded RTSP client feeds the decoder. */
public class CameraVideo(private val netGuard: NetGuard, private val ffmpeg: File?, private val config: RtspStreamClient.Config = RtspStreamClient.Config()) {
    private class DecoderGone : RuntimeException("decoder exited")

    public val available: Boolean get() = ffmpeg != null

    private val problems = RecentProblems()
    private val started = AtomicInteger()
    private val framesShown = AtomicLong()
    @Volatile private var lastCodec: VideoCodec? = null

    @Volatile private var fingerprint: Pair<String, String>? = null

    /**
     * The decoder's SHA-256, so the owner can compare it with the checksum its publisher gives. Written in groups of eight so the report's redaction (which
     * shortens long hex runs, because keys look like that) leaves it whole; a program's checksum is not a secret. Worked out once per file version.
     */
    private fun ffmpegFingerprint(): String {
        val f = ffmpeg ?: return ""
        val version = "${f.absolutePath}|${f.length()}|${f.lastModified()}"
        fingerprint?.let { (v, fp) -> if (v == version) return fp }
        val fp = try {
            val md = MessageDigest.getInstance("SHA-256")
            f.inputStream().use { s -> val b = ByteArray(64 * 1024); while (true) { val n = s.read(b); if (n < 0) break; md.update(b, 0, n) } }
            md.digest().joinToString("") { "%02x".format(it) }.chunked(8).joinToString(" ")
        } catch (e: IOException) {
            "unreadable (${e.javaClass.simpleName})"
        }
        fingerprint = version to fp
        return fp
    }

    /** Facts for the diagnostics report: whether a decoder was found (and its checksum), how many streams were tried, which codec the last one used, how many pictures arrived, and why the last ones stopped. Never an address or a login. */
    public fun diagnostics(): List<String> =
        listOf("ffmpeg found: ${ffmpeg != null}; streams started: ${started.get()}; codec of the last stream: ${lastCodec?.label ?: "none yet"}; pictures decoded: ${framesShown.get()}") +
            listOfNotNull(ffmpeg?.let { "ffmpeg: beside Patchbay (never taken from PATH); SHA-256 ${ffmpegFingerprint()}" }) +
            problems.list().map { "problem: $it" }

    /** Runs until cancelled or the stream ends. [onFrame] gets JPEG bytes at the decoder's frame rate. */
    public suspend fun play(lease: StreamLease, onFrame: (ByteArray) -> Unit): PatchbayResult<Unit> {
        val exe = ffmpeg ?: return PatchbayResult.Err(PatchbayError.Unsupported("Video needs ffmpeg. Put ffmpeg.exe in the Patchbay folder (see the camera help).")).also { problems.add("no ffmpeg found") }
        // The decoder is started once the camera has said which codec it sends (H.264 and H.265 need different ffmpeg input formats).
        return playWith(lease, { codec -> VideoDecoder(exe, codec = codec) }, onFrame)
    }

    /** Plays with a decoder you made (tests use a stand-in program); it is started before the camera is contacted and told nothing about the codec. */
    public suspend fun play(lease: StreamLease, decoder: VideoDecoder, onFrame: (ByteArray) -> Unit): PatchbayResult<Unit> {
        started.incrementAndGet()
        try {
            decoder.start { jpeg -> framesShown.incrementAndGet(); onFrame(jpeg) }
        } catch (e: IOException) {
            problems.add("could not start ffmpeg: ${e.javaClass.simpleName}")
            return PatchbayResult.Err(PatchbayError.Unsupported("Couldn't start ffmpeg: ${e.javaClass.simpleName}"))
        }
        // It was started before the camera was contacted, so it is closed here even if the stream never got as far as using it.
        try { return stream(lease, { decoder }, onFrame, alreadyStarted = true) } finally { decoder.close() }
    }

    private suspend fun playWith(lease: StreamLease, decoderFor: (VideoCodec) -> VideoDecoder, onFrame: (ByteArray) -> Unit): PatchbayResult<Unit> {
        started.incrementAndGet()
        return stream(lease, decoderFor, onFrame, alreadyStarted = false)
    }

    private class DecoderStartFailed(val reason: IOException) : RuntimeException("decoder did not start")

    private suspend fun stream(lease: StreamLease, decoderFor: (VideoCodec) -> VideoDecoder, onFrame: (ByteArray) -> Unit, alreadyStarted: Boolean): PatchbayResult<Unit> {
        var decoder: VideoDecoder? = null
        val result = try {
            RtspStreamClient(netGuard, config).stream(
                lease,
                onCodec = { codec ->
                    lastCodec = codec
                    val d = decoderFor(codec)
                    if (!alreadyStarted) {
                        try { d.start { jpeg -> framesShown.incrementAndGet(); onFrame(jpeg) } } catch (e: IOException) { throw DecoderStartFailed(e) }
                    }
                    decoder = d
                },
                onNal = { nal -> try { (decoder ?: throw DecoderGone()).write(nal) } catch (e: IOException) { throw DecoderGone() } },
            )
        } catch (e: DecoderGone) {
            PatchbayResult.Err(PatchbayError.Unsupported("ffmpeg stopped. Check that this is a working ffmpeg build."))
        } catch (e: DecoderStartFailed) {
            problems.add("could not start ffmpeg: ${e.reason.javaClass.simpleName}")
            PatchbayResult.Err(PatchbayError.Unsupported("Couldn't start ffmpeg: ${e.reason.javaClass.simpleName}"))
        } finally {
            decoder?.close()
        }
        // Fixed-shape reasons only ("the camera offers no H.264 or H.265 video...", "the camera stopped sending"); stopping on purpose is not a problem.
        if (result is PatchbayResult.Err && result.error !is PatchbayError.Cancelled) problems.add(result.error.message.filter { it.code in 32..126 }.take(120))
        return result
    }
}
