package dev.patchbay.ui.screens

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.patchbay.core.home.LiveHome
import dev.patchbay.core.model.CapabilityState
import dev.patchbay.core.model.Command
import dev.patchbay.core.model.DeviceId
import dev.patchbay.core.model.Home
import dev.patchbay.ui.designsystem.HSpace
import dev.patchbay.ui.designsystem.PButton
import dev.patchbay.ui.designsystem.PText
import dev.patchbay.ui.designsystem.Patchbay
import dev.patchbay.ui.designsystem.Shapes
import dev.patchbay.ui.designsystem.Space
import dev.patchbay.ui.designsystem.VFill
import dev.patchbay.ui.designsystem.VSpace

/** Desktop sections. */
enum class Section(val label: String) { HOME("Home"), AUTOMATIONS("Automations"), ACTIVITY("Activity"), NETWORK("Network"), SETTINGS("Settings"), DEMO("Demo home") }

/**
 * Desktop: navigation rail, then the section, with the open device beside the list. Keyboard-first: every target is focusable and shows the
 * focus ring, and Ctrl+K finds anything.
 */
@Composable
fun DesktopApp(live: LiveHome, settings: AppSettings, demo: () -> LiveHome, start: Section = Section.HOME) {
    var section by remember { mutableStateOf(start) }
    var open by remember { mutableStateOf<DeviceId?>(null) }
    var barOpen by remember { mutableStateOf(false) }
    val rootFocus = remember { FocusRequester() }
    LaunchedEffect(barOpen) { if (!barOpen) rootFocus.requestFocus() }
    NoticeHost(
        Modifier.fillMaxSize().background(Patchbay.colors.background).focusRequester(rootFocus).focusable()
            .onPreviewKeyEvent { e -> if (e.type == KeyEventType.KeyDown && e.isCtrlPressed && e.key == Key.K) { barOpen = !barOpen; true } else false },
    ) {
        val notices = LocalNotices.current
        Row(Modifier.fillMaxSize()) {
            NavRail(section, { section = it }) { barOpen = true }
            Box(Modifier.weight(1f).fillMaxHeight()) {
                when (section) {
                    Section.HOME -> LiveScreenDesktop(live, selected = open, onSelect = { open = it }, onOpenDemo = { section = Section.DEMO })
                    Section.AUTOMATIONS -> ScrollPage { AutomationsScreen(live, Modifier.width(720.dp)) }
                    Section.ACTIVITY -> ScrollPage { ActivityScreen(live, Modifier.width(720.dp)) }
                    Section.NETWORK -> ScrollPage { NetworkScreen(live, Modifier.width(640.dp)) }
                    Section.SETTINGS -> SettingsScreen(settings, live, Modifier.width(640.dp), setOf(SettingsPage.ACTIVITY, SettingsPage.NETWORK, SettingsPage.DEMO))
                    Section.DEMO -> DemoFrame(onLeave = null) {
                        val pretend = remember { demo() }
                        var shown by remember { mutableStateOf<DeviceId?>(null) }
                        LiveScreenDesktop(pretend, selected = shown, onSelect = { shown = it })
                    }
                }
            }
        }
        if (barOpen) CommandBar(paletteItems(live, notices, onOpenDevice = { open = it; section = Section.HOME }, onSection = { section = it })) { barOpen = false }
    }
}

/** Everything the command bar offers: screens, scenes, "all off", and every device (open it; lights and plugs can also be switched). */
private fun paletteItems(live: LiveHome, notices: Notices, onOpenDevice: (DeviceId) -> Unit, onSection: (Section) -> Unit): List<PaletteItem> = buildList {
    live.scenes.value.forEach { sc -> add(PaletteItem("Run scene: ${sc.name}", "scene") { notices.runScene(live, sc) }) }
    add(PaletteItem("Switch everything off", "lights and plugs") { notices.allOff(live) })
    live.devices.value.forEach { d ->
        add(PaletteItem(d.device.name, "open") { onOpenDevice(d.device.id) })
        if (tileToggles(d)) {
            val on = d.snapshot?.state<CapabilityState.PowerState>()?.on == true
            add(PaletteItem((if (on) "Turn off " else "Turn on ") + d.device.name, if (on) "off" else "on") { notices.send(live, d, Command.SetPower(!on)) })
        }
    }
    Section.entries.forEach { sec -> add(PaletteItem("Go to ${sec.label}", "screen") { onSection(sec) }) }
}

