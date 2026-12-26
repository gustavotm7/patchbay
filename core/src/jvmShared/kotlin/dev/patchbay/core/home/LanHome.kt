package dev.patchbay.core.home

import dev.patchbay.core.adapter.DeviceAdapter
import dev.patchbay.core.adapter.DiscoveredDevice
import dev.patchbay.core.adapter.ManualAdd
import dev.patchbay.core.adapter.Pace
import dev.patchbay.core.adapter.Pairing
import dev.patchbay.core.adapter.PairingPrompt
import dev.patchbay.core.adapter.PastedKey
import dev.patchbay.core.adapter.StreamLease
import dev.patchbay.core.adapter.StreamProvider
import dev.patchbay.core.backup.Backup
import dev.patchbay.core.discovery.Finding
import dev.patchbay.core.discovery.NetworkCensus
import dev.patchbay.core.log.SessionLog
import dev.patchbay.core.model.AdapterId
import dev.patchbay.core.model.CapabilityState
import dev.patchbay.core.model.Command
import dev.patchbay.core.model.CommandValidator
import dev.patchbay.core.model.Device
import dev.patchbay.core.model.DeviceId
import dev.patchbay.core.model.DeviceKind
import dev.patchbay.core.model.DeviceSnapshot
import dev.patchbay.core.model.EpochMillis
import dev.patchbay.core.model.Reachability
import dev.patchbay.core.model.RoomId
import dev.patchbay.core.model.TrendSource
import dev.patchbay.core.net.NetGuard
import dev.patchbay.core.net.NetGuardStats
import dev.patchbay.core.result.PatchbayError
import dev.patchbay.core.result.PatchbayResult
import dev.patchbay.core.result.invalid
import dev.patchbay.core.store.HomeStore
import dev.patchbay.core.store.StoredDevice
import dev.patchbay.core.store.StoredPairing
import java.time.ZoneId
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import kotlin.random.Random
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

private const val KEYS_AT_ONCE = 4
private const val OFFLINE_SETTLE_MS = 15_000L
private const val BEAT_MS = 15_000L

/** Switching back and forth between windows doesn't ask every device each time. */
private const val NUDGE_GAP_MS = 10_000L

/** A gap this long between two beats means the phone or laptop was asleep, or Android had frozen the app. */
private const val SLEPT_MS = 60_000L

/** Up to here a gap is a phone dozing while it watches: what changed meanwhile is still worth reacting to. */
private const val LONG_AGO_MS = 10 * 60_000L
private const val OBSERVER_RETRY_MS = 5_000L
private const val OBSERVER_RETRY_MAX_MS = 60_000L

/**
 * [LiveHome] over real adapters. One instance per process, created by Bootstrap.
 *
 * This class owns the list of devices and how devices come and go: scanning, adding by address, pairing, forgetting, and the observers that keep
 * each device's state current. Everything else the home does is a separate part it wires together (they share a [HomeContext]): the activity list,
 * scenes, automations, adaptive lighting, away mode, notifications, what the devices' reports mean for the owner, self-healing rediscovery,
 * preferences and the diagnostics report.
 */
