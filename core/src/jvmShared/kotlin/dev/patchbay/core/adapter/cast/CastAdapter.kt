package dev.patchbay.core.adapter.cast

import dev.patchbay.core.adapter.AdapterHealth
import dev.patchbay.core.adapter.DeviceAdapter
import dev.patchbay.core.adapter.DiscoveredDevice
import dev.patchbay.core.adapter.HealthState
import dev.patchbay.core.adapter.Pace
import dev.patchbay.core.adapter.Pairing
import dev.patchbay.core.adapter.PairingPrompt
import dev.patchbay.core.adapter.RecentProblems
import dev.patchbay.core.discovery.DeviceKey
import dev.patchbay.core.discovery.Finding
import dev.patchbay.core.model.AdapterId
import dev.patchbay.core.model.Capability
import dev.patchbay.core.model.CapabilityState
import dev.patchbay.core.model.Command
import dev.patchbay.core.model.ControlPath
import dev.patchbay.core.model.DeviceId
import dev.patchbay.core.model.DeviceKind
import dev.patchbay.core.model.DeviceSnapshot
import dev.patchbay.core.model.EpochMillis
import dev.patchbay.core.model.MediaAction
import dev.patchbay.core.model.PlaybackStatus
import dev.patchbay.core.model.Reachability
import dev.patchbay.core.net.LanAddress
import dev.patchbay.core.net.NetGuard
import dev.patchbay.core.net.TlsConnection
import dev.patchbay.core.net.orClose
import dev.patchbay.core.net.tls.PinnedTls
import dev.patchbay.core.result.PatchbayError
import dev.patchbay.core.result.PatchbayResult
import java.io.DataInputStream
import java.io.IOException
import java.io.OutputStream
import java.net.SocketTimeoutException
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

/**
 * Chromecast, Google TV and Cast speakers over Cast v2: TLS on 8009 with a trust-on-first-use key pin (ADR 0005),
 * heartbeat, receiver status (volume, running app) and media status. Controls: volume, mute, play, pause, stop.
 * Nothing is cast to the device and no app is launched.
 *
 * Cast devices renew their TLS key from time to time. At pairing the device also proves which device certificate it holds
 * (Cast device authentication, [CastDeviceAuth]) and that certificate's key is pinned too. When the TLS key later changes, the new
 * key is accepted only if the device signs it with the pinned device certificate; anything else is the usual loud, sticky
 * trust alert (ADR 0019). Google's certificate chain is deliberately not validated (docs/protocols/cast.md): the pins are the
 * trust anchor, and Google's CA expiry can't break us.
 *
 * Devices come from the network census (mDNS `_googlecast._tcp`) through [CastFinder].
 */
