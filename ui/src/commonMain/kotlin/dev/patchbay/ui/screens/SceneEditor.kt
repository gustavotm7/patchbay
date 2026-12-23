package dev.patchbay.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import dev.patchbay.core.home.LiveDevice
import dev.patchbay.core.home.LiveHome
import dev.patchbay.core.home.Names
import dev.patchbay.core.home.Scene
import dev.patchbay.core.model.CapabilityState
import dev.patchbay.core.model.DeviceKind
import dev.patchbay.core.model.Reachability
import dev.patchbay.core.result.errorOrNull
import dev.patchbay.ui.designsystem.ButtonKind
import dev.patchbay.ui.designsystem.Hairline
import dev.patchbay.ui.designsystem.PButton
import dev.patchbay.ui.designsystem.PField
import dev.patchbay.ui.designsystem.PText
import dev.patchbay.ui.designsystem.PToggle
import dev.patchbay.ui.designsystem.Panel
import dev.patchbay.ui.designsystem.Patchbay
import dev.patchbay.ui.designsystem.Space
import dev.patchbay.ui.designsystem.VSpace
import kotlinx.coroutines.launch

/** Lights and plugs, thermostats, and the volume of TVs and speakers: what a scene may hold (core refuses anything else). */
internal fun sceneable(d: LiveDevice): Boolean {
    val s = d.snapshot?.takeIf { it.reachability == Reachability.ONLINE } ?: return false
    return when (d.device.kind) {
        DeviceKind.LIGHT, DeviceKind.PLUG -> s.state<CapabilityState.PowerState>() != null
        DeviceKind.THERMOSTAT -> s.state<CapabilityState.ThermostatState>() != null
        DeviceKind.TV, DeviceKind.MEDIA_RECEIVER, DeviceKind.SPEAKER -> s.state<CapabilityState.VolumeState>() != null
        else -> false
    }
}

/** Makes a scene from how things are now, or changes [existing]. */
@Composable
internal fun SceneEditor(live: LiveHome, existing: Scene?, onClose: () -> Unit) {
    val c = Patchbay.colors
    val devices by live.devices.collectAsState()
    val scope = rememberCoroutineScope()
    val inScene = existing?.devices.orEmpty()
    val offered = devices.filter { sceneable(it) || it.device.id in inScene }
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var picked by remember { mutableStateOf(if (existing != null) inScene.toSet() else offered.map { it.device.id }.toSet()) }
    var recapture by remember { mutableStateOf(existing == null) }
    var error by remember { mutableStateOf<String?>(null) }
    LocalBackHandler.current(true, onClose)
    PText(if (existing == null) "New scene" else "Edit scene", Patchbay.type.largeTitle)
    PText("Set things the way you want them first. The scene remembers it.", Patchbay.type.body, c.textSecondary)
    VSpace(Space.l)
    Panel(Modifier.fillMaxWidth()) {
        PField("Name", name, { name = Names.typing(it) })
        VSpace(Space.l)
        PText("What it sets", Patchbay.type.bodyStrong)
        offered.forEach { d ->
            val now = if (sceneable(d)) tileStatus(d) else "Can't be reached now; keeps what was saved"
            PToggle(d.device.name, d.device.id in picked, { on -> picked = if (on) picked + d.device.id else picked - d.device.id }, detail = now)
        }
        if (offered.isEmpty()) PText("Nothing that can be part of a scene is reachable right now.", Patchbay.type.caption, c.attention)
        if (existing != null) {
            VSpace(Space.m)
            Hairline()
            VSpace(Space.xs)
            PToggle(
                "Save them as they are now", recapture, { recapture = it },
                detail = if (recapture) "Replaces what the scene had." else "Keeps what the scene has. Newly added devices are saved as they are now.",
            )
        }
        error?.let { VSpace(Space.s); PText(it, Patchbay.type.caption, c.alarm) }
        VSpace(Space.l)
        Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            PButton("Cancel", onClose, Modifier.weight(1f))
            PButton(
                "Save scene", { scope.launch { error = live.saveScene(name, picked.toList(), existing?.id, recapture).errorOrNull()?.message; if (error == null) onClose() } },
                Modifier.weight(1f), ButtonKind.PRIMARY, enabled = Names.clean(name) != null && picked.isNotEmpty(),
            )
        }
    }
    if (existing != null) {
        VSpace(Space.m)
        ConfirmingDelete(existing.name) { scope.launch { live.deleteScene(existing.id); onClose() } }
    }
}
