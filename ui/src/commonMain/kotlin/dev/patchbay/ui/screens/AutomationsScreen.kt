package dev.patchbay.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import dev.patchbay.core.home.Automation
import dev.patchbay.core.home.LiveHome
import dev.patchbay.core.model.DeviceKind
import dev.patchbay.ui.designsystem.HSpace
import dev.patchbay.ui.designsystem.Legend
import dev.patchbay.ui.designsystem.PButton
import dev.patchbay.ui.designsystem.PSwitch
import dev.patchbay.ui.designsystem.PText
import dev.patchbay.ui.designsystem.PToggle
import dev.patchbay.ui.designsystem.Panel
import dev.patchbay.ui.designsystem.Patchbay
import dev.patchbay.ui.designsystem.Shapes
import dev.patchbay.ui.designsystem.Space
import dev.patchbay.ui.designsystem.VSpace
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// Scenes, schedules and away mode (the things you set up once).

/** Delete needs a second tap within three seconds, so it can't be hit by accident next to Run. */
@Composable
internal fun ConfirmingDelete(what: String, onConfirm: () -> Unit) {
    val c = Patchbay.colors
    var armed by remember { mutableStateOf(false) }
    LaunchedEffect(armed) { if (armed) { delay(3_000); armed = false } }
    Box(
        Modifier.height(Space.touchTarget).clip(Shapes.pill)
            .clickable(role = Role.Button, onClickLabel = if (armed) "Confirm delete $what" else "Delete $what") { if (armed) onConfirm() else armed = true }
            .padding(horizontal = Space.m),
        contentAlignment = Alignment.Center,
    ) { PText(if (armed) "Tap again to delete" else "Delete", Patchbay.type.caption, if (armed) c.alarm else c.textSecondary) }
}

/** Scenes, schedules and away mode: the things you set up once, kept off the home screen. Making or changing one takes over the page. */
@Composable
fun AutomationsScreen(live: LiveHome, modifier: Modifier = Modifier) {
    val scenes by live.scenes.collectAsState()
    val automations by live.automations.collectAsState()
    // "scene", "automation", or either with ":id" to change one.
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    val close = { editing = null }
    val id = editing?.substringAfter(':', "")?.ifEmpty { null }
    Column(modifier) {
        when (editing?.substringBefore(':')) {
            "scene" -> key(editing) { SceneEditor(live, scenes.firstOrNull { it.id == id }, close) }
            "automation" -> key(editing) { AutomationEditor(live, automations.firstOrNull { it.id == id }, close) }
            else -> {
                PText("Automations", Patchbay.type.largeTitle)
                PText("Scenes, schedules and away mode.", Patchbay.type.body, Patchbay.colors.textSecondary)
                VSpace(Space.l)
                ScenesPanel(live) { editing = "scene" + if (it == null) "" else ":$it" }
                AutomationsPanel(live) { editing = "automation" + if (it == null) "" else ":$it" }
                AwayPanel(live)
            }
        }
    }
}

/** A saved thing you can open to change, with one action beside it. */
@Composable
private fun EditableRow(title: String, detail: String, detailColor: Color, onOpen: () -> Unit, action: @Composable () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(
            Modifier.weight(1f).defaultMinSize(minHeight = Space.touchTarget).clip(Shapes.control)
                .clickable(role = Role.Button, onClickLabel = "Change $title", onClick = onOpen).padding(vertical = Space.xs),
            verticalArrangement = Arrangement.Center,
        ) {
            PText(title, Patchbay.type.bodyStrong)
            PText(detail, Patchbay.type.caption, detailColor)
        }
        HSpace(Space.m)
        action()
    }
}

