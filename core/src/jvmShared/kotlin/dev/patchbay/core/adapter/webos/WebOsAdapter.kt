package dev.patchbay.core.adapter.webos

import dev.patchbay.core.adapter.AdapterHealth
import dev.patchbay.core.adapter.DeviceAdapter
import dev.patchbay.core.adapter.DiscoveredDevice
import dev.patchbay.core.adapter.HealthState
import dev.patchbay.core.adapter.ManualAdd
import dev.patchbay.core.adapter.Pace
import dev.patchbay.core.adapter.Pairing
import dev.patchbay.core.adapter.PairingPrompt
import dev.patchbay.core.adapter.RecentProblems
import dev.patchbay.core.discovery.Asking
import dev.patchbay.core.discovery.DeviceKey
import dev.patchbay.core.discovery.Ssdp
import dev.patchbay.core.home.Names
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
import dev.patchbay.core.model.Reachability
import dev.patchbay.core.model.RemoteKey
import dev.patchbay.core.net.GuardedUdp
import dev.patchbay.core.net.LanAddress
import dev.patchbay.core.net.NetGuard
import dev.patchbay.core.net.WakeOnLan
import dev.patchbay.core.net.orClose
import dev.patchbay.core.net.tls.PinnedTls
import dev.patchbay.core.net.ws.WebSocketClient
import dev.patchbay.core.result.PatchbayError
import dev.patchbay.core.result.PatchbayResult
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.min
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * LG webOS TVs over SSAP (docs/protocols/lg-webos.md).
 *
 * - **TLS only** (`wss://:3001`), with the TV's self-signed key pinned on first use (ADR 0005). The legacy
 *   cleartext `ws://:3000` is never used, so the client key never crosses the LAN in the clear.
 * - Pairing needs the user twice: confirm the fingerprint in Patchbay, then accept the prompt on the TV.
 * - Power-on uses Wake-on-LAN. The TV's MAC is read over the authenticated connection, so the TV must have been
 *   reached once this session, and "Turn on via Wi-Fi" must be enabled on the TV.
 */
