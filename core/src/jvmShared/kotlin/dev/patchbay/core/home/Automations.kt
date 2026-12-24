package dev.patchbay.core.home

import dev.patchbay.core.model.CapabilityState
import dev.patchbay.core.model.DeviceId
import dev.patchbay.core.model.DeviceSnapshot
import dev.patchbay.core.result.PatchbayError
import dev.patchbay.core.result.PatchbayResult
import dev.patchbay.core.result.invalid
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Scenes that start by themselves: at a time of day or sunrise/sunset on chosen days ([tick], called every 15 seconds, with catch-up after sleep), or when a device does
 * something ([onDeviceEvent]). They run only while Patchbay runs.
 *
 * One limit keeps a device-triggered automation from running away: while an automation's scene is running, and for [CHAIN_WINDOW_MS] afterwards,
 * device events start nothing. The devices that scene just changed would otherwise start more scenes, and two automations that undo each other
 * would fight forever. Automations waiting for the same event all run together. A scene you run yourself can still start automations.
 *
 * An automation may also carry an [AutomationCondition] (a daily window and/or home or away). It is checked at the moment the automation would run, for both kinds;
 * when it does not hold, Activity says why and nothing runs.
 */
internal class Automations(
    private val ctx: HomeContext,
    private val scenes: Scenes,
    private val activity: ActivityLog,
    private val location: StateFlow<HomeLocation?>,
    private val isAway: () -> Boolean,
    private val connected: () -> Boolean,
    private val runScene: suspend (String) -> PatchbayResult<Unit>,
) {
    private val _automations = MutableStateFlow<List<Automation>>(emptyList())
    val automations: StateFlow<List<Automation>> = _automations.asStateFlow()
    @Volatile private var stored: List<StoredAutomation> = emptyList()
    /** For each enabled automation, the time of the last tick that looked at it (see [tick]). */
    private val checkedUntil = ConcurrentHashMap<String, Long>()
    private val recentRuns = ConcurrentHashMap<String, CopyOnWriteArrayList<Long>>()
    @Volatile private var chainBlockedUntil = Long.MIN_VALUE

    companion object {
        const val CHAIN_WINDOW_MS = 30_000L

        /** How late a scheduled time may still run (after sleep or Doze); older than this it is skipped. */
        const val GRACE_MS = 10 * 60_000L

        /** A device-triggered automation may start at most this many scenes in [RUN_WINDOW_MS]. */
        const val MAX_RUNS_PER_WINDOW = 6
        const val RUN_WINDOW_MS = 10 * 60_000L
    }

    fun load() {
        val raw = ctx.store?.setting("automations") ?: return
        val decoded: List<StoredAutomation> = try { ctx.json.decodeFromString(raw) } catch (e: Exception) { emptyList() }
        // A trigger this version doesn't know (a newer file, or damage) is dropped, never fatal.
        stored = decoded.filter { a -> a.trigger == null || DeviceEvent.entries.any { it.name == a.trigger.event && (!it.isTemperature || a.trigger.celsius != null) } }
        if (stored.size != decoded.size) ctx.log?.warn("home", "dropped ${decoded.size - stored.size} automations with an unknown trigger")
        // A condition that can no longer be read must not quietly turn into "always": switch that automation off, where its owner will see it.
        val damaged = stored.count { it.enabled && Conditions.isDamaged(it.condition) }
        if (damaged > 0) {
            stored = stored.map { if (it.enabled && Conditions.isDamaged(it.condition)) it.copy(enabled = false) else it }
            ctx.log?.warn("home", "switched off $damaged automations whose condition could not be read")
        }
        publish()
    }

    fun publish() {
        _automations.value = stored.map { a ->
            val trigger = a.trigger?.let { t ->
                DeviceTrigger(DeviceId(t.device), deviceName(t.device), DeviceEvent.entries.first { it.name == t.event }, TriggerDetail(t.sensor, t.celsius))
            }
            Automation(a.id, a.name, a.sceneId, scenes.find(a.sceneId)?.name, a.hour, a.minute, a.days.toSet(), a.enabled, a.sun, a.offset, trigger, Conditions.fromStored(a.condition))
        }
    }

    private fun persist() {
        ctx.store?.putSetting("automations", ctx.json.encodeToString(stored))
        publish()
    }

    private fun deviceName(id: String): String? = ctx.devices.value.firstOrNull { it.device.id.value == id }?.device?.name

    /** Null when the condition is acceptable (or absent); otherwise what is wrong with it. */
    private fun conditionProblem(c: AutomationCondition?): PatchbayError? {
        val w = c?.window ?: return null
        fun bad(p: DayPoint) = when (p) {
            is DayPoint.Clock -> p.hour !in 0..23 || p.minute !in 0..59
            is DayPoint.Sun -> p.offsetMinutes !in -180..180
        }
        if (bad(w.from) || bad(w.until)) return PatchbayError.InvalidArgument("Use times between 00:00 and 23:59, and sunrise or sunset shifted by up to 3 hours")
        if (w.from == w.until) return PatchbayError.InvalidArgument("The window must start and end at different times")
        if (w.needsLocation && location.value == null) return PatchbayError.InvalidArgument("Set your home location in Settings first")
        return null
    }

    private fun check(a: StoredAutomation, nowMillis: Long): Conditions.Verdict =
        Conditions.check(Conditions.fromStored(a.condition), nowMillis, ctx.zone, location.value, isAway())

    /** True when [id] has already started [MAX_RUNS_PER_WINDOW] scenes in the last [RUN_WINDOW_MS]; otherwise counts this run. */
    private fun tooBusy(id: String, now: Long): Boolean {
        val runs = recentRuns.getOrPut(id) { CopyOnWriteArrayList() }
        runs.removeAll { now - it >= RUN_WINDOW_MS || it > now }
        if (runs.size >= MAX_RUNS_PER_WINDOW) return true
        runs += now
        return false
    }

    /** Runs [sceneId] and shuts device events out until it has finished and settled (see the class comment). */
    private fun launchScene(sceneId: String) {
        chainBlockedUntil = ctx.clock() + CHAIN_WINDOW_MS
        ctx.scope.launch {
            try { runScene(sceneId) } finally { chainBlockedUntil = ctx.clock() + CHAIN_WINDOW_MS }
        }
    }

    suspend fun saveDeviceAutomation(name: String, sceneId: String, device: DeviceId, event: DeviceEvent, condition: AutomationCondition? = null, id: String? = null, detail: TriggerDetail = TriggerDetail()): PatchbayResult<Unit> {
        val clean = Names.clean(name) ?: return invalid(Names.RULE)
        if (scenes.find(sceneId) == null) return PatchbayResult.Err(PatchbayError.InvalidArgument("Pick a scene to run"))
        val live = ctx.devices.value.firstOrNull { it.device.id == device }
            ?: return PatchbayResult.Err(PatchbayError.InvalidArgument("Pick a device"))
        if (event !in DeviceEvent.availableFor(live.device.capabilities)) {
            return PatchbayResult.Err(PatchbayError.InvalidArgument("${live.device.name} can't tell Patchbay when it ${event.label}"))
        }
        if (event.isPresence && detail.sensor !in DeviceEvent.presenceSensors(live.device.capabilities)) return invalid("Pick a room")
        if (event.isTemperature) {
            if (detail.sensor !in DeviceEvent.thermometers(live.device.capabilities)) return invalid("Pick a thermometer")
            if (detail.celsius == null || detail.celsius !in TriggerDetail.COLDEST..TriggerDetail.WARMEST) return invalid("Pick a temperature between ${TriggerDetail.COLDEST.toInt()} and ${TriggerDetail.WARMEST.toInt()} °C")
        }
        val stored = StoredTrigger(device.value, event.name, detail.sensor.takeIf { event.isPresence || event.isTemperature }, detail.celsius.takeIf { event.isTemperature })
        conditionProblem(condition)?.let { return PatchbayResult.Err(it) }
        return put(
            StoredAutomation(
                id ?: UUID.randomUUID().toString().take(8), clean, sceneId, 0, 0, (1..7).toList(), true, null, 0, stored,
                condition?.takeUnless { it.isEmpty }?.let(Conditions::toStored),
            ),
            editing = id != null,
        )
    }

    /** Adds an automation, or replaces the one it was edited from: same place in the list, still switched off if it was. */
    private fun put(a: StoredAutomation, editing: Boolean): PatchbayResult<Unit> {
        synchronized(this) {
            if (!editing) stored = stored + a
            else {
                if (stored.none { it.id == a.id }) return invalid("That automation is gone")
                stored = stored.map { if (it.id == a.id) a.copy(enabled = it.enabled) else it }
            }
            persist()
        }
        return PatchbayResult.Ok(Unit)
    }

    /** A device did something. Starts the scene of every enabled automation waiting for it, unless the limits in the class comment say not to. */
    fun onDeviceEvent(device: DeviceId, event: DeviceEvent) {
        // Decided once per event, so automations waiting for the same event all run.
        val blocked = ctx.clock() < chainBlockedUntil
        for (a in stored) {
            val t = a.trigger ?: continue
            if (!a.enabled || t.device != device.value || t.event != event.name) continue
            start(a, "${deviceName(t.device) ?: "A device"} ${event.label}", blocked)
        }
    }

    /** What each presence sensor said last. A first reading, or the first after a long time away, is not an arrival. */
    private val presence = ConcurrentHashMap<Pair<DeviceId, String>, Boolean>()

    /** For each temperature automation, whether its limit was passed at the last reading. Kept while away: coming home to a warm house is what it is for. */
    private val passed = ConcurrentHashMap<String, Boolean>()

    fun forgetPresence() {
        presence.clear()
    }

    /**
     * Every report from a device that can be reached: room sensors and thermometers. Unlike lights, these are not switched by scenes, so the 30-second rule is not
     * applied to them; the cap on runs is.
     */
    fun onReport(s: DeviceSnapshot) {
        for (r in s.states) {
            if (r !is CapabilityState.OccupancyReading) continue
            val before = presence.put(s.deviceId to r.sensorName, r.occupied)
            if (before == null || before == r.occupied) continue
            val event = if (r.occupied) DeviceEvent.SOMEONE_THERE else DeviceEvent.NOBODY_THERE
            for (a in stored) {
                val t = a.trigger ?: continue
                if (a.enabled && t.device == s.deviceId.value && t.event == event.name && t.sensor == r.sensorName) start(a, said(t), blocked = false)
            }
        }
        for (a in stored) {
            val t = a.trigger ?: continue
            if (t.device != s.deviceId.value) continue
            val warmer = when (t.event) { DeviceEvent.WARMER_THAN.name -> true; DeviceEvent.COLDER_THAN.name -> false; else -> continue }
            val limit = t.celsius ?: continue
            val now = temperature(s, t.sensor) ?: continue
            val key = "${a.id} ${t.sensor} ${t.event} $limit" // an edited automation starts afresh
            val was = passed[key]
            // Once passed, it has to go back half a degree before it can be passed again.
            val back = if (was == true) TriggerDetail.SWING else 0.0
            val isNow = if (warmer) now > limit - back else now < limit + back
            passed[key] = isNow
            if (was == false && isNow && a.enabled) start(a, said(t), blocked = false)
        }
    }

    private fun temperature(s: DeviceSnapshot, sensor: String?): Double? =
        if (sensor != null) s.states.firstNotNullOfOrNull { r -> (r as? CapabilityState.RoomTemperatureReading)?.takeIf { it.sensorName == sensor }?.temperature?.value }
        else s.state<CapabilityState.ThermostatState>()?.current?.value ?: s.state<CapabilityState.TemperatureReading>()?.temperature?.value

    private fun said(t: StoredTrigger): String =
        DeviceTrigger.sentence(deviceName(t.device) ?: "a device", DeviceEvent.entries.first { it.name == t.event }, TriggerDetail(t.sensor, t.celsius))

    /** Runs [a]'s scene because of [why], unless its conditions or the limits in the class comment say not to. */
    private fun start(a: StoredAutomation, why: String, blocked: Boolean) {
        val title = "Automation: ${a.name}"
        val scene = scenes.find(a.sceneId)
        if (scene == null) { activity.record(title, "Skipped: its scene was deleted"); return }
        (check(a, ctx.clock()) as? Conditions.Verdict.Fails)?.let { activity.record(title, "Not run: $why, but it ${it.why}"); return }
        if (blocked) {
            activity.record(title, "Not run: $why right after an automation ran, and automations don't start each other")
            return
        }
        // Second line of defence, for loops the 30-second window misses (a device that reports late, two automations that undo each other): a hard cap.
        if (tooBusy(a.id, ctx.clock())) {
            activity.record(title, "Not run: it has already run $MAX_RUNS_PER_WINDOW times in the last ${RUN_WINDOW_MS / 60_000} minutes, so it is being held back. Check that it isn't undoing itself")
            return
        }
        activity.record(title, "Running scene ${scene.name} because $why")
        launchScene(scene.id)
    }

    suspend fun save(name: String, sceneId: String, hour: Int, minute: Int, days: Set<Int>, sun: String?, offsetMinutes: Int, condition: AutomationCondition? = null, id: String? = null): PatchbayResult<Unit> {
        val clean = Names.clean(name) ?: return invalid(Names.RULE)
        if (sun != null) {
            if (sun != "sunrise" && sun != "sunset") return PatchbayResult.Err(PatchbayError.InvalidArgument("Choose sunrise or sunset"))
            if (offsetMinutes !in -180..180) return PatchbayResult.Err(PatchbayError.InvalidArgument("The offset can be up to 3 hours before or after"))
            if (location.value == null) return PatchbayResult.Err(PatchbayError.InvalidArgument("Set your home location in Settings first"))
        } else if (hour !in 0..23 || minute !in 0..59) {
            return PatchbayResult.Err(PatchbayError.InvalidArgument("The time must be between 00:00 and 23:59"))
        }
        if (days.isEmpty() || days.any { it !in 1..7 }) return PatchbayResult.Err(PatchbayError.InvalidArgument("Pick at least one day"))
        if (scenes.find(sceneId) == null) return PatchbayResult.Err(PatchbayError.InvalidArgument("Pick a scene to run"))
        conditionProblem(condition)?.let { return PatchbayResult.Err(it) }
        return put(
            StoredAutomation(
                id ?: UUID.randomUUID().toString().take(8), clean, sceneId, if (sun == null) hour else 0, if (sun == null) minute else 0,
                days.sorted(), true, sun, if (sun == null) 0 else offsetMinutes,
                condition = condition?.takeUnless { it.isEmpty }?.let(Conditions::toStored),
            ),
            editing = id != null,
        )
    }

    suspend fun setEnabled(id: String, enabled: Boolean) {
        synchronized(this) {
            stored = stored.map { if (it.id == id) it.copy(enabled = enabled) else it }
            persist()
        }
    }

    suspend fun delete(id: String) {
        synchronized(this) {
            stored = stored.filterNot { it.id == id }
            persist()
        }
    }

    /**
     * Runs every enabled automation whose time came up since it was last looked at, once. Called every 15 seconds, but a sleeping laptop or a phone in Doze
     * can leave a gap of many minutes: a time that fell inside the gap still runs, late, as long as it is at most [GRACE_MS] old (Activity says how late). A time
     * that passed before the automation was created, enabled or Patchbay started is never run, and nothing runs twice, because each moment falls in exactly one gap.
     * A local time that does not exist (the clocks went forward) runs at the first moment after it.
     */
    fun tick(nowMillis: Long) {
        val today = Instant.ofEpochMilli(nowMillis).atZone(ctx.zone).toLocalDate()
        val seen = HashSet<String>()
        for (a in stored) {
            if (!a.enabled) continue
            seen += a.id
            // First look at an automation: only the last minute counts, which is what "at exactly this minute" meant before catch-up existed.
            val from = checkedUntil[a.id] ?: (nowMillis - 60_000L)
            checkedUntil[a.id] = nowMillis
            // The grace window is far shorter than a day, so today and yesterday are the only dates that can hold a due moment.
            for (day in listOf(today.minusDays(1), today)) {
                if (day.dayOfWeek.value !in a.days) continue
                val due = scheduledAt(a, day) ?: continue
                if (due <= from || due > nowMillis || nowMillis - due >= GRACE_MS) continue
                val scene = scenes.find(a.sceneId)
                if (scene == null) {
                    activity.record("Automation: ${a.name}", "Skipped: its scene was deleted")
                    continue
                }
                val late = (nowMillis - due) / 60_000L
                val lateNote = if (late >= 2) " ($late minutes late: Patchbay was asleep or busy at the time)" else ""
                (check(a, nowMillis) as? Conditions.Verdict.Fails)?.let { activity.record("Automation: ${a.name}", "Not run: it ${it.why}$lateNote"); continue }
                if (!connected()) { activity.record("Automation: ${a.name}", "Not run: Patchbay wasn't on your home network$lateNote"); continue }
                activity.record("Automation: ${a.name}", "Running scene ${scene.name}$lateNote")
                launchScene(scene.id)
            }
        }
        checkedUntil.keys.retainAll(seen) // a disabled or deleted automation starts afresh when it comes back
    }

    /** When [a] is due on [day] (epoch millis), or null for a sunrise or sunset that cannot be worked out (no location, no sunrise at this latitude). */
    private fun scheduledAt(a: StoredAutomation, day: LocalDate): Long? {
        val sunName = a.sun ?: return day.atTime(a.hour, a.minute).atZone(ctx.zone).toInstant().toEpochMilli()
        val loc = location.value ?: return null
        val (rise, set) = SunTimes.compute(loc.latitude, loc.longitude, day.dayOfYear) ?: return null
        val minutes = if (sunName == "sunrise") rise else set
        val instant = day.atStartOfDay(ZoneOffset.UTC).toInstant().plusSeconds((minutes * 60).toLong() + a.offset * 60L)
        // Sun times are minutes after 00:00 UTC; a result that lands on another local date belongs to that date's own entry.
        // Whole minutes, as the time-of-day automations are: a sunset at 16:44:37 is due at 16:44.
        val due = instant.truncatedTo(ChronoUnit.MINUTES)
        return if (due.atZone(ctx.zone).toLocalDate() == day) due.toEpochMilli() else null
    }
}
