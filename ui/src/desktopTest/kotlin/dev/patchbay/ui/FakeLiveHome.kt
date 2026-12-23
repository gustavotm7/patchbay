package dev.patchbay.ui

import dev.patchbay.core.adapter.ManualAdd
import dev.patchbay.core.adapter.PairingPrompt
import dev.patchbay.core.adapter.StreamLease
import dev.patchbay.core.discovery.Finding
import dev.patchbay.core.home.AdapterScan
import dev.patchbay.core.home.Automation
import dev.patchbay.core.home.AutomationCondition
import dev.patchbay.core.home.AwayState
import dev.patchbay.core.home.DeviceEvent
import dev.patchbay.core.home.DeviceTrigger
import dev.patchbay.core.home.HomeLocation
import dev.patchbay.core.home.LedgerEntry
import dev.patchbay.core.home.LiveDevice
import dev.patchbay.core.home.LiveHome
import dev.patchbay.core.home.QuietHours
import dev.patchbay.core.home.ScanState
import dev.patchbay.core.home.Scene
import dev.patchbay.core.model.AdapterId
import dev.patchbay.core.model.Command
import dev.patchbay.core.model.DeviceId
import dev.patchbay.core.model.Home
import dev.patchbay.core.model.Reachability
import dev.patchbay.core.model.RoomId
import dev.patchbay.core.model.TrendSource
import dev.patchbay.core.net.NetGuardStats
import dev.patchbay.core.result.PatchbayError
import dev.patchbay.core.result.PatchbayResult
import dev.patchbay.simulators.DemoHome
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow

/** A fixed set of live devices for the tile screens: lights on and off, a plug, a TV, a printer, a camera, an unreachable one, one to pair. */
internal open class FakeLiveHome(private val home: Home, devicesOverride: List<LiveDevice>? = null) : LiveHome {
    private fun live(id: DeviceId, reach: Reachability? = null, pair: Boolean = false, name: String? = null, room: String? = null, trust: Boolean = false, addr: String = "192.168.1.${20 + id.value.length}"): LiveDevice {
        val d = home.device(id)!!.let { if (name != null) it.copy(name = name) else it }.copy(roomId = room?.let { RoomId(it) })
        val snap = home.snapshot(id)?.let { sn -> if (reach != null) sn.copy(reachability = reach, states = emptyList()) else sn }
        return LiveDevice(d, if (pair) null else snap, addr, needsPairing = pair, trustChanged = trust)
    }

    /** The devices shown; a test changes this to play a device's own report arriving. */
    val deviceFlow: MutableStateFlow<List<LiveDevice>> = MutableStateFlow(
        devicesOverride ?: listOf(
            live(DemoHome.Ids.FLOOR_LAMP, name = "Floor lamp", room = "Living room"),
            live(DemoHome.Ids.SHELF_STRIP, name = "Shelf strip", room = "Living room"),
            live(DemoHome.Ids.BEDSIDE, name = "Bedside", room = "Bedroom"),
            live(DemoHome.Ids.TV, name = "LG OLED", room = "Living room"),
            live(DemoHome.Ids.PRINTER, name = "Workshop H2D", room = "Workshop"),
            live(DemoHome.Ids.CAMERA, name = "Front door", pair = true),
            live(DemoHome.Ids.THERMOSTAT, name = "Hall thermostat"),
            live(DemoHome.Ids.PURIFIER, reach = Reachability.OFFLINE, name = "Air purifier"),
            live(DemoHome.Ids.GOOGLE_TV, reach = Reachability.DEGRADED, name = "Living room cast", trust = true),
        ),
    )
    override val devices: StateFlow<List<LiveDevice>> = deviceFlow
    override val scanState: StateFlow<ScanState> = MutableStateFlow(ScanState.DONE)
    override val netStats: StateFlow<NetGuardStats> = MutableStateFlow(NetGuardStats(allowed = 214, denied = 0))
    override val census: StateFlow<List<Finding>> = MutableStateFlow(emptyList())
    override val problem: StateFlow<String?> = MutableStateFlow(null)
    override val scanReport: StateFlow<List<AdapterScan>> = MutableStateFlow(
        listOf(
            AdapterScan("Govee lights", 0, "Turn on “LAN Control” for each light in the Govee app. If Windows Firewall blocked Patchbay, allow it on Private networks.", true),
            AdapterScan("LG TVs", 1, null, true),
            AdapterScan("Bambu printers", 1, null, true),
            AdapterScan("TP-Link Kasa plugs", 1, "Finds plugs on older firmware only.", true),
            AdapterScan("RTSP cameras", 0, null, false),
        ),
    )
    override fun dismissProblem() {}
    override val activity: StateFlow<List<LedgerEntry>> = MutableStateFlow(
        listOf(
            LedgerEntry(1_000, "Living room cast", "Presented a different security key than the one you paired (stopped talking to it)"),
            LedgerEntry(2_000, "Scene: Movie night", "Ran (2 of 2 devices responded)"),
            LedgerEntry(3_000, "Floor lamp", "Turned on (from Patchbay)"),
            LedgerEntry(4_000, "Air purifier", "Went offline"),
            LedgerEntry(5_000, "Workshop H2D", "Printer: printing (at the device or another app)"),
        ),
    )
    override fun timeLabel(epochMillis: Long): String = "Today 19:${(30 + epochMillis / 1000).toString().padStart(2, '0')}"
    override fun activityCsv(): String = "csv"
    /** What the screens asked of the home, in order; a test reads these and sets the answers below. */
    val sent = CopyOnWriteArrayList<Pair<DeviceId, Command>>()
    val forgotten = CopyOnWriteArrayList<DeviceId>()
    val pairRequests = CopyOnWriteArrayList<DeviceId>()
    val scenesRun = CopyOnWriteArrayList<String>()
    @Volatile var sendResult: () -> PatchbayResult<Unit> = { PatchbayResult.Ok(Unit) }
    @Volatile var runSceneResult: () -> PatchbayResult<Unit> = { PatchbayResult.Ok(Unit) }
    @Volatile var diagnosticsHeaders: List<String>? = null

