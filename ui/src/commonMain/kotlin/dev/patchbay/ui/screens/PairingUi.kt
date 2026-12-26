package dev.patchbay.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.patchbay.core.adapter.PairingPrompt
import dev.patchbay.core.home.LiveDevice
import dev.patchbay.core.home.LiveHome
import dev.patchbay.core.model.Capability
import dev.patchbay.core.model.CapabilityState
import dev.patchbay.core.model.Command
import dev.patchbay.core.model.DeviceId
import dev.patchbay.core.model.MediaAction
import dev.patchbay.core.model.PlaybackStatus
import dev.patchbay.core.model.Reachability
import dev.patchbay.core.result.PatchbayError
import dev.patchbay.core.result.errorOrNull
import dev.patchbay.core.result.forPeople
import dev.patchbay.ui.designsystem.BusyArc
import dev.patchbay.ui.designsystem.ButtonKind
import dev.patchbay.ui.designsystem.ChoiceGrid
import dev.patchbay.ui.designsystem.HSpace
import dev.patchbay.ui.designsystem.Legend
import dev.patchbay.ui.designsystem.PButton
import dev.patchbay.ui.designsystem.PField
import dev.patchbay.ui.designsystem.PSlider
import dev.patchbay.ui.designsystem.PText
import dev.patchbay.ui.designsystem.PToggle
import dev.patchbay.ui.designsystem.Patchbay
import dev.patchbay.ui.designsystem.Readout
import dev.patchbay.ui.designsystem.SecretOnScreen
import dev.patchbay.ui.designsystem.Space
import dev.patchbay.ui.designsystem.Tone
import dev.patchbay.ui.designsystem.VSpace
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Bridges an adapter's suspend [PairingPrompt] to the UI. Each step is shown in [PairingSheet] until the user answers. Codes are masked.
 */
class PairingDialogState : PairingPrompt {
    sealed interface Step {
        class Fingerprint(val deviceName: String, val fingerprint: String, val reply: CompletableDeferred<Boolean>) : Step
        class Code(val label: String, val length: IntRange, val reply: CompletableDeferred<String?>) : Step
        class Instruction(val message: String) : Step
        class Failed(val message: String) : Step
    }

    var step: Step? by mutableStateOf(null)
        private set

    private var job: Job? = null

    /** Pairs [device], one at a time. A cancelled attempt leaves nothing on screen; a failed one says why. */
    fun start(scope: CoroutineScope, live: LiveHome, device: DeviceId, onPaired: () -> Unit = {}) {
        if (job?.isActive == true) return
        job = scope.launch {
            step = Step.Instruction("Connecting…")
            val error = live.pair(device, this@PairingDialogState).errorOrNull()
            if (!isActive) return@launch
            done(error?.takeIf { it !is PatchbayError.Cancelled }?.forPeople())
            if (error == null) onPaired()
        }
    }

    override suspend fun confirmFingerprint(deviceName: String, sha256: String): Boolean {
        val d = CompletableDeferred<Boolean>()
        step = Step.Fingerprint(deviceName, sha256, d)
        val trusted = d.await()
        if (trusted) step = Step.Instruction("Connecting…")
        return trusted
    }

    override suspend fun askForCode(label: String, length: IntRange): String? {
        val d = CompletableDeferred<String?>()
        step = Step.Code(label, length, d)
        val code = d.await()
        if (code != null) step = Step.Instruction("Checking the code…")
        return code
    }

    override suspend fun instruct(message: String) {
        step = Step.Instruction(message)
    }

    fun done(error: String?) {
        step = error?.let { Step.Failed(it) }
    }

    /** Backs out: a question is answered "no", and a wait for the device is given up. */
    fun dismiss() {
        when (val s = step) {
            is Step.Fingerprint -> s.reply.complete(false)
            is Step.Code -> s.reply.complete(null)
            is Step.Instruction -> job?.cancel()
            is Step.Failed, null -> {}
        }
        step = null
    }
}

/** Setting devices up from one screen: pairing, then a name and a room. Outlives the list it was started from. */
class Setup(private val live: LiveHome, private val scope: CoroutineScope) {
    val pairing = PairingDialogState()

    /** Devices waiting for [SetupSheet], one after the other. */
    var placing by mutableStateOf<List<DeviceId>>(emptyList())

    /** Devices to pair in one go, each followed by its name and room. */
    var toPair by mutableStateOf<List<DeviceId>>(emptyList())

