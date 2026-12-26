package dev.patchbay.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import dev.patchbay.core.home.KeysUsed
import dev.patchbay.core.home.LiveDevice
import dev.patchbay.core.home.LiveHome
import dev.patchbay.core.home.Names
import dev.patchbay.core.home.RoomLights
import dev.patchbay.core.home.ScanState
import dev.patchbay.core.model.Capability
import dev.patchbay.core.model.CapabilityState
import dev.patchbay.core.model.Command
import dev.patchbay.core.model.DeviceId
import dev.patchbay.core.model.DeviceKind
import dev.patchbay.core.model.Percent
import dev.patchbay.core.model.PrintStage
import dev.patchbay.core.model.Reachability
import dev.patchbay.core.result.PatchbayResult
import dev.patchbay.core.result.errorOrNull
import dev.patchbay.core.result.forPeople
import dev.patchbay.ui.designsystem.ButtonKind
import dev.patchbay.ui.designsystem.ChoiceGrid
import dev.patchbay.ui.designsystem.Fmt
import dev.patchbay.ui.designsystem.HSpace
import dev.patchbay.ui.designsystem.Hairline
import dev.patchbay.ui.designsystem.Legend
import dev.patchbay.ui.designsystem.PButton
import dev.patchbay.ui.designsystem.PField
import dev.patchbay.ui.designsystem.PText
import dev.patchbay.ui.designsystem.Panel
import dev.patchbay.ui.designsystem.Patchbay
import dev.patchbay.ui.designsystem.Shapes
import dev.patchbay.ui.designsystem.Space
import dev.patchbay.ui.designsystem.Tone
import dev.patchbay.ui.designsystem.ToneMarker
import dev.patchbay.ui.designsystem.VSpace
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// The home screen: header and summary, needs-attention list, scene pills, device tiles by room, and the phone/desktop list-and-detail layouts.

/**
 * What a new user sees before anything is found: one primary action, and what to have ready if the first scan finds nothing. Finding devices is
 * also where Android asks for the local network permission, because this is where it makes sense.
 */
@Composable
internal fun FirstRunPanel(scan: ScanState, onFind: () -> Unit, onOpenDemo: (() -> Unit)? = null, onRestore: (() -> Unit)? = null) {
    val c = Patchbay.colors
    val scanning = scan == ScanState.SCANNING
    val scanned = scan == ScanState.DONE || scan == ScanState.FAILED
    Panel(Modifier.fillMaxWidth()) {
        PText(if (scanned) "No devices found yet" else "Let's find your devices", Patchbay.type.title)
        VSpace(Space.xs)
        PText(
            if (scanned) "This is common the first time. Check these, then search again."
            else "Patchbay looks for lights, plugs, TVs, thermostats and printers on this Wi-Fi. There's no account, and nothing leaves your home.",
            Patchbay.type.body, c.textSecondary,
        )
        if (scanned) {
            VSpace(Space.m)
            for ((what, tip) in listOf(
                "Wi-Fi" to "Use the same network as your devices, not a guest network.",
                "Govee lights" to "Turn on “LAN Control” for each light in the Govee app.",
                "TVs and printers" to "They must be switched on.",
                "ecobee" to "Remove it from Apple Home first and have its setup code ready.",
            )) {
                PText(what, Patchbay.type.bodyStrong)
                PText(tip, Patchbay.type.caption, c.textSecondary)
                VSpace(Space.s)
            }
        }
        VSpace(Space.m)
        PButton(if (scanning) "Searching…" else if (scanned) "Search again" else "Find my devices", onFind, Modifier.fillMaxWidth(), ButtonKind.PRIMARY, enabled = !scanning, busy = scanning)
        if (LocalLanAccess.current.status == LanStatus.NEEDS_PERMISSION) {
            VSpace(Space.s)
            PText("Android will ask to let Patchbay find devices on your network. It can't work without that, and uses it for nothing else.", Patchbay.type.caption, c.textSecondary)
        }
        if (onOpenDemo != null) {
            VSpace(Space.s)
            PButton("Look around a demo home", onOpenDemo, Modifier.fillMaxWidth())
        }
        if (onRestore != null) {
            VSpace(Space.s)
            PButton("Restore a backup", onRestore, Modifier.fillMaxWidth())
        }
    }
}

