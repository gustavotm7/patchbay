package dev.patchbay.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import dev.patchbay.core.home.Automation
import dev.patchbay.core.home.AutomationCondition
import dev.patchbay.core.home.DayPoint
import dev.patchbay.core.home.DeviceEvent
import dev.patchbay.core.home.DeviceTrigger
import dev.patchbay.core.home.LiveDevice
import dev.patchbay.core.home.LiveHome
import dev.patchbay.core.home.Names
import dev.patchbay.core.home.TimeWindow
import dev.patchbay.core.home.TriggerDetail
import dev.patchbay.core.result.errorOrNull
import dev.patchbay.core.result.forPeople
import dev.patchbay.ui.designsystem.ButtonKind
import dev.patchbay.ui.designsystem.ChoiceGrid
import dev.patchbay.ui.designsystem.Legend
import dev.patchbay.ui.designsystem.PButton
import dev.patchbay.ui.designsystem.PField
import dev.patchbay.ui.designsystem.PText
import dev.patchbay.ui.designsystem.Panel
import dev.patchbay.ui.designsystem.Patchbay
import dev.patchbay.ui.designsystem.Segmented
import dev.patchbay.ui.designsystem.Shapes
import dev.patchbay.ui.designsystem.Space
import dev.patchbay.ui.designsystem.TimeField
import dev.patchbay.ui.designsystem.VSpace
import kotlinx.coroutines.launch

private enum class Start(val label: String) { TIME("At a time"), SUNRISE("At sunrise"), SUNSET("At sunset"), DEVICE("When a device does something") }

private enum class Window(val label: String) { ANY("Any time"), DARK("After dark"), DAY("In daytime"), BETWEEN("Between two times") }

private enum class Presence(val label: String, val away: Boolean?) { EITHER("Home or away", null), HOME("Only at home", false), AWAY("Only away", true) }

/** "At sunset", "30 min after sunset", "15 min before sunrise". */
internal fun sunText(sun: String, offset: Int): String = when {
    offset == 0 -> "At $sun"
    offset > 0 -> "$offset min after $sun"
    else -> "${-offset} min before $sun"
}

/**
 * An automation in three short steps: when, what, and anything that limits it. Each step asks one kind of question, and the summary at the top
 * always says what it will do so far.
 */