public class LanHome(
    private val netGuard: NetGuard,
    private val adapters: List<DeviceAdapter>,
    private val scope: CoroutineScope,
    private val log: SessionLog?,
    private val store: HomeStore? = null,
    private val censusEngine: NetworkCensus? = null,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val zone: ZoneId = ZoneId.systemDefault(),
    private val random: Random = Random.Default,
    private val pace: Pace = Pace(),
    offlineSettleMs: Long = OFFLINE_SETTLE_MS,
) : LiveHome {

    // Everything below is declared before `init` runs: restoring saved devices starts observers that use all of it at once.

    private val _devices = MutableStateFlow<List<LiveDevice>>(emptyList())
    override val devices: StateFlow<List<LiveDevice>> = _devices.asStateFlow()
    private val _scan = MutableStateFlow(ScanState.IDLE)
    override val scanState: StateFlow<ScanState> = _scan.asStateFlow()
    override val netStats: StateFlow<NetGuardStats> get() = netGuard.stats
    private val _census = MutableStateFlow<List<Finding>>(emptyList())
    override val census: StateFlow<List<Finding>> = _census.asStateFlow()
    private val _problem = MutableStateFlow<String?>(null)
    override val problem: StateFlow<String?> = _problem.asStateFlow()
    private val _report = MutableStateFlow<List<AdapterScan>>(emptyList())
    override val scanReport: StateFlow<List<AdapterScan>> = _report.asStateFlow()
    @Volatile private var connected = true
    @Volatile private var inFront = true
    @Volatile private var lastBeat = clock()
    @Volatile private var lastNudge = 0L
    private val joining = Mutex()
    private val _rooms = MutableStateFlow<List<String>>(emptyList())
    override val rooms: StateFlow<List<String>> = _rooms.asStateFlow()

    private val owners = ConcurrentHashMap<DeviceId, DeviceAdapter>()
    private val observers = ConcurrentHashMap<DeviceId, Job>()
    private val pendingPairing = ConcurrentHashMap<DeviceId, DiscoveredDevice>()

    /** What each paired device's adapter was last given, kept so a device that moves can be re-registered at its new address without losing its secret or pinned key. */
    private val pairings = ConcurrentHashMap<DeviceId, Pairing>()

    /** Every write the session makes goes through this; a restored backup freezes it (see [FreezableStore]). */
    private val frozenWrites = AtomicInteger()
    private val live: FreezableStore? = store?.let { s -> FreezableStore(s) { if (frozenWrites.incrementAndGet() == 1) log?.warn("home", "a backup was restored: changes are not saved until Patchbay is restarted") } }
    private val extraSources = CopyOnWriteArrayList<Pair<String, () -> List<String>>>()
    private val ctx = HomeContext(scope, clock, zone, random, live, log, devices)
    private val activityLog = ActivityLog(ctx)
    private val notifier = Notifier(ctx)
    private val prefs = HomePreferences(ctx)
    private val sceneBook = Scenes(ctx, activityLog) { id, command -> send(id, command) }
    private val schedule = Automations(ctx, sceneBook, activityLog, prefs.location, { awayMode.away.value.active }, { connected }) { id -> runScene(id) }
    private val adaptiveLights = AdaptiveLighting(ctx, activityLog) { id, command -> send(id, command) }
    private val awayMode = AwayMode(ctx, activityLog, { id, command -> send(id, command) }) { allOff() }
    private val timers = OffTimers(ctx, activityLog, { connected }) { t ->
        when (t) {
            is OffTarget.Device -> send(t.id, Command.SetPower(false)) is PatchbayResult.Ok
            is OffTarget.Room -> RoomLights(_devices.value, t.name).let { r -> r.lit.isEmpty() || sendEach(r.power(false)).isEmpty() }
        }
    }
    private val shortcutList = Shortcuts(ctx, sceneBook.scenes, { id -> runScene(id) }, { id, command -> send(id, command) }, { sendEach(it) }) { allOff() }
    private val _leaving = MutableStateFlow<Set<DeviceId>>(emptySet())
    override val leaving: StateFlow<Set<DeviceId>> = _leaving.asStateFlow()
    private val departures = ConcurrentHashMap<DeviceId, Job>()
    private val watcher = DeviceWatcher(ctx, activityLog, notifier, { message -> report(message) }, offlineSettleMs, { schedule.onReport(it) }) { id, event -> schedule.onDeviceEvent(id, event) }
    private val healer = SelfHeal(ctx, adapters, { owners[it] }, { _scan.value == ScanState.SCANNING }) { adapter, found -> synchronized(this) { add(adapter, found) } }
    private val diagnostics = DiagnosticsCollector(
        ctx, adapters, { owners[it] }, healer, { netGuard.stats.value }, { _report.value }, { _census.value }, activityLog,
        sceneBook.scenes, schedule.automations, _rooms, { maxLines -> recentLog(maxLines) }, { extraSources.toList() },
    )

    // What the parts publish, as the interface asks for it.
    override val activity: StateFlow<List<LedgerEntry>> = activityLog.entries
    override fun timeLabel(epochMillis: Long): String = activityLog.timeLabel(epochMillis)
    override fun activityCsv(): String = activityLog.csv()
    override val trends: TrendSource = watcher.trends
    override val quietHours: StateFlow<QuietHours?> = notifier.quietHours
    override suspend fun setQuietHours(quiet: QuietHours?): Unit = notifier.setQuietHours(quiet)
    override val notifications: Flow<String> = notifier.messages
    override val location: StateFlow<HomeLocation?> = prefs.location
    override suspend fun setLocation(latitude: Double, longitude: Double, label: String?): PatchbayResult<Unit> = prefs.setLocation(latitude, longitude, label)
    override val favourites: StateFlow<Set<DeviceId>> = prefs.favourites
    override suspend fun setFavourite(device: DeviceId, on: Boolean): Unit = prefs.setFavourite(device, on)
    override val scenes: StateFlow<List<Scene>> = sceneBook.scenes
    override suspend fun saveScene(name: String, devices: List<DeviceId>, id: String?, recapture: Boolean): PatchbayResult<Unit> = sceneBook.save(name, devices, id, recapture)
    override val shortcuts: StateFlow<List<Shortcut>> = shortcutList.shortcuts
    override val offTimers: StateFlow<Map<OffTarget, Long>> = timers.timers
    override suspend fun setOffTimer(target: OffTarget, minutes: Int?): Unit = timers.set(target, minutes)
    override suspend fun setShortcuts(keys: List<String>): Unit = shortcutList.set(keys)
    override suspend fun runShortcut(key: String): PatchbayResult<String> {
        // A widget tap may be the first thing after hours asleep: "on" from last night must not decide which way a light is switched.
        catchUpAfterSleep()
        return shortcutList.run(key)
    }
    override suspend fun runScene(id: String): PatchbayResult<Unit> = sceneBook.run(id)
    override suspend fun deleteScene(id: String): Unit = sceneBook.delete(id)
    override val automations: StateFlow<List<Automation>> = schedule.automations
    override suspend fun saveAutomation(
        name: String, sceneId: String, hour: Int, minute: Int, days: Set<Int>, sun: String?, offsetMinutes: Int, condition: AutomationCondition?, id: String?,
    ): PatchbayResult<Unit> = schedule.save(name, sceneId, hour, minute, days, sun, offsetMinutes, condition, id)
    override suspend fun saveDeviceAutomation(name: String, sceneId: String, device: DeviceId, event: DeviceEvent, condition: AutomationCondition?, id: String?, detail: TriggerDetail): PatchbayResult<Unit> =
        schedule.saveDeviceAutomation(name, sceneId, device, event, condition, id, detail)
    override suspend fun setAutomationEnabled(id: String, enabled: Boolean): Unit = schedule.setEnabled(id, enabled)
    override suspend fun deleteAutomation(id: String): Unit = schedule.delete(id)
    override val adaptive: StateFlow<Set<DeviceId>> = adaptiveLights.adaptive
    override suspend fun setAdaptive(device: DeviceId, on: Boolean): Unit = adaptiveLights.set(device, on)
    override val away: StateFlow<AwayState> = awayMode.away
    override suspend fun setAway(active: Boolean, simulate: Set<DeviceId>): Unit = awayMode.set(active, simulate)
    override fun diagnosticsReport(header: List<String>): String = diagnostics.report(header)
    override fun addDiagnosticsSource(name: String, lines: () -> List<String>) { extraSources += name to lines }

    override suspend fun createBackup(passphrase: String): PatchbayResult<String> {
        val s = store ?: return PatchbayResult.Err(PatchbayError.Unsupported("Nothing is saved on this device, so there is nothing to back up"))
        val chars = passphrase.toCharArray()
        return try {
            withContext(Dispatchers.Default) { Backup.create(s, chars, clock()) }
        } finally {
            chars.fill('\u0000')
        }
    }

    override suspend fun restoreBackup(text: String, passphrase: String): PatchbayResult<String> {
        val s = store ?: return PatchbayResult.Err(PatchbayError.Unsupported("Nothing is saved on this device, so there is nowhere to restore to"))
        val chars = passphrase.toCharArray()
        val r = try {
            withContext(Dispatchers.Default) { Backup.restore(s, text, chars, clock()) }
        } finally {
            chars.fill('\u0000')
        }
        return when (r) {
            is PatchbayResult.Err -> r
            is PatchbayResult.Ok -> {
                live?.freeze()
                log?.info("home", "restored a backup: ${r.value.devices} devices, ${r.value.pairings} pairings")
                report("Backup restored. Patchbay has to start again to use it. Until then, changes are not saved.")
                PatchbayResult.Ok("Restored ${r.value.devices} devices and ${r.value.pairings} pairings.")
            }
        }
    }

    /**
     * Each of these runs one round of its job: automations whose minute it is, adaptive colour, away-mode presence, and a quiet search for devices that
     * stopped answering. They run by themselves every 15 seconds; public so tests can drive them with a fixed clock.
     */
    public fun tickAutomations(nowMillis: Long = clock()): Unit = schedule.tick(nowMillis)
    public fun tickTimers(nowMillis: Long = clock()): Unit = timers.tick(nowMillis)
    public fun tickAdaptive(nowMillis: Long = clock()): Unit = adaptiveLights.tick(nowMillis)
    public fun tickAway(nowMillis: Long = clock()): Unit = awayMode.tick(nowMillis)
    public suspend fun tickHeal(nowMillis: Long = clock()): Unit = healer.tick(nowMillis)

    init {
        sceneBook.onChanged = { schedule.publish() }
        sceneBook.load()
        activityLog.load()
        schedule.load()
        adaptiveLights.load()
        awayMode.load()
        notifier.load()
        prefs.load()
        shortcutList.load()
        timers.load()
        watcher.loadTrends()
        restoreSaved()
        schedule.publish() // device names for triggers, now that the saved devices are back
        scope.launch { schedule.automations.collect { updatePace() } }
        refreshRooms()
        scope.launch {
            while (true) {
                delay(BEAT_MS)
                catchUpAfterSleep()
                lastBeat = clock()
                // One failing job (a full disk under the activity log, say) must not stop the others, or the loop, for the rest of the session.
                guarded("automations") { tickAutomations() }
                guarded("timers") { tickTimers() }
                if (connected) {
                    guarded("adaptive lighting") { tickAdaptive() }
                    guarded("away mode") { tickAway() }
                }
            }
        }
        scope.launch {
            while (true) {
                delay(BEAT_MS)
                if (!connected) continue
                try { tickHeal() } catch (e: CancellationException) { throw e } catch (e: Exception) { log?.warn("home", "quiet rescan failed: ${e.javaClass.simpleName}") }
            }
        }
    }

    override fun dismissProblem() {
        _problem.value = null
    }

    /** The tail of this session's log (already redacted), for the diagnostics report. */
    private fun recentLog(maxLines: Int): String {
        val f = log?.file?.takeIf { it.exists() } ?: return "No log yet."
        return f.readLines().takeLast(maxLines.coerceIn(1, 2_000)).joinToString("\n")
    }

    internal fun reportStartupProblem(message: String): Unit = report(message)

    private fun report(message: String) {
        _problem.value = message
        log?.warn("home", message)
    }

    // ---- devices: coming, going and staying current

    /** Devices saved by earlier sessions appear immediately and are polled; no scan needed. */
    private fun restoreSaved() {
        val saved = live?.devices() ?: return
        for (sd in saved) {
            val adapter = adapters.firstOrNull { it.id.value == sd.adapter } ?: continue
            val pairing = live.pairing(sd.id)?.let { Pairing(it.deviceId, it.secret, it.pinnedSha256) }
            if (pairing != null) pairings[sd.id] = pairing
            if (adapter.restore(sd.id, sd.address, pairing) is PatchbayResult.Err) continue
            val device = Device(
                id = sd.id, name = sd.name, kind = sd.kind, vendor = sd.vendor, model = sd.model, roomId = sd.roomId,
                placement = null, controlPath = sd.controlPath, capabilities = adapter.capabilities(sd.id), adapter = adapter.id,
            )
            val unpaired = adapter.requiresPairing && pairing == null
            if (unpaired) {
                pendingPairing[sd.id] = DiscoveredDevice(
                    adapter.id, sd.adapterKey, sd.address, sd.port, sd.kind, sd.vendor, sd.model, sd.name, sd.controlPath, EpochMillis(sd.lastSeen),
                )
            }
            track(adapter, device, sd.address, observe = !unpaired)
        }
        if (saved.isNotEmpty()) log?.info("home", "restored ${_devices.value.size} saved device(s)")
    }

    private fun track(adapter: DeviceAdapter, device: Device, address: String?, observe: Boolean = true) {
        owners[device.id] = adapter
        _devices.update { it + LiveDevice(device, null, address, needsPairing = !observe) }
        if (observe) startObserving(adapter, device.id)
    }

    // ---- being on the network, and being looked at (ADR 0023)

    override fun setConnected(connected: Boolean) {
        if (this.connected == connected) return
        this.connected = connected
        log?.info("home", if (connected) "back on a local network" else "not on a local network: waiting")
        if (connected) beenElsewhere(Reachability.NEVER_CONNECTED)
        scope.launch {
            joining.withLock {
                when {
                    this@LanHome.connected != connected -> {} // changed again meanwhile; the later change does it
                    connected -> rejoin()
                    else -> leave()
                }
            }
        }
    }

    override fun setInFront(inFront: Boolean) {
        this.inFront = inFront
        updatePace()
        if (!inFront || !connected || catchUpAfterSleep()) return
        // The first question after a while often goes missing while the phone's Wi-Fi wakes up, so ask again shortly after.
        if (clock() - lastNudge < NUDGE_GAP_MS) return
        lastNudge = clock()
        scope.launch { for (wait in listOf(0L, 2_000L, 6_000L)) { delay(wait); pace.nudge() } }
    }

    /** Nobody is looking: ask less often, unless an automation is waiting for a device to do something. */
    private fun updatePace() {
        pace.slow = !inFront && schedule.automations.value.none { it.enabled && it.trigger != null }
    }

    /** True when there was a gap: connections from before it are dead even if they don't look it, so everything starts again. */
    private fun catchUpAfterSleep(): Boolean {
        val gap = clock() - lastBeat
        if (gap < SLEPT_MS || !connected) return false
        lastBeat = clock()
        log?.info("home", "awake again after ${gap / 1_000} s")
        markStale(Reachability.NEVER_CONNECTED)
        if (gap >= LONG_AGO_MS) { watcher.forgetStates(); schedule.forgetPresence() }
        scope.launch { joining.withLock { rejoin() } }
        return true
    }

    private suspend fun leave() {
        val running = observers.values.toList()
        observers.clear()
        running.forEach { it.cancel() }
        withTimeoutOrNull(OBSERVER_RETRY_MS) { running.joinAll() }
        beenElsewhere(Reachability.OFFLINE)
    }

    private fun rejoin() {
        if (!connected) return
        for (d in _devices.value) if (!d.needsPairing) owners[d.device.id]?.let { startObserving(it, d.device.id) }
    }

    private fun beenElsewhere(mark: Reachability) {
        watcher.forgetStates()
        schedule.forgetPresence()
        watcher.forgetWhoAnswered()
        healer.startAfresh()
        markStale(mark)
    }

    /** What was last known stays on screen, but marked [mark]: it may be hours old, so nothing may act on it until the device has answered again. */
    private fun markStale(mark: Reachability) {
        _devices.update { list -> list.map { d -> d.snapshot?.let { d.copy(snapshot = it.copy(reachability = mark)) } ?: d } }
    }

    private fun startObserving(adapter: DeviceAdapter, id: DeviceId) {
        if (!connected) return // it starts with the rest when there is a network
        val previous = observers[id]
        previous?.cancel()
        observers[id] = scope.launch {
            // The one before must have let go of its connection first, or its goodbye would close the new one.
            previous?.join()
            // An adapter that throws must not freeze this device at its last state while the screen still says online: log it and observe again.
            var wait = OBSERVER_RETRY_MS
            while (true) {
                try {
                    adapter.observe(id).collect { snap -> wait = OBSERVER_RETRY_MS; updateSnapshot(snap) }
                    return@launch
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    log?.warn("home", "observing ${id.value.take(8)} failed (${e.javaClass.simpleName}); trying again in ${wait / 1000} s")
                }
                delay(wait)
                wait = (wait * 2).coerceAtMost(OBSERVER_RETRY_MAX_MS)
            }
        }
    }

    /** Runs one round of a periodic job; anything but cancellation is logged (class name only, never the message) and the job runs again next round. */
    private inline fun guarded(what: String, block: () -> Unit) {
        try { block() } catch (e: CancellationException) { throw e } catch (e: Exception) { log?.warn("home", "$what failed (${e.javaClass.simpleName}); it will run again") }
    }

    override suspend fun pair(device: DeviceId, prompt: PairingPrompt): PatchbayResult<Unit> {
        val adapter = owners[device] ?: return PatchbayResult.Err(PatchbayError.Unreachable("unknown device"))
        val found = pendingPairing[device] ?: return PatchbayResult.Err(PatchbayError.InvalidArgument("device is already paired"))
        val answer = adapter.pair(found, prompt)
        currentCoroutineContext().ensureActive() // cancelled while the device was thinking: say nothing, keep nothing
        val pairing = when (val r = answer) {
            is PatchbayResult.Ok -> r.value
            is PatchbayResult.Err -> {
                // Backing out is the user's choice, not a fault: say nothing and leave nothing on screen.
                if (r.error !is PatchbayError.Cancelled) log?.warn("home", "pairing failed: ${r.error.message}")
                return r
            }
        }
        live?.savePairing(StoredPairing(device, pairing.secret, pairing.pinnedFingerprint, clock()))
        adapter.restore(device, found.address, pairing)
        pairings[device] = pairing
        pendingPairing.remove(device)
        val learned = adapter.learned(device)
        _devices.update { list ->
            list.map {
                if (it.device.id != device) it
                else it.copy(needsPairing = false, device = if (learned == null) it.device else it.device.copy(kind = learned.first, model = learned.second, capabilities = adapter.capabilities(device)))
            }
        }
        if (learned != null) live?.devices()?.firstOrNull { it.id == device }?.let { live.saveDevice(it.copy(kind = learned.first, model = learned.second), clock()) }
        log?.info("home", "paired ${found.displayName ?: found.model ?: "device"} (key pinned)")
        startObserving(adapter, device)
        return PatchbayResult.Ok(Unit)
    }

    override val keyLists: Set<AdapterId> = adapters.filter { it.takesKeyList }.map { it.id }.toSet()

    override suspend fun useKeys(text: String): PatchbayResult<KeysUsed> {
        val read = adapters.filter { it.takesKeyList }.map { it.readKeys(text) }
        val keys = read.flatMap { (it as? PatchbayResult.Ok)?.value.orEmpty() }
        if (keys.isEmpty()) return read.firstNotNullOfOrNull { it as? PatchbayResult.Err } ?: super.useKeys(text)
        val waiting = keys.filter { pendingPairing.containsKey(it.device) }
        val gate = Semaphore(KEYS_AT_ONCE)
        val done = coroutineScope { waiting.map { k -> async { gate.withPermit { k.device to useKey(k) } } }.awaitAll() }
        val nameNow = { id: DeviceId -> _devices.value.firstOrNull { it.device.id == id }?.device?.name }
        val ready = done.filter { it.second }.mapNotNull { (id, _) -> nameNow(id) }
        // A refused one still has its placeholder here; the list knows it by the name the owner gave it.
        val refused = waiting.filter { k -> k.device to false in done }.mapNotNull { k -> k.name?.let { Names.clean(Names.typing(it)) } ?: nameNow(k.device) }
        return PatchbayResult.Ok(KeysUsed(ready, refused, keys.count { k -> _devices.value.none { it.device.id == k.device } }))
    }

    private suspend fun useKey(k: PastedKey): Boolean {
        val placeholder = pendingPairing[k.device]?.displayName
        val answer = pair(k.device, object : PairingPrompt {
            override suspend fun askForCode(label: String, length: IntRange): String = k.key
            override suspend fun confirmFingerprint(deviceName: String, sha256: String): Boolean = false
            override suspend fun instruct(message: String) {}
        })
        if (answer is PatchbayResult.Err) return false
        // A name the owner chose stays; only the "Tuya device 2" kind is replaced.
        val now = _devices.value.firstOrNull { it.device.id == k.device }?.device?.name
        val better = k.name?.let { Names.clean(Names.typing(it)) }
        if (better != null && placeholder != null && now?.startsWith(placeholder) == true) rename(k.device, better)
        return true
    }

    override val manualAdd: List<ManualAdd> = adapters.mapNotNull { it.manualAdd }

    override suspend fun addManually(adapter: AdapterId, address: String, key: String, choice: String?): PatchbayResult<DeviceId> {
        val a = adapters.firstOrNull { it.id == adapter } ?: return PatchbayResult.Err(PatchbayError.InvalidArgument("unknown system"))
        val first = when (val r = a.manualDevice(address.trim(), key.trim(), choice)) {
            is PatchbayResult.Ok -> r.value
            is PatchbayResult.Err -> { log?.warn("home", "add by address failed: ${r.error.message}"); return r }
        }
        val found = when (val r = a.resolveManual(first)) {
            is PatchbayResult.Ok -> r.value
            is PatchbayResult.Err -> { log?.warn("home", "add by address failed: ${r.error.message}"); return r }
        }
        synchronized(this) { add(a, found); a.alsoThere(found).forEach { add(a, it) } }
        log?.info("home", "added ${found.vendor ?: "device"} by address ${found.address}")
        return PatchbayResult.Ok(a.deviceId(found))
    }

    override suspend fun streamLease(device: DeviceId): PatchbayResult<StreamLease> {
        val provider = owners[device] as? StreamProvider
            ?: return PatchbayResult.Err(PatchbayError.Unsupported("this device has no stream"))
        if (pendingPairing.containsKey(device)) return PatchbayResult.Err(PatchbayError.Unauthorized("pair this device first"))
        return provider.streamLease(device).also { if (it is PatchbayResult.Ok) log?.info("home", "stream opened for a camera") }
    }

    override fun forgetSoon(device: DeviceId, graceMillis: Long) {
        _leaving.update { it + device }
        departures.put(device, scope.launch {
            delay(graceMillis)
            try { withContext(NonCancellable) { forget(device) } } finally { departures.remove(device); _leaving.update { it - device } }
        })?.cancel()
    }

    override fun keep(device: DeviceId) {
        departures.remove(device)?.cancel()
        _leaving.update { it - device }
    }

    override suspend fun forget(device: DeviceId) {
        val name = _devices.value.firstOrNull { it.device.id == device }?.device?.name ?: return
        observers.remove(device)?.cancel()
        try { owners[device]?.unpair(device) } catch (e: Exception) { log?.warn("home", "could not ask a device to forget us: ${e.javaClass.simpleName}") }
        watcher.forget(device)
        healer.forget(device)
        pairings.remove(device)
        owners.remove(device); pendingPairing.remove(device)
        synchronized(this) {
            _devices.update { list -> list.filterNot { it.device.id == device } }
            refreshRooms()
        }
        schedule.publish()
        live?.forget(device)
        activityLog.record(name, "Removed from Patchbay")
        log?.info("home", "removed a device and its saved pairing")
    }

    override suspend fun allOff(room: String?): SwitchedOff {
        val targets = _devices.value.filter {
            val snap = it.snapshot
            (it.device.kind == DeviceKind.LIGHT || it.device.kind == DeviceKind.PLUG) && (room == null || it.device.roomId?.value == room) &&
                snap != null && snap.reachability == Reachability.ONLINE &&
                snap.state<CapabilityState.PowerState>()?.on == true
        }
        val failed = sendEach(targets.associate { it.device.id to listOf(Command.SetPower(false)) })
        if (targets.isNotEmpty() || room == null) {
            activityLog.record(room ?: "All lights and plugs", "Switched off from Patchbay (${targets.size - failed.size} of ${targets.size})")
        }
        return SwitchedOff(targets.map { it.device.id }.toSet() - failed, failed)
    }

    private fun refreshRooms() {
        _rooms.value = _devices.value.mapNotNull { it.device.roomId?.value }.distinct().sortedBy { it.lowercase() }
    }

    override suspend fun assignRoom(device: DeviceId, room: String?) {
        val name = room?.let { Names.clean(it, Names.ROOM_MAX) ?: return }
        val roomId = name?.let { RoomId(it) }
        synchronized(this) {
            _devices.update { list -> list.map { if (it.device.id == device) it.copy(device = it.device.copy(roomId = roomId)) else it } }
            refreshRooms()
        }
        live?.setRoom(device, roomId)
    }

    override suspend fun rename(device: DeviceId, name: String): PatchbayResult<Unit> {
        val clean = Names.clean(name) ?: return invalid(Names.RULE)
        val old = _devices.value.firstOrNull { it.device.id == device }?.device?.name ?: return PatchbayResult.Err(PatchbayError.InvalidArgument("unknown device"))
        synchronized(this) {
            _devices.update { list -> list.map { if (it.device.id == device) it.copy(device = it.device.copy(name = clean)) else it } }
        }
        live?.devices()?.firstOrNull { it.id == device }?.let { live.saveDevice(it.copy(name = clean), clock()) }
        if (old != clean) activityLog.record(clean, "Renamed (was $old)")
        schedule.publish()
        return PatchbayResult.Ok(Unit)
    }

    // ---- finding devices

    override suspend fun scan(): PatchbayResult<Int> {
        _scan.value = ScanState.SCANNING
        try {
            coroutineScope {
                val censusJob = censusEngine?.let { c -> async { c.run() } }
                // All adapters listen at once, so a scan takes as long as the slowest one, not the sum.
                val counts = ConcurrentHashMap<AdapterId, Int>()
                adapters.map { a ->
                    launch { a.discover().collect { found -> counts.merge(a.id, 1, Int::plus); synchronized(this@LanHome) { add(a, found) } } }
                }.forEach { it.join() }
                _report.value = adapters.map { a -> AdapterScan(a.systemName, counts[a.id] ?: 0, a.discoveryNote, a.discoverable) }
                when (val r = censusJob?.await()) {
                    is PatchbayResult.Ok -> _census.value = r.value
                    is PatchbayResult.Err -> report(r.error.message)
                    null -> {}
                }
            }
        } catch (e: CancellationException) {
            _scan.value = ScanState.IDLE
            throw e
        } catch (e: Exception) {
            // Adapters return errors as values; this only catches programming errors, and reports them.
            _scan.value = ScanState.FAILED
            report("scan failed: ${e.javaClass.simpleName}")
            return PatchbayResult.Err(PatchbayError.ProtocolViolation("scan failed"))
        }
        _scan.value = ScanState.DONE
        log?.info("home", "scan finished: ${_devices.value.size} managed, ${_census.value.size} answered the census")
        return PatchbayResult.Ok(_devices.value.size)
    }

    /** A device found by a scan, a quiet search or an address: new ones are added, a known one at a new address is told about it. Called under this home's lock. */
    private fun add(adapter: DeviceAdapter, found: DiscoveredDevice) {
        val id = adapter.deviceId(found)
        val existing = _devices.value.firstOrNull { it.device.id == id }
        if (existing == null) {
            // The name the device or the owner gave it wins; otherwise "Vendor Model". Duplicates get a number.
            val baseName = found.displayName?.trim()?.takeIf { it.isNotEmpty() } ?: listOfNotNull(found.vendor, found.model).joinToString(" ")
            val sameName = _devices.value.count { it.device.name == baseName || it.device.name.startsWith("$baseName ") && it.device.name.removePrefix("$baseName ").all(Char::isDigit) }
            val device = Device(
                id = id,
                name = baseName + if (sameName > 0) " ${sameName + 1}" else "",
                kind = found.kind, vendor = found.vendor, model = found.model, roomId = null, placement = null,
                controlPath = found.controlPath, capabilities = adapter.capabilities(id), adapter = adapter.id,
            )
            val unpaired = adapter.requiresPairing && live?.pairing(id) == null
            if (unpaired) pendingPairing[id] = found
            track(adapter, device, found.address, observe = !unpaired)
            log?.info("home", "found ${device.name} at ${found.address}" + if (unpaired) " (needs pairing)" else "")
        } else if (existing.address != found.address && existing.snapshot?.reachability == Reachability.ONLINE) {
            // It answers where it is. Another address may be its second connection (a TV on cable and Wi-Fi), or something else pretending to be it.
            return
        } else if (existing.address != found.address) {
            // Not paired yet: pair with it where it is now, keeping what the owner chose when adding it.
            pendingPairing.computeIfPresent(id) { _, waiting -> waiting.copy(address = found.address, port = found.port) }
            _devices.update { list -> list.map { if (it.device.id == id) it.copy(address = found.address) else it } }
            // The device moved (a DHCP change, a router reboot): tell its adapter, or it keeps knocking on the old address. The pairing
            // and pinned key travel with it; an unpaired device that needs pairing has nothing to re-register yet.
            val kept = pairings[id]
            if (!adapter.requiresPairing || kept != null) {
                adapter.relocate(id, found, kept)
                activityLog.record(existing.device.name, "Found again at a new address")
                log?.info("home", "${existing.device.name} moved to ${found.address}")
            }
        }
        val d = (existing?.device ?: _devices.value.first { it.device.id == id }.device)
        live?.saveDevice(
            StoredDevice(
                d.id, adapter.id.value, found.key, d.name, d.kind, d.vendor, d.model, found.address, found.port,
                d.controlPath, d.roomId, 0, 0,
            ),
            now = clock(),
        )
    }

    // ---- what a device reports, and commands to it

    private fun updateSnapshot(snap: DeviceSnapshot) {
        if (!connected) return // a straggler from before the network went away
        // Capabilities can grow once a device is connected (e.g. a TV's input list), so refresh them too.
        val caps = owners[snap.deviceId]?.capabilities(snap.deviceId)
        val trust = owners[snap.deviceId]?.trustChanged(snap.deviceId) == true
        _devices.update { list ->
            list.map {
                if (it.device.id != snap.deviceId) it
                else it.copy(
                    snapshot = merge(it.snapshot, snap), trustChanged = trust,
                    device = if (caps != null && caps != it.device.capabilities) it.device.copy(capabilities = caps) else it.device,
                )
            }
        }
        healer.noteReachability(snap.deviceId, snap.reachability)
        watcher.onSnapshot(snap, trust)
    }

    /** An unreachable poll keeps the last known values, marked with the new reachability. */
    private fun merge(old: DeviceSnapshot?, new: DeviceSnapshot): DeviceSnapshot =
        if (new.states.isEmpty() && old != null) old.copy(reachability = new.reachability, observedAt = new.observedAt) else new

    override suspend fun send(device: DeviceId, command: Command): PatchbayResult<Unit> {
        val live = _devices.value.firstOrNull { it.device.id == device }
            ?: return PatchbayResult.Err(PatchbayError.Unreachable("unknown device"))
        if (!connected) return PatchbayResult.Err(PatchbayError.Unreachable("You're not on your home network"))
        val ok = CommandValidator.validate(live.device, command, live.snapshot)
        if (ok is PatchbayResult.Err) return ok
        val adapter = owners[device] ?: return PatchbayResult.Err(PatchbayError.Unreachable("no adapter"))
        watcher.commandSent(device)
        val r = adapter.command(device, command)
        if (r is PatchbayResult.Ok) {
            optimistic(device, command)
            if (command is Command.SetPower && !command.on) timers.switchedOff(OffTarget.Device(device))
        }
        else log?.warn("home", "a command failed: ${(r as PatchbayResult.Err).error.message}") // the screen that sent it says so, next to what was tapped
        return r
    }

    /** Shows the commanded value immediately; the next poll confirms or corrects it. */
    private fun optimistic(device: DeviceId, command: Command) {
        _devices.update { list ->
            list.map {
                if (it.device.id != device) it else {
                    val s = it.snapshot ?: DeviceSnapshot(device, Reachability.ONLINE, emptyList(), EpochMillis(clock()))
                    it.copy(snapshot = s.copy(states = optimisticStates(s.states, command)))
                }
            }
        }
    }
}