/** Says why nothing can be reached, when the reason is this phone and not the devices. Not shown when all is well. */
@Composable
internal fun LanNotice(hasDevices: Boolean) {
    val lan = LocalLanAccess.current
    val c = Patchbay.colors
    val (title, detail) = when (lan.status) {
        LanStatus.READY -> return
        LanStatus.NO_NETWORK -> "You're not on Wi-Fi" to "Patchbay works on your home network only. Connect to your home Wi-Fi to see and control your devices."
        LanStatus.NEEDS_PERMISSION -> if (!hasDevices) return else "Patchbay can't see your home network" to "Android's “Nearby devices” permission is off, so no device can be reached."
    }
    Panel(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ToneMarker(Tone.ATTENTION, Modifier.size(10.dp))
            HSpace(Space.m)
            PText(title, Patchbay.type.bodyStrong)
        }
        VSpace(Space.xs)
        PText(detail, Patchbay.type.body, c.textSecondary)
        if (lan.status == LanStatus.NEEDS_PERMISSION) {
            VSpace(Space.m)
            PButton("Allow", { lan.request {} }, kind = ButtonKind.PRIMARY)
        }
    }
    VSpace(Space.l)
}

/** One glanceable line under the title: how many devices, what is on, the temperature, a print in progress. */
internal fun homeSummary(devices: List<LiveDevice>): String {
    val parts = mutableListOf(if (devices.size == 1) "1 device" else "${devices.size} devices")
    val online = devices.filter { it.snapshot?.reachability == Reachability.ONLINE }
    val on = online.count { (it.device.kind == DeviceKind.LIGHT || it.device.kind == DeviceKind.PLUG) && it.snapshot?.state<CapabilityState.PowerState>()?.on == true }
    if (on > 0) parts += "$on on"
    online.firstNotNullOfOrNull { it.snapshot?.state<CapabilityState.ThermostatState>() }?.let { parts += "${Fmt.celsius(it.current.value)}\u00A0°C" }
    online.firstNotNullOfOrNull { it.snapshot?.state<CapabilityState.PrintJobState>()?.takeIf { j -> j.stage == PrintStage.PRINTING } }
        ?.let { parts += "print ${Fmt.percent(it.progress.value)}\u00A0%" }
    return parts.joinToString(" · ")
}

