package dev.patchbay.core.adapter.govee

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
import dev.patchbay.core.home.Names
import dev.patchbay.core.model.AdapterId
import dev.patchbay.core.model.Capability
import dev.patchbay.core.model.Command
import dev.patchbay.core.model.ControlPath
import dev.patchbay.core.model.DeviceId
import dev.patchbay.core.model.DeviceKind
import dev.patchbay.core.model.DeviceSnapshot
import dev.patchbay.core.model.EpochMillis
import dev.patchbay.core.model.Kelvin
import dev.patchbay.core.model.Reachability
import dev.patchbay.core.net.GuardedUdp
import dev.patchbay.core.net.LanAddress
import dev.patchbay.core.net.NetGuard
import dev.patchbay.core.result.PatchbayError
import dev.patchbay.core.result.PatchbayResult
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.min
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Govee LAN adapter (UDP). Requires "LAN Control" to be enabled per device in the Govee app; devices
 * that don't support it never answer the scan, so discovery only ever finds LAN-capable devices.
 *
 * Security note: the protocol is unauthenticated cleartext. Anyone on the LAN can control these lights
 * or forge status (THREAT_MODEL §6). We mitigate forgery by trusting only the UDP source address and by
 * strict parsing; we can't fix the protocol.
 */
public class GoveeLanAdapter(
    private val netGuard: NetGuard,
    private val scope: CoroutineScope,
    private val config: Config = Config(),
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val pace: Pace = Pace(),
) : DeviceAdapter, AutoCloseable {

    public data class Config(
        /** Where scans go. Real homes: the multicast group. Tests: simulator addresses. */
        val scanTargets: List<String> = listOf(GoveeProtocol.SCAN_GROUP),
        val scanPort: Int = GoveeProtocol.SCAN_PORT,
        /** Devices always reply to this port, regardless of our source port. 0 = ephemeral (tests only). */
        val listenPort: Int = GoveeProtocol.LISTEN_PORT,
        val commandPort: Int = GoveeProtocol.COMMAND_PORT,
        val scanWindowMs: Long = 3_500,
        val statusTimeoutMs: Long = 1_500,
        val pollIntervalMs: Long = 5_000,
        /** Minimum gap between datagrams to one device; Govee firmware drops rapid bursts. */
        val minCommandGapMs: Long = 120,
        val maxBackoffMs: Long = 60_000,
        val bindLoopbackOnly: Boolean = false,
    )

    override val id: AdapterId = ID
    override val systemName: String = "Govee lights"
    override val discoveryNote: String =
        "Turn on “LAN Control” for each light in the Govee app: open the light, then its settings (not every model has it). Then scan again, or add the light by its address below. Lights reply on UDP port 4002. On Windows, make sure your Wi-Fi is set to a Private network (Settings → Network → Wi-Fi → your network → Private) and that Windows Firewall allows Patchbay on it."

    override val manualAdd: ManualAdd = ManualAdd(ID, "Govee light", "Name (optional)", keyOptional = true)

    private val known = ConcurrentHashMap<DeviceId, LanAddress>()
    private val pendingStatus = ConcurrentHashMap<LanAddress, CompletableDeferred<GoveeProtocol.Message.Status>>()
    private val scanReplies = MutableSharedFlow<Pair<LanAddress, GoveeProtocol.Message.ScanReply>>(extraBufferCapacity = 64)
    private val lastSend = ConcurrentHashMap<LanAddress, Long>()
    private val sendLock = Mutex()
    private val lastContact = ConcurrentHashMap<DeviceId, Long>()

    private var socket: GuardedUdp? = null
    private var receiver: Job? = null

    /** Rejected inbound messages (for diagnostics). Never contains payload contents. */
    @Volatile public var rejectedMessages: Long = 0
        private set

    private val problems = RecentProblems()
    private val scanInfo = ConcurrentHashMap<DeviceId, Pair<GoveeProtocol.Message.ScanReply, Boolean>>()
    private val statusTimeouts = AtomicLong()
    private val scansSent = AtomicLong()
    private val scanAnswers = AtomicLong()

    private fun rejected(why: String) {
        rejectedMessages++
        problems.add(why)
    }

    override fun diagnostics(device: DeviceId): List<String> = buildList {
        scanInfo[device]?.let { (info, ipMatches) ->
            add("model ${info.sku.take(20)}; Wi-Fi firmware ${info.wifiFirmware?.take(20) ?: "not reported"}; Bluetooth firmware ${info.bleFirmware?.take(20) ?: "not reported"}")
            add("the address the light reports for itself ${if (info.claimedIp == null) "was not included" else if (ipMatches) "matches" else "differs from"} the address it answered from")
        }
        add("address known: ${known.containsKey(device)}")
    }

    override fun adapterDiagnostics(): List<String> =
        listOf("listening on the reply port: ${socket != null}; scans sent: ${scansSent.get()}; scan answers heard: ${scanAnswers.get()}; messages rejected as out of spec: $rejectedMessages; status requests that got no answer: ${statusTimeouts.get()}") + problems.list().map { "problem: $it" }

    /** Binds the listen socket and starts the receive loop. Idempotent. */
    public fun start(): PatchbayResult<Int> {
        socket?.let { return PatchbayResult.Ok(it.localPort) }
        val s = when (val r = netGuard.openUdp(config.listenPort, config.bindLoopbackOnly)) {
            is PatchbayResult.Ok -> r.value
            is PatchbayResult.Err -> {
                val why = PatchbayError.Unreachable("Govee needs UDP port ${config.listenPort}; is another app (e.g. Home Assistant) using it?")
                problems.add(why.message)
                return PatchbayResult.Err(why)
            }
        }
        socket = s
        receiver = scope.launch {
            while (isActive && !s.isClosed) {
                val d = (s.receive(GoveeProtocol.MAX_MESSAGE_BYTES, 1_000) as? PatchbayResult.Ok)?.value ?: continue
                when (val m = GoveeProtocol.parse(d.payload)) {
                    is PatchbayResult.Err -> rejected(m.error.message)
                    is PatchbayResult.Ok -> when (val msg = m.value) {
                        is GoveeProtocol.Message.ScanReply -> { scanAnswers.incrementAndGet(); scanReplies.tryEmit(d.from to msg) }
                        is GoveeProtocol.Message.Status -> pendingStatus.remove(d.from)?.complete(msg)
                    }
                }
            }
        }
        return PatchbayResult.Ok(s.localPort)
    }

    override fun discover(): Flow<DiscoveredDevice> = channelFlow {
        val s = socket ?: run { start(); socket } ?: return@channelFlow
        val seen = HashSet<String>()
        // Subscribe before sending the scan so no early reply is missed.
        val collector = launch(start = CoroutineStart.UNDISPATCHED) {
            scanReplies.collect { (from, reply) ->
                if (seen.add(reply.deviceKey)) send(remember(from, reply, name = null))
            }
        }
        val asking = launch {
            Asking.repeatedly {
                for (t in config.scanTargets) (netGuard.address(t) as? PatchbayResult.Ok)?.value?.let { askWho(s, it) }
            }
        }
        delay(config.scanWindowMs)
        asking.cancel()
        collector.cancel()
    }

    private suspend fun askWho(s: GuardedUdp, target: LanAddress) {
        val r = paced(target) { s.send(target, config.scanPort, GoveeProtocol.scan) }
        if (r is PatchbayResult.Err) problems.add("scan could not be sent: ${r.error::class.simpleName}") else scansSent.incrementAndGet()
    }

    private fun remember(from: LanAddress, reply: GoveeProtocol.Message.ScanReply, name: String?): DiscoveredDevice {
        val deviceId = deviceIdFor(reply.deviceKey)
        known[deviceId] = from
        scanInfo[deviceId] = reply to (reply.claimedIp == from.literal)
        return DiscoveredDevice(
            adapter = ID, key = reply.deviceKey, address = from.literal, port = config.commandPort,
            kind = DeviceKind.LIGHT, vendor = "Govee", model = reply.sku, displayName = name,
            controlPath = ControlPath.LOCAL_AFTER_SETUP, seenAt = EpochMillis(clock()),
        )
    }

    /** For Add by address: a placeholder; [resolveManual] then asks the light who it is. */
    override fun manualDevice(address: String, key: String, choice: String?): PatchbayResult<DiscoveredDevice> {
        val a = when (val r = netGuard.address(address)) {
            is PatchbayResult.Ok -> r.value
            is PatchbayResult.Err -> return r
        }
        return PatchbayResult.Ok(
            DiscoveredDevice(
                adapter = ID, key = "pending", address = a.literal, port = config.commandPort, kind = DeviceKind.LIGHT, vendor = "Govee", model = null,
                displayName = Names.clean(key), controlPath = ControlPath.LOCAL_AFTER_SETUP, seenAt = EpochMillis(clock()),
            ),
        )
    }

    /** Lights answer the same scan message sent straight to them, which works where the router doesn't pass multicast on. */
    override suspend fun resolveManual(found: DiscoveredDevice): PatchbayResult<DiscoveredDevice> {
        val addr = when (val r = netGuard.address(found.address)) {
            is PatchbayResult.Ok -> r.value
            is PatchbayResult.Err -> return r
        }
        (start() as? PatchbayResult.Err)?.let { return it }
        val s = socket ?: return PatchbayResult.Err(PatchbayError.Unreachable("Govee adapter not started"))
        val reply = withTimeoutOrNull(config.scanWindowMs) {
            coroutineScope {
                val answer = async(start = CoroutineStart.UNDISPATCHED) { scanReplies.first { it.first == addr }.second }
                val asking = launch { Asking.repeatedly { askWho(s, addr) } }
                answer.await().also { asking.cancel() }
            }
        } ?: return PatchbayResult.Err(
            PatchbayError.Unreachable("No Govee light answered at that address. Turn on “LAN Control” for it in the Govee app (not every model has it), and check the IP."),
        )
        return PatchbayResult.Ok(remember(addr, reply, found.displayName))
    }

    override fun restore(device: DeviceId, address: String, pairing: Pairing?): PatchbayResult<Unit> =
        when (val a = netGuard.address(address)) {
            is PatchbayResult.Ok -> { known[device] = a.value; PatchbayResult.Ok(Unit) }
            is PatchbayResult.Err -> a
        }

    /** Govee LAN has no pairing. We confirm the device answers a status query, and store no secret. */
    override suspend fun pair(device: DiscoveredDevice, prompt: PairingPrompt): PatchbayResult<Pairing> {
        val deviceId = deviceIdFor(device.key)
        return when (val r = status(deviceId)) {
            is PatchbayResult.Ok -> PatchbayResult.Ok(Pairing(deviceId, ByteArray(0), pinnedFingerprint = null))
            is PatchbayResult.Err -> r
        }
    }

    override fun deviceId(found: DiscoveredDevice): DeviceId = deviceIdFor(found.key)

    override fun capabilities(device: DeviceId): List<Capability> = CAPABILITIES

    override fun observe(device: DeviceId): Flow<DeviceSnapshot> = flow {
        var failures = 0
        var backoff = config.pollIntervalMs
        while (currentCoroutineContext().isActive) {
            when (val r = status(device)) {
                is PatchbayResult.Ok -> {
                    failures = 0
                    backoff = config.pollIntervalMs
                    emit(DeviceSnapshot(device, Reachability.ONLINE, r.value.toStates(), EpochMillis(clock())))
                }
                is PatchbayResult.Err -> {
                    failures++
                    val reach = if (failures >= 3) Reachability.OFFLINE else Reachability.DEGRADED
                    emit(DeviceSnapshot(device, reach, emptyList(), EpochMillis(clock())))
                    // Never hammer an unreachable device: exponential back-off, capped.
                    backoff = min(backoff * 2, config.maxBackoffMs)
                }
            }
            pace.pause(if (failures == 0) pace.poll(config.pollIntervalMs) else backoff)
        }
    }

    override suspend fun command(device: DeviceId, command: Command): PatchbayResult<Unit> {
        val s = socket ?: return PatchbayResult.Err(PatchbayError.Unreachable("Govee adapter not started"))
        val addr = known[device] ?: return PatchbayResult.Err(PatchbayError.Unreachable("unknown Govee device"))
        val payload = when (command) {
            is Command.SetPower -> GoveeProtocol.turn(command.on)
            is Command.SetBrightness -> GoveeProtocol.brightness(command.level.value.toInt().coerceIn(1, 100))
            is Command.SetColour -> GoveeProtocol.colour(command.colour)
            is Command.SetColourTemperature -> {
                val k = command.kelvin.value.coerceIn(GoveeProtocol.MIN_KELVIN, GoveeProtocol.MAX_KELVIN)
                GoveeProtocol.colourTemperature(Kelvin(k))
            }
            else -> return PatchbayResult.Err(PatchbayError.Unsupported("Govee lights don't support ${command::class.simpleName}"))
        }
        return paced(addr) { s.send(addr, config.commandPort, payload) }
    }

    override suspend fun health(device: DeviceId): AdapterHealth {
        if (known[device] == null) return AdapterHealth(HealthState.UNPAIRED, null, "not discovered yet")
        val ok = status(device) is PatchbayResult.Ok
        val last = lastContact[device]?.let(::EpochMillis)
        return AdapterHealth(if (ok) HealthState.OK else HealthState.UNREACHABLE, last, null)
    }

    /** One devStatus round trip. Replies are matched by UDP source address. */
    public suspend fun status(device: DeviceId): PatchbayResult<GoveeProtocol.Message.Status> {
        val s = socket ?: return PatchbayResult.Err(PatchbayError.Unreachable("Govee adapter not started"))
        val addr = known[device] ?: return PatchbayResult.Err(PatchbayError.Unreachable("unknown Govee device"))
        val waiter = CompletableDeferred<GoveeProtocol.Message.Status>()
        pendingStatus[addr]?.cancel()
        pendingStatus[addr] = waiter
        val sent = paced(addr) { s.send(addr, config.commandPort, GoveeProtocol.devStatus) }
        if (sent is PatchbayResult.Err) {
            pendingStatus.remove(addr, waiter)
            return sent
        }
        val reply = withTimeoutOrNull(config.statusTimeoutMs) { waiter.await() }
        pendingStatus.remove(addr, waiter)
        return if (reply != null) {
            lastContact[device] = clock()
            PatchbayResult.Ok(reply)
        } else {
            statusTimeouts.incrementAndGet()
            problems.add("devStatus: no answer within ${config.statusTimeoutMs} ms")
            PatchbayResult.Err(PatchbayError.Timeout("Govee device didn't answer devStatus"))
        }
    }

    private suspend fun <T> paced(to: LanAddress, block: suspend () -> T): T = sendLock.withLock {
        val wait = (lastSend[to] ?: 0L) + config.minCommandGapMs - clock()
        if (wait > 0) delay(wait)
        lastSend[to] = clock()
        block()
    }

    override fun close() {
        receiver?.cancel()
        socket?.close()
        socket = null
    }

    public companion object {
        public val ID: AdapterId = AdapterId("govee-lan")

        public fun deviceIdFor(key: String): DeviceId = DeviceId("govee-$key")

        /** The LAN API exposes the same controls on every LAN-capable model. */
        public val CAPABILITIES: List<Capability> = listOf(
            Capability.Power,
            Capability.Brightness(),
            Capability.ColourTemperature(Kelvin(GoveeProtocol.MIN_KELVIN), Kelvin(GoveeProtocol.MAX_KELVIN)),
            Capability.RgbColour,
        )
    }
}