@Composable
private fun NavRail(section: Section, onSection: (Section) -> Unit, onCommandBar: () -> Unit) {
    val c = Patchbay.colors
    Column(Modifier.width(220.dp).fillMaxHeight().background(c.surface).padding(vertical = Space.l, horizontal = Space.m)) {
        Column(Modifier.padding(horizontal = Space.m)) {
            PText("Patchbay", Patchbay.type.title)
            PText("Your home, on your network", Patchbay.type.caption, c.textSecondary)
        }
        VSpace(Space.xl)
        Section.entries.forEach { s ->
            val sel = s == section
            Row(
                Modifier.fillMaxWidth().defaultMinSize(minHeight = 40.dp)
                    .clip(Shapes.control)
                    .background(if (sel) c.raised else c.surface, Shapes.control)
                    .semantics { selected = sel }
                    .clickable(role = Role.Tab) { onSection(s) }.padding(horizontal = Space.m),
                verticalAlignment = Alignment.CenterVertically,
            ) { PText(s.label, Patchbay.type.bodyStrong, if (sel) c.text else c.textSecondary) }
            VSpace(Space.xxs)
        }
        VFill()
        Row(
            Modifier.clip(Shapes.control).clickable(role = Role.Button, onClickLabel = "Open the command bar", onClick = onCommandBar).padding(Space.m),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PText("Ctrl K", Patchbay.type.mono, c.text)
            HSpace(Space.s)
            PText("Find anything", Patchbay.type.caption, c.textSecondary)
        }
    }
}

enum class PhoneTab(val label: String) { HOME("Home"), AUTOMATIONS("Automations"), SETTINGS("Settings") }

/** Phone and tablet entry point. [demo] makes a pretend home, shown with the same screens as the real one. */
@Composable
fun PhoneApp(live: LiveHome, settings: AppSettings, demo: () -> LiveHome) {
    var inDemo by rememberSaveable { mutableStateOf(false) }
    LocalBackHandler.current(inDemo) { inDemo = false }
    if (!inDemo) PhoneFrame(live, settings, onOpenDemo = { inDemo = true })
    else DemoFrame(onLeave = { inDemo = false }) {
        val pretend = remember { demo() }
        PhoneFrame(pretend, null, null)
    }
}

/** A strip that says this isn't real, over the same screens. The pretend home needs no network and has no camera pictures. */
@Composable
private fun DemoFrame(onLeave: (() -> Unit)?, content: @Composable () -> Unit) {
    val c = Patchbay.colors
    CompositionLocalProvider(LocalLanAccess provides LanAccess(), LocalCameraPlayer provides null) {
        Column(Modifier.fillMaxSize().background(c.background)) {
            Row(Modifier.fillMaxWidth().background(c.surface).padding(horizontal = Space.l), verticalAlignment = Alignment.CenterVertically) {
                PText("Demo home: pretend devices, try anything.", Patchbay.type.caption, c.textSecondary, Modifier.weight(1f).padding(vertical = Space.m))
                if (onLeave != null) PButton("Leave", onLeave)
            }
            Box(Modifier.weight(1f).fillMaxWidth()) { content() }
        }
    }
}

/**
 * Three tabs along the bottom. On a wide or low screen (a tablet, a phone on its side) they move to the left edge, and from [TWO_PANES] on the
 * open device sits beside the list.
 */
