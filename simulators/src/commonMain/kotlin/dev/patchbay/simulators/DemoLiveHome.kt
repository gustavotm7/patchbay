package dev.patchbay.simulators

import dev.patchbay.core.adapter.ManualAdd
import dev.patchbay.core.adapter.PairingPrompt
import dev.patchbay.core.adapter.StreamLease
import dev.patchbay.core.discovery.Finding
import dev.patchbay.core.home.*
import dev.patchbay.core.home.OffTarget
import dev.patchbay.core.home.TriggerDetail
import dev.patchbay.core.model.AdapterId
import dev.patchbay.core.model.CapabilityState
import dev.patchbay.core.model.Command
import dev.patchbay.core.model.CommandValidator
import dev.patchbay.core.model.DeviceId
import dev.patchbay.core.model.DeviceKind
import dev.patchbay.core.model.MediaAction
import dev.patchbay.core.model.Percent
import dev.patchbay.core.model.PlaybackStatus
import dev.patchbay.core.model.PrintAction
import dev.patchbay.core.model.PrintStage
import dev.patchbay.core.model.RoomId
import dev.patchbay.core.model.TrendSource
import dev.patchbay.core.net.NetGuardStats
import dev.patchbay.core.result.PatchbayResult
import dev.patchbay.core.result.invalid
import dev.patchbay.core.result.ok
import dev.patchbay.core.result.unsupported
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.update

/**
 * A pretend home behind the real screens: the devices of [DemoHome], kept in memory, that answer to every control. Nothing touches a network and
 * nothing is saved; leaving the demo forgets it. Scheduled things can be made and changed but never run.
 */
public class DemoLiveHome : LiveHome {
    private val shown = with(DemoHome.Ids) { listOf(FLOOR_LAMP, TV, GOOGLE_TV, BEDSIDE, KITCHEN_SPEAKER, THERMOSTAT, SHELF_STRIP, PRINTER) }
    private val home = DemoHome.home()
    private var nextId = 10

    override val devices: MutableStateFlow<List<LiveDevice>> = MutableStateFlow(
        shown.map { id ->
            val d = home.device(id)!!
            val room = d.roomId?.let { r -> home.floorPlan.rooms.first { it.id == r }.name }
            LiveDevice(d.copy(roomId = room?.let { RoomId(it) }), home.snapshot(id), address = null)
        },
    )
    override val rooms: MutableStateFlow<List<String>> = MutableStateFlow(emptyList<String>()).also { it.value = roomsNow() }
    private fun roomsNow() = devices.value.mapNotNull { it.device.roomId?.value }.distinct().sorted()

    override val scanState: MutableStateFlow<ScanState> = MutableStateFlow(ScanState.IDLE)
    override val netStats: StateFlow<NetGuardStats> = MutableStateFlow(NetGuardStats())
    override val census: StateFlow<List<Finding>> = MutableStateFlow(emptyList())
    override val problem: StateFlow<String?> = MutableStateFlow(null)
    override val scanReport: StateFlow<List<AdapterScan>> = MutableStateFlow(emptyList())
    override fun dismissProblem() {}
    override suspend fun scan(): PatchbayResult<Int> {
        scanState.value = ScanState.SCANNING; delay(1_200); scanState.value = ScanState.DONE
        return PatchbayResult.Ok(devices.value.size)
    }

    override suspend fun send(device: DeviceId, command: Command): PatchbayResult<Unit> {
        val d = devices.value.firstOrNull { it.device.id == device } ?: return invalid("That device is gone")
        (CommandValidator.validate(d.device, command, d.snapshot) as? PatchbayResult.Err)?.let { return it }
        change(device) { s -> react(s, command) }
        return ok()
    }

    private fun change(id: DeviceId, f: (CapabilityState) -> CapabilityState) = devices.update { list ->
        list.map { d -> if (d.device.id != id) d else d.copy(snapshot = d.snapshot?.let { it.copy(states = it.states.map(f)) }) }
    }

