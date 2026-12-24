package dev.patchbay.simulators

import dev.patchbay.core.net.tls.ClientIdentity
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.Socket
import java.security.KeyFactory
import java.security.KeyStore
import java.security.PrivateKey
import java.security.Signature
import java.security.cert.CertificateFactory
import java.security.spec.PKCS8EncodedKeySpec
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLServerSocket
import javax.net.ssl.SSLSocket
import kotlin.concurrent.thread

/**
 * A fake Chromecast: Cast v2 over TLS (self-signed, like the real device) with its own independent protobuf framing, so a
 * mistake in the adapter's codec isn't mirrored here. Answers connect and heartbeat, receiver status and volume, and the media
 * namespace of a running app. Binds loopback only. Fault injection: [offline], [badLength], [garbageFrames].
 *
 * Device authentication: with a [deviceCertificate], a challenge is answered like a real device does, by signing the nonce followed by
 * this connection's TLS certificate with the device key. Without one the simulator answers with an auth error. Faults: [badDeviceSignature],
 * [echoNonce].
 */
public class CastSimulator(
    public val address: String,
    keyStore: KeyStore,
    keyPassword: CharArray,
    public val friendlyName: String = "Living room TV",
    port: Int = 0,
    private val deviceCertificate: Identity? = null,
) : AutoCloseable {

    /** A certificate and its key (RSA-2048, self-signed). Used as a device certificate, or as a TLS identity through [keyStore]. */
    public class Identity(public val certificate: ByteArray, public val key: PrivateKey) {
        public fun keyStore(password: CharArray): KeyStore = KeyStore.getInstance("PKCS12").apply {
            load(null, null)
            val cert = CertificateFactory.getInstance("X.509").generateCertificate(certificate.inputStream())
            setKeyEntry("device", key, password, arrayOf(cert))
        }

        public companion object {
            public fun generate(name: String = "Cast device"): Identity {
                val b = ClientIdentity.generate(name).toBytes() // 2-byte length, certificate DER, PKCS#8 key
                val n = ((b[0].toInt() and 0xff) shl 8) or (b[1].toInt() and 0xff)
                val key = KeyFactory.getInstance("RSA").generatePrivate(PKCS8EncodedKeySpec(b.copyOfRange(2 + n, b.size)))
                return Identity(b.copyOfRange(2, 2 + n), key)
            }
        }
    }

    init {
        require(address.startsWith("127.")) { "simulators bind loopback only" }
    }

    /** Connections the app has open right now. */
    public val openConnections: AtomicInteger = AtomicInteger()

    @Volatile public var volume: Double = 0.4
    @Volatile public var muted: Boolean = false
    @Volatile public var appRunning: Boolean = true
    @Volatile public var playerState: String = "PLAYING"
    @Volatile public var offline: Boolean = false
    @Volatile public var badLength: Boolean = false
    @Volatile public var garbageFrames: Boolean = false
    /** Signs the wrong bytes, like an impostor replaying a captured device certificate. */
    @Volatile public var badDeviceSignature: Boolean = false
    /** Older receivers leave the nonce out of the reply and sign the TLS certificate alone. */
    @Volatile public var echoNonce: Boolean = true
    /** Device-auth challenges received. */
    @Volatile public var authChallenges: Int = 0

    /** Every message received: namespace, destination and payload. */
    public val received: MutableList<Triple<String, String, String>> = CopyOnWriteArrayList()

    private val bind = InetAddress.getByName(address)
    private val server: SSLServerSocket
    public val port: Int get() = server.localPort
    private val clients = CopyOnWriteArrayList<OutputStream>()
    private val sockets = CopyOnWriteArrayList<Socket>()

    init {
        val kmf = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).apply { init(keyStore, keyPassword) }
        val ctx = SSLContext.getInstance("TLS").apply { init(kmf.keyManagers, null, null) }
        server = ctx.serverSocketFactory.createServerSocket(port, 8, bind) as SSLServerSocket
        thread(isDaemon = true, name = "cast-sim-accept") {
            while (!server.isClosed) {
                val c = runCatching { server.accept() }.getOrNull() ?: break
                thread(isDaemon = true, name = "cast-sim-conn") { openConnections.incrementAndGet(); runCatching { serve(c) }; runCatching { c.close() }; openConnections.decrementAndGet() }
            }
        }
    }

    private fun serve(c: Socket) {
        sockets += c
        if (offline) return
        val inp = DataInputStream(c.getInputStream())
        val out = c.getOutputStream()
        clients += out
        try {
            if (badLength) { out.write(byteArrayOf(0x7f, 0x7f, 0x7f, 0x7f)); out.flush(); return }
            if (garbageFrames) { send(out, byteArrayOf(0x7f, 0x01, 0x02), raw = true); }
            while (true) {
                val len = inp.readInt()
                if (len !in 1..65_536) return
                val body = ByteArray(len).also { inp.readFully(it) }
                val m = decode(body) ?: continue
                if (m.ns.endsWith("deviceauth")) { authChallenges++; answerAuth(out, c, m); continue }
                received += Triple(m.ns, m.dest, m.payload)
                // A real device answers with the request's own id (pychromecast waits for it); status it pushes by itself uses 0.
                val id = Regex(""""requestId"\s*:\s*(\d+)""").find(m.payload)?.groupValues?.get(1)?.toIntOrNull() ?: 1
                when {
                    m.ns.endsWith("heartbeat") && "PING" in m.payload -> reply(out, "receiver-0", m.ns, """{"type":"PONG"}""", m.src)
                    m.ns.endsWith("receiver") && "GET_STATUS" in m.payload -> reply(out, "receiver-0", m.ns, receiverStatus(id), m.src)
                    m.ns.endsWith("receiver") && "SET_VOLUME" in m.payload -> {
                        Regex(""""level"\s*:\s*([0-9.]+)""").find(m.payload)?.let { volume = it.groupValues[1].toDouble() }
                        Regex(""""muted"\s*:\s*(true|false)""").find(m.payload)?.let { muted = it.groupValues[1].toBoolean() }
                        broadcast("receiver-0", m.ns, receiverStatus(id), m.src)
                    }
                    m.ns.endsWith("media") && "GET_STATUS" in m.payload -> reply(out, "web-5", m.ns, mediaStatus(id), m.src)
                    m.ns.endsWith("media") && ("\"PLAY\"" in m.payload || "\"PAUSE\"" in m.payload || "\"STOP\"" in m.payload) -> {
                        playerState = when {
                            "\"PLAY\"" in m.payload -> "PLAYING"
                            "\"PAUSE\"" in m.payload -> "PAUSED"
                            else -> "IDLE"
                        }
                        if (playerState == "IDLE") appRunning = false
                        broadcast("web-5", m.ns, mediaStatus(id), m.src)
                        if (!appRunning) broadcast("receiver-0", "urn:x-cast:com.google.cast.receiver", receiverStatus())
                    }
                }
            }
        } finally {
            clients -= out
        }
    }

    /** What a device really sends when somebody pauses it: only what changed. */
    public fun pushPartialMedia(state: String) {
        playerState = state
        broadcast("web-5", "urn:x-cast:com.google.cast.media", """{"type":"MEDIA_STATUS","requestId":0,"status":[{"mediaSessionId":3,"playerState":"$state"}]}""")
    }

    /** The app ends: it closes its own channel, then the device says that nothing runs. */
    public fun endApp() {
        appRunning = false
        goodbyeFrom("web-5")
        pushStatus()
    }

    public fun goodbyeFrom(app: String): Unit = broadcast(app, "urn:x-cast:com.google.cast.tp.connection", """{"type":"CLOSE"}""")

    /** Pushes the current receiver status to every client, like the device does when something changes. */
    public fun pushStatus() {
        broadcast("receiver-0", "urn:x-cast:com.google.cast.receiver", receiverStatus())
    }

    private fun receiverStatus(requestId: Int = 0): String {
        val apps = if (appRunning) ""","applications":[{"displayName":"YouTube","appId":"233637DE","transportId":"web-5","sessionId":"s1"}]""" else ""
        return """{"type":"RECEIVER_STATUS","requestId":$requestId,"status":{"volume":{"level":$volume,"muted":$muted}$apps}}"""
    }

    private fun mediaStatus(requestId: Int = 0): String =
        if (!appRunning || playerState == "IDLE") """{"type":"MEDIA_STATUS","requestId":$requestId,"status":[]}"""
        else """{"type":"MEDIA_STATUS","requestId":$requestId,"status":[{"mediaSessionId":3,"playerState":"$playerState","currentTime":12.5,"media":{"duration":240.0,"metadata":{"title":"Song","artist":"Band"}}}]}"""

    private fun reply(out: OutputStream, src: String, ns: String, payload: String, to: String = "sender-patchbay") = send(out, encode(src, to, ns, payload))

    private fun broadcast(src: String, ns: String, payload: String, to: String = "sender-patchbay") {
        val bytes = encode(src, to, ns, payload)
        for (o in clients) runCatching { send(o, bytes) }
    }

    private fun send(out: OutputStream, body: ByteArray, raw: Boolean = false) = synchronized(out) {
        if (!raw) out.write(byteArrayOf((body.size ushr 24).toByte(), (body.size ushr 16).toByte(), (body.size ushr 8).toByte(), body.size.toByte())) else out.write(byteArrayOf(0, 0, 0, body.size.toByte()))
        out.write(body); out.flush()
    }

    /** Signs nonce || TLS certificate with the device key (SHA256withRSA, PKCS#1 v1.5), as the device-auth challenge asked. */
    private fun answerAuth(out: OutputStream, c: Socket, m: Msg) {
        val identity = deviceCertificate
        val reply = if (identity == null) {
            pb { bytes(3, pb { varint(1, 0) }) } // AuthError { error_type = INTERNAL_ERROR }
        } else {
            val challenge = fields(fields(m.binary ?: return)[1] ?: return)
            val nonce = challenge[2] ?: ByteArray(0)
            val tls = (c as SSLSocket).session.localCertificates.first().encoded
            val signed = (if (echoNonce) nonce else ByteArray(0)) + if (badDeviceSignature) tls.copyOf().also { it[it.size - 1] = (it.last() + 1).toByte() } else tls
            val signature = Signature.getInstance("SHA256withRSA").run { initSign(identity.key); update(signed); sign() }
            pb {
                bytes(2, pb {
                    bytes(1, signature); bytes(2, identity.certificate); varint(4, 1); varint(6, 1)
                    if (echoNonce) bytes(5, nonce)
                })
            }
        }
        send(out, pb {
            varint(1, 0); bytes(2, "receiver-0".toByteArray()); bytes(3, m.src.toByteArray()); bytes(4, m.ns.toByteArray())
            varint(5, 1); bytes(7, reply)
        })
    }

    // ---- independent protobuf (varint + length-delimited only) ----

    private class Pb {
        val o = ByteArrayOutputStream()
        fun v(x: Int) { var n = x; while (n >= 0x80) { o.write((n and 0x7f) or 0x80); n = n ushr 7 }; o.write(n) }
        fun varint(f: Int, x: Int) { o.write(f shl 3); v(x) }
        fun bytes(f: Int, b: ByteArray) { o.write((f shl 3) or 2); v(b.size); o.write(b) }
    }

    private fun pb(build: Pb.() -> Unit): ByteArray = Pb().apply(build).o.toByteArray()

    /** The length-delimited fields of a message by number (last one wins); varints are skipped. */
    private fun fields(b: ByteArray): Map<Int, ByteArray> {
        val m = HashMap<Int, ByteArray>()
        var i = 0
        fun v(): Int { var r = 0; var sh = 0; while (true) { val x = b[i++].toInt() and 0xff; r = r or ((x and 0x7f) shl sh); if (x < 0x80) return r; sh += 7 } }
        return try {
            while (i < b.size) {
                val tag = v()
                if (tag and 7 == 0) { v(); continue }
                val len = v(); m[tag ushr 3] = b.copyOfRange(i, i + len); i += len
            }
            m
        } catch (e: Exception) { emptyMap() }
    }

    private class Msg(val src: String, val dest: String, val ns: String, val payload: String, val binary: ByteArray?)

    private fun encode(src: String, dest: String, ns: String, payload: String): ByteArray {
        val o = ByteArrayOutputStream()
        fun v(x: Int) { var n = x; while (n >= 0x80) { o.write((n and 0x7f) or 0x80); n = n ushr 7 }; o.write(n) }
        fun s(f: Int, t: String) { val b = t.toByteArray(); o.write((f shl 3) or 2); v(b.size); o.write(b) }
        o.write(0x08); o.write(0); s(2, src); s(3, dest); s(4, ns); o.write(0x28); o.write(0); s(6, payload)
        return o.toByteArray()
    }

    private fun decode(b: ByteArray): Msg? {
        var i = 0
        fun v(): Int { var r = 0; var sh = 0; while (true) { val x = b[i++].toInt() and 0xff; r = r or ((x and 0x7f) shl sh); if (x < 0x80) return r; sh += 7 } }
        var src = ""; var dest = ""; var ns = ""; var payload = ""; var binary: ByteArray? = null
        return try {
            while (i < b.size) {
                val tag = v()
                if (tag and 7 == 0) { v(); continue }
                val len = v()
                if (tag ushr 3 == 7) binary = b.copyOfRange(i, i + len)
                val t = String(b, i, len); i += len
                when (tag ushr 3) { 2 -> src = t; 3 -> dest = t; 4 -> ns = t; 6 -> payload = t }
            }
            Msg(src, dest, ns, payload, binary)
        } catch (e: Exception) { null }
    }

    /** Like a device that is switched off or replaced: stops accepting and drops the connections it has. */
    override fun close() {
        server.close()
        sockets.forEach { runCatching { it.close() } }
    }
}