    /** What the last search left to set up: new devices, and those that still need pairing. Empty once the owner said "Not now". */
    var fresh by mutableStateOf<List<DeviceId>>(emptyList())

    /** The sheet that puts many devices in rooms at once is open. */
    var placingMany by mutableStateOf(false)

    /** A backup is being put back, straight from the first screen. */
    var restoring by mutableStateOf(false)

    /** The room whose lights are being controlled together. */
    var room by mutableStateOf<String?>(null)

    fun pair(device: DeviceId) = pairing.start(scope, live, device) { toPair = toPair - device; placing = listOf(device) }

    /** Searches, and remembers what is new. */
    fun find() {
        scope.launch {
            val before = live.devices.value.map { it.device.id }.toSet()
            live.scan()
            fresh = live.devices.value.filter { it.device.id !in before || it.needsPairing }.map { it.device.id }
        }
    }
}

@Composable
fun rememberSetup(live: LiveHome): Setup {
    val scope = LocalNotices.current.scope
    return remember(live) { Setup(live, scope) }
}

/** The pairing steps over whatever screen started them, so they are in view however far the list was scrolled. */
@Composable
internal fun PairingSheet(state: PairingDialogState) {
    if (state.step != null) Sheet(onBack = { state.dismiss() }) { PairingSteps(state) }
}

@Composable
internal fun PairingSteps(state: PairingDialogState) {
    val c = Patchbay.colors
    val step = state.step ?: return
    SecretOnScreen()
    Column {
        Legend("Pairing")
        VSpace(Space.s)
        when (step) {
            is PairingDialogState.Step.Fingerprint -> {
                PText("Is “${step.deviceName}” yours?", Patchbay.type.title)
                VSpace(Space.xs)
                PText(
                    "If you're setting up your own device on your own Wi-Fi, choose Trust. Patchbay remembers this device's key and warns you if it ever changes.",
                    Patchbay.type.body, c.textSecondary,
                )
                VSpace(Space.m)
                PText("Key fingerprint", Patchbay.type.caption, c.textSecondary)
                PText(step.fingerprint, Patchbay.type.mono, c.textSecondary)
                VSpace(Space.l)
                Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                    PButton("Cancel", { state.dismiss() }, Modifier.weight(1f))
                    PButton("Trust", { step.reply.complete(true) }, Modifier.weight(1f), ButtonKind.PRIMARY)
                }
            }
            is PairingDialogState.Step.Code -> {
                var text by remember(step) { mutableStateOf("") }
                PField(step.label, text, { v -> text = v.filter { !it.isISOControl() && !it.isWhitespace() }.take(step.length.last) }, secret = true)
                VSpace(Space.l)
                Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                    PButton("Cancel", { state.dismiss() }, Modifier.weight(1f))
                    PButton("OK", { step.reply.complete(text) }, Modifier.weight(1f), ButtonKind.PRIMARY, enabled = text.length in step.length)
                }
            }
            is PairingDialogState.Step.Instruction -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BusyArc(c.text, Modifier.size(20.dp))
                    HSpace(Space.m)
                    PText(step.message, Patchbay.type.bodyStrong, modifier = Modifier.weight(1f))
                }
                VSpace(Space.l)
                PButton("Cancel", { state.dismiss() }, Modifier.fillMaxWidth())
            }
            is PairingDialogState.Step.Failed -> {
                PText("That didn't work", Patchbay.type.title)
                VSpace(Space.xs)
                PText(step.message, Patchbay.type.body, c.alarm)
                VSpace(Space.l)
                PButton("Close", { state.dismiss() }, Modifier.fillMaxWidth())
            }
        }
    }
}