/** The home: a large title, a Scan button, and one tile per device found on this network. The sheets of [setup] are shown by the screen around this list. */
@Composable
fun LiveDeviceList(
    live: LiveHome,
    selected: DeviceId?,
    onSelect: (DeviceId) -> Unit,
    modifier: Modifier = Modifier,
    setup: Setup = rememberSetup(live),
    onOpenDemo: (() -> Unit)? = null,
) {
    val c = Patchbay.colors
    val all by live.devices.collectAsState()
    val leaving by live.leaving.collectAsState()
    val devices = all.filterNot { it.device.id in leaving }
    val scan by live.scanState.collectAsState()
    val problem by live.problem.collectAsState()
    val rooms by live.rooms.collectAsState()
    val notices = LocalNotices.current
    val lan = LocalLanAccess.current
    val find: () -> Unit = { lan.request { setup.find() } }

    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                PText("Home", Patchbay.type.largeTitle)
                PText(
                    when {
                        scan == ScanState.SCANNING -> "Searching your network…"
                        scan == ScanState.FAILED -> "The search didn't finish"
                        devices.isEmpty() -> "Lights, plugs, TVs and more, without the cloud"
                        else -> homeSummary(devices)
                    },
                    Patchbay.type.body, c.textSecondary,
                )
            }
            // The first-run panel has its own, bigger button.
            if (devices.isNotEmpty()) PButton(if (scan == ScanState.SCANNING) "Scanning…" else "Scan", find, enabled = scan != ScanState.SCANNING, busy = scan == ScanState.SCANNING)
        }
        problem?.let {
            VSpace(Space.m)
            Row(Modifier.fillMaxWidth().background(c.attention.copy(alpha = 0.16f), Shapes.control).padding(start = Space.m), verticalAlignment = Alignment.CenterVertically) {
                ToneMarker(Tone.ATTENTION, Modifier.size(8.dp))
                HSpace(Space.s)
                PText(it, Patchbay.type.caption, c.attention, Modifier.weight(1f).padding(vertical = Space.m))
                Box(
                    Modifier.height(Space.touchTarget).clip(Shapes.control)
                        .clickable(role = Role.Button, onClickLabel = "Dismiss") { live.dismissProblem() }.padding(horizontal = Space.l),
                    contentAlignment = Alignment.Center,
                ) { PText("Dismiss", Patchbay.type.bodyStrong, c.attention) }
            }
        }
        VSpace(Space.l)
        LanNotice(hasDevices = devices.isNotEmpty())
        if (devices.isEmpty()) {
            FirstRunPanel(scan, find, onOpenDemo, onRestore = { setup.restoring = true }.takeIf { LocalBackupFiles.current != null })
        } else {
            FreshDevices(live, devices, setup)
            KeysPanel(live, devices, setup)
            // Away from home every device is silent, and that is not a problem with the devices.
            NeedsAttention(if (LocalLanAccess.current.status == LanStatus.READY) devices else devices.filter { it.trustChanged }, onSelect)
            SceneStrip(live)
            val favs by live.favourites.collectAsState()
            val sections = buildList {
                add("Favourites" to devices.filter { it.device.id in favs })
                rooms.forEach { room -> add(room to devices.filter { it.device.roomId?.value == room }) }
                val unplaced = devices.filter { it.device.roomId == null }
                add((if (rooms.isNotEmpty() || favs.isNotEmpty()) "Other devices" else if (unplaced.size >= MANY) "Devices" else null) to unplaced)
            }.filter { it.second.isNotEmpty() }
            for ((title, inSection) in sections) {
                if (title != null) SectionHeader(
                    title, inSection.count(::isLit).takeIf { title in rooms } ?: 0,
                    onOpen = if (title in rooms && RoomLights(devices, title).all.isNotEmpty()) ({ setup.room = title }) else null,
                    onPlace = if (title !in rooms && inSection.count { !it.needsPairing } >= MANY && inSection.all { it.device.roomId == null }) ({ setup.placingMany = true }) else null,
                ) { notices.allOff(live, title) }
                TileGrid(inSection) { d, m -> LiveTile(live, d, d.device.id == selected, onSelect, setup, m) }
                VSpace(Space.l)
            }
        }
        // Nothing is missing until something has been looked for.
        if (devices.isNotEmpty() || scan == ScanState.DONE || scan == ScanState.FAILED) MissingDevicePanel(live)
    }
}

/** A light or plug that is on right now. */
private fun isLit(d: LiveDevice): Boolean =
    (d.device.kind == DeviceKind.LIGHT || d.device.kind == DeviceKind.PLUG) && d.snapshot?.reachability == Reachability.ONLINE && d.snapshot?.state<CapabilityState.PowerState>()?.on == true

/** From this many devices on, they are named and placed together instead of one by one. */
private const val MANY = 3

/** A room's name (a tap opens all its lights as one), with a way to switch it off while something in it is on, or to choose rooms for what has none. */
@Composable
private fun SectionHeader(title: String, lit: Int, onOpen: (() -> Unit)?, onPlace: (() -> Unit)?, onOff: () -> Unit) {
    val c = Patchbay.colors
    Row(Modifier.fillMaxWidth().defaultMinSize(minHeight = Space.touchTarget), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.weight(1f).then(if (onOpen == null) Modifier else Modifier.clip(Shapes.control).clickable(role = Role.Button, onClickLabel = "Control all lights in $title", onClick = onOpen))
                .defaultMinSize(minHeight = Space.touchTarget).semantics(mergeDescendants = true) { heading() },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PText(title, Patchbay.type.title)
            if (onOpen != null) { HSpace(Space.s); PText("›", Patchbay.type.title, c.textSecondary) }
        }
        if (onPlace != null) Box(
            Modifier.clip(Shapes.pill).clickable(role = Role.Button, onClick = onPlace).defaultMinSize(minHeight = Space.touchTarget).padding(horizontal = Space.m),
            contentAlignment = Alignment.Center,
        ) { PText("Choose rooms", Patchbay.type.bodyStrong, c.textSecondary) }
        if (lit > 0) Box(
            Modifier.clip(Shapes.pill).clickable(role = Role.Button, onClickLabel = "Switch off everything in $title", onClick = onOff)
                .defaultMinSize(minHeight = Space.touchTarget).padding(horizontal = Space.m),
            contentAlignment = Alignment.Center,
        ) { PText("$lit on · Turn off", Patchbay.type.bodyStrong, c.textSecondary) }
    }
}