/** Saved scenes with a Run button each; tap one to change it. */
@Composable
internal fun ScenesPanel(live: LiveHome, onEdit: (String?) -> Unit) {
    val c = Patchbay.colors
    val scenes by live.scenes.collectAsState()
    val devices by live.devices.collectAsState()
    val notices = LocalNotices.current
    Panel(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Legend("Scenes")
                if (scenes.isEmpty()) PText("One tap sets several lights, plugs and volumes the way they are now.", Patchbay.type.caption, c.textSecondary)
            }
            PButton("New scene", { onEdit(null) }, enabled = devices.any(::sceneable))
        }
        scenes.forEach { sc ->
            VSpace(Space.s)
            EditableRow(sc.name, if (sc.devices.size == 1) "1 device" else "${sc.devices.size} devices", c.textSecondary, { onEdit(sc.id) }) {
                PButton("Run", { notices.runScene(live, sc) })
            }
        }
    }
    VSpace(Space.l)
}

internal fun daysText(days: Set<Int>): String = when {
    days.size == 7 -> "Every day"
    days == setOf(1, 2, 3, 4, 5) -> "Weekdays"
    days == setOf(6, 7) -> "Weekends"
    else -> days.sorted().joinToString(" ") { listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")[it - 1] }
}

/** The "when" of an automation in words, for its row, with what restricts it ("only after dark") when something does. */
internal fun whenText(a: Automation): String {
    val only = a.condition?.describe()?.takeIf { it.isNotEmpty() }?.let { " · $it" } ?: ""
    val t = a.trigger
    if (t != null) return "When ${t.deviceName ?: "a removed device"} ${t.event.label}$only"
    return (a.sun?.let { sunText(it, a.offsetMinutes) }
        ?: "%02d:%02d".format(a.hour, a.minute)) + " · ${daysText(a.days)}$only"
}

/** What runs by itself, each with its switch; tap one to change it. */
@Composable
internal fun AutomationsPanel(live: LiveHome, onEdit: (String?) -> Unit) {
    val c = Patchbay.colors
    val automations by live.automations.collectAsState()
    val scenes by live.scenes.collectAsState()
    val scope = rememberCoroutineScope()
    Panel(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Legend("Automations")
                PText(
                    if (scenes.isEmpty()) "Make a scene first; an automation runs it for you." else "Run a scene at a time, at sunrise or sunset, or when a device does something. Works ${whileRunning()}.",
                    Patchbay.type.caption, c.textSecondary,
                )
            }
            HSpace(Space.m)
            PButton("New", { onEdit(null) }, enabled = scenes.isNotEmpty())
        }
        automations.forEach { a ->
            VSpace(Space.s)
            val broken = a.sceneName == null || (a.trigger != null && a.trigger?.deviceName == null)
            EditableRow(a.name, whenText(a) + " · ${a.sceneName ?: "scene deleted"}", if (broken) c.attention else c.textSecondary, { onEdit(a.id) }) {
                PSwitch(a.name, a.enabled, { on -> scope.launch { live.setAutomationEnabled(a.id, on) } })
            }
        }
    }
    VSpace(Space.l)
}

/** Away mode: everything off now, and optionally the lights imitate someone being home in the evening. */
@Composable
internal fun AwayPanel(live: LiveHome) {
    val c = Patchbay.colors
    val away by live.away.collectAsState()
    val devices by live.devices.collectAsState()
    val scope = rememberCoroutineScope()
    val lights = devices.filter { it.device.kind == DeviceKind.LIGHT }.map { it.device.id }
    if (lights.isEmpty() && !away.active) return
    var simulate by remember { mutableStateOf(true) }
    Panel(Modifier.fillMaxWidth()) {
        Legend("Away mode")
        VSpace(Space.xs)
        PToggle("Away", away.active, { on -> scope.launch { live.setAway(on, if (on && simulate) lights.toSet() else emptySet()) } })
        if (!away.active) {
            PToggle("Imitate someone home with my lights", simulate, { simulate = it })
        }
        VSpace(Space.xs)
        PText(
            if (away.active) "Away is on. Everything was switched off${if (away.simulate.isNotEmpty()) "; lights switch on and off between 18:00 and 23:00 as if someone were home" else ""}."
            else "Turning it on switches everything off now. With the imitation on, lights come and go in the evening until 23:00. Works ${whileRunning()}.",
            Patchbay.type.caption, c.textSecondary,
        )
    }
    VSpace(Space.l)
}