@Composable
internal fun AutomationEditor(live: LiveHome, existing: Automation?, onClose: () -> Unit) {
    val c = Patchbay.colors
    val scenes by live.scenes.collectAsState()
    val devices by live.devices.collectAsState()
    val location by live.location.collectAsState()
    val scope = rememberCoroutineScope()
    val watchable = devices.filter { DeviceEvent.availableFor(it.device.capabilities).isNotEmpty() }

    var step by remember { mutableStateOf(1) }
    var start by remember { mutableStateOf(when { existing?.trigger != null -> Start.DEVICE; existing?.sun == "sunrise" -> Start.SUNRISE; existing?.sun == "sunset" -> Start.SUNSET; else -> Start.TIME }) }
    var time by remember { mutableStateOf(existing?.takeIf { it.sun == null && it.trigger == null }?.let { DayPoint.Clock(it.hour, it.minute).text() } ?: "07:30") }
    var offset by remember { mutableStateOf(existing?.offsetMinutes ?: 0) }
    var days by remember { mutableStateOf(existing?.days ?: (1..7).toSet()) }
    var device by remember { mutableStateOf(existing?.trigger?.device) }
    var event by remember { mutableStateOf(existing?.trigger?.event) }
    var sensor by remember { mutableStateOf(existing?.trigger?.detail?.sensor) }
    var degrees by remember { mutableStateOf(existing?.trigger?.detail?.celsius ?: 25.0) }
    var scene by remember { mutableStateOf(existing?.sceneId?.takeIf { id -> scenes.any { it.id == id } } ?: scenes.singleOrNull()?.id) }
    val had = existing?.condition?.window
    var window by remember { mutableStateOf(when (had) { null -> Window.ANY; TimeWindow.AFTER_DARK -> Window.DARK; TimeWindow.DAYTIME -> Window.DAY; else -> Window.BETWEEN }) }
    var from by remember { mutableStateOf<DayPoint?>(had?.from ?: DayPoint.Clock(18, 0)) }
    var until by remember { mutableStateOf<DayPoint?>(had?.until ?: DayPoint.Clock(23, 0)) }
    var presence by remember { mutableStateOf(Presence.entries.first { it.away == existing?.condition?.whileAway }) }
    var typedName by remember { mutableStateOf(existing?.name) }
    var error by remember { mutableStateOf<String?>(null) }

    val sun = when (start) { Start.SUNRISE -> "sunrise"; Start.SUNSET -> "sunset"; else -> null }
    val clock = DayPoint.parse(time) as? DayPoint.Clock
    val deviceName = devices.firstOrNull { it.device.id == device }?.device?.name
    val detail = TriggerDetail(sensor.takeIf { event?.isPresence == true || event?.isTemperature == true }, degrees.takeIf { event?.isTemperature == true })
    val whenSaid = when (start) {
        Start.TIME -> clock?.let { "At ${it.text()}" }
        Start.DEVICE -> event?.let { e -> deviceName?.let { "When ${DeviceTrigger.sentence(it, e, detail)}" } }
        else -> sun?.let { sunText(it, offset) }
    }
    val sceneName = scenes.firstOrNull { it.id == scene }?.name
    // A name is made up from the answers, so nobody has to think of one. A colon isn't allowed in names.
    val made = listOfNotNull(sceneName, whenSaid?.replaceFirstChar { it.lowercase() }?.replace(':', '.')?.replace("\u00A0°C", " degrees")).joinToString(" ")
    val name = typedName ?: made.takeIf { Names.clean(it) != null } ?: sceneName.orEmpty()
    val needsLocation = sun != null || window == Window.DARK || window == Window.DAY || (window == Window.BETWEEN && (from is DayPoint.Sun || until is DayPoint.Sun))

    val back = { if (step > 1) { step--; error = null } else onClose() }
    LocalBackHandler.current(true, back)

    fun save() {
        val w = when (window) {
            Window.ANY -> null
            Window.DARK -> TimeWindow.AFTER_DARK
            Window.DAY -> TimeWindow.DAYTIME
            Window.BETWEEN -> { val a = from; val b = until; if (a == null || b == null) { error = "Finish both times, for example 18:00 and 23:00"; return } else TimeWindow(a, b) }
        }
        val condition = AutomationCondition(w, presence.away).takeUnless { it.isEmpty }
        val sid = scene ?: return
        scope.launch {
            val r = if (start == Start.DEVICE) live.saveDeviceAutomation(name, sid, device ?: return@launch, event ?: return@launch, condition, existing?.id, detail)
            else live.saveAutomation(name, sid, clock?.hour ?: 0, clock?.minute ?: 0, days, sun, if (sun == null) 0 else offset, condition, existing?.id)
            error = r.errorOrNull()?.forPeople()
            if (error == null) onClose()
        }
    }

    PText(if (existing == null) "New automation" else "Edit automation", Patchbay.type.largeTitle)
    PText(listOfNotNull(whenSaid, sceneName?.let { "run $it" }).joinToString(", ").ifEmpty { "Step by step" }, Patchbay.type.body, c.textSecondary)
    VSpace(Space.l)
    Panel(Modifier.fillMaxWidth()) {
        Legend("Step $step of 3")
        VSpace(Space.xs)
        when (step) {
            1 -> {
                PText("When?", Patchbay.type.title)
                VSpace(Space.m)
                ChoiceGrid(Start.entries, start, { it.label }, { start = it })
                VSpace(Space.l)
                when (start) {
                    Start.TIME -> TimeField("Time (24 hour)", time, { time = it })
                    Start.DEVICE -> {
                        if (watchable.isEmpty()) PText("No device Patchbay can watch yet. Lights, plugs, TVs, printers and thermostats can.", Patchbay.type.caption, c.attention)
                        ChoiceGrid(watchable, watchable.firstOrNull { it.device.id == device }, { it.device.name }, { device = it.device.id; event = DeviceEvent.availableFor(it.device.capabilities).first(); sensor = DeviceEvent.presenceSensors(it.device.capabilities).firstOrNull() })
                        watchable.firstOrNull { it.device.id == device }?.let { d ->
                            VSpace(Space.m)
                            ChoiceGrid(DeviceEvent.availableFor(d.device.capabilities), event, { it.label.replaceFirstChar { ch -> ch.uppercase() } + if (it.isTemperature) "…" else "" }, { e ->
                                event = e
                                val sensors = if (e.isTemperature) DeviceEvent.thermometers(d.device.capabilities) else DeviceEvent.presenceSensors(d.device.capabilities)
                                if (sensor !in sensors) sensor = sensors.firstOrNull()
                            })
                            event?.let { e -> SensorChoice(d, e, sensor, { sensor = it }, degrees) { degrees = it } }
                        }
                        VSpace(Space.s)
                        PText(
                            if (event?.isPresence == true) "Room sensors can take a while to notice that a room is empty."
                            else if (event?.isTemperature == true) "It runs once each time the limit is passed."
                            else "Automations never set each other off: nothing starts within 30 seconds of another one.",
                            Patchbay.type.caption, c.textTertiary,
                        )
                    }
                    else -> OffsetStepper(sun!!, offset) { offset = it }
                }
                if (start != Start.DEVICE) {
                    VSpace(Space.l)
                    PText("Days", Patchbay.type.bodyStrong)
                    VSpace(Space.xs)
                    DayPicker(days) { days = it }
                }
            }
            2 -> {
                PText("Which scene?", Patchbay.type.title)
                VSpace(Space.m)
                ChoiceGrid(scenes, scenes.firstOrNull { it.id == scene }, { it.name }, { scene = it.id })
            }
            else -> {
                PText("Only if…", Patchbay.type.title)
                PText("Leave these as they are for no limits.", Patchbay.type.caption, c.textSecondary)
                VSpace(Space.m)
                ChoiceGrid(Window.entries, window, { it.label }, { window = it })
                if (window == Window.BETWEEN) {
                    VSpace(Space.m)
                    DayPointPicker("From", from) { from = it }
                    VSpace(Space.m)
                    DayPointPicker("Until", until) { until = it }
                }
                VSpace(Space.m)
                ChoiceGrid(Presence.entries, presence, { it.label }, { presence = it }, columns = 1)
                VSpace(Space.l)
                PField("Name", name, { typedName = Names.typing(it) })
            }
        }
        if (needsLocation && location == null && (step == 1 && sun != null || step == 3)) {
            VSpace(Space.l)
            PText("Sunrise and sunset depend on where you are. Pick your town from this list; nothing is looked up online.", Patchbay.type.caption, c.attention)
            VSpace(Space.s)
            LocationPicker(live)
        }
        error?.let { VSpace(Space.s); PText(it, Patchbay.type.caption, c.alarm) }
        VSpace(Space.l)
        Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            PButton(if (step == 1) "Cancel" else "Back", back, Modifier.weight(1f))
            val ready = when (step) {
                1 -> whenSaid != null && days.isNotEmpty() && (sun == null || location != null)
                2 -> sceneName != null
                else -> Names.clean(name) != null && (!needsLocation || location != null)
            }
            PButton(if (step < 3) "Next" else "Save", { if (step < 3) step++ else save() }, Modifier.weight(1f), ButtonKind.PRIMARY, enabled = ready)
        }
    }
    if (existing != null) {
        VSpace(Space.m)
        ConfirmingDelete(existing.name) { scope.launch { live.deleteAutomation(existing.id); onClose() } }
    }
}