/**
 * What the last search left to do, in the order that works: pair first (each device gets its name and room right after), then rooms for what was ready from the start.
 * Lights that wait for keys have [KeysPanel].
 */
@Composable
private fun FreshDevices(live: LiveHome, devices: List<LiveDevice>, setup: Setup) {
    val fresh = devices.filter { it.device.id in setup.fresh }
    val toPair = fresh.filter { it.needsPairing && it.device.adapter !in live.keyLists }
    val ready = fresh.filter { !it.needsPairing && it.device.roomId == null }
    if (toPair.isEmpty() && ready.isEmpty()) return
    val names = (if (toPair.isNotEmpty()) toPair else ready).map { it.device.name }
    val which = if (names.size <= 5) names.joinToString(", ") else names.take(4).joinToString(", ") + " and ${names.size - 4} more"
    Panel(Modifier.fillMaxWidth()) {
        PText(
            if (toPair.isNotEmpty()) (if (names.size == 1) "$which needs pairing" else "${names.size} devices need pairing")
            else if (names.size == 1) "$which has no room yet" else "${names.size} devices have no room yet",
            Patchbay.type.bodyStrong,
        )
        PText(
            if (toPair.isNotEmpty()) (if (names.size == 1) "" else "$which. ") + "It takes about a minute each, once. You name and place it on the way."
            else (if (names.size == 1) "" else "$which. ") + "Give them names and rooms, so they're easy to find.",
            Patchbay.type.caption, Patchbay.colors.textSecondary,
        )
        VSpace(Space.m)
        Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            PButton("Not now", { setup.fresh = emptyList() }, Modifier.weight(1f))
            if (toPair.isNotEmpty()) PButton(if (toPair.size == 1) "Pair it" else "Pair them", { setup.toPair = toPair.map { it.device.id } }, Modifier.weight(1f), ButtonKind.PRIMARY)
            else PButton("Set up", { if (ready.size >= MANY) setup.placingMany = true else setup.placing = ready.map { it.device.id }; setup.fresh = emptyList() }, Modifier.weight(1f), ButtonKind.PRIMARY)
        }
    }
    VSpace(Space.l)
}

/**
 * Scenes as one row of pills under the header: one tap runs a scene, so the home screen leads with devices instead of setup panels.
 * Making and changing scenes lives on the Automations screen.
 */
@Composable
internal fun SceneStrip(live: LiveHome) {
    val scenes by live.scenes.collectAsState()
    val notices = LocalNotices.current
    if (scenes.isEmpty()) return
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Space.s), verticalAlignment = Alignment.CenterVertically) {
        scenes.forEach { sc -> PButton(sc.name, { notices.runScene(live, sc) }) }
        PButton("All off", { notices.allOff(live) })
    }
    VSpace(Space.l)
}

/**
 * A device tile with optimistic switching: a tap flips a light or plug on screen at once (with a light haptic tick) and the device's own report
 * confirms it a moment later. If the command fails, or nothing confirms within three seconds, it flips back. A lit light dims by dragging.
 */
@Composable
internal fun LiveTile(live: LiveHome, d: LiveDevice, selected: Boolean, onSelect: (DeviceId) -> Unit, setup: Setup, modifier: Modifier) {
    val notices = LocalNotices.current
    val haptic = LocalHapticFeedback.current
    val toggles = tileToggles(d)
    val actualOn = d.snapshot?.state<CapabilityState.PowerState>()?.on == true
    val actualLevel = d.snapshot?.state<CapabilityState.BrightnessState>()?.level?.value?.roundToInt()?.coerceIn(1, 100)
    var pending by remember(d.device.id) { mutableStateOf<Boolean?>(null) }
    var dimmed by remember(d.device.id) { mutableStateOf<Int?>(null) }
    LaunchedEffect(actualOn) { pending = null }
    LaunchedEffect(actualLevel) { dimmed = null }
    LaunchedEffect(pending) { if (pending != null) { delay(3_000); pending = null } }
    LaunchedEffect(dimmed) { if (dimmed != null) { delay(3_000); dimmed = null } }
    fun switch(target: Boolean) {
        pending = target
        notices.scope.launch {
            live.send(d.device.id, Command.SetPower(target)).errorOrNull()?.let { e ->
                pending = null
                notices.show("${d.device.name}: ${e.forPeople()}", "Try again") { switch(target) }
            }
        }
    }
    val canDim = toggles && actualLevel != null && d.device.capability<Capability.Brightness>() != null && (pending ?: actualOn)
    DeviceTile(
        d, selected,
        onPrimary = {
            when {
                d.needsPairing -> setup.pair(d.device.id)
                toggles -> { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); switch(!(pending ?: actualOn)) }
                else -> onSelect(d.device.id)
            }
        },
        onDetails = if (toggles) ({ onSelect(d.device.id) }) else null,
        modifier = modifier,
        optimisticOn = if (toggles) pending else null,
        level = if (canDim) dimmed ?: actualLevel else null,
        onLevel = if (canDim) ({ v, done -> dimmed = v; if (done) notices.send(live, d, Command.SetBrightness(Percent(v.toDouble()))) }) else null,
    )
}

