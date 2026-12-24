package dev.patchbay.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import dev.patchbay.core.home.LiveDevice
import dev.patchbay.core.home.LiveHome
import dev.patchbay.core.home.Names
import dev.patchbay.core.home.OffTarget
import dev.patchbay.core.model.Capability
import dev.patchbay.core.model.CapabilityState
import dev.patchbay.core.model.Command
import dev.patchbay.core.model.DeviceId
import dev.patchbay.core.model.DeviceKind
import dev.patchbay.core.model.Reachability
import dev.patchbay.core.result.errorOrNull
import dev.patchbay.ui.designsystem.ButtonKind
import dev.patchbay.ui.designsystem.ChoiceGrid
import dev.patchbay.ui.designsystem.Legend
import dev.patchbay.ui.designsystem.PButton
import dev.patchbay.ui.designsystem.PField
import dev.patchbay.ui.designsystem.PText
import dev.patchbay.ui.designsystem.PToggle
import dev.patchbay.ui.designsystem.Panel
import dev.patchbay.ui.designsystem.Patchbay
import dev.patchbay.ui.designsystem.Shapes
import dev.patchbay.ui.designsystem.Space
import dev.patchbay.ui.designsystem.Tone
import dev.patchbay.ui.designsystem.VSpace
import kotlinx.coroutines.launch

// A device page: its controls by kind, then name, room, adaptive lighting and removal.

/** A device's page: its controls first, then its settings (name, room, favourite, removal) folded away until wanted. */
@Composable
fun LiveDetail(live: LiveHome, id: DeviceId, modifier: Modifier = Modifier, setup: Setup = rememberSetup(live)) {
    val devices by live.devices.collectAsState()
    val d = devices.firstOrNull { it.device.id == id } ?: return
    var settingsOpen by rememberSaveable(id.value) { mutableStateOf(false) }
    Column(modifier) {
        LiveDetailBody(live, d, setup)
        VSpace(Space.l)
        // Only for what is on: a light, a plug or a TV.
        val snap = d.snapshot
        if (!d.trustChanged && !d.needsPairing && d.device.kind in listOf(DeviceKind.LIGHT, DeviceKind.PLUG, DeviceKind.TV) && d.device.capability<Capability.Power>() != null &&
            snap?.reachability == Reachability.ONLINE && snap.state<CapabilityState.PowerState>()?.on == true
        ) {
            OffTimer(live, OffTarget.Device(id))
            VSpace(Space.l)
        }
        AdaptivePanel(live, d)
        // A device that isn't who it was has one useful next step, and it is in there.
        val open = settingsOpen || d.trustChanged
        Disclosure("Name, room and removal", open) { settingsOpen = !open }
        if (open) {
            VSpace(Space.m)
            NamePanel(live, d)
            VSpace(Space.m)
            RoomPanel(live, d)
            VSpace(Space.m)
            RemovePanel(live, d)
        }
    }
}