/** Which room or thermometer, and for a temperature the limit, half a degree at a time. */
@Composable
private fun SensorChoice(d: LiveDevice, event: DeviceEvent, sensor: String?, onSensor: (String?) -> Unit, degrees: Double, onDegrees: (Double) -> Unit) {
    if (!event.isPresence && !event.isTemperature) return
    val sensors: List<String?> = if (event.isTemperature) DeviceEvent.thermometers(d.device.capabilities) else DeviceEvent.presenceSensors(d.device.capabilities)
    if (sensors.size > 1) {
        VSpace(Space.m)
        PText(if (event.isTemperature) "Which thermometer?" else "Which room?", Patchbay.type.bodyStrong)
        VSpace(Space.xs)
        ChoiceGrid(sensors.indices.toList(), sensors.indexOf(sensor), { sensors[it] ?: d.device.name }, { onSensor(sensors[it]) })
    }
    if (event.isTemperature) {
        VSpace(Space.m)
        PText(DeviceTrigger.degrees(degrees), Patchbay.type.title, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        VSpace(Space.xs)
        Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            PButton("Colder", { onDegrees((degrees - 0.5).coerceAtLeast(TriggerDetail.COLDEST)) }, Modifier.weight(1f), repeats = true, enabled = degrees > TriggerDetail.COLDEST)
            PButton("Warmer", { onDegrees((degrees + 0.5).coerceAtMost(TriggerDetail.WARMEST)) }, Modifier.weight(1f), repeats = true, enabled = degrees < TriggerDetail.WARMEST)
        }
    }
}