/** Anything that needs a look, one tap from the main screen: a changed security key first, then devices that stopped answering. */
@Composable
internal fun NeedsAttention(devices: List<LiveDevice>, onSelect: (DeviceId) -> Unit) {
    val c = Patchbay.colors
    val trouble = devices.filter { it.trustChanged } + devices.filter { !it.trustChanged && it.snapshot?.reachability == Reachability.OFFLINE && !it.needsPairing }
    if (trouble.isEmpty()) return
    Panel(Modifier.fillMaxWidth()) {
        Legend("Needs attention")
        trouble.forEach { d ->
            VSpace(Space.s)
            Row(
                Modifier.fillMaxWidth().clip(Shapes.control).clickable(role = Role.Button) { onSelect(d.device.id) }.padding(vertical = Space.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ToneMarker(if (d.trustChanged) Tone.ALARM else Tone.ATTENTION, Modifier.size(10.dp))
                HSpace(Space.m)
                Column(Modifier.weight(1f)) {
                    PText(d.device.name, Patchbay.type.bodyStrong)
                    PText(
                        if (d.trustChanged) "Different security key: Patchbay stopped talking to it" else "No reply for a while",
                        Patchbay.type.caption, if (d.trustChanged) c.alarm else c.textSecondary,
                    )
                }
                PText("›", Patchbay.type.title, c.textSecondary)
            }
        }
    }
    VSpace(Space.l)
}

/** Phone: list, then detail. The list keeps its place while a device is open. */
@Composable
fun LiveScreenPhone(live: LiveHome, modifier: Modifier = Modifier, onOpenDemo: (() -> Unit)? = null) {
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    val selected = open?.let { DeviceId(it) }
    val listScroll = rememberScrollState()
    val setup = rememberSetup(live)
    val all by live.devices.collectAsState()
    // A removed device has no page to show: go back to the list.
    val leaving by live.leaving.collectAsState()
    LaunchedEffect(all, leaving, open) { if (open != null && (all.none { it.device.id.value == open } || leaving.any { it.value == open })) open = null }
    LocalBackHandler.current(open != null) { open = null }
    Box(modifier.fillMaxSize().background(Patchbay.colors.background)) {
        val m = Patchbay.motion
        AnimatedContent(
            targetState = selected,
            modifier = Modifier.fillMaxSize(),
            transitionSpec = {
                val slide = tween<IntOffset>(m.medium + 60, easing = m.easing)
                val fade = tween<Float>(m.medium, easing = m.easing)
                // Forward: the page comes from the right and the list drifts left. Back: the reverse.
                val (inFrom, outTo) = if (targetState != null) (1f / 5) to (-1f / 8) else (-1f / 8) to (1f / 5)
                (slideInHorizontally(slide) { (it * inFrom).toInt() } + fadeIn(fade)) togetherWith (slideOutHorizontally(slide) { (it * outTo).toInt() } + fadeOut(fade))
            },
            label = "device-page",
        ) { shown ->
            if (shown == null) {
                Column(Modifier.fillMaxSize().verticalScroll(listScroll).padding(Space.l)) {
                    LiveDeviceList(live, null, { open = it.value }, setup = setup, onOpenDemo = onOpenDemo)
                }
            } else {
                Column(Modifier.fillMaxSize()) {
                    BackBar("Home") { open = null }
                    ScrollPage { LiveDetail(live, shown, setup = setup) }
                }
            }
        }
        PairingSheet(setup.pairing)
        SetupSheet(live, setup)
        PairNextSheet(live, setup)
        PlaceManySheet(live, setup)
        if (setup.restoring) RestoreSheet(live) { setup.restoring = false }
        RoomSheet(live, setup)
    }
}

/** Desktop: list and detail side by side. */
@Composable
fun LiveScreenDesktop(
    live: LiveHome,
    modifier: Modifier = Modifier,
    selected: DeviceId? = null,
    onSelect: (DeviceId?) -> Unit = {},
    onOpenDemo: (() -> Unit)? = null,
) {
    val leaving by live.leaving.collectAsState()
    val setup = rememberSetup(live)
    Box(modifier.fillMaxSize()) {
        Row(Modifier.fillMaxSize().padding(Space.xl)) {
            Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState())) {
                LiveDeviceList(live, selected, onSelect, setup = setup, onOpenDemo = onOpenDemo)
            }
            HSpace(Space.xl)
            Column(Modifier.weight(0.6f).widthIn(max = 460.dp).fillMaxHeight().verticalScroll(rememberScrollState())) {
                selected?.takeIf { id -> leaving.none { it == id } }?.let { LiveDetail(live, it, setup = setup) } ?: PText("Select a device", Patchbay.type.body, Patchbay.colors.textSecondary)
            }
        }
        PairingSheet(setup.pairing)
        SetupSheet(live, setup)
        PairNextSheet(live, setup)
        PlaceManySheet(live, setup)
        if (setup.restoring) RestoreSheet(live) { setup.restoring = false }
        RoomSheet(live, setup)
    }
}