/** A row that opens and closes what is below it. */
@Composable
private fun Disclosure(label: String, open: Boolean, onToggle: () -> Unit) {
    val c = Patchbay.colors
    Row(
        Modifier.fillMaxWidth().clip(Shapes.panel).background(c.surface, Shapes.panel)
            .semantics { stateDescription = if (open) "expanded" else "collapsed" }
            .clickable(role = Role.Button, onClick = onToggle).padding(horizontal = Space.l).defaultMinSize(minHeight = Space.touchTarget + Space.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PText(label, Patchbay.type.bodyStrong, modifier = Modifier.weight(1f))
        PText(if (open) "−" else "+", Patchbay.type.title, c.textSecondary)
    }
}

/** The controls for a live device, by what it is and what it can do. */
@Composable
private fun LiveDetailBody(live: LiveHome, d: LiveDevice, setup: Setup) {
    val notices = LocalNotices.current
    val id = d.device.id
    val send: (Command) -> Unit = { cmd -> notices.send(live, d, cmd) }
    val pair = { setup.pair(id) }
    val snap = d.snapshot
    val kind = d.device.kind
    when {
        d.trustChanged -> TrustAlert(d)
        snap?.reachability == Reachability.OFFLINE && !d.needsPairing -> OfflineNotice(d)
        kind == DeviceKind.CAMERA -> SensitiveGate { CameraPanel(d, onPair = pair, onWatch = { live.streamLease(id) }) }
        kind == DeviceKind.APPLIANCE && d.device.capability<Capability.Power>() == null -> DataPointsPanel(d, pair)
        d.needsPairing -> NeedsPairing(d, pair)
        kind == DeviceKind.LIGHT -> LightPanel(d, onCommand = send)
        // Keys and nothing else; a TV that also tells its volume and apps has them all on its own page.
        d.device.capability<Capability.RemoteKeys>() != null && d.device.capability<Capability.Volume>() == null -> RemotePanel(d, onCommand = send)
        kind == DeviceKind.TV || kind == DeviceKind.MEDIA_RECEIVER || kind == DeviceKind.SPEAKER -> TvPanel(d, onCommand = send)
        kind == DeviceKind.PRINTER_3D ->
            if (snap?.state<CapabilityState.PrintJobState>() == null) Waiting(d)
            else PrinterPanel(
                d.device, snap, live.trends, roomName = null,
                onPrintAction = { send(Command.ControlPrint(it)) },
                onLight = { send(Command.SetAuxLight("Chamber light", it)) },
                camera = { snap.state<CapabilityState.StreamState>()?.let { PrintCamera(it.available) { live.streamLease(id) } } },
                timeLabel = live::timeLabel,
            )
        kind == DeviceKind.THERMOSTAT ->
            if (snap?.state<CapabilityState.ThermostatState>() == null) Waiting(d)
            else ThermostatPanel(
                d.device, snap, live.trends, roomName = null,
                onMode = { send(Command.SetHvacMode(it)) },
                onSetpoints = SetpointListener { h, k -> send(Command.SetSetpoints(h, k)) },
            )
        kind == DeviceKind.PLUG || d.device.capability<Capability.Power>() != null -> PlugPanel(d, onCommand = send)
        else -> DeviceHeader(d.device.name, listOf(d.device.vendor, d.address))
    }
}

@Composable
private fun Waiting(d: LiveDevice) {
    DeviceHeader(d.device.name, listOf(d.device.vendor, d.device.model))
    VSpace(Space.s)
    PText("Waiting for the first reading…", Patchbay.type.body, Patchbay.colors.textSecondary)
}

/** The same first step for every device that must be paired, with what to have ready. */
@Composable
private fun NeedsPairing(d: LiveDevice, onPair: () -> Unit) {
    DeviceHeader(d.device.name, listOf(d.device.vendor, d.device.model), "Needs pairing", Tone.ATTENTION)
    VSpace(Space.m)
    PText(
        when (d.device.kind) {
            DeviceKind.THERMOSTAT -> "Have the setup code ready (on the thermostat: Settings, HomeKit). If it is in Apple Home, remove it there first."
            DeviceKind.PRINTER_3D -> "Have the access code ready (on the printer's screen, in its network settings)."
            DeviceKind.TV, DeviceKind.MEDIA_RECEIVER -> "Have the TV on and in view: it may ask you to accept, or show a code."
            else -> "This device needs a one-time setup before Patchbay can control it."
        },
        Patchbay.type.body, Patchbay.colors.textSecondary,
    )
    VSpace(Space.m)
    PButton("Pair", onPair, Modifier.fillMaxWidth(), ButtonKind.PRIMARY)
}

/** A device in read-only "learn" mode: pair with its local key, then list the data points it reports so the right controls can be built for it. */
@Composable
private fun DataPointsPanel(d: LiveDevice, onPair: () -> Unit) {
    val c = Patchbay.colors
    val values = d.snapshot?.state<CapabilityState.DiagnosticValues>()
    DeviceHeader(d.device.name, listOf("Read-only: Patchbay shows what this device reports and sends it nothing"))
    VSpace(Space.m)
    if (d.needsPairing) {
        PText("Enter this device's 16-character local key. It comes from the maker's developer site.", Patchbay.type.body, c.textSecondary)
        VSpace(Space.s)
        PButton("Enter local key", onPair, kind = ButtonKind.PRIMARY)
    } else if (values == null) {
        PText("Waiting for the first reading…", Patchbay.type.body, c.textSecondary)
    } else {
        Panel(Modifier.fillMaxWidth()) {
            Legend(values.title)
            VSpace(Space.xs)
            values.values.forEach { (k, v) ->
                Row(Modifier.fillMaxWidth().height(28.dp), verticalAlignment = Alignment.CenterVertically) {
                    PText("DP $k", Patchbay.type.mono, c.textSecondary, Modifier.width(72.dp))
                    PText(v, Patchbay.type.mono, c.text)
                }
            }
        }
        VSpace(Space.s)
        CopyButton("Copy data points") { values.values.entries.joinToString("\n") { (k, v) -> "DP $k = $v" } }
    }
}

/** Which room this device is in: pick an existing room, none, or type a new one. */
@Composable
internal fun RoomPanel(live: LiveHome, d: LiveDevice) {
    val rooms by live.rooms.collectAsState()
    val scope = rememberCoroutineScope()
    var newRoom by remember { mutableStateOf("") }
    Panel(Modifier.fillMaxWidth()) {
        Legend("Room")
        VSpace(Space.s)
        val none = "None"
        ChoiceGrid(listOf(none) + rooms, d.device.roomId?.value ?: none, { it }, { r -> scope.launch { live.assignRoom(d.device.id, r.takeIf { it != none }) } })
        VSpace(Space.m)
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            PField("New room", newRoom, { newRoom = Names.typing(it, Names.ROOM_MAX) }, Modifier.weight(1f))
            PButton("Add", { scope.launch { live.assignRoom(d.device.id, newRoom); newRoom = "" } }, enabled = Names.clean(newRoom, Names.ROOM_MAX) != null)
        }
    }
}

