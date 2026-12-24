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
import dev.patchbay.ui.designsystem.Fmt
import dev.patchbay.ui.designsystem.Legend
import dev.patchbay.ui.designsystem.PButton
import dev.patchbay.ui.designsystem.PText
import dev.patchbay.ui.designsystem.Patchbay
import dev.patchbay.ui.designsystem.Readout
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
        s?.state<CapabilityState.EnergyReading>()?.let { e ->
            VSpace(Space.l)
            Legend("Using now")
            Readout(Fmt.watts(e.watts), "W", Patchbay.type.valueL, spokenUnit = "watts", label = "Using now")
            e.totalKwh?.let { PText("${Fmt.fixed(it, if (it < 100) 1 else 0)} kWh counted by the plug so far", Patchbay.type.caption, Patchbay.colors.textSecondary) }
        }
    }
}