    override suspend fun forget(device: DeviceId) { forgotten += device }
    override suspend fun allOff(): PatchbayResult<Int> = PatchbayResult.Ok(2)
    override val rooms: StateFlow<List<String>> = MutableStateFlow(listOf("Bedroom", "Living room", "Workshop"))
    override suspend fun assignRoom(device: DeviceId, room: String?) {}
    override val scenes: StateFlow<List<Scene>> = MutableStateFlow(
        listOf(
            Scene("1", "Movie night", listOf(DemoHome.Ids.FLOOR_LAMP, DemoHome.Ids.SHELF_STRIP)),
            Scene("2", "Good night", listOf(DemoHome.Ids.FLOOR_LAMP, DemoHome.Ids.SHELF_STRIP, DemoHome.Ids.BEDSIDE)),
        ),
    )
    override val automations: StateFlow<List<Automation>> = MutableStateFlow(
        listOf(
            Automation("a1", "Evening lights", "1", "Movie night", 19, 30, setOf(1, 2, 3, 4, 5, 6, 7), true),
            Automation("a2", "Bedtime", "2", "Good night", 23, 0, setOf(1, 2, 3, 4, 5), true),
            Automation("a3", "At dusk", "1", "Movie night", 0, 0, setOf(1, 2, 3, 4, 5, 6, 7), true, "sunset", 30),
            Automation(
                "a4", "Lamp wind down", "2", "Good night", 0, 0, setOf(1, 2, 3, 4, 5, 6, 7), true,
                trigger = DeviceTrigger(DemoHome.Ids.FLOOR_LAMP, "Floor lamp", DeviceEvent.TURNED_ON),
            ),
        ),
    )
    /** What the automation form asked to save for a device trigger; the answer is set by a test. */
    data class DeviceAutomationRequest(
        val name: String, val sceneId: String, val device: DeviceId, val event: DeviceEvent, val condition: AutomationCondition? = null,
    )
    val deviceAutomationRequests = CopyOnWriteArrayList<DeviceAutomationRequest>()
    @Volatile var deviceAutomationResult: PatchbayResult<Unit> = PatchbayResult.Ok(Unit)
    override suspend fun saveDeviceAutomation(
        name: String, sceneId: String, device: DeviceId, event: DeviceEvent, condition: AutomationCondition?,
    ): PatchbayResult<Unit> {
        deviceAutomationRequests += DeviceAutomationRequest(name, sceneId, device, event, condition)
        return deviceAutomationResult
    }