/**
 * The answer to "where is my lamp?": what each system that found nothing needs, then adding a device by its address, for the ones that never
 * announce themselves and for networks where a scan can't see them. An added device then pairs like a scanned one.
 */
@Composable
internal fun MissingDevicePanel(live: LiveHome) {
    val options = live.manualAdd
    val report by live.scanReport.collectAsState()
    val silent = report.filter { it.discoverable && it.found == 0 && it.note != null }
    if (options.isEmpty() && silent.isEmpty()) return
    val c = Patchbay.colors
    var open by rememberSaveable { mutableStateOf(false) }
    VSpace(Space.m)
    Panel(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                PText("Missing a device?", Patchbay.type.bodyStrong)
                PText(
                    if (silent.isEmpty()) "What to check, and how to add a device by its address."
                    else "Not found: ${silent.joinToString(", ") { it.name }}. See what each one needs, or add it by its address.",
                    Patchbay.type.caption, c.textSecondary,
                )
            }
            HSpace(Space.m)
            PButton(if (open) "Close" else "Help", { open = !open })
        }
        if (!open) return@Panel
        silent.forEach {
            VSpace(Space.m)
            PText(it.name, Patchbay.type.bodyStrong)
            PText(it.note.orEmpty(), Patchbay.type.caption, c.textSecondary)
        }
        if (options.isNotEmpty()) {
            VSpace(Space.l)
            Hairline()
            VSpace(Space.l)
            AddByAddress(live, onAdded = { open = false })
        }
    }
}