public class CastAdapter(
    private val netGuard: NetGuard,
    private val finder: CastFinder,
    private val config: Config = Config(),
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val pace: Pace = Pace(),
) : DeviceAdapter {

    public fun interface CastFinder {
        public suspend fun find(): List<Finding>
    }

    public data class Config(
        val port: Int = CastProtocol.PORT,
        val connectTimeoutMs: Int = 5_000,
        /** Read timeout: when nothing arrives, send a PING; three silent intervals in a row drop the session. */
        val heartbeatMs: Int = 5_000,
        /** How long a device has to answer the device-authentication challenge. */
        val deviceAuthTimeoutMs: Int = 5_000,
        val minEmitGapMs: Long = 250,
        val maxBackoffMs: Long = 60_000,
    )

    override val id: AdapterId = ID
    override fun trustChanged(device: DeviceId): Boolean = device in trustBroken
    override suspend fun unpair(device: DeviceId) { trustBroken -= device }
    override val requiresPairing: Boolean = true
    override val systemName: String = "Cast and Google TV"
    override val discoveryNote: String =
        "Chromecasts, Google TVs and speakers with Cast built in must be on and on the same network. A guest network or a VLAN hides them."

    /**
     * [pairedPin] is the TLS key pinned at pairing (what was stored); [pin] is the TLS key accepted now, which differs after a renewal
     * that device authentication vouched for. [deviceKey] is the pinned device certificate key, or null for pairings made before ADR 0019
     * or with a device that didn't authenticate.
     */
    private class Known(val address: LanAddress, val pairedPin: String?, val pin: String?, val name: String, val deviceKey: String?)

    private class Session(val tls: TlsConnection, val out: OutputStream) {
        @Volatile var transportId: String? = null
        @Volatile var mediaSessionId: Int? = null
        @Volatile var volume: Double? = null
        @Volatile var muted: Boolean? = null
        @Volatile var appName: String? = null
        @Volatile var media: CastProtocol.MediaStatus? = null

        /** The app that said goodbye last: its goodbye is not the device's. */
        @Volatile var closedApp: String? = null
        fun send(m: CastProtocol.Message) {
            synchronized(this) { out.write(CastProtocol.frame(m)); out.flush() }
        }
    }

    private val known = ConcurrentHashMap<DeviceId, Known>()
    private val sessions = ConcurrentHashMap<DeviceId, Session>()
    private val lastContact = ConcurrentHashMap<DeviceId, Long>()
    private val trustBroken = ConcurrentHashMap.newKeySet<DeviceId>()
    private val requestIds = AtomicInteger(1)

    /** Messages rejected as out of spec (diagnostics only). */
    @Volatile public var rejectedMessages: Long = 0
        private set

    private val problems = RecentProblems()
    private val namespacesSeen = ConcurrentHashMap<DeviceId, MutableSet<String>>()
    private val sessionsOpened = AtomicInteger()
    private val renewals = ConcurrentHashMap<DeviceId, Int>()
    private val random = SecureRandom()

    private fun rejected(why: String) {
        rejectedMessages++
        problems.add(why)
    }

    /** Which message namespaces a device uses is protocol shape, not content: kept (bounded, plain characters only) for the diagnostics report. */
    private fun noteNamespace(device: DeviceId, namespace: String) {
        val set = namespacesSeen.getOrPut(device) { ConcurrentHashMap.newKeySet() }
        if (set.size < MAX_NAMESPACES) set += namespace.filter { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' || it in "._:-" }.take(64)
    }

    override fun diagnostics(device: DeviceId): List<String> = buildList {
        val k = known[device]
        add("pinned key present: ${k?.pin != null}; connected now: ${sessions.containsKey(device)}; sessions opened by this adapter: ${sessionsOpened.get()}")
        add("device certificate pinned: ${k?.deviceKey != null}; renewed TLS keys accepted after device authentication: ${renewals[device] ?: 0}")
        namespacesSeen[device]?.sorted()?.let { add("message namespaces seen: ${it.joinToString(", ").ifEmpty { "none" }}") }
        sessions[device]?.let { add("volume reported: ${it.volume != null}; a media app is running: ${it.transportId != null}; media status reported: ${it.media != null}") }
    }

    override fun adapterDiagnostics(): List<String> = listOf("messages rejected as out of spec: $rejectedMessages") + problems.list().map { "problem: $it" }

    override fun discover(): Flow<DiscoveredDevice> = flow {
        for (f in finder.find()) {
            if (f.services.none { it.startsWith("_googlecast._tcp") }) continue
            val model = f.model?.take(32)
            emit(
                DiscoveredDevice(
                    adapter = ID, key = DeviceKey.of(f.ids["_googlecast._tcp"], f.address, minLength = 8), address = f.address, port = config.port,
                    kind = kindFor(model), vendor = "Google Cast", model = model ?: "Cast device",
                    displayName = f.friendlyName?.take(48)?.takeIf { it.isNotBlank() },
                    controlPath = ControlPath.LOCAL_AFTER_SETUP, seenAt = EpochMillis(clock()),
                ),
            )
        }
    }


    /** Audio-only models are speakers; everything else is a media receiver (Chromecast, Google TV, Cast TVs). */
    private fun kindFor(model: String?): DeviceKind {
        val m = model?.lowercase() ?: return DeviceKind.MEDIA_RECEIVER
        return if (listOf("mini", "home", "audio", "speaker", "nest hub", "max").any { it in m } && "tv" !in m) DeviceKind.SPEAKER else DeviceKind.MEDIA_RECEIVER
    }

    override fun deviceId(found: DiscoveredDevice): DeviceId = DeviceId("cast-${found.key.lowercase()}")

    override fun capabilities(device: DeviceId): List<Capability> = CAPABILITIES

    override fun restore(device: DeviceId, address: String, pairing: Pairing?): PatchbayResult<Unit> {
        val before = known[device]
        val samePairing = before != null && pairing?.pinnedFingerprint == before.pairedPin
        if (!samePairing) trustBroken -= device // a fresh pairing with a different key is a fresh decision to trust
        val a = when (val r = netGuard.address(address)) {
            is PatchbayResult.Ok -> r.value
            is PatchbayResult.Err -> return r
        }
        val moved = before?.address?.let { it != a } == true
        // A TLS key that device authentication vouched for this run stays accepted while the pairing is the same one.
        val pin = if (samePairing) before.pin else pairing?.pinnedFingerprint
        known[device] = Known(a, pairing?.pinnedFingerprint, pin, before?.name ?: "Cast device", pairing?.let { deviceKeyOf(it.secret) })
        if (moved) sessions.remove(device)?.tls?.close() // the old connection points at the old address; the next loop connects to the new one
        return PatchbayResult.Ok(Unit)
    }

    /**
     * Pairing is the fingerprint check only: there is no code. The pinned key is what later connections must present. The device is also
     * asked to authenticate; when it does, its device certificate key is pinned as well (stored as the pairing secret), so a later TLS key
     * renewal can be checked instead of raising a false alert. A device that doesn't authenticate still pairs, as before.
     */
    override suspend fun pair(device: DiscoveredDevice, prompt: PairingPrompt): PatchbayResult<Pairing> {
        val addr = when (val r = netGuard.address(device.address)) {
            is PatchbayResult.Ok -> r.value
            is PatchbayResult.Err -> return r
        }
        val name = device.displayName ?: "Cast device"
        val tls = when (val r = netGuard.connectTls(addr, config.port, pinnedSha256 = null, deviceName = name, timeoutMs = config.connectTimeoutMs)) {
            is PatchbayResult.Ok -> r.value
            is PatchbayResult.Err -> return r
        }
        val deviceKey = when (val r = tls.orClose { withContext(Dispatchers.IO) { authenticate(tls, pinned = null) } }) {
            is PatchbayResult.Ok -> r.value
            is PatchbayResult.Err -> { problems.add("device authentication at pairing: ${r.error.message}"); null }
        }
        val confirmed = try { prompt.confirmFingerprint(name, PinnedTls.display(tls.spkiSha256)) } finally { tls.close() }
        if (!confirmed) return PatchbayResult.Err(PatchbayError.Cancelled("pairing cancelled"))
        val id = deviceId(device)
        known[id] = Known(addr, tls.spkiSha256, tls.spkiSha256, name, deviceKey)
        return PatchbayResult.Ok(Pairing(id, deviceKey?.let(::secretFor) ?: ByteArray(0), tls.spkiSha256))
    }

    /**
     * Sends a device-authentication challenge on a fresh connection (before CONNECT) and checks the reply against the TLS certificate this
     * connection presented. Returns the device certificate's key hash. With [pinned], only that device certificate is accepted.
     */
    private fun authenticate(tls: TlsConnection, pinned: String?): PatchbayResult<String> {
        val nonce = ByteArray(NONCE_BYTES).also { random.nextBytes(it) }
        return try {
            val presented = tls.socket.session.peerCertificates.firstOrNull()?.encoded
                ?: return PatchbayResult.Err(PatchbayError.Unauthorized("the device presented no certificate"))
            val previousTimeout = tls.socket.soTimeout
            tls.socket.soTimeout = config.deviceAuthTimeoutMs
            val out = tls.socket.getOutputStream()
            out.write(CastProtocol.frameDeviceAuthChallenge(nonce)); out.flush()
            val input = DataInputStream(tls.socket.getInputStream())
            repeat(MAX_FRAMES_BEFORE_AUTH) {
                val header = ByteArray(4).also { input.readFully(it) }
                val n = when (val r = CastProtocol.frameLength(header)) {
                    is PatchbayResult.Ok -> r.value
                    is PatchbayResult.Err -> { rejected("frame length outside the allowed range"); return r }
                }
                val body = ByteArray(n).also { input.readFully(it) }
                val reply = when (val r = CastProtocol.decodeDeviceAuth(body)) {
                    is PatchbayResult.Ok -> r.value
                    is PatchbayResult.Err -> { if (r.error !is PatchbayError.Unsupported) rejected(r.error.message); return@repeat }
                }
                val response = when (val r = CastDeviceAuth.parseResponse(reply)) {
                    is PatchbayResult.Ok -> r.value
                    is PatchbayResult.Err -> { if (r.error !is PatchbayError.Unsupported) rejected("device-auth reply: ${r.error.message}"); return r }
                }
                tls.socket.soTimeout = previousTimeout
                return CastAuthCheck.verify(response, nonce, presented, pinned)
            }
            PatchbayResult.Err(PatchbayError.Unauthorized("the device did not answer the authentication challenge"))
        } catch (e: SocketTimeoutException) {
            PatchbayResult.Err(PatchbayError.Timeout("the device did not answer the authentication challenge in time"))
        } catch (e: IOException) {
            PatchbayResult.Err(PatchbayError.Unreachable("device authentication failed: ${e.javaClass.simpleName}"))
        }
    }

    override fun observe(device: DeviceId): Flow<DeviceSnapshot> = flow {
        var failures = 0
        var backoff = 2_000L
        while (currentCoroutineContext().isActive) {
            val session = when (val r = connect(device)) {
                is PatchbayResult.Ok -> r.value
                is PatchbayResult.Err -> {
                    failures++
                    problems.add("connect: ${r.error.message}")
                    emit(DeviceSnapshot(device, if (failures >= 3) Reachability.OFFLINE else Reachability.DEGRADED, emptyList(), EpochMillis(clock())))
                    backoff = min(backoff * 2, config.maxBackoffMs)
                    pace.pause(backoff)
                    continue
                }
            }
            failures = 0; backoff = 2_000L
            sessionsOpened.incrementAndGet()
            val input = DataInputStream(session.tls.socket.getInputStream())
            var silent = 0
            var lastEmit = 0L
            var said: List<CapabilityState>? = null
            try {
                while (currentCoroutineContext().isActive) {
                    val message = try {
                        readMessage(input)
                    } catch (e: SocketTimeoutException) {
                        if (++silent >= 3) break
                        session.send(CastProtocol.message(CastProtocol.RECEIVER, CastProtocol.NS_HEARTBEAT, CastProtocol.PING))
                        continue
                    }
                    silent = 0
                    val m = message ?: continue
                    lastContact[device] = clock()
                    noteNamespace(device, m.namespace)
                    val changed = handle(session, m)
                    // The gap only thins out repetitions: "connected" and "now playing" arrive together, and the second one must not be lost.
                    val states = statesOf(session)
                    if (changed && (states != said || clock() - lastEmit >= config.minEmitGapMs)) {
                        said = states
                        lastEmit = clock()
                        emit(DeviceSnapshot(device, Reachability.ONLINE, states, EpochMillis(clock())))
                    }
                    if (CastProtocol.messageType(m.payload) == "CLOSE" && m.namespace == CastProtocol.NS_CONNECTION && m.source != session.closedApp) break
                }
            } catch (e: IOException) {
                // fall through: the session ended; reconnect with back-off
            } finally {
                // Also when this is cancelled (removed, restarted): only its own connection, never one opened since.
                sessions.remove(device, session)
                session.tls.close()
            }
            emit(DeviceSnapshot(device, Reachability.DEGRADED, emptyList(), EpochMillis(clock())))
            pace.pause(backoff)
        }
    }.flowOn(Dispatchers.IO)

    /** Reads one framed message. A frame that doesn't parse is counted and skipped; a bad length ends the session. */
    private fun readMessage(input: DataInputStream): CastProtocol.Message? {
        val header = ByteArray(4).also { input.readFully(it) }
        val n = when (val r = CastProtocol.frameLength(header)) {
            is PatchbayResult.Ok -> r.value
            is PatchbayResult.Err -> { rejected("frame length outside the allowed range"); throw IOException("bad frame length") }
        }
        val body = ByteArray(n).also { input.readFully(it) }
        return when (val r = CastProtocol.decode(body)) {
            is PatchbayResult.Ok -> r.value
            is PatchbayResult.Err -> { if (r.error !is PatchbayError.Unsupported) rejected(r.error.message); null }
        }
    }

    /** Applies one message to the session. Returns true when something worth showing changed. */
    private fun handle(s: Session, m: CastProtocol.Message): Boolean {
        when (m.namespace) {
            CastProtocol.NS_CONNECTION -> {
                // An app says goodbye when it ends (a song is over, the next app starts). The device itself is still there.
                if (CastProtocol.messageType(m.payload) != "CLOSE" || m.source != s.transportId) return false
                s.closedApp = m.source
                s.transportId = null; s.media = null; s.mediaSessionId = null; s.appName = null
                return true
            }
            CastProtocol.NS_HEARTBEAT -> {
                if (CastProtocol.messageType(m.payload) == "PING") s.send(CastProtocol.message(CastProtocol.RECEIVER, CastProtocol.NS_HEARTBEAT, CastProtocol.PONG))
                return false
            }
            CastProtocol.NS_RECEIVER -> {
                val st = (CastProtocol.parseReceiverStatus(m.payload) as? PatchbayResult.Ok)?.value ?: run {
                    if (CastProtocol.messageType(m.payload) == "RECEIVER_STATUS") rejected("RECEIVER_STATUS did not have the expected shape")
                    return false
                }
                st.volume?.let { s.volume = it }
                st.muted?.let { s.muted = it }
                s.appName = st.appName
                val transport = st.transportId
                if (transport != s.transportId) {
                    s.transportId = transport
                    s.media = null; s.mediaSessionId = null
                    if (transport != null) {
                        s.send(CastProtocol.message(transport, CastProtocol.NS_CONNECTION, CastProtocol.CONNECT))
                        s.send(CastProtocol.message(transport, CastProtocol.NS_MEDIA, CastProtocol.getStatus(requestIds.getAndIncrement())))
                    }
                }
                return true
            }
            CastProtocol.NS_MEDIA -> {
                if (m.source != s.transportId) return false // only the app we connected to
                return when (val r = CastProtocol.parseMediaStatus(m.payload, s.media)) {
                    is PatchbayResult.Ok -> { s.media = r.value; s.mediaSessionId = r.value?.mediaSessionId; true }
                    is PatchbayResult.Err -> { if (CastProtocol.messageType(m.payload) == "MEDIA_STATUS") rejected("MEDIA_STATUS did not have the expected shape"); false }
                }
            }
        }
        return false
    }

    private fun statesOf(s: Session): List<CapabilityState> = buildList {
        s.volume?.let { add(CapabilityState.VolumeState((it * 100).roundToInt().coerceIn(0, 100), s.muted ?: false)) }
        val media = s.media
        val status = when (media?.playerState) {
            "PLAYING" -> PlaybackStatus.PLAYING
            "PAUSED" -> PlaybackStatus.PAUSED
            "BUFFERING" -> PlaybackStatus.BUFFERING
            else -> PlaybackStatus.IDLE
        }
        add(
            CapabilityState.MediaState(
                status, media?.title ?: s.appName, media?.artist,
                media?.positionSec?.let { (it * 1000).toLong() }, media?.durationSec?.let { (it * 1000).toLong() },
            ),
        )
    }

    private suspend fun connect(device: DeviceId): PatchbayResult<Session> {
        val k = known[device] ?: return PatchbayResult.Err(PatchbayError.Unreachable("unknown device"))
        // Sticky: once a different key was presented nothing is sent to this device until the owner removes it and pairs again.
        if (device in trustBroken) return PatchbayResult.Err(PatchbayError.TrustChanged(k.name, "${k.name} presented a different key than the one you paired"))
        val tls = when (val r = netGuard.connectTls(k.address, config.port, k.pin, k.name, config.connectTimeoutMs)) {
            is PatchbayResult.Ok -> r.value
            is PatchbayResult.Err -> {
                if (r.error !is PatchbayError.TrustChanged) return r
                when (val renewed = renewedKey(device, k)) {
                    is PatchbayResult.Ok -> renewed.value
                    is PatchbayResult.Err -> {
                        if (renewed.error is PatchbayError.Unreachable) return renewed // no answer at all: nothing learned, try again later
                        problems.add("a different TLS key: ${renewed.error.message}")
                        trustBroken += device
                        return r
                    }
                }
            }
        }
        return try {
            tls.socket.soTimeout = config.heartbeatMs
            val s = Session(tls, tls.socket.getOutputStream())
            s.send(CastProtocol.message(CastProtocol.RECEIVER, CastProtocol.NS_CONNECTION, CastProtocol.CONNECT))
            s.send(CastProtocol.message(CastProtocol.RECEIVER, CastProtocol.NS_RECEIVER, CastProtocol.getStatus(requestIds.getAndIncrement())))
            sessions[device] = s
            PatchbayResult.Ok(s)
        } catch (e: IOException) {
            tls.close()
            PatchbayResult.Err(PatchbayError.Unreachable("could not start a session: ${e.javaClass.simpleName}"))
        }
    }

    /**
     * The device presented a TLS key other than the pinned one. It is accepted only when device authentication on a new connection shows
     * the pinned device certificate signed it. Any other outcome is an error; only [PatchbayError.Unreachable] (the second connection never
     * got as far as TLS) leaves the decision for a later attempt.
     */
    private suspend fun renewedKey(device: DeviceId, k: Known): PatchbayResult<TlsConnection> {
        val deviceKey = k.deviceKey ?: return PatchbayResult.Err(PatchbayError.Unauthorized("no device certificate was pinned at pairing"))
        val tls = when (val r = netGuard.connectTls(k.address, config.port, pinnedSha256 = null, deviceName = k.name, timeoutMs = config.connectTimeoutMs)) {
            is PatchbayResult.Ok -> r.value
            is PatchbayResult.Err -> return r
        }
        return when (val r = tls.orClose { withContext(Dispatchers.IO) { authenticate(tls, pinned = deviceKey) } }) {
            is PatchbayResult.Ok -> {
                known[device] = Known(k.address, k.pairedPin, tls.spkiSha256, k.name, deviceKey)
                renewals.merge(device, 1, Int::plus)
                PatchbayResult.Ok(tls)
            }
            is PatchbayResult.Err -> {
                tls.close()
                // A reply that never came is not proof of anything, but the key did change: fail safe, never Unreachable here.
                if (r.error is PatchbayError.Unreachable) PatchbayResult.Err(PatchbayError.Unauthorized(r.error.message)) else r
            }
        }
    }

    override suspend fun command(device: DeviceId, command: Command): PatchbayResult<Unit> {
        val s = sessions[device] ?: return PatchbayResult.Err(PatchbayError.Unreachable("not connected to the device yet"))
        return try {
            when (command) {
                is Command.SetVolume -> {
                    s.send(CastProtocol.message(CastProtocol.RECEIVER, CastProtocol.NS_RECEIVER, CastProtocol.setVolume(command.level.coerceIn(0, 100) / 100.0, requestIds.getAndIncrement())))
                    PatchbayResult.Ok(Unit)
                }
                is Command.SetMute -> {
                    s.send(CastProtocol.message(CastProtocol.RECEIVER, CastProtocol.NS_RECEIVER, CastProtocol.setMuted(command.muted, requestIds.getAndIncrement())))
                    PatchbayResult.Ok(Unit)
                }
                is Command.Media -> {
                    val type = when (command.action) {
                        MediaAction.PLAY -> "PLAY"
                        MediaAction.PAUSE -> "PAUSE"
                        MediaAction.STOP -> "STOP"
                        else -> return PatchbayResult.Err(PatchbayError.Unsupported("only play, pause and stop are supported for Cast"))
                    }
                    val transport = s.transportId
                    val mediaId = s.mediaSessionId
                    if (transport == null || mediaId == null) return PatchbayResult.Err(PatchbayError.Unsupported("nothing is playing on this device"))
                    s.send(CastProtocol.message(transport, CastProtocol.NS_MEDIA, CastProtocol.mediaCommand(type, mediaId, requestIds.getAndIncrement())))
                    PatchbayResult.Ok(Unit)
                }
                else -> PatchbayResult.Err(PatchbayError.Unsupported("Cast devices accept volume, mute, play, pause and stop"))
            }
        } catch (e: IOException) {
            PatchbayResult.Err(PatchbayError.Unreachable("the connection to the device dropped"))
        }
    }

    override suspend fun health(device: DeviceId): AdapterHealth {
        val k = known[device] ?: return AdapterHealth(HealthState.UNPAIRED, null, "not discovered yet")
        val last = lastContact[device]?.let(::EpochMillis)
        return when {
            device in trustBroken -> AdapterHealth(HealthState.TRUST_CHANGED, last, "${k.name} presented a different key than the one you paired")
            sessions.containsKey(device) -> AdapterHealth(HealthState.OK, last, null)
            else -> AdapterHealth(HealthState.UNREACHABLE, last, null)
        }
    }

    public companion object {
        private const val MAX_NAMESPACES = 12
        private const val NONCE_BYTES = 16
        /** Messages a device may send before its device-auth reply (real ones send none). */
        private const val MAX_FRAMES_BEFORE_AUTH = 4
        private const val SECRET_PREFIX = "cast-da:v1:"

        /** The pairing secret holds the pinned device certificate key (64 hex digits). It is not secret, but it is stored with the pairing. */
        private fun secretFor(deviceKey: String): ByteArray = (SECRET_PREFIX + deviceKey.lowercase()).encodeToByteArray()

        private fun deviceKeyOf(secret: ByteArray): String? {
            if (secret.size != SECRET_PREFIX.length + 64) return null
            val text = secret.decodeToString()
            if (!text.startsWith(SECRET_PREFIX)) return null
            return text.removePrefix(SECRET_PREFIX).takeIf { key -> key.all { it in '0'..'9' || it in 'a'..'f' } }
        }
        public val ID: AdapterId = AdapterId("cast-v2")

        public val CAPABILITIES: List<Capability> = listOf(
            Capability.Volume(maximum = 100, supportsMute = true),
            Capability.MediaTransport(setOf(MediaAction.PLAY, MediaAction.PAUSE, MediaAction.STOP)),
        )
    }
}
