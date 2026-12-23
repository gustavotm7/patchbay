package dev.patchbay.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.patchbay.core.home.LiveDevice
import dev.patchbay.core.model.CapabilityState
import dev.patchbay.core.model.Command
import dev.patchbay.ui.designsystem.ButtonKind
import dev.patchbay.ui.designsystem.PButton
import dev.patchbay.ui.designsystem.Space
import dev.patchbay.ui.designsystem.VSpace

/** Power-only control for plugs and any other device whose only controllable capability is Power. */
@Composable
fun PlugPanel(live: LiveDevice, onCommand: (Command) -> Unit, modifier: Modifier = Modifier) {
    val s = live.snapshot
    val on = s?.state<CapabilityState.PowerState>()?.on ?: false
    Column(modifier) {
        val (status, tone) = reachStatus(s) { onOff(on) }
        DeviceHeader(live.device.name, listOf(live.device.vendor, live.device.model, live.address), status, tone)
        VSpace(Space.l)
        Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            PButton("Turn on", { onCommand(Command.SetPower(true)) }, Modifier.weight(1f), ButtonKind.PRIMARY, enabled = s != null && !on)
            PButton("Turn off", { onCommand(Command.SetPower(false)) }, Modifier.weight(1f), ButtonKind.DESTRUCTIVE, enabled = s != null && on)
        }
    }
}