/** Devices that each need a key (Lepro and other Tuya lights): all of them set up with one paste. */
@Composable
private fun KeysPanel(live: LiveHome, devices: List<LiveDevice>, setup: Setup) {
    val waiting = devices.count { it.needsPairing && it.device.adapter in live.keyLists }
    var message by remember { mutableStateOf<String?>(null) }
    var trouble by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    if (waiting == 0 && message == null && !busy) return
    val c = Patchbay.colors
    val scope = rememberCoroutineScope()
    val clipboard = rememberClipboard()
    Panel(Modifier.fillMaxWidth()) {
        if (waiting > 0 || busy) {
            PText(if (waiting == 1) "1 light needs its key" else "$waiting lights need their keys", Patchbay.type.bodyStrong)
            PText("Copy the keys from the key helper on your computer, then paste them here. Every light is set up at once.", Patchbay.type.caption, c.textSecondary)
            VSpace(Space.m)
            PButton(
                if (busy) "Setting up…" else "Paste keys", {
                    busy = true
                    scope.launch {
                        val before = live.devices.value.filter { it.needsPairing }.map { it.device.id }.toSet()
                        val r = live.useKeys(clipboard.read())
                        // They have their names from the list; their rooms come next.
                        setup.fresh = (setup.fresh + live.devices.value.filter { it.device.id in before && !it.needsPairing }.map { it.device.id }).distinct()
                        message = (r as? PatchbayResult.Ok)?.value?.let(::keysResult)
                        trouble = when (r) { is PatchbayResult.Ok -> keysRefused(r.value); is PatchbayResult.Err -> r.error.forPeople() }
                        // The keys are stored now; don't leave them where other apps can read them. Kept only if they are still needed.
                        if (r is PatchbayResult.Ok && r.value.refused.isEmpty() && r.value.notFound == 0) clipboard.write("")
                        busy = false
                    }
                },
                Modifier.fillMaxWidth(), ButtonKind.PRIMARY, enabled = !busy, busy = busy,
            )
        }
        message?.let {
            if (waiting > 0 || busy) VSpace(Space.m)
            PText(it, Patchbay.type.body, c.textSecondary)
            if (waiting == 0 && !busy) {
                VSpace(Space.m)
                PButton("Done", { message = null; trouble = null })
            }
        }
        trouble?.let { VSpace(Space.s); PText(it, Patchbay.type.body, c.alarm) }
    }
    VSpace(Space.l)
}

/** What went wrong with some of the keys, by the names in the list. */
internal fun keysRefused(r: KeysUsed): String? = r.refused.takeIf { it.isNotEmpty() }?.let { "Didn't accept the key: ${it.joinToString(", ")}. Switch it on, close its app and paste again. A light that was added to its app again has a new key." }

internal fun keysResult(r: KeysUsed): String? = buildList {
    if (r.ready.isNotEmpty()) add(if (r.ready.size == 1) "${r.ready.single()} is ready." else "${r.ready.size} lights are ready.")
    if (r.notFound > 0) add((if (r.notFound == 1) "1 key is for something" else "${r.notFound} keys are for things") + " Patchbay hasn't found. If a light is missing, switch it on, scan and paste again.")
    if (isEmpty() && r.refused.isEmpty()) add("Those are already set up.")
}.joinToString(" ").ifEmpty { null }

@Composable
private fun AddByAddress(live: LiveHome, onAdded: () -> Unit) {
    val options = live.manualAdd
    val c = Patchbay.colors
    val scope = rememberCoroutineScope()
    var address by rememberSaveable { mutableStateOf("") }
    var key by rememberSaveable { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var chosen by rememberSaveable { mutableStateOf(0) }
    var profile by rememberSaveable { mutableStateOf(0) }
    val option = options[chosen.coerceIn(0, options.lastIndex)]
    Legend("Add by address")
    VSpace(Space.xs)
    PText("Your router's device list shows each device's IP address.", Patchbay.type.caption, c.textSecondary)
    VSpace(Space.s)
    if (options.size > 1) {
        ChoiceGrid(options.indices.toList(), chosen, { options[it].title }, { chosen = it; profile = 0; error = null })
        VSpace(Space.m)
    }
    if (option.choices.isNotEmpty()) {
        ChoiceGrid(option.choices.indices.toList(), profile, { option.choices[it] }, { profile = it })
        VSpace(Space.m)
    }
    PField("IP address", address, { v -> address = v.filter { it.isLetterOrDigit() || it == '.' || it == ':' }.take(45) }, keyboard = KeyboardType.Uri)
    VSpace(Space.m)
    PField(option.keyLabel, key, { key = Names.typing(it) })
    error?.let {
        VSpace(Space.xs)
        PText(it, Patchbay.type.caption, c.alarm)
    }
    VSpace(Space.m)
    PButton(
        "Add", {
            scope.launch {
                val r = live.addManually(option.adapter, address, key, option.choices.getOrNull(profile))
                error = r.errorOrNull()?.forPeople()
                if (error == null) { address = ""; key = ""; onAdded() }
            }
        },
        Modifier.fillMaxWidth(), ButtonKind.PRIMARY, enabled = address.isNotBlank() && (key.isNotBlank() || option.keyOptional),
    )
    VSpace(Space.xs)
    PText("It appears as a tile; tap it to pair.", Patchbay.type.caption, c.textTertiary)
}
