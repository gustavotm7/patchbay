package dev.patchbay.core.home

import dev.patchbay.core.model.DeviceId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** "Turn off in 30 minutes" for a device or a room's lights. Saved, so a restart in between doesn't leave the light on. */
internal class OffTimers(
    private val ctx: HomeContext,
    private val activity: ActivityLog,
    private val connected: () -> Boolean,
    /** Switches it off; false when something didn't respond. */
    private val off: suspend (OffTarget) -> Boolean,
) {
    private val _timers = MutableStateFlow<Map<OffTarget, Long>>(emptyMap())
    val timers: StateFlow<Map<OffTarget, Long>> = _timers.asStateFlow()

    fun load() {
        val raw = ctx.store?.setting(SETTING) ?: return
        val saved = try { ctx.json.decodeFromString<Map<String, Long>>(raw) } catch (e: Exception) { emptyMap() }
        _timers.value = saved.entries.take(MAX).mapNotNull { (k, at) -> parse(k)?.let { it to at } }.toMap()
    }

    fun set(target: OffTarget, minutes: Int?) {
        if (minutes != null && (minutes !in 1..MAX_MINUTES || _timers.value.size >= MAX)) return
        change { if (minutes == null) it - target else it + (target to ctx.clock() + minutes * 60_000L) }
    }

    /** It was switched off by hand: whatever is switched on later is not what the timer was for. */
    fun switchedOff(target: OffTarget) {
        if (target in _timers.value) change { it - target }
    }

    fun tick(now: Long) {
        for ((target, at) in _timers.value) {
            if (at > now) continue
            val late = now - at > GRACE_MS
            if (!late && !connected()) continue // back on the network within the grace time is still in time
            change { it - target }
            val name = nameOf(target) ?: continue // gone meanwhile
            if (late) { activity.record(name, "Not switched off by its timer: Patchbay wasn't running or not on your home network at the time"); continue }
            ctx.scope.launch { activity.record(name, if (off(target)) "Switched off by its timer" else "Its timer ran out, but it didn't respond") }
        }
    }

    private fun nameOf(t: OffTarget): String? = when (t) {
        is OffTarget.Device -> ctx.devices.value.firstOrNull { it.device.id == t.id }?.device?.name
        is OffTarget.Room -> t.name.takeIf { RoomLights(ctx.devices.value, it).all.isNotEmpty() }?.let { "$it lights" }
    }

    private fun change(f: (Map<OffTarget, Long>) -> Map<OffTarget, Long>) {
        _timers.update(f)
        ctx.store?.putSetting(SETTING, ctx.json.encodeToString(_timers.value.mapKeys { (t, _) -> text(t) }))
    }

    private fun text(t: OffTarget): String = when (t) { is OffTarget.Device -> "device:${t.id.value}"; is OffTarget.Room -> "room:${t.name}" }
    private fun parse(s: String): OffTarget? = when (s.substringBefore(':')) {
        "device" -> OffTarget.Device(DeviceId(s.substringAfter(':')))
        "room" -> OffTarget.Room(s.substringAfter(':'))
        else -> null
    }

    private companion object {
        const val SETTING = "off-timers"
        const val MAX = 50
        const val MAX_MINUTES = 12 * 60
        const val GRACE_MS = 30 * 60_000L
    }
}