/** The loud one (ADR 0005): the device is not who you paired. No controls are shown. */
@Composable
private fun TrustAlert(d: LiveDevice) {
    val c = Patchbay.colors
    Column {
        DeviceHeader(d.device.name, listOf(d.device.vendor, d.address), "Security alert", Tone.ALARM)
        VSpace(Space.l)
        Panel(Modifier.fillMaxWidth()) {
            PText("This device is presenting a different security key.", Patchbay.type.bodyStrong, c.alarm)
            VSpace(Space.xs)
            PText(
                "Patchbay remembers the key this device showed when you paired it, and it has stopped talking to it. A firmware update or a factory reset can change the key. " +
                    "So can another device on your network pretending to be this one. If you know why it changed, remove it below, scan, and pair it again. If you don't, leave it alone.",
                Patchbay.type.body, c.textSecondary,
            )
        }
    }
}

/** No dead buttons: when a device doesn't answer, say so instead of showing controls that do nothing. */
@Composable
private fun OfflineNotice(d: LiveDevice) {
    val c = Patchbay.colors
    Column {
        DeviceHeader(d.device.name, listOf(d.device.vendor, d.device.model, d.address), "Offline", Tone.ALARM)
        VSpace(Space.l)
        Panel(Modifier.fillMaxWidth()) {
            PText("No reply from this device.", Patchbay.type.bodyStrong)
            VSpace(Space.xs)
            PText("It may be switched off, unplugged, or on another network. Patchbay keeps trying, so it comes back by itself when it answers.", Patchbay.type.body, c.textSecondary)
        }
    }
}

/** Forget a device and its saved pairing. One tap, with Undo at the bottom of the screen for a few seconds. */
@Composable
internal fun RemovePanel(live: LiveHome, d: LiveDevice) {
    val notices = LocalNotices.current
    Panel(Modifier.fillMaxWidth()) {
        PText("Forgets this device and its pairing. It comes back on the next scan, unpaired.", Patchbay.type.caption, Patchbay.colors.textSecondary)
        VSpace(Space.s)
        PButton("Remove ${d.device.name}", { notices.remove(live, d) }, kind = ButtonKind.DESTRUCTIVE)
    }
}

/** Adaptive lighting for a light with a white colour temperature: cool at midday, warm in the evening, never overriding a change you make. */
@Composable
internal fun AdaptivePanel(live: LiveHome, d: LiveDevice) {
    if (d.device.kind != DeviceKind.LIGHT || d.needsPairing || d.trustChanged || d.device.capability<Capability.ColourTemperature>() == null) return
    val adaptive by live.adaptive.collectAsState()
    val scope = rememberCoroutineScope()
    Panel(Modifier.fillMaxWidth()) {
        PToggle("Follow the day", d.device.id in adaptive, { on -> scope.launch { live.setAdaptive(d.device.id, on) } })
        PText(
            "Cool white at midday, warm in the evening. If you change the colour yourself, it waits until the light has been off and on again. Works ${whileRunning()}.",
            Patchbay.type.caption, Patchbay.colors.textSecondary,
        )
    }
    VSpace(Space.l)
}

/** Give a device a name of your own, and pin it to the top of the home screen. */
@Composable
internal fun NamePanel(live: LiveHome, d: LiveDevice) {
    val favs by live.favourites.collectAsState()
    val scope = rememberCoroutineScope()
    val id = d.device.id
    val current = d.device.name
    var text by remember(id, current) { mutableStateOf(current) }
    var error by remember { mutableStateOf<String?>(null) }
    Panel(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            PField("Name", text, { text = Names.typing(it) }, Modifier.weight(1f))
            PButton("Save", { scope.launch { error = live.rename(id, text).errorOrNull()?.message } }, enabled = text.isNotBlank() && text.trim() != current)
        }
        error?.let {
            VSpace(Space.xs)
            PText(it, Patchbay.type.caption, Patchbay.colors.alarm)
        }
        VSpace(Space.xs)
        PToggle("Show in Favourites", id in favs, { on -> scope.launch { live.setFavourite(id, on) } })
    }
}