    /** What one reading becomes after a command. A white and a colour replace each other, as on the real lights. */
    private fun react(s: CapabilityState, c: Command): CapabilityState = when {
        s is CapabilityState.PowerState && c is Command.SetPower -> CapabilityState.PowerState(c.on)
        s is CapabilityState.PowerState && (c is Command.SetBrightness || c is Command.SetColour || c is Command.SetColourTemperature) -> CapabilityState.PowerState(true)
        s is CapabilityState.BrightnessState && c is Command.SetBrightness -> CapabilityState.BrightnessState(c.level)
        (s is CapabilityState.ColourTemperatureState || s is CapabilityState.RgbState) && c is Command.SetColourTemperature -> CapabilityState.ColourTemperatureState(c.kelvin)
        (s is CapabilityState.ColourTemperatureState || s is CapabilityState.RgbState) && c is Command.SetColour -> CapabilityState.RgbState(c.colour)
        s is CapabilityState.VolumeState && c is Command.SetVolume -> s.copy(level = c.level)
        s is CapabilityState.VolumeState && c is Command.SetMute -> s.copy(muted = c.muted)
        (s is CapabilityState.InputState || s is CapabilityState.AppState) && c is Command.OpenApp -> CapabilityState.AppState(c.name)
        (s is CapabilityState.InputState || s is CapabilityState.AppState) && c is Command.SelectInput -> CapabilityState.InputState(c.source)
        s is CapabilityState.MediaState && c is Command.Media -> when (c.action) {
            MediaAction.PLAY -> s.copy(status = PlaybackStatus.PLAYING)
            MediaAction.PAUSE -> s.copy(status = PlaybackStatus.PAUSED)
            MediaAction.STOP -> s.copy(status = PlaybackStatus.IDLE)
            else -> s
        }
        s is CapabilityState.ThermostatState && c is Command.SetHvacMode -> s.copy(mode = c.mode)
        s is CapabilityState.ThermostatState && c is Command.SetSetpoints -> s.copy(heatSetpoint = c.heat ?: s.heatSetpoint, coolSetpoint = c.cool ?: s.coolSetpoint)
        s is CapabilityState.PrintJobState && c is Command.ControlPrint -> when (c.action) {
            PrintAction.PAUSE -> s.copy(stage = PrintStage.PAUSED)
            PrintAction.RESUME -> s.copy(stage = PrintStage.PRINTING)
            PrintAction.STOP -> s.copy(stage = PrintStage.IDLE)
        }
        s is CapabilityState.AuxLightState && c is Command.SetAuxLight -> s.copy(on = c.on)
        else -> s
    }

    override suspend fun allOff(room: String?): SwitchedOff {
        val on = devices.value.filter { d ->
            (d.device.kind == DeviceKind.LIGHT || d.device.kind == DeviceKind.PLUG) && (room == null || d.device.roomId?.value == room) && d.snapshot?.state<CapabilityState.PowerState>()?.on == true
        }.map { it.device.id }.toSet()
        on.forEach { send(it, Command.SetPower(false)) }
        return SwitchedOff(on, emptySet())
    }

    override suspend fun assignRoom(device: DeviceId, room: String?) {
        val name = room?.let { Names.clean(it, Names.ROOM_MAX) ?: return }
        devices.update { l -> l.map { if (it.device.id == device) it.copy(device = it.device.copy(roomId = name?.let { n -> RoomId(n) })) else it } }
        rooms.value = roomsNow()
    }

    override suspend fun rename(device: DeviceId, name: String): PatchbayResult<Unit> {
        val clean = Names.clean(name) ?: return invalid(Names.RULE)
        devices.update { l -> l.map { if (it.device.id == device) it.copy(device = it.device.copy(name = clean)) else it } }
        return ok()
    }

    // Removal is hidden, never carried out: there is nothing to forget, and leaving the demo brings everything back.
    override val leaving: MutableStateFlow<Set<DeviceId>> = MutableStateFlow(emptySet())
    override suspend fun forget(device: DeviceId) { leaving.update { it + device } }
    override fun forgetSoon(device: DeviceId, graceMillis: Long) { leaving.update { it + device } }
    override fun keep(device: DeviceId) { leaving.update { it - device } }

    override val favourites: MutableStateFlow<Set<DeviceId>> = MutableStateFlow(setOf(DemoHome.Ids.FLOOR_LAMP))
    override suspend fun setFavourite(device: DeviceId, on: Boolean) { favourites.update { if (on) it + device else it - device } }

    private val saved = HashMap<String, List<Command>>()
    override val scenes: MutableStateFlow<List<Scene>> = MutableStateFlow(
        listOf(Scene("1", "Movie night", listOf(DemoHome.Ids.FLOOR_LAMP, DemoHome.Ids.SHELF_STRIP)), Scene("2", "Good night", listOf(DemoHome.Ids.FLOOR_LAMP, DemoHome.Ids.SHELF_STRIP, DemoHome.Ids.BEDSIDE))),
    )

    init {
        saved["1"] = listOf(Command.SetPower(true), Command.SetBrightness(Percent(15.0)))
        saved["2"] = listOf(Command.SetPower(false))
    }

    override suspend fun saveScene(name: String, devices: List<DeviceId>, id: String?, recapture: Boolean): PatchbayResult<Unit> {
        val clean = Names.clean(name) ?: return invalid(Names.RULE)
        val scene = Scene(id ?: (nextId++).toString(), clean, devices)
        scenes.update { l -> if (l.any { it.id == scene.id }) l.map { if (it.id == scene.id) scene else it } else l + scene }
        return ok()
    }

    override suspend fun runScene(id: String): PatchbayResult<Unit> {
        val s = scenes.value.firstOrNull { it.id == id } ?: return invalid("That scene is gone")
        s.devices.forEach { d -> (saved[id] ?: listOf(Command.SetPower(true))).forEach { send(d, it) } }
        return ok()
    }

    override suspend fun deleteScene(id: String) { scenes.update { l -> l.filterNot { it.id == id } } }

