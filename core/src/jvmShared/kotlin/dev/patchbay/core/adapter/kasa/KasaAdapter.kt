package dev.patchbay.core.adapter.kasa

import dev.patchbay.core.adapter.AdapterHealth
import dev.patchbay.core.adapter.DeviceAdapter
import dev.patchbay.core.adapter.DiscoveredDevice
import dev.patchbay.core.adapter.HealthState
import dev.patchbay.core.adapter.ManualAdd
import dev.patchbay.core.adapter.Pace
import dev.patchbay.core.adapter.Pairing
import dev.patchbay.core.adapter.PairingPrompt
import dev.patchbay.core.adapter.RecentProblems
import dev.patchbay.core.model.AdapterId
import dev.patchbay.core.model.Capability
import dev.patchbay.core.model.CapabilityState
import dev.patchbay.core.model.Command
import dev.patchbay.core.model.ControlPath
import dev.patchbay.core.model.DeviceId
import dev.patchbay.core.model.DeviceKind
import dev.patchbay.core.model.DeviceSnapshot
import dev.patchbay.core.model.EpochMillis
import dev.patchbay.core.model.Percent
import dev.patchbay.core.model.Reachability
import dev.patchbay.core.net.LanAddress
import dev.patchbay.core.net.NetGuard
import dev.patchbay.core.result.PatchbayError
import dev.patchbay.core.result.PatchbayResult
import java.io.IOException
import java.io.InputStream
import java.net.SocketTimeoutException
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * TP-Link Kasa plugs and switches over the legacy local protocol (TCP/UDP 9999). No account, no cloud.
 * Plugs that only speak KLAP (newer firmware) don't answer here and are not found; they show up in the
 * network census instead. The protocol is unauthenticated: anyone on the LAN can switch these plugs
 * (THREAT_MODEL §6). We trust only the network source address and parse strictly.
 */
