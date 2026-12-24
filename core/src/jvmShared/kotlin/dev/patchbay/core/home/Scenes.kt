package dev.patchbay.core.home

import dev.patchbay.core.model.CapabilityState
import dev.patchbay.core.model.Celsius
import dev.patchbay.core.model.Command
import dev.patchbay.core.model.DeviceId
import dev.patchbay.core.model.DeviceKind
import dev.patchbay.core.model.HvacMode
import dev.patchbay.core.model.Kelvin
import dev.patchbay.core.model.Percent
import dev.patchbay.core.model.Reachability
import dev.patchbay.core.model.Rgb
import dev.patchbay.core.result.PatchbayError
import dev.patchbay.core.result.PatchbayResult
import dev.patchbay.core.result.invalid
import java.util.UUID
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Saved scenes: the state of some lights, plugs, thermostats and TV volumes, put back with one tap. Nothing that moves, records, locks or heats a
 * printer can be part of one.
 */
internal class Scenes(
    private val ctx: HomeContext,
    private val activity: ActivityLog,
    private val send: suspend (DeviceId, Command) -> PatchbayResult<Unit>,
) {
    private val _scenes = MutableStateFlow<List<Scene>>(emptyList())
    val scenes: StateFlow<List<Scene>> = _scenes.asStateFlow()
    @Volatile private var stored: List<StoredScene> = emptyList()

    /** Told after a scene is renamed or deleted, because automations show the name of the scene they run. */
    var onChanged: () -> Unit = {}

    fun find(id: String): StoredScene? = stored.firstOrNull { it.id == id }

    fun load() {
        val raw = ctx.store?.setting("scenes") ?: return
        stored = try {
            ctx.json.decodeFromString<List<StoredScene>>(raw)
        } catch (e: Exception) {
            ctx.log?.warn("home", "saved scenes could not be read; starting with none")
            emptyList()
        }
        _scenes.value = stored.map { s -> Scene(s.id, s.name, s.steps.map { DeviceId(it.device) }) }
    }

    private fun persist() {
        ctx.store?.putSetting("scenes", ctx.json.encodeToString(stored))
        _scenes.value = stored.map { s -> Scene(s.id, s.name, s.steps.map { DeviceId(it.device) }) }
    }

    suspend fun save(name: String, devices: List<DeviceId>, id: String? = null, recapture: Boolean = true): PatchbayResult<Unit> {
        val clean = Names.clean(name) ?: return invalid(Names.RULE)
        val editing = id?.let { find(it) ?: return invalid("That scene is gone") }
        if (editing != null && stored.any { it.id != editing.id && it.name.equals(clean, ignoreCase = true) }) return invalid("Another scene is already called $clean")
        val steps = devices.mapNotNull { device ->
            val kept = editing?.steps?.firstOrNull { it.device == device.value }
            // A device that can't be reached right now keeps what the scene had for it, even when the rest is saved afresh.
            if (kept != null && !recapture) kept else capture(device) ?: kept
        }
        if (steps.isEmpty()) return PatchbayResult.Err(PatchbayError.InvalidArgument("Pick at least one light or plug that is reachable right now"))
        synchronized(this) {
            val existing = editing ?: stored.firstOrNull { it.name.equals(clean, ignoreCase = true) }
            val scene = StoredScene(existing?.id ?: UUID.randomUUID().toString().take(8), clean, steps)
            // An edited scene keeps its place in the list.
            stored = if (editing != null) stored.map { if (it.id == scene.id) scene else it } else stored.filterNot { it.id == scene.id } + scene
            persist()
        }
        onChanged()
        ctx.log?.info("home", "saved a scene with ${steps.size} devices")
        return PatchbayResult.Ok(Unit)
    }

    /** How [id] is right now, as far as a scene may hold it; null when it can't be part of one or isn't reachable. */
    private fun capture(id: DeviceId): StoredStep? {
        val live = ctx.devices.value.firstOrNull { it.device.id == id } ?: return null
        // Lights, plugs, thermostats and the volume of TVs and speakers only: nothing that moves, records, locks or heats a printer can be part of a scene.
        val kind = live.device.kind
        val isThermostat = kind == DeviceKind.THERMOSTAT
        val isVolume = kind == DeviceKind.TV || kind == DeviceKind.MEDIA_RECEIVER || kind == DeviceKind.SPEAKER
        if (kind != DeviceKind.LIGHT && kind != DeviceKind.PLUG && !isThermostat && !isVolume) return null
        val snap = live.snapshot ?: return null
        if (snap.reachability != Reachability.ONLINE) return null
        if (isVolume) {
            val v = snap.state<CapabilityState.VolumeState>() ?: return null
            return StoredStep(device = id.value, power = true, volume = v.level, muted = v.muted)
        }
        if (isThermostat) {
            val t = snap.state<CapabilityState.ThermostatState>() ?: return null
            return StoredStep(device = id.value, power = t.mode != HvacMode.OFF, hvacMode = t.mode.name, heat = t.heatSetpoint?.value, cool = t.coolSetpoint?.value)
        }
        val power = snap.state<CapabilityState.PowerState>() ?: return null
        return StoredStep(
            device = id.value, power = power.on,
            brightness = if (power.on) snap.state<CapabilityState.BrightnessState>()?.level?.value else null,
            kelvin = if (power.on) snap.state<CapabilityState.ColourTemperatureState>()?.kelvin?.value else null,
            rgb = if (power.on && snap.state<CapabilityState.ColourTemperatureState>() == null) {
                snap.state<CapabilityState.RgbState>()?.colour?.let { listOf(it.r, it.g, it.b) }
            } else null,
        )
    }

    suspend fun run(id: String): PatchbayResult<Unit> {
        val scene = stored.firstOrNull { it.id == id } ?: return PatchbayResult.Err(PatchbayError.InvalidArgument("unknown scene"))
        // Every device at the same time, each with its own commands in order: lights change together and a dead one holds nobody up.
        val byDevice = scene.steps.groupBy { DeviceId(it.device) }
        val failed = atOnce(byDevice.keys.toList()) { id -> byDevice.getValue(id).map { runStep(it) }.all { it } }.size
        val total = byDevice.size
        activity.record("Scene: ${scene.name}", "Ran (${total - failed} of $total devices responded)")
        ctx.log?.info("home", "ran a scene: ${total - failed} of $total devices responded")
        return if (failed == 0) PatchbayResult.Ok(Unit)
        else PatchbayResult.Err(PatchbayError.Unreachable("$failed of $total devices didn't respond"))
    }

    private suspend fun runStep(step: StoredStep): Boolean {
        val target = DeviceId(step.device)
        val hvac = step.hvacMode?.let { m -> HvacMode.entries.firstOrNull { it.name == m } }
        val commands = if (step.volume != null) buildList<Command> {
            add(Command.SetVolume(step.volume.coerceIn(0, 100)))
            step.muted?.let { add(Command.SetMute(it)) }
        } else if (step.hvacMode != null) buildList<Command> {
            if (hvac != null) {
                add(Command.SetHvacMode(hvac))
                // Setpoints only for the mode being restored; the thermostat ignores the rest anyway.
                val h = step.heat?.takeIf { it.isFinite() && it in Celsius.MIN..Celsius.MAX }?.let { Celsius(it) }
                val k = step.cool?.takeIf { it.isFinite() && it in Celsius.MIN..Celsius.MAX }?.let { Celsius(it) }
                when (hvac) {
                    HvacMode.HEAT -> if (h != null) add(Command.SetSetpoints(h, null))
                    HvacMode.COOL -> if (k != null) add(Command.SetSetpoints(null, k))
                    HvacMode.AUTO -> if (h != null || k != null) add(Command.SetSetpoints(h, k))
                    HvacMode.OFF -> {}
                }
            }
        } else buildList<Command> {
            add(Command.SetPower(step.power))
            if (step.power) {
                step.brightness?.let { add(Command.SetBrightness(Percent(it))) }
                val k = step.kelvin
                val rgb = step.rgb
                if (k != null) add(Command.SetColourTemperature(Kelvin(k)))
                else if (rgb != null && rgb.size == 3) add(Command.SetColour(Rgb(rgb[0], rgb[1], rgb[2])))
            }
        }
        var ok = true
        for (c in commands) {
            val r = send(target, c)
            if (r is PatchbayResult.Err) {
                ok = false
                if (r.error is PatchbayError.Unreachable || r.error is PatchbayError.Timeout) return false // it isn't there: don't wait again for each setting
            }
            delay(40)
        }
        return ok
    }

    fun delete(id: String) {
        synchronized(this) {
            stored = stored.filterNot { it.id == id }
            persist()
        }
        onChanged()
    }
}