/** TV, Chromecast and speaker controls rendered from capabilities: power, volume, mute, inputs, transport, and what's playing. */
@Composable
fun TvPanel(live: LiveDevice, onCommand: (Command) -> Unit, modifier: Modifier = Modifier) {
    val c = Patchbay.colors
    val s = live.snapshot
    val on = s?.state<CapabilityState.PowerState>()?.on ?: false
    val vol = s?.state<CapabilityState.VolumeState>()
    val media = s?.state<CapabilityState.MediaState>()
    val hasPower = live.device.capability<Capability.Power>() != null
    val hasTransport = live.device.capability<Capability.MediaTransport>() != null
    Column(modifier) {
        val (status, tone) = when {
            live.needsPairing -> "Needs pairing" to Tone.ATTENTION
            s?.reachability == Reachability.OFFLINE -> "Offline" to Tone.ALARM
            s?.reachability == Reachability.DEGRADED -> "No reply" to Tone.ATTENTION
            !hasPower && media?.status == PlaybackStatus.PLAYING -> "Playing" to Tone.ACTIVE
            !hasPower && media?.status == PlaybackStatus.PAUSED -> "Paused" to Tone.NEUTRAL
            !hasPower -> "Online" to Tone.NEUTRAL
            on -> "On" to Tone.ACTIVE
            else -> "Standby" to Tone.NEUTRAL
        }
        DeviceHeader(live.device.name, listOf(live.device.vendor, live.device.model, live.address), status, tone)
        VSpace(Space.l)
        val nowPlaying = media?.title
        if (nowPlaying != null) {
            Legend("Now playing")
            PText(nowPlaying, Patchbay.type.bodyStrong, maxLines = 2)
            media?.subtitle?.let { PText(it, Patchbay.type.caption, c.textSecondary, maxLines = 1) }
            VSpace(Space.l)
        }
        Legend("Volume")
        // Shown where the finger is; sent when it lets go, and now and then on the way.
        var dragged by remember(vol?.level) { mutableStateOf<Int?>(null) }
        val level = dragged ?: vol?.level
        Readout(level?.toString() ?: "—", "/ 100", Patchbay.type.valueL, spokenUnit = "of 100", label = "Volume")
        PSlider("Volume", level ?: 0, { v, done -> dragged = v; if (done) onCommand(Command.SetVolume(v)) }, enabled = vol != null)
        Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            for ((label, step) in listOf("−" to -1, "+" to 1)) {
                PButton(label, { level?.let { l -> (l + step).coerceIn(0, 100).let { dragged = it; onCommand(Command.SetVolume(it)) } } }, Modifier.weight(1f), enabled = vol != null, repeats = true)
            }
        }
        PToggle("Mute", vol?.muted ?: false, { onCommand(Command.SetMute(it)) })
        if (live.device.capability<Capability.RemoteKeys>() != null && on) {
            VSpace(Space.m)
            NavigationKeys({ k -> { onCommand(Command.PressKey(k)) } })
        }
        if (hasTransport) {
            VSpace(Space.m)
            Legend("Playback")
            VSpace(Space.xs)
            Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                PButton("Play", { onCommand(Command.Media(MediaAction.PLAY)) }, Modifier.weight(1f))
                PButton("Pause", { onCommand(Command.Media(MediaAction.PAUSE)) }, Modifier.weight(1f))
                PButton("Stop", { onCommand(Command.Media(MediaAction.STOP)) }, Modifier.weight(1f))
            }
        }
        val inputs = live.device.capability<Capability.InputSource>()?.sources.orEmpty()
        if (inputs.isNotEmpty()) {
            VSpace(Space.m)
            Legend("Input")
            VSpace(Space.xs)
            ChoiceGrid(inputs, s?.state<CapabilityState.InputState>()?.current, { it }, { onCommand(Command.SelectInput(it)) }, columns = 3)
        }
        val apps = live.device.capability<Capability.Apps>()?.names.orEmpty()
        if (apps.isNotEmpty() && on) {
            VSpace(Space.m)
            Legend("Apps")
            VSpace(Space.xs)
            var all by remember { mutableStateOf(false) }
            val front = s?.state<CapabilityState.AppState>()?.current
            // The TV's own order puts what is used most first.
            ChoiceGrid(if (all || apps.size <= FIRST_APPS + 1) apps else apps.take(FIRST_APPS), front, { it }, { onCommand(Command.OpenApp(it)) }, columns = 3)
            if (!all && apps.size > FIRST_APPS + 1) {
                VSpace(Space.xs)
                PButton("All ${apps.size} apps", { all = true }, Modifier.fillMaxWidth())
            }
        }
        if (hasPower) {
            VSpace(Space.m)
            Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                PButton("Turn on", { onCommand(Command.SetPower(true)) }, Modifier.weight(1f), ButtonKind.PRIMARY, enabled = !on)
                PButton("Turn off", { onCommand(Command.SetPower(false)) }, Modifier.weight(1f), ButtonKind.DESTRUCTIVE, enabled = on)
            }
            if (!on) {
                VSpace(Space.xs)
                PText("If it doesn't turn on, switch on “Turn on via Wi-Fi” in the TV's settings.", Patchbay.type.caption, c.textTertiary)
            }
        }
    }
}

private const val FIRST_APPS = 9
