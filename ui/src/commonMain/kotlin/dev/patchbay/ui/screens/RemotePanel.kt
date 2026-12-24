package dev.patchbay.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.patchbay.core.home.LiveDevice
import dev.patchbay.core.model.Command
import dev.patchbay.core.model.RemoteKey
import dev.patchbay.ui.designsystem.ButtonKind
import dev.patchbay.ui.designsystem.Legend
import dev.patchbay.ui.designsystem.PButton
import dev.patchbay.ui.designsystem.PText
import dev.patchbay.ui.designsystem.Patchbay
import dev.patchbay.ui.designsystem.Space
import dev.patchbay.ui.designsystem.Tone
import dev.patchbay.ui.designsystem.VSpace

/** A TV remote: d-pad, back and home, play/pause, volume and power. Keys only; nothing is installed, launched or read. */
@Composable
fun RemotePanel(live: LiveDevice, onCommand: (Command) -> Unit, modifier: Modifier = Modifier) {
    val c = Patchbay.colors
    val s = live.snapshot
    fun key(k: RemoteKey) = { onCommand(Command.PressKey(k)) }
    Column(modifier) {
        val (status, tone) = reachStatus(s) { "Connected" to Tone.ACTIVE }
        DeviceHeader(live.device.name, listOf(live.device.vendor, live.address), status, tone)
        VSpace(Space.l)
        NavigationKeys(::key) { PButton("Play/Pause", key(RemoteKey.PLAY_PAUSE), it) }
        VSpace(Space.m)
        Legend("Volume")
        VSpace(Space.xs)
        Row(horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
            PButton("Vol −", key(RemoteKey.VOLUME_DOWN), Modifier.weight(1f), repeats = true)
            PButton("Mute", key(RemoteKey.MUTE), Modifier.weight(1f))
            PButton("Vol +", key(RemoteKey.VOLUME_UP), Modifier.weight(1f), repeats = true)
        }
        VSpace(Space.m)
        PButton("Power", key(RemoteKey.POWER), kind = ButtonKind.DESTRUCTIVE)
        VSpace(Space.xs)
        PText("Power toggles the TV like the power button on its remote.", Patchbay.type.caption, c.textTertiary)
    }
}

/** Arrows around OK, then Back, Home and what else belongs in that row. */
@Composable
internal fun NavigationKeys(key: (RemoteKey) -> () -> Unit, more: (@Composable (Modifier) -> Unit)? = null) {
    Legend("Navigate")
    VSpace(Space.xs)
    DpadRow { PButton("Up", key(RemoteKey.UP), it, repeats = true) }
    VSpace(Space.xs)
    Row(horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
        PButton("Left", key(RemoteKey.LEFT), Modifier.weight(1f), repeats = true)
        PButton("OK", key(RemoteKey.SELECT), Modifier.weight(1f), ButtonKind.PRIMARY)
        PButton("Right", key(RemoteKey.RIGHT), Modifier.weight(1f), repeats = true)
    }
    VSpace(Space.xs)
    DpadRow { PButton("Down", key(RemoteKey.DOWN), it, repeats = true) }
    VSpace(Space.m)
    Row(horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
        PButton("Back", key(RemoteKey.BACK), Modifier.weight(1f))
        PButton("Home", key(RemoteKey.HOME), Modifier.weight(1f))
        more?.invoke(Modifier.weight(1f))
    }
}

/** One key in the middle column, so Up and Down line up with OK. */
@Composable
private fun DpadRow(key: @Composable (Modifier) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
        Box(Modifier.weight(1f))
        key(Modifier.weight(1f))
        Box(Modifier.weight(1f))
    }
}