public class KasaAdapter(
    private val netGuard: NetGuard,
    @Suppress("unused") private val scope: CoroutineScope,
    private val config: Config = Config(),
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val pace: Pace = Pace(),
) : DeviceAdapter {

    public data class Config(
        /** Where scans go. Real homes: limited broadcast. Tests: simulator addresses. */
        val scanTargets: List<String> = listOf("255.255.255.255"),
        val port: Int = KasaProtocol.PORT,
        val scanWindowMs: Long = 2_400,
        /** The discovery datagram is sent this many times across the window (UDP is lossy; plugs sometimes miss one). */
        val scanAttempts: Int = 3,
        /** Also broadcast on each connected network's own broadcast address, not only 255.255.255.255. */
        val includeLocalBroadcasts: Boolean = true,
        /** A plug that answers here but not on [port] has newer (KLAP) firmware. */
        val webPort: Int = 80,
        val ioTimeoutMs: Int = 2_000,
        val pollIntervalMs: Long = 5_000,
        /** How often a plug that measures is asked for its power. */
        val meterIntervalMs: Long = 10_000,
        val maxBackoffMs: Long = 60_000,
    )

    override val id: AdapterId = ID
    override val systemName: String = "TP-Link Kasa plugs"
    override val discoveryNote: String =
        "Finds plugs on older firmware only. A plug that never appears usually has newer firmware (it needs your TP-Link login, not supported yet). Use Add by address to check one."
    override val manualAdd: ManualAdd = ManualAdd(ID, "TP-Link Kasa plug", "Name (optional: the plug's own name is used)", keyOptional = true)

    private val known = ConcurrentHashMap<DeviceId, LanAddress>()
    private val locks = ConcurrentHashMap<LanAddress, Mutex>()
    private val lastContact = ConcurrentHashMap<DeviceId, Long>()

    /** Inbound messages rejected as out of spec (diagnostics only; never holds payload contents). */
    @Volatile public var rejectedMessages: Long = 0
        private set

    private val problems = RecentProblems()
    private val lastInfo = ConcurrentHashMap<DeviceId, KasaProtocol.Sysinfo>()
    /** The last reading of each plug that measures. It is asked less often than its switch, and not at all once it has failed twice in a row. */
    private class Meter(val at: Long, val reading: KasaProtocol.Energy?, val misses: Int)
    private val meters = ConcurrentHashMap<DeviceId, Meter>()
    private val recent = ConcurrentHashMap<LanAddress, Pair<Long, KasaProtocol.Sysinfo>>()

    private fun rejected(why: String) {
        rejectedMessages++
        problems.add(why)
    }

    override fun diagnostics(device: DeviceId): List<String> = buildList {
        lastInfo[device]?.let { add("model ${it.model.take(24)}; firmware ${it.firmware?.take(40) ?: "not reported"}") }
        add("address known: ${known.containsKey(device)}")
    }

    override fun adapterDiagnostics(): List<String> = listOf("messages rejected as out of spec: $rejectedMessages") + problems.list().map { "problem: $it" }

    override fun discover(): Flow<DiscoveredDevice> = channelFlow {
        val udp = (netGuard.openUdp(0) as? PatchbayResult.Ok)?.value ?: return@channelFlow
        try {
            val targets = (config.scanTargets + if (config.includeLocalBroadcasts) netGuard.localBroadcastAddresses() else emptyList())
                .distinct().mapNotNull { (netGuard.address(it) as? PatchbayResult.Ok)?.value }
            val seen = HashSet<String>()
            val attempts = config.scanAttempts.coerceAtLeast(1)
            val slice = config.scanWindowMs / attempts
            repeat(attempts) {
                for (t in targets) udp.send(t, config.port, KasaProtocol.discoveryDatagram)
                val sliceEnd = clock() + slice
                while (clock() < sliceEnd && currentCoroutineContext().isActive) {
                    val d = (udp.receive(KasaProtocol.MAX_MESSAGE_BYTES, 100) as? PatchbayResult.Ok)?.value ?: continue
                    when (val r = KasaProtocol.parseSysinfo(KasaProtocol.unscramble(d.payload))) {
                        is PatchbayResult.Err -> if (r.error !is PatchbayError.Unsupported) rejected(r.error.message)
                        is PatchbayResult.Ok -> if (seen.add(r.value.deviceKey)) for (found in discovered(r.value, d.from)) {
                            known[deviceIdFor(found.key)] = d.from
                            lastInfo[deviceIdFor(found.key)] = r.value
                            send(found)
                        }
                    }
                }
            }
        } finally {
            udp.close()
        }
    }

    /** One device, or one for each outlet of a strip: each has its own name and its own switch. A dimmer is a light on the wall. */
    private fun discovered(info: KasaProtocol.Sysinfo, from: LanAddress): List<DiscoveredDevice> {
        fun one(key: String, name: String) = DiscoveredDevice(
            adapter = ID, key = key, address = from.literal, port = config.port,
            kind = if (info.brightness != null) DeviceKind.LIGHT else DeviceKind.PLUG, vendor = "TP-Link", model = info.model,
            displayName = name.ifBlank { null },
            controlPath = ControlPath.LOCAL, seenAt = EpochMillis(clock()),
        )
        if (info.outlets.isEmpty()) return listOf(one(info.deviceKey, info.alias))
        return info.outlets.mapIndexed { i, o -> one("${info.deviceKey}-${i + 1}", o.alias.ifBlank { "${info.alias} ${i + 1}" }) }
    }

    /** Which outlet of a strip a device is, counted from 0; null for anything with one switch. */
    private fun outletOf(device: DeviceId): Int? = OUTLET.find(device.value)?.groupValues?.get(1)?.toInt()?.minus(1)

    /** The rest of a strip that was added by its address: the first outlet is the one that was asked for. */
    override fun alsoThere(found: DiscoveredDevice): List<DiscoveredDevice> {
        val info = lastInfo[deviceIdFor(found.key)] ?: return emptyList()
        val at = known[deviceIdFor(found.key)] ?: return emptyList()
        return discovered(info, at).filter { it.key != found.key }.onEach { known[deviceIdFor(it.key)] = at; lastInfo[deviceIdFor(it.key)] = info }
    }

    /** For Add by address: a placeholder entry; [resolveManual] then asks the plug who it is. */
    override fun manualDevice(address: String, key: String, choice: String?): PatchbayResult<DiscoveredDevice> {
        val a = when (val r = netGuard.address(address)) {
            is PatchbayResult.Ok -> r.value
            is PatchbayResult.Err -> return r
        }
        return PatchbayResult.Ok(
            DiscoveredDevice(
                adapter = ID, key = "pending", address = a.literal, port = config.port, kind = DeviceKind.PLUG,
                vendor = "TP-Link", model = null, displayName = null, controlPath = ControlPath.LOCAL, seenAt = EpochMillis(clock()),
            ),
        )
    }

    /**
     * Asks the plug at the address for its identity over the legacy protocol. If it doesn't answer there, checks the web
     * port to tell "newer firmware" apart from "wrong address or offline", so the message says which.
     */
    override suspend fun resolveManual(found: DiscoveredDevice): PatchbayResult<DiscoveredDevice> {
        val addr = when (val r = netGuard.address(found.address)) {
            is PatchbayResult.Ok -> r.value
            is PatchbayResult.Err -> return r
        }
        val reply = when (val r = exchange(addr, KasaProtocol.GET_SYSINFO)) {
            is PatchbayResult.Ok -> r.value
            is PatchbayResult.Err -> return PatchbayResult.Err(unansweredOnLegacyPort(addr, r.error))
        }
        val info = when (val r = KasaProtocol.parseSysinfo(reply)) {
            is PatchbayResult.Ok -> r.value
            is PatchbayResult.Err -> { rejected(r.error.message); return r }
        }
        val first = discovered(info, addr).first()
        known[deviceIdFor(first.key)] = addr
        lastInfo[deviceIdFor(first.key)] = info
        return PatchbayResult.Ok(first)
    }

    private suspend fun unansweredOnLegacyPort(addr: LanAddress, cause: PatchbayError): PatchbayError {
        val web = netGuard.connectTcp(addr, config.webPort, 1_500)
        return if (web is PatchbayResult.Ok) {
            web.value.close()
            PatchbayError.Unsupported(
                "That plug answers, but not on Kasa's older local protocol (port ${config.port}). It has newer firmware that needs your TP-Link login, which Patchbay doesn't support yet.",
            )
        } else {
            PatchbayError.Unreachable("No answer from that address (${cause.message}). Check the IP and that the plug is on this network.")
        }
    }

    override fun restore(device: DeviceId, address: String, pairing: Pairing?): PatchbayResult<Unit> =
        when (val a = netGuard.address(address)) {
            is PatchbayResult.Ok -> { known[device] = a.value; PatchbayResult.Ok(Unit) }
            is PatchbayResult.Err -> a
        }

    /** No pairing: we confirm the plug answers and store no secret. */
    override suspend fun pair(device: DiscoveredDevice, prompt: PairingPrompt): PatchbayResult<Pairing> {
        val id = deviceIdFor(device.key)
        return when (val r = status(id)) {
            is PatchbayResult.Ok -> PatchbayResult.Ok(Pairing(id, ByteArray(0), pinnedFingerprint = null))
            is PatchbayResult.Err -> r
        }
    }

    override fun deviceId(found: DiscoveredDevice): DeviceId = deviceIdFor(found.key)

    override fun capabilities(device: DeviceId): List<Capability> = buildList {
        addAll(if (lastInfo[device]?.brightness != null) DIMMER else CAPABILITIES)
        if (lastInfo[device]?.measures == true) add(Capability.EnergyMeter)
    }

    override fun observe(device: DeviceId): Flow<DeviceSnapshot> = flow {
        var failures = 0
        var backoff = config.pollIntervalMs
        while (currentCoroutineContext().isActive) {
            when (val r = status(device)) {
                is PatchbayResult.Ok -> {
                    failures = 0
                    backoff = config.pollIntervalMs
                    emit(DeviceSnapshot(device, Reachability.ONLINE, states(device, r.value) + listOfNotNull(energy(device, r.value)), EpochMillis(clock())))
                }
                is PatchbayResult.Err -> {
                    failures++
                    emit(DeviceSnapshot(device, if (failures >= 3) Reachability.OFFLINE else Reachability.DEGRADED, emptyList(), EpochMillis(clock())))
                    backoff = min(backoff * 2, config.maxBackoffMs)
                }
            }
            pace.pause(if (failures == 0) pace.poll(config.pollIntervalMs) else backoff)
        }
    }

    override suspend fun command(device: DeviceId, command: Command): PatchbayResult<Unit> {
        val addr = known[device] ?: return PatchbayResult.Err(PatchbayError.Unreachable("unknown Kasa device"))
        val message = when (command) {
            is Command.SetPower -> {
                val n = outletOf(device)
                val outlet = if (n == null) null else {
                    val info = when (val r = if (lastInfo[device] != null) PatchbayResult.Ok(lastInfo.getValue(device)) else status(device)) { is PatchbayResult.Ok -> r.value; is PatchbayResult.Err -> return r }
                    info.outlets.getOrNull(n)?.id ?: return PatchbayResult.Err(PatchbayError.Unsupported("this strip no longer has that outlet"))
                }
                KasaProtocol.setRelay(command.on, outlet)
            }
            is Command.SetBrightness -> {
                if (lastInfo[device]?.brightness == null) return PatchbayResult.Err(PatchbayError.Unsupported("this plug doesn't dim"))
                KasaProtocol.setBrightness(command.level.value.roundToInt())
            }
            else -> return PatchbayResult.Err(PatchbayError.Unsupported("Kasa plugs don't support ${command::class.simpleName}"))
        }
        recent.remove(addr)
        return when (val r = exchange(addr, message)) {
            is PatchbayResult.Ok -> (if (command is Command.SetPower) KasaProtocol.parseSetRelay(r.value) else KasaProtocol.parseSetBrightness(r.value))
                .also { if (it is PatchbayResult.Err) rejected("command: ${it.error.message}") }
            is PatchbayResult.Err -> { problems.add("command: ${r.error.message}"); r }
        }.also { recent.remove(addr); meters.computeIfPresent(device) { _, m -> Meter(0, m.reading, m.misses) } }
    }

    private suspend fun energy(device: DeviceId, info: KasaProtocol.Sysinfo): CapabilityState.EnergyReading? {
        if (!info.measures) return null
        val last = meters[device]
        val due = last == null || (last.misses < 2 && clock() - last.at >= config.meterIntervalMs)
        val now = if (!due) last else {
            val addr = known[device] ?: return null
            val outlet = outletOf(device)?.let { info.outlets.getOrNull(it)?.id ?: return null }
            val r = when (val x = exchange(addr, KasaProtocol.readMeter(outlet))) { is PatchbayResult.Ok -> KasaProtocol.parseMeter(x.value); is PatchbayResult.Err -> x }
            if (r is PatchbayResult.Err) problems.add("meter: ${r.error.message}")
            Meter(clock(), (r as? PatchbayResult.Ok)?.value, if (r is PatchbayResult.Ok) 0 else (last?.misses ?: 0) + 1).also { meters[device] = it }
        }
        return now.reading?.let { CapabilityState.EnergyReading(it.watts, it.totalKwh) }
    }

    private fun states(device: DeviceId, info: KasaProtocol.Sysinfo): List<CapabilityState> = buildList {
        val n = outletOf(device)
        (if (n == null) info.relayOn else info.outlets.getOrNull(n)?.on)?.let { add(CapabilityState.PowerState(it)) }
        info.brightness?.let { add(CapabilityState.BrightnessState(Percent(it.toDouble()))) }
    }

    override suspend fun health(device: DeviceId): AdapterHealth {
        if (known[device] == null) return AdapterHealth(HealthState.UNPAIRED, null, "not discovered yet")
        val ok = status(device) is PatchbayResult.Ok
        return AdapterHealth(if (ok) HealthState.OK else HealthState.UNREACHABLE, lastContact[device]?.let(::EpochMillis), null)
    }

    public suspend fun status(device: DeviceId): PatchbayResult<KasaProtocol.Sysinfo> {
        val addr = known[device] ?: return PatchbayResult.Err(PatchbayError.Unreachable("unknown Kasa device"))
        // The outlets of a strip are asked about one after the other; one answer covers them all.
        if (outletOf(device) != null) recent[addr]?.let { (at, info) -> if (System.nanoTime() - at < SHARED_NS) return PatchbayResult.Ok(info.also { lastInfo[device] = it; lastContact[device] = clock() }) }
        return when (val r = exchange(addr, KasaProtocol.GET_SYSINFO)) {
            is PatchbayResult.Err -> { problems.add("get_sysinfo: ${r.error.message}"); r }
            is PatchbayResult.Ok -> KasaProtocol.parseSysinfo(r.value).also {
                when (it) {
                    is PatchbayResult.Ok -> { lastContact[device] = clock(); lastInfo[device] = it.value; recent[addr] = System.nanoTime() to it.value }
                    is PatchbayResult.Err -> rejected(it.error.message)
                }
            }
        }
    }

    /** One request/response over a fresh TCP connection (plugs allow few concurrent ones), serialised per plug. */
    private suspend fun exchange(addr: LanAddress, message: String): PatchbayResult<ByteArray> =
        locks.getOrPut(addr) { Mutex() }.withLock {
            val socket = when (val c = netGuard.connectTcp(addr, config.port, config.ioTimeoutMs)) {
                is PatchbayResult.Ok -> c.value
                is PatchbayResult.Err -> return@withLock c
            }
            withContext(Dispatchers.IO) {
                try {
                    socket.use {
                        it.getOutputStream().apply { write(KasaProtocol.frame(message)); flush() }
                        val input = it.getInputStream()
                        val header = input.readExactly(4)
                        when (val len = KasaProtocol.frameLength(header)) {
                            is PatchbayResult.Err -> len
                            is PatchbayResult.Ok -> PatchbayResult.Ok(KasaProtocol.unscramble(input.readExactly(len.value)))
                        }
                    }
                } catch (e: SocketTimeoutException) {
                    PatchbayResult.Err(PatchbayError.Timeout("Kasa plug didn't answer"))
                } catch (e: IOException) {
                    PatchbayResult.Err(PatchbayError.Unreachable("Kasa connection failed: ${e.javaClass.simpleName}"))
                }
            }
        }

    private fun InputStream.readExactly(n: Int): ByteArray {
        val out = ByteArray(n)
        var off = 0
        while (off < n) {
            val r = read(out, off, n - off)
            if (r < 0) throw IOException("closed")
            off += r
        }
        return out
    }

    public companion object {
        public val ID: AdapterId = AdapterId("kasa-legacy")

        public fun deviceIdFor(key: String): DeviceId = DeviceId("kasa-$key")

        public val CAPABILITIES: List<Capability> = listOf(Capability.Power)
        private val DIMMER: List<Capability> = listOf(Capability.Power, Capability.Brightness())
        private val OUTLET = Regex("-([1-8])$")
        private const val SHARED_NS = 1_000_000_000L
    }
}