public class WebOsAdapter(
    private val netGuard: NetGuard,
    private val config: Config = Config(),
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val pace: Pace = Pace(),
) : DeviceAdapter, AutoCloseable {

    public data class Config(
        val ssdpTargets: List<String> = listOf(Ssdp.GROUP_V4),
        val ssdpPort: Int = Ssdp.PORT,
        val wssPort: Int = Ssap.WSS_PORT,
        /** Where the oldest sets listen, unencrypted. Only looked at to say so, never used. */
        val oldPort: Int = 3000,
        val scanWindowMs: Long = 4_000,
        val replyTimeoutMs: Int = 4_000,
        val pairingTimeoutMs: Int = 60_000,
        val pollIntervalMs: Long = 5_000,
        val maxBackoffMs: Long = 60_000,
        val bindLoopbackOnly: Boolean = false,
        /** Where magic packets go: LAN broadcast plus the TV's own address. */
        val wolTargets: List<String> = listOf(WakeOnLan.BROADCAST),
        val wolPort: Int = WakeOnLan.PORT,
    )

    override val id: AdapterId = ID
    override fun trustChanged(device: DeviceId): Boolean = device in trustBroken
    override suspend fun unpair(device: DeviceId) { trustBroken -= device }
    override val systemName: String = "LG TVs"
    override val discoveryNote: String = "The TV must be on, on the same network, with “LG Connect Apps” (or “Mobile TV On”) enabled in its settings. If a scan still misses it, add it by its address below."
    override val requiresPairing: Boolean = true
    override val manualAdd: ManualAdd = ManualAdd(ID, "LG TV", "Name (optional)", keyOptional = true)

    private class Known(val address: LanAddress, val clientKey: String?, val pin: String?, val name: String)

    private class Session(val ws: WebSocketClient, val device: DeviceId) {
        var nextId = 1
        val lock = Mutex()
        var inputsRead = false

        /** What this session has already been asked, so that a TV that refuses isn't asked every few seconds. */
        var appsAsked = false
        var keysAsked = false
        var tellsFront = true
    }

    /** The connection remote keys go over, opened with the first press. */
    private class KeySocket(val ws: WebSocketClient, @Volatile var usedAt: Long)

    private val known = ConcurrentHashMap<DeviceId, Known>()

    /** Each TV's inputs, as last listed. Kept when the connection drops, so an input can be chosen right after it is back. */
    private val inputs = ConcurrentHashMap<DeviceId, List<Ssap.Input>>()
    private val apps = ConcurrentHashMap<DeviceId, List<Ssap.App>>()

    /** TVs that let this pairing press keys. Older ones may refuse; then the arrows aren't offered. */
    private val takesKeys = ConcurrentHashMap.newKeySet<DeviceId>()
    private val keySockets = ConcurrentHashMap<DeviceId, KeySocket>()
    private val sessionLocks = ConcurrentHashMap<DeviceId, Mutex>()
    private val keyLocks = ConcurrentHashMap<DeviceId, Mutex>()
    private val sessions = ConcurrentHashMap<DeviceId, Session>()
    private val lastContact = ConcurrentHashMap<DeviceId, Long>()
    private val trustBroken = ConcurrentHashMap.newKeySet<DeviceId>()
    private val macs = ConcurrentHashMap<DeviceId, ByteArray>()

    /** What each TV called itself while pairing, to tell several apart. */
    private val models = ConcurrentHashMap<DeviceId, String>()
    override fun learned(device: DeviceId): Pair<DeviceKind, String>? = models[device]?.let { DeviceKind.TV to it }

    private val problems = RecentProblems()
    private val uriOutcomes = ConcurrentHashMap<DeviceId, ConcurrentHashMap<String, String>>()
    private val sessionsOpened = AtomicInteger()

    /** Which of our own request addresses the TV answered and which it refused: this differs between webOS versions, so it is what a report needs. */
    private fun note(device: DeviceId, uri: String, r: PatchbayResult<JsonObject>) {
        val map = uriOutcomes.getOrPut(device) { ConcurrentHashMap() }
        if (map.size >= MAX_URIS && !map.containsKey(uri)) return
        val outcome = when (r) {
            is PatchbayResult.Ok -> "ok"
            is PatchbayResult.Err -> "failed: " + r.error.message.filter { it.code in 32..126 }.take(60)
        }
        map[uri] = outcome
        if (r is PatchbayResult.Err) problems.add("${spoken(uri)} $outcome")
    }

    /** Slashes become spaces so a long request address is not mistaken for a token by the redactor. */
    private fun spoken(uri: String): String = uri.replace('/', ' ')

    override fun diagnostics(device: DeviceId): List<String> = buildList {
        val k = known[device]
        add("client key stored: ${k?.clientKey != null}; pinned key present: ${k?.pin != null}; connected now: ${sessions.containsKey(device)}; sessions opened by this adapter: ${sessionsOpened.get()}")
        add("Wake-on-LAN address learned: ${macs.containsKey(device)}; inputs listed by the TV: ${inputs[device]?.size ?: "unknown"}; apps: ${apps[device]?.size ?: "unknown"}; takes remote keys: ${device in takesKeys}")
        uriOutcomes[device]?.entries?.sortedBy { it.key }?.forEach { (uri, outcome) -> add("request ${spoken(uri)}: $outcome") }
    }

    override fun adapterDiagnostics(): List<String> = problems.list().map { "problem: $it" }

    override fun discover(): Flow<DiscoveredDevice> = channelFlow {
        val sock = (netGuard.openUdp(0, config.bindLoopbackOnly) as? PatchbayResult.Ok)?.value ?: return@channelFlow
        sock.use { s ->
            val asking = launch {
                Asking.repeatedly {
                    for (t in config.ssdpTargets) (netGuard.address(t) as? PatchbayResult.Ok)?.value?.let {
                        s.send(it, config.ssdpPort, Ssdp.search(Ssap.SSDP_ST))
                        // Some sets ignore that question but answer the one every casting TV answers; they still say they run webOS.
                        s.send(it, config.ssdpPort, Ssdp.search(DIAL_ST))
                    }
                }
            }
            val seen = HashSet<String>()
            val heard = HashSet<LanAddress>()
            val onlySaysWebOs = LinkedHashSet<LanAddress>()
            val deadline = System.nanoTime() + config.scanWindowMs * 1_000_000
            while (currentCoroutineContext().isActive) {
                val left = ((deadline - System.nanoTime()) / 1_000_000).toInt()
                if (left <= 0) break
                val (from, key) = nextTv(s, left, onlySaysWebOs) ?: continue
                heard += from
                if (seen.add(key)) send(found(from, key, null))
            }
            asking.cancel()
            for (from in onlySaysWebOs - heard) {
                // One already known at that address is that one, whatever its key.
                if (known.values.any { it.address == from }) continue
                val port = (netGuard.connectTcp(from, config.wssPort, 1_500) as? PatchbayResult.Ok)?.value ?: continue
                port.close()
                send(found(from, DeviceKey.byAddress(from.literal), null))
            }
        }
    }

    /** The next answer from an LG TV within [timeoutMs]: where it came from and the TV's key. */
    private suspend fun nextTv(s: GuardedUdp, timeoutMs: Int, otherWebOs: MutableSet<LanAddress>? = null): Pair<LanAddress, String>? {
        val d = (s.receive(4_096, timeoutMs) as? PatchbayResult.Ok)?.value ?: return null
        val reply = (Ssdp.parse(d.payload) as? PatchbayResult.Ok)?.value ?: return null
        if (reply.st?.contains("webos-second-screen") != true) {
            if (reply.server?.contains("webos", ignoreCase = true) == true && (otherWebOs?.size ?: MAX_OTHERS) < MAX_OTHERS) otherWebOs?.add(d.from)
            return null
        }
        // A TV that was added by address, before it ever answered a search, stays the same TV.
        val byAddress = DeviceKey.byAddress(d.from.literal)
        if (known[DeviceId("lg-webos-$byAddress")]?.address == d.from) return d.from to byAddress
        val key = reply.usn?.substringAfter("uuid:")?.substringBefore("::")?.filter { it.isLetterOrDigit() || it == '-' }?.take(48)?.takeIf { it.isNotEmpty() }
        return d.from to (key ?: d.from.literal.replace('.', '-').replace(':', '-'))
    }

    private fun found(from: LanAddress, key: String, name: String?): DiscoveredDevice {
        known.putIfAbsent(DeviceId("lg-webos-$key"), Known(from, null, null, "LG TV"))
        return DiscoveredDevice(
            adapter = ID, key = key, address = from.literal, port = config.wssPort, kind = DeviceKind.TV, vendor = "LG", model = "webOS TV",
            displayName = name, controlPath = ControlPath.LOCAL, seenAt = EpochMillis(clock()),
        )
    }

    /** For Add by address: a placeholder; [resolveManual] then looks whether a TV is there. */
    override fun manualDevice(address: String, key: String, choice: String?): PatchbayResult<DiscoveredDevice> {
        val a = when (val r = netGuard.address(address)) {
            is PatchbayResult.Ok -> r.value
            is PatchbayResult.Err -> return r
        }
        return PatchbayResult.Ok(
            DiscoveredDevice(
                adapter = ID, key = "pending", address = a.literal, port = config.wssPort, kind = DeviceKind.TV, vendor = "LG", model = "webOS TV",
                displayName = Names.clean(key), controlPath = ControlPath.LOCAL, seenAt = EpochMillis(clock()),
            ),
        )
    }

    /** Asks the TV directly who it is; one that doesn't say is still accepted if its control port is open. Nothing is sent to that port before pairing. */
    override suspend fun resolveManual(found: DiscoveredDevice): PatchbayResult<DiscoveredDevice> {
        val addr = when (val r = netGuard.address(found.address)) {
            is PatchbayResult.Ok -> r.value
            is PatchbayResult.Err -> return r
        }
        val said = (netGuard.openUdp(0, config.bindLoopbackOnly) as? PatchbayResult.Ok)?.value?.use { s ->
            s.send(addr, config.ssdpPort, Ssdp.search(Ssap.SSDP_ST, mx = 1))
            nextTv(s, DIRECT_ANSWER_MS)?.takeIf { it.first == addr }?.second
        }
        if (said != null) return PatchbayResult.Ok(found(addr, said, found.displayName))
        return when (val r = netGuard.connectTcp(addr, config.wssPort, 2_000)) {
            is PatchbayResult.Ok -> { r.value.close(); PatchbayResult.Ok(found(addr, DeviceKey.byAddress(addr.literal), found.displayName)) }
            is PatchbayResult.Err -> PatchbayResult.Err(PatchbayError.Unreachable("No LG TV answered at that address. Check the IP, and that the TV is on."))
        }
    }

    override fun deviceId(found: DiscoveredDevice): DeviceId = DeviceId("lg-webos-${found.key}")

    override fun capabilities(device: DeviceId): List<Capability> = buildList {
        add(Capability.Power)
        add(Capability.Volume(maximum = 100, supportsMute = true))
        add(Capability.InputSource(inputs[device]?.map { it.label } ?: emptyList()))
        add(Capability.MediaTransport(setOf(MediaAction.PLAY, MediaAction.PAUSE, MediaAction.STOP)))
        apps[device]?.takeIf { it.isNotEmpty() }?.let { list -> add(Capability.Apps(list.map { it.name })) }
        if (device in takesKeys) add(Capability.RemoteKeys(KEYS))
    }

    override fun restore(device: DeviceId, address: String, pairing: Pairing?): PatchbayResult<Unit> {
        if (pairing?.pinnedFingerprint != known[device]?.pin) trustBroken -= device // a fresh pairing with a different key is a fresh decision to trust
        val a = when (val r = netGuard.address(address)) {
            is PatchbayResult.Ok -> r.value
            is PatchbayResult.Err -> return r
        }
        // Secret = client key, optionally followed by "\n" + the TV's MAC (learned at pairing, for Wake-on-LAN).
        val parts = pairing?.secret?.decodeToString()?.split('\n')
        parts?.getOrNull(1)?.let(WakeOnLan::parseMac)?.let { macs[device] = it }
        known[device] = Known(a, parts?.firstOrNull(), pairing?.pinnedFingerprint, "LG TV")
        hangUp(device)
        return PatchbayResult.Ok(Unit)
    }

    override suspend fun pair(device: DiscoveredDevice, prompt: PairingPrompt): PatchbayResult<Pairing> {
        val id = deviceId(device)
        val addr = when (val r = netGuard.address(device.address)) {
            is PatchbayResult.Ok -> r.value
            is PatchbayResult.Err -> return r
        }
        val tls = when (val r = netGuard.connectTls(addr, config.wssPort, pinnedSha256 = null, deviceName = "TV", timeoutMs = config.replyTimeoutMs)) {
            is PatchbayResult.Ok -> r.value
            is PatchbayResult.Err -> {
                val old = (netGuard.connectTcp(addr, config.oldPort, 1_500) as? PatchbayResult.Ok)?.value?.also { it.close() } != null
                return if (old) PatchbayResult.Err(PatchbayError.Unsupported("This TV only offers an unencrypted connection, as LG's oldest smart TVs do. Patchbay doesn't use those.")) else r
            }
        }
        // 1. The user confirms the TV's key before we send anything that matters.
        if (!tls.orClose { prompt.confirmFingerprint(device.displayName ?: "LG TV", PinnedTls.display(tls.spkiSha256)) }) {
            tls.close()
            return PatchbayResult.Err(PatchbayError.Cancelled("pairing cancelled"))
        }
        val ws = when (val r = tls.orClose { withContext(Dispatchers.IO) { WebSocketClient.handshake(tls.socket, "${addr.literal}:${config.wssPort}") } }) {
            is PatchbayResult.Ok -> r.value
            is PatchbayResult.Err -> { tls.close(); return r }
        }
        return ws.orClose { withContext(Dispatchers.IO) {
            try {
                ws.sendText(Ssap.hello())
                expect<Ssap.Incoming.Hello>(ws) ?: return@withContext err("TV didn't say hello")
                // Newer sets say this only to someone who has not registered yet.
                ws.sendText(Ssap.request("pb_info", "system/getSystemInfo"))
                (next(ws) as? Ssap.Incoming.Response)?.payload?.let(Ssap::model)?.let { models[id] = it }
                ws.sendText(Ssap.register(null))
                // 2. The TV shows its own prompt; tell the user, then wait (up to a minute) for them to accept.
                tls.socket.soTimeout = config.pairingTimeoutMs
                val first = next(ws).let { if (it is Ssap.Incoming.Response && it.id == "pb_info") next(ws) else it } // a slow answer to the question before
                when (first) {
                    is Ssap.Incoming.PromptShown -> prompt.instruct("Accept the “Patchbay” request on your TV")
                    is Ssap.Incoming.Registered -> return@withContext PatchbayResult.Ok(Pairing(id, secretFor(ws, first.clientKey ?: return@withContext err("the TV gave no key")), tls.spkiSha256))
                    is Ssap.Incoming.Error -> return@withContext PatchbayResult.Err(PatchbayError.Unauthorized("The TV refused to pair. In its settings, look for “LG Connect Apps” or “Mobile TV On” and switch it on.").also { problems.add("pairing refused: ${first.message}") })
                    else -> return@withContext err("unexpected pairing reply")
                }
                when (val second = next(ws)) {
                    is Ssap.Incoming.Registered -> PatchbayResult.Ok(Pairing(id, secretFor(ws, second.clientKey ?: return@withContext err("the TV gave no key")), tls.spkiSha256))
                    is Ssap.Incoming.Error -> PatchbayResult.Err(PatchbayError.Unauthorized("The TV said no. Try again, and choose Yes on the TV with its remote."))
                    null -> PatchbayResult.Err(PatchbayError.Timeout("Nobody answered on the TV. Try again, and choose Yes on the TV within a minute."))
                    else -> err("unexpected pairing reply")
                }
            } finally {
                ws.close()
            }
        } }
    }

    override fun observe(device: DeviceId): Flow<DeviceSnapshot> = flow {
        var failures = 0
        var backoff = config.pollIntervalMs
        try {
            while (currentCoroutineContext().isActive) {
                val states = poll(device)
                if (states is PatchbayResult.Ok) {
                    failures = 0; backoff = config.pollIntervalMs
                    lastContact[device] = clock()
                    emit(DeviceSnapshot(device, Reachability.ONLINE, states.value, EpochMillis(clock())))
                } else {
                    failures++
                    hangUp(device)
                    // A TV in standby often drops the socket: report OFFLINE after a few misses, never hammer it.
                    emit(DeviceSnapshot(device, if (failures >= 3) Reachability.OFFLINE else Reachability.DEGRADED, emptyList(), EpochMillis(clock())))
                    backoff = min(backoff * 2, config.maxBackoffMs)
                }
                pace.pause(if (failures == 0) pace.poll(config.pollIntervalMs) else backoff)
            }
        } finally {
            // Removed, restarted, or the phone left the network: what is kept for the next question goes too.
            hangUp(device)
        }
    }

    private fun hangUp(device: DeviceId) {
        sessions.remove(device)?.ws?.close()
        keySockets.remove(device)?.ws?.close()
    }

    private suspend fun poll(device: DeviceId): PatchbayResult<List<CapabilityState>> {
        val s = when (val r = session(device)) {
            is PatchbayResult.Ok -> r.value
            is PatchbayResult.Err -> return r
        }
        val power = request(s, "com.webos.service.tvpower/power/getPowerState")
        val volume = request(s, "audio/getVolume")
        if (!s.inputsRead) (request(s, "tv/getExternalInputList") as? PatchbayResult.Ok)?.let { r -> s.inputsRead = true; Ssap.inputs(r.value).takeIf { it.isNotEmpty() }?.let { inputs[device] = it } }
        val on = (power as? PatchbayResult.Ok)?.value?.let(Ssap::powerOn) ?: true
        // What it can do beyond the basics is asked once for each connection, while it is on.
        if (on && !s.appsAsked) { s.appsAsked = true; (request(s, "com.webos.applicationManager/listLaunchPoints") as? PatchbayResult.Ok)?.let { r -> Ssap.apps(r.value).takeIf { it.isNotEmpty() }?.let { apps[device] = it } } }
        if (on && !s.keysAsked) { s.keysAsked = true; if (keyPath(s) is PatchbayResult.Ok) takesKeys += device else takesKeys -= device }
        val front = if (on && s.tellsFront) when (val r = request(s, "com.webos.applicationManager/getForegroundAppInfo")) {
            is PatchbayResult.Ok -> Ssap.foreground(r.value)
            is PatchbayResult.Err -> { if (r.error is PatchbayError.Unsupported) s.tellsFront = false; null }
        } else null
        keySockets[device]?.let { k -> if (clock() - k.usedAt > KEYS_IDLE_MS && keySockets.remove(device, k)) k.ws.close() }
        val states = buildList {
            // Older firmware lacks getPowerState; if we can talk to it, it's on.
            add(CapabilityState.PowerState(on))
            (volume as? PatchbayResult.Ok)?.value?.let(Ssap::volume)?.let { add(CapabilityState.VolumeState(it.level, it.muted)) }
            if (front != null) {
                val input = inputs[device]?.firstOrNull { it.appId == front }
                if (input != null) add(CapabilityState.InputState(input.label))
                else apps[device]?.firstOrNull { it.id == front }?.let { add(CapabilityState.AppState(it.name)) }
            }
        }
        return if (volume is PatchbayResult.Err && power is PatchbayResult.Err) volume else PatchbayResult.Ok(states)
    }

    override suspend fun command(device: DeviceId, command: Command): PatchbayResult<Unit> {
        // A TV in standby has no session to talk to: waking it is a broadcast, not an SSAP call.
        if (command is Command.SetPower && command.on) return wake(device)
        if (command is Command.PressKey) return press(device, command.key)
        val s = when (val r = session(device)) {
            is PatchbayResult.Ok -> r.value
            is PatchbayResult.Err -> return r
        }
        val empty = JsonObject(emptyMap())
        // Payloads are built structurally: values that came from the TV (input IDs) can't inject JSON.
        val (uri, payload) = when (command) {
            is Command.SetVolume -> "audio/setVolume" to buildJsonObject { put("volume", command.level) }
            is Command.SetMute -> "audio/setMute" to buildJsonObject { put("mute", command.muted) }
            is Command.SetPower -> if (command.on) return wake(device) else "system/turnOff" to empty
            is Command.SelectInput -> {
                val inputId = inputs[device].orEmpty().firstOrNull { it.label == command.source || it.id == command.source }?.id
                    ?: return PatchbayResult.Err(PatchbayError.InvalidArgument("unknown input"))
                "tv/switchInput" to buildJsonObject { put("inputId", inputId) }
            }
            is Command.OpenApp -> {
                val app = apps[device].orEmpty().firstOrNull { it.name == command.name }?.id ?: return PatchbayResult.Err(PatchbayError.InvalidArgument("unknown app"))
                "system.launcher/launch" to buildJsonObject { put("id", app) }
            }
            is Command.Media -> when (command.action) {
                MediaAction.PLAY -> "media.controls/play" to empty
                MediaAction.PAUSE -> "media.controls/pause" to empty
                MediaAction.STOP -> "media.controls/stop" to empty
                else -> return PatchbayResult.Err(PatchbayError.Unsupported("${command.action} not supported"))
            }
            else -> return PatchbayResult.Err(PatchbayError.Unsupported("TVs don't support ${command::class.simpleName}"))
        }
        return when (val r = request(s, uri, payload)) {
            is PatchbayResult.Ok -> PatchbayResult.Ok(Unit)
            // Going to standby, a TV may hang up instead of answering. The next reading shows whether it did.
            is PatchbayResult.Err -> if (command is Command.SetPower && (r.error is PatchbayError.Unreachable || r.error is PatchbayError.Timeout)) PatchbayResult.Ok(Unit) else r
        }
    }

    private suspend fun keyPath(s: Session): PatchbayResult<String> = when (val r = request(s, "com.webos.service.networkinput/getPointerInputSocket")) {
        is PatchbayResult.Err -> r
        is PatchbayResult.Ok -> Ssap.keySocketPath(r.value)?.let { PatchbayResult.Ok(it) } ?: err("no usable address for remote keys")
    }

    /** Presses a key. A connection that was cut in the meantime is opened once more, so the press isn't lost. */
    private suspend fun press(device: DeviceId, key: RemoteKey): PatchbayResult<Unit> {
        val button = Ssap.buttonFor(key) ?: return PatchbayResult.Err(PatchbayError.Unsupported("LG remotes have no $key key"))
        return keyLocks.getOrPut(device) { Mutex() }.withLock {
            var last: PatchbayResult<Unit> = err("not sent")
            repeat(2) {
                val k = when (val r = keySocket(device)) { is PatchbayResult.Ok -> r.value; is PatchbayResult.Err -> return@withLock r }
                k.usedAt = clock()
                last = withContext(Dispatchers.IO) { k.ws.sendText(Ssap.press(button)) }
                if (last is PatchbayResult.Ok) return@withLock last
                keySockets.remove(device, k); k.ws.close()
            }
            last
        }
    }

    private suspend fun keySocket(device: DeviceId): PatchbayResult<KeySocket> {
        keySockets[device]?.let { return PatchbayResult.Ok(it) }
        val s = when (val r = session(device)) { is PatchbayResult.Ok -> r.value; is PatchbayResult.Err -> return r }
        val path = when (val r = keyPath(s)) { is PatchbayResult.Ok -> r.value; is PatchbayResult.Err -> return r }
        val k = known[device] ?: return PatchbayResult.Err(PatchbayError.Unreachable("unknown TV"))
        val tls = when (val r = netGuard.connectTls(k.address, config.wssPort, k.pin, k.name, config.replyTimeoutMs)) {
            is PatchbayResult.Ok -> r.value
            is PatchbayResult.Err -> { if (r.error is PatchbayError.TrustChanged) trustBroken += device; return r }
        }
        return tls.orClose {
            when (val r = withContext(Dispatchers.IO) { WebSocketClient.handshake(tls.socket, "${k.address.literal}:${config.wssPort}", path) }) {
                is PatchbayResult.Ok -> PatchbayResult.Ok(KeySocket(r.value, clock()).also { keySockets[device] = it })
                is PatchbayResult.Err -> { tls.close(); r }
            }
        }
    }

    override suspend fun health(device: DeviceId): AdapterHealth {
        val k = known[device] ?: return AdapterHealth(HealthState.UNPAIRED, null, "not discovered yet")
        if (k.clientKey == null) return AdapterHealth(HealthState.UNPAIRED, null, "pair to control")
        if (device in trustBroken) return AdapterHealth(HealthState.TRUST_CHANGED, lastContact[device]?.let(::EpochMillis), "TV key changed")
        return AdapterHealth(if (session(device) is PatchbayResult.Ok) HealthState.OK else HealthState.UNREACHABLE, lastContact[device]?.let(::EpochMillis), null)
    }

    /** One authenticated connection per TV, reused across polls and commands. */
    private suspend fun session(device: DeviceId): PatchbayResult<Session> {
        sessions[device]?.let { return PatchbayResult.Ok(it) }
        // A tap and the regular check may both find no connection: the second waits for the first one's instead of opening its own.
        return sessionLocks.getOrPut(device) { Mutex() }.withLock { sessions[device]?.let { PatchbayResult.Ok(it) } ?: open(device) }
    }

    private suspend fun open(device: DeviceId): PatchbayResult<Session> {
        val k = known[device] ?: return PatchbayResult.Err(PatchbayError.Unreachable("unknown TV"))
        val key = k.clientKey ?: return PatchbayResult.Err(PatchbayError.Unauthorized("TV not paired"))
        // Sticky: once a different key was presented nothing is sent to this device until the owner removes it and pairs again.
        if (device in trustBroken) return PatchbayResult.Err(PatchbayError.TrustChanged(k.name, "${k.name} presented a different key than the one you paired"))
        val tls = when (val r = netGuard.connectTls(k.address, config.wssPort, k.pin, k.name, config.replyTimeoutMs)) {
            is PatchbayResult.Ok -> r.value
            is PatchbayResult.Err -> {
                if (r.error is PatchbayError.TrustChanged) trustBroken += device
                return r
            }
        }
        return tls.orClose { withContext(Dispatchers.IO) {
            val ws = when (val r = WebSocketClient.handshake(tls.socket, "${k.address.literal}:${config.wssPort}", maxMessage = Ssap.MAX_MESSAGE)) {
                is PatchbayResult.Ok -> r.value
                is PatchbayResult.Err -> { tls.close(); return@withContext r }
            }
            ws.sendText(Ssap.hello())
            if (expect<Ssap.Incoming.Hello>(ws) == null) { ws.close(); return@withContext err("TV didn't say hello") }
            ws.sendText(Ssap.register(key))
            if (expect<Ssap.Incoming.Registered>(ws) == null) {
                ws.close()
                return@withContext PatchbayResult.Err(PatchbayError.Unauthorized("the TV no longer accepts this pairing; pair again"))
            }
            val s = Session(ws, device)
            sessionsOpened.incrementAndGet()
            // Learn the MAC for Wake-on-LAN while we're authenticated.
            (request(s, "com.webos.service.connectionmanager/getinfo") as? PatchbayResult.Ok)?.value
                ?.let(Ssap::macAddress)?.let(WakeOnLan::parseMac)?.let { macs[device] = it }
            PatchbayResult.Ok(s)
        }.also { r -> if (r is PatchbayResult.Ok) sessions[device] = r.value } }
    }

    private suspend fun request(s: Session, uri: String, payload: JsonObject = JsonObject(emptyMap())): PatchbayResult<JsonObject> =
        requestOnce(s, uri, payload).also { note(s.device, uri, it) }

    private suspend fun requestOnce(s: Session, uri: String, payload: JsonObject): PatchbayResult<JsonObject> =
        s.lock.withLock {
            withContext(Dispatchers.IO) {
                val id = "pb_${s.nextId++}"
                (s.ws.sendText(Ssap.request(id, uri, payload)) as? PatchbayResult.Err)?.let { return@withContext it }
                // Replies arrive in order on this connection; skip anything that isn't ours (bounded).
                repeat(8) {
                    when (val m = next(s.ws)) {
                        is Ssap.Incoming.Response -> if (m.id == id) return@withContext PatchbayResult.Ok(m.payload)
                        is Ssap.Incoming.Error -> if (m.id == id) return@withContext PatchbayResult.Err(PatchbayError.Unsupported("TV: ${m.message}"))
                        null -> return@withContext PatchbayResult.Err(PatchbayError.Unreachable("TV closed the connection"))
                        else -> {}
                    }
                }
                err("no reply for $uri")
            }
        }

    /** While still authenticated at pairing, also ask for the MAC so power-on works after a restart. */
    private fun secretFor(ws: WebSocketClient, clientKey: String): ByteArray {
        val mac = runCatching {
            ws.sendText(Ssap.request("pb_mac", "com.webos.service.connectionmanager/getinfo"))
            (next(ws) as? Ssap.Incoming.Response)?.payload?.let(Ssap::macAddress)
        }.getOrNull()
        return (if (mac != null) "$clientKey\n$mac" else clientKey).encodeToByteArray()
    }

    private suspend fun wake(device: DeviceId): PatchbayResult<Unit> {
        val mac = macs[device] ?: return PatchbayResult.Err(
            PatchbayError.Unsupported("Patchbay hasn't learned this TV's MAC yet: turn it on once with the remote while Patchbay is running"),
        )
        val sock = when (val r = netGuard.openUdp(0, config.bindLoopbackOnly)) {
            is PatchbayResult.Ok -> r.value
            is PatchbayResult.Err -> return r
        }
        sock.use { u ->
            val targets = (config.wolTargets + listOfNotNull(known[device]?.address?.literal)).distinct()
            var sent = false
            for (t in targets) {
                val a = (netGuard.address(t) as? PatchbayResult.Ok)?.value ?: continue
                if (u.send(a, config.wolPort, WakeOnLan.packet(mac)) is PatchbayResult.Ok) sent = true
            }
            return if (sent) PatchbayResult.Ok(Unit) else PatchbayResult.Err(PatchbayError.Unreachable("couldn't send the wake-up packet"))
        }
    }

    private fun next(ws: WebSocketClient): Ssap.Incoming? {
        val text = (ws.receiveText() as? PatchbayResult.Ok)?.value ?: return null
        return (Ssap.parse(text) as? PatchbayResult.Ok)?.value
    }

    private inline fun <reified T : Ssap.Incoming> expect(ws: WebSocketClient): T? = next(ws) as? T

    private fun err(why: String): PatchbayResult.Err = PatchbayResult.Err(PatchbayError.ProtocolViolation("webos: $why"))

    override fun close() {
        (sessions.keys + keySockets.keys).forEach(::hangUp)
    }

    public companion object {
        public val ID: AdapterId = AdapterId("lg-webos")
        private const val DIAL_ST = "urn:dial-multiscreen-org:service:dial:1"
        private const val MAX_OTHERS = 16
        private const val DIRECT_ANSWER_MS = 1_500
        private const val MAX_URIS = 24
        private const val KEYS_IDLE_MS = 60_000L
        private val KEYS = RemoteKey.entries.filter { Ssap.buttonFor(it) != null }.toSet()
    }
}