    override val automations: MutableStateFlow<List<Automation>> = MutableStateFlow(
        listOf(Automation("a1", "Evening lights", "1", "Movie night", 0, 0, (1..7).toSet(), true, "sunset", 30), Automation("a2", "Bedtime", "2", "Good night", 23, 0, (1..5).toSet(), true)),
    )

    private fun put(a: Automation): PatchbayResult<Unit> {
        automations.update { l -> if (l.any { it.id == a.id }) l.map { if (it.id == a.id) a.copy(enabled = it.enabled) else it } else l + a }
        return ok()
    }

    override suspend fun saveAutomation(name: String, sceneId: String, hour: Int, minute: Int, days: Set<Int>, sun: String?, offsetMinutes: Int, condition: AutomationCondition?, id: String?): PatchbayResult<Unit> =
        put(Automation(id ?: "a${nextId++}", Names.clean(name) ?: return invalid(Names.RULE), sceneId, scenes.value.firstOrNull { it.id == sceneId }?.name, hour, minute, days, true, sun, offsetMinutes, null, condition))

    override suspend fun saveDeviceAutomation(name: String, sceneId: String, device: DeviceId, event: DeviceEvent, condition: AutomationCondition?, id: String?, detail: TriggerDetail): PatchbayResult<Unit> =
        put(
            Automation(
                id ?: "a${nextId++}", Names.clean(name) ?: return invalid(Names.RULE), sceneId, scenes.value.firstOrNull { it.id == sceneId }?.name, 0, 0, (1..7).toSet(), true,
                trigger = DeviceTrigger(device, devices.value.firstOrNull { it.device.id == device }?.device?.name, event, detail), condition = condition,
            ),
        )

    override suspend fun setAutomationEnabled(id: String, enabled: Boolean) { automations.update { l -> l.map { if (it.id == id) it.copy(enabled = enabled) else it } } }
    override suspend fun deleteAutomation(id: String) { automations.update { l -> l.filterNot { it.id == id } } }

    override val shortcuts: StateFlow<List<Shortcut>> = MutableStateFlow(emptyList())
    override suspend fun setShortcuts(keys: List<String>) {}
    override suspend fun runShortcut(key: String): PatchbayResult<String> = invalid(NOT_IN_DEMO)
    override val location: MutableStateFlow<HomeLocation?> = MutableStateFlow(HomeLocation(51.5, -0.12, "London, United Kingdom"))
    override suspend fun setLocation(latitude: Double, longitude: Double, label: String?): PatchbayResult<Unit> { location.value = HomeLocation(latitude, longitude, label); return ok() }
    override val quietHours: MutableStateFlow<QuietHours?> = MutableStateFlow(null)
    override suspend fun setQuietHours(quiet: QuietHours?) { quietHours.value = quiet }
    override val adaptive: MutableStateFlow<Set<DeviceId>> = MutableStateFlow(emptySet())
    override suspend fun setAdaptive(device: DeviceId, on: Boolean) { adaptive.update { if (on) it + device else it - device } }
    override val away: MutableStateFlow<AwayState> = MutableStateFlow(AwayState())
    override suspend fun setAway(active: Boolean, simulate: Set<DeviceId>) { away.value = AwayState(active, simulate); if (active) allOff() }
    override val trends: TrendSource = DemoHome.trends
    override val notifications: Flow<String> = emptyFlow()
    override val activity: StateFlow<List<LedgerEntry>> = MutableStateFlow(emptyList())
    override val offTimers: MutableStateFlow<Map<OffTarget, Long>> = MutableStateFlow(emptyMap())
    override suspend fun setOffTimer(target: OffTarget, minutes: Int?) { offTimers.update { if (minutes == null) it - target else it + (target to clock + minutes * 60_000L) } }
    /** The demo's clock stands still at the moment its readings were taken. */
    private val clock = home.snapshot(DemoHome.Ids.PRINTER)!!.observedAt.value
    override fun timeLabel(epochMillis: Long): String = (epochMillis / 60_000 % 1_440).let { m -> "Today ${(m / 60).toString().padStart(2, '0')}:${(m % 60).toString().padStart(2, '0')}" }
    override fun activityCsv(): String = ""
    override fun diagnosticsReport(header: List<String>): String = NOT_IN_DEMO
    override val manualAdd: List<ManualAdd> = emptyList()
    override suspend fun addManually(adapter: AdapterId, address: String, key: String, choice: String?): PatchbayResult<DeviceId> = unsupported(NOT_IN_DEMO)
    override suspend fun pair(device: DeviceId, prompt: PairingPrompt): PatchbayResult<Unit> = unsupported(NOT_IN_DEMO)
    override suspend fun streamLease(device: DeviceId): PatchbayResult<StreamLease> = unsupported(NOT_IN_DEMO)
    override suspend fun createBackup(passphrase: String): PatchbayResult<String> = unsupported(NOT_IN_DEMO)
    override suspend fun restoreBackup(text: String, passphrase: String): PatchbayResult<String> = unsupported(NOT_IN_DEMO)

    private companion object { const val NOT_IN_DEMO = "This isn't part of the demo" }
}
