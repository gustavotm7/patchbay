package dev.patchbay.core.home

import dev.patchbay.core.model.CapabilityState
import dev.patchbay.core.model.Command
import dev.patchbay.core.model.DeviceId
import dev.patchbay.core.model.DeviceKind
import dev.patchbay.core.model.Reachability
import dev.patchbay.core.result.PatchbayError
import dev.patchbay.core.result.PatchbayResult
import dev.patchbay.core.result.invalid
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withTimeoutOrNull

/** The owner's shortcuts for the widget and the Quick Settings tile (see [Shortcut]). One whose scene or device is gone disappears by itself. */
internal class Shortcuts(private val ctx: HomeContext, private val scenes: StateFlow<List<Scene>>, private val runScene: suspend (String) -> PatchbayResult<Unit>, private val send: suspend (DeviceId, Command) -> PatchbayResult<Unit>, private val sendEach: suspend (Map<DeviceId, List<Command>>) -> Set<DeviceId>, private val allOff: suspend () -> SwitchedOff) {
    private val keys = MutableStateFlow<List<String>>(emptyList())

    val shortcuts: StateFlow<List<Shortcut>> = combine(keys, scenes, ctx.devices) { k, s, d -> k.mapNotNull { resolve(it, s, d) } }
        .stateIn(ctx.scope, SharingStarted.Eagerly, emptyList())

    fun load() {
        val raw = ctx.store?.setting("shortcuts") ?: return
        keys.value = try { ctx.json.decodeFromString<List<String>>(raw).take(Shortcut.MAX) } catch (e: Exception) { emptyList() }
    }

    fun set(new: List<String>) {
        keys.value = new.distinct().take(Shortcut.MAX)
        ctx.store?.putSetting("shortcuts", ctx.json.encodeToString(keys.value))
    }

    private fun switchable(d: LiveDevice) = !d.trustChanged && (d.device.kind == DeviceKind.LIGHT || d.device.kind == DeviceKind.PLUG)

    private fun resolve(key: String, scenes: List<Scene>, devices: List<LiveDevice>): Shortcut? = when (key.substringBefore(':')) {
        "all-off" -> Shortcut.AllOff
        "scene" -> scenes.firstOrNull { it.id == key.substringAfter(':') }?.let { Shortcut.RunScene(it.id, it.name) }
        "device" -> devices.firstOrNull { it.device.id.value == key.substringAfter(':') && switchable(it) }
            ?.let { Shortcut.Switch(it.device.id, it.device.name, it.snapshot?.state<CapabilityState.PowerState>()?.on) }
        "room" -> RoomLights(devices, key.substringAfter(':')).takeIf { it.all.isNotEmpty() }
            ?.let { r -> Shortcut.Room(r.room, if (r.answering.isEmpty()) null else r.lit.isNotEmpty()) }
        else -> null
    }

    /**
     * Does what [key] says and answers with a few words for the widget. Only a shortcut the owner has set is accepted. The app may have been started
     * just for this, so a device gets a few seconds to report whether it is on before it is switched the other way.
     */
    suspend fun run(key: String): PatchbayResult<String> {
        if (key !in keys.value) return invalid("That shortcut is no longer set up")
        return when (val s = resolve(key, scenes.value, ctx.devices.value)) {
            null -> invalid("That shortcut is no longer set up")
            is Shortcut.RunScene -> when (val r = runScene(s.id)) { is PatchbayResult.Ok -> PatchbayResult.Ok("${s.label}: done"); is PatchbayResult.Err -> r }
            is Shortcut.AllOff -> allOff().let { r -> if (r.failed.isEmpty()) PatchbayResult.Ok("Switched off ${r.off.size}") else PatchbayResult.Err(PatchbayError.Unreachable("${r.failed.size} didn't respond")) }
            is Shortcut.Room -> {
                fun now() = RoomLights(ctx.devices.value, s.room)
                // Every light gets the chance to say how it is; whoever hasn't by then is left out.
                withTimeoutOrNull(REPORT_WAIT_MS / 2) { ctx.devices.first { list -> RoomLights(list, s.room).let { it.answering.size == it.all.size } } }
                val lights = now()
                if (lights.answering.isEmpty()) return PatchbayResult.Err(PatchbayError.Unreachable("${s.label} didn't answer"))
                val on = lights.lit.isEmpty()
                val failed = sendEach(lights.power(on))
                if (failed.isEmpty()) PatchbayResult.Ok("${s.label}: ${if (on) "on" else "off"}") else PatchbayResult.Err(PatchbayError.Unreachable("${failed.size} didn't respond"))
            }
            is Shortcut.Switch -> {
                val on = withTimeoutOrNull(REPORT_WAIT_MS) {
                    ctx.devices.first { list -> list.firstOrNull { it.device.id == s.device }?.snapshot?.let { it.reachability == Reachability.ONLINE && it.state<CapabilityState.PowerState>() != null } == true }
                }?.first { it.device.id == s.device }?.snapshot?.state<CapabilityState.PowerState>()?.on
                    ?: return PatchbayResult.Err(PatchbayError.Unreachable("${s.label} didn't answer"))
                when (val r = send(s.device, Command.SetPower(!on))) { is PatchbayResult.Ok -> PatchbayResult.Ok("${s.label}: ${if (on) "off" else "on"}"); is PatchbayResult.Err -> r }
            }
        }
    }

    private companion object { const val REPORT_WAIT_MS = 6_000L }
}