private val DAY_NAMES = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")

@Composable
private fun DayPicker(days: Set<Int>, onChange: (Set<Int>) -> Unit) {
    val c = Patchbay.colors
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
        DAY_NAMES.forEachIndexed { i, day ->
            val d = i + 1
            val on = d in days
            Box(
                Modifier.weight(1f).defaultMinSize(minHeight = Space.touchTarget).clip(Shapes.control).background(if (on) c.inverse else c.raised, Shapes.control)
                    .clickable(role = Role.Checkbox) { onChange(if (on) days - d else days + d) }
                    .semantics { contentDescription = day; stateDescription = if (on) "selected" else "not selected" },
                contentAlignment = Alignment.Center,
            ) { PText(day.take(1), Patchbay.type.bodyStrong, if (on) c.onInverse else c.text, Modifier.clearAndSetSemantics { }) }
        }
    }
    VSpace(Space.xs)
    PText(if (days.isEmpty()) "Pick at least one day" else daysText(days), Patchbay.type.caption, if (days.isEmpty()) c.attention else c.textSecondary)
}

/** Shifts a sunrise or sunset by a quarter of an hour at a time, up to three hours either way. */
@Composable
private fun OffsetStepper(sun: String, offset: Int, onChange: (Int) -> Unit) {
    PText(sunText(sun, offset), Patchbay.type.bodyStrong, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
    VSpace(Space.xs)
    Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
        PButton("15 min earlier", { onChange((offset - 15).coerceAtLeast(-180)) }, Modifier.weight(1f), repeats = true, enabled = offset > -180)
        PButton("15 min later", { onChange((offset + 15).coerceAtMost(180)) }, Modifier.weight(1f), repeats = true, enabled = offset < 180)
    }
}

/** One end of a window: a clock time, sunrise or sunset. Null while a time is half typed. */
@Composable
private fun DayPointPicker(label: String, point: DayPoint?, onChange: (DayPoint?) -> Unit) {
    val kinds = listOf("Time", "Sunrise", "Sunset")
    var text by remember { mutableStateOf((point as? DayPoint.Clock)?.text() ?: "18:00") }
    val kind = when (point) { is DayPoint.Sun -> if (point.sunset) "Sunset" else "Sunrise"; else -> "Time" }
    PText(label, Patchbay.type.bodyStrong)
    VSpace(Space.xs)
    Segmented(kinds, kind, { it }, { k -> onChange(if (k == "Time") DayPoint.parse(text) else DayPoint.Sun(k == "Sunset")) }, Modifier.fillMaxWidth())
    VSpace(Space.s)
    if (point is DayPoint.Sun) OffsetStepper(kind.lowercase(), point.offsetMinutes) { onChange(point.copy(offsetMinutes = it)) }
    else TimeField("$label (24 hour)", text, { text = it; onChange(DayPoint.parse(it)) })
}