    /** What the clock-automation form asked to save, for tests of its conditions. */
    val timeAutomationRequests = CopyOnWriteArrayList<Pair<String, AutomationCondition?>>()
    override suspend fun saveAutomation(
        name: String, sceneId: String, hour: Int, minute: Int, days: Set<Int>, sun: String?, offsetMinutes: Int, condition: AutomationCondition?,
    ): PatchbayResult<Unit> { timeAutomationRequests += name to condition; return PatchbayResult.Ok(Unit) }
    override val trends: TrendSource = TrendSource { _, _ -> null }
    override val quietHours: StateFlow<QuietHours?> = MutableStateFlow(QuietHours(22 * 60, 7 * 60))
    override suspend fun setQuietHours(quiet: QuietHours?) {}
    override val location: StateFlow<HomeLocation?> = MutableStateFlow(HomeLocation(51.5, -0.12))
    override suspend fun setLocation(latitude: Double, longitude: Double): PatchbayResult<Unit> = PatchbayResult.Ok(Unit)
    override val favourites: StateFlow<Set<DeviceId>> = MutableStateFlow(setOf(DemoHome.Ids.FLOOR_LAMP, DemoHome.Ids.PRINTER))
    override suspend fun setFavourite(device: DeviceId, on: Boolean) {}
    override suspend fun rename(device: DeviceId, name: String): PatchbayResult<Unit> = PatchbayResult.Ok(Unit)
    override val notifications: Flow<String> = emptyFlow()
    override suspend fun setAutomationEnabled(id: String, enabled: Boolean) {}
    override suspend fun deleteAutomation(id: String) {}
    override val adaptive: StateFlow<Set<DeviceId>> = MutableStateFlow(emptySet())
    override suspend fun setAdaptive(device: DeviceId, on: Boolean) {}
    override val away: StateFlow<AwayState> = MutableStateFlow(AwayState())
    override suspend fun setAway(active: Boolean, simulate: Set<DeviceId>) {}
    override suspend fun saveScene(name: String, devices: List<DeviceId>): PatchbayResult<Unit> = PatchbayResult.Ok(Unit)
    override suspend fun runScene(id: String): PatchbayResult<Unit> { scenesRun += id; return runSceneResult() }
    override suspend fun deleteScene(id: String) {}
    /** What the backup panel was asked to do; the answers are set by a test. */
    val backupRequests = CopyOnWriteArrayList<Pair<String, String>>()
    @Volatile var backupResult: PatchbayResult<String> = PatchbayResult.Ok("PATCHBAY-BACKUP-1:AAAA")
    @Volatile var restoreResult: PatchbayResult<String> = PatchbayResult.Ok("Restored 3 devices and 2 pairings. Close Patchbay and open it again to use them.")
    override suspend fun createBackup(passphrase: String): PatchbayResult<String> { backupRequests += "create" to passphrase; return backupResult }
    override suspend fun restoreBackup(text: String, passphrase: String): PatchbayResult<String> { backupRequests += "restore:$text" to passphrase; return restoreResult }
    override fun diagnosticsReport(header: List<String>): String { diagnosticsHeaders = header; return "diagnostics for " + header.joinToString(" | ") }
    override val manualAdd: List<ManualAdd> = listOf(ManualAdd(AdapterId("rtsp"), "RTSP camera", "Name"))
    override suspend fun addManually(adapter: AdapterId, address: String, key: String, choice: String?): PatchbayResult<DeviceId> =
        PatchbayResult.Err(PatchbayError.Unsupported("screenshot fake"))
    val scans = AtomicInteger()
    override suspend fun scan(): PatchbayResult<Int> { scans.incrementAndGet(); return PatchbayResult.Ok(devices.value.size) }
    /** Plays the device's side of pairing. */
    @Volatile var pairing: suspend (PairingPrompt) -> PatchbayResult<Unit> = { PatchbayResult.Ok(Unit) }
    override suspend fun pair(device: DeviceId, prompt: PairingPrompt): PatchbayResult<Unit> { pairRequests += device; return pairing(prompt) }
    override suspend fun streamLease(device: DeviceId): PatchbayResult<StreamLease> = PatchbayResult.Err(PatchbayError.Unsupported("screenshot fake"))
    override suspend fun send(device: DeviceId, command: Command): PatchbayResult<Unit> { sent += device to command; return sendResult() }
}
