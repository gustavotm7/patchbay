package dev.patchbay.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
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
import dev.patchbay.ui.designsystem.BusyArc
import dev.patchbay.ui.designsystem.ButtonKind
import dev.patchbay.ui.designsystem.ChoiceGrid
import dev.patchbay.ui.designsystem.FormFactor
import dev.patchbay.ui.designsystem.HSpace
import dev.patchbay.ui.designsystem.Legend
import dev.patchbay.ui.designsystem.PButton
import dev.patchbay.ui.designsystem.PField
import dev.patchbay.ui.designsystem.PText
import dev.patchbay.ui.designsystem.PToggle
import dev.patchbay.ui.designsystem.Panel
import dev.patchbay.ui.designsystem.Patchbay
import dev.patchbay.ui.designsystem.Readout
import dev.patchbay.ui.designsystem.Shapes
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
    fun start(scope: CoroutineScope, live: LiveHome, device: DeviceId) {
        if (job?.isActive == true) return
        job = scope.launch {
            step = Step.Instruction("Connecting…")
            val error = live.pair(device, this@PairingDialogState).errorOrNull()
            if (isActive) done(error?.takeIf { it !is PatchbayError.Cancelled }?.message)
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

/** Pairing for one screen: the dialog's state, and a way to start it that outlives the list it was tapped in. */
class Pairing(private val live: LiveHome, private val scope: CoroutineScope) {
    val dialog = PairingDialogState()
    fun start(device: DeviceId) = dialog.start(scope, live, device)
}

@Composable
fun rememberPairing(live: LiveHome): Pairing {
    val scope = rememberCoroutineScope()
    return remember(live) { Pairing(live, scope) }
}

/**
 * The pairing steps over whatever screen started them, so they are in view however far the list was scrolled. Taps outside do nothing: a
 * code half typed isn't lost to a stray touch. Back answers like Cancel.
 */
@Composable
internal fun PairingSheet(state: PairingDialogState) {
    if (state.step == null) return
    LocalBackHandler.current(true) { state.dismiss() }
    val phone = Patchbay.formFactor == FormFactor.PHONE
    Box(
        Modifier.fillMaxSize().background(Patchbay.colors.background.copy(alpha = 0.72f)).pointerInput(Unit) { detectTapGestures { } },
        contentAlignment = if (phone) Alignment.BottomCenter else Alignment.Center,
    ) { PairingPanel(state, Modifier.padding(Space.l).widthIn(max = 480.dp).verticalScroll(rememberScrollState())) }
}

@Composable
fun PairingPanel(state: PairingDialogState, modifier: Modifier = Modifier) {
    val c = Patchbay.colors
    val step = state.step ?: return
    Panel(modifier.fillMaxWidth().border(Space.hair, c.outline, Shapes.panel)) {
        Legend("Pairing")
        VSpace(Space.s)
        when (step) {
            is PairingDialogState.Step.Fingerprint -> {
                PText("Is this your ${step.deviceName}?", Patchbay.type.title)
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
        Row(verticalAlignment = Alignment.CenterVertically) {
            Readout(vol?.level?.toString() ?: "—", "/ 100", Patchbay.type.valueL, spokenUnit = "of 100", label = "Volume")
        }
        VSpace(Space.s)
        Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            for ((label, step) in listOf("−5" to -5, "−1" to -1, "+1" to 1, "+5" to 5)) {
                PButton(label, { vol?.let { onCommand(Command.SetVolume((it.level + step).coerceIn(0, 100))) } }, Modifier.weight(1f), enabled = vol != null)
            }
        }
        PToggle("Mute", vol?.muted ?: false, { onCommand(Command.SetMute(it)) })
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
            ChoiceGrid(inputs, null, { it }, { onCommand(Command.SelectInput(it)) }, columns = 3)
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