@Composable
private fun PhoneFrame(live: LiveHome, settings: AppSettings?, onOpenDemo: (() -> Unit)?) {
    var tab by rememberSaveable { mutableStateOf(PhoneTab.HOME) }
    val tabs = if (settings != null) PhoneTab.entries else PhoneTab.entries - PhoneTab.SETTINGS
    // Back goes to the first tab before it leaves the app.
    LocalBackHandler.current(tab != PhoneTab.HOME) { tab = PhoneTab.HOME }
    val places = rememberSaveableStateHolder()
    BoxWithConstraints(Modifier.fillMaxSize().background(Patchbay.colors.background)) {
        val side = maxWidth >= 600.dp || maxHeight < 480.dp
        val twoPanes = maxWidth >= TWO_PANES
        val page: @Composable (Modifier) -> Unit = { m ->
            NoticeHost(m) {
                Crossfade(tab, Modifier.fillMaxSize(), tween(Patchbay.motion.medium, easing = Patchbay.motion.easing), label = "tab") { shown ->
                    places.SaveableStateProvider(shown.name) {
                        when (shown) {
                            PhoneTab.HOME -> if (twoPanes) TwoPaneHome(live, onOpenDemo) else LiveScreenPhone(live, onOpenDemo = onOpenDemo)
                            PhoneTab.AUTOMATIONS -> ScrollPage { AutomationsScreen(live, Modifier.widthIn(max = 720.dp)) }
                            PhoneTab.SETTINGS -> if (settings != null) SettingsScreen(settings, live, Modifier.widthIn(max = 720.dp), onOpenDemo = onOpenDemo)
                        }
                    }
                }
            }
        }
        if (side) Row(Modifier.fillMaxSize()) {
            Column(Modifier.width(96.dp).fillMaxHeight().background(Patchbay.colors.surface).verticalScroll(rememberScrollState()).padding(Space.xs)) {
                tabs.forEach { TabButton(it, it == tab, Modifier.fillMaxWidth()) { tab = it } }
            }
            page(Modifier.weight(1f).fillMaxHeight())
        } else Column(Modifier.fillMaxSize()) {
            page(Modifier.weight(1f).fillMaxWidth())
            Row(Modifier.fillMaxWidth().background(Patchbay.colors.surface).padding(horizontal = Space.s, vertical = Space.xs)) {
                tabs.forEach { TabButton(it, it == tab, Modifier.weight(1f)) { tab = it } }
            }
        }
    }
}

private val TWO_PANES = 840.dp

@Composable
private fun TwoPaneHome(live: LiveHome, onOpenDemo: (() -> Unit)?) {
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    LocalBackHandler.current(open != null) { open = null }
    LiveScreenDesktop(live, selected = open?.let { DeviceId(it) }, onSelect = { open = it?.value }, onOpenDemo = onOpenDemo)
}

@Composable
private fun TabButton(tab: PhoneTab, selected: Boolean, modifier: Modifier, onSelect: () -> Unit) {
    val c = Patchbay.colors
    val color = if (selected) c.text else c.textSecondary
    Column(
        modifier.defaultMinSize(minHeight = 60.dp).clip(Shapes.control)
            .semantics { this.selected = selected }
            .clickable(role = Role.Tab, onClick = onSelect).padding(vertical = Space.xs),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        TabIcon(tab, selected, color, Modifier.size(24.dp))
        VSpace(Space.xxs)
        // Like Android's own tab bars: these labels stop growing before three of them no longer fit.
        val d = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides Density(d.density, d.fontScale.coerceAtMost(1.3f))) { PText(tab.label, Patchbay.type.caption, color, maxLines = 1) }
    }
}

/** Plain geometric tab icons (no icon font): tiles, a play ring, sliders. Filled when selected. */
@Composable
private fun TabIcon(tab: PhoneTab, selected: Boolean, color: Color, modifier: Modifier) {
    val cutout = Patchbay.colors.surface
    Canvas(modifier) {
        val sw = 1.75.dp.toPx()
        val st = Stroke(sw)
        val s = size.minDimension
        when (tab) {
            PhoneTab.HOME -> for (i in 0..1) for (j in 0..1) {
                val tl = Offset(s * (0.1f + 0.46f * i), s * (0.1f + 0.46f * j))
                val sz = Size(s * 0.34f, s * 0.34f)
                val r = CornerRadius(s * 0.09f)
                if (selected) drawRoundRect(color, tl, sz, r) else drawRoundRect(color, tl, sz, r, style = st)
            }
            PhoneTab.AUTOMATIONS -> {
                // A ring with a play triangle: "run this".
                drawCircle(color, s * 0.42f - sw / 2, style = st)
                val tri = Path().apply {
                    moveTo(s * 0.42f, s * 0.32f); lineTo(s * 0.70f, s * 0.5f); lineTo(s * 0.42f, s * 0.68f); close()
                }
                if (selected) drawPath(tri, color) else drawPath(tri, color, style = st)
            }
            PhoneTab.SETTINGS -> {
                // Three sliders: a line each, with a knob at a different position.
                for ((i, k) in listOf(0.3f, 0.65f, 0.45f).withIndex()) {
                    val y = s * (0.22f + 0.28f * i)
                    drawLine(color, Offset(s * 0.1f, y), Offset(s * 0.9f, y), sw)
                    drawCircle(cutout, s * 0.11f, Offset(s * k, y))
                    if (selected) drawCircle(color, s * 0.11f, Offset(s * k, y))
                    else drawCircle(color, s * 0.11f, Offset(s * k, y), style = st)
                }
            }
        }
    }
}
