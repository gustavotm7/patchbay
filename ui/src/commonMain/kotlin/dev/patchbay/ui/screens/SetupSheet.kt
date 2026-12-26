package dev.patchbay.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import dev.patchbay.core.home.RoomGuess
import dev.patchbay.core.model.Device
import dev.patchbay.core.model.DeviceKind
import dev.patchbay.ui.designsystem.ButtonKind
import dev.patchbay.ui.designsystem.ChoiceGrid
import dev.patchbay.ui.designsystem.PButton
import dev.patchbay.ui.designsystem.PField
import dev.patchbay.ui.designsystem.PText
import dev.patchbay.ui.designsystem.Patchbay
import dev.patchbay.ui.designsystem.Space
import dev.patchbay.ui.designsystem.VSpace
import kotlinx.coroutines.launch

/** The owner's rooms first, then common ones, so the first device doesn't start from an empty list. */
internal fun suggestedRooms(existing: List<String>): List<String> =
    (existing + RoomGuess.COMMON.filter { r -> existing.none { it.equals(r, ignoreCase = true) } }).take(maxOf(6, existing.size))

/** Straight after a device is paired or found: what do you call it, and where is it? One device at a time; skipping is always fine. */
@Composable
internal fun SetupSheet(live: LiveHome, setup: Setup) {
    val devices by live.devices.collectAsState()
    val rooms by live.rooms.collectAsState()
    val queue = setup.placing
    val d = queue.firstNotNullOfOrNull { id -> devices.firstOrNull { it.device.id == id } } ?: return
    val scope = rememberCoroutineScope()
    var name by remember(d.device.id) { mutableStateOf(d.device.name) }
    var room by remember(d.device.id) { mutableStateOf(d.device.roomId?.value ?: RoomGuess.of(d.device.name, rooms)) }
    var other by remember(d.device.id) { mutableStateOf("") }
    var typed by remember(d.device.id) { mutableStateOf(false) }
    val last = queue.size <= 1
    val next = { setup.placing = queue - d.device.id }
    Sheet(onBack = { setup.placing = emptyList() }) {
        PText(if (last) "Name it and place it" else "Name it and place it (${queue.size} left)", Patchbay.type.title)
        PText(makeAndModel(d), Patchbay.type.caption, Patchbay.colors.textSecondary)
        VSpace(Space.m)
        PField("Name", name, { name = Names.typing(it); typed = true })
        VSpace(Space.m)
        PText("Room", Patchbay.type.bodyStrong)
        VSpace(Space.xs)
        ChoiceGrid(suggestedRooms(rooms), room.takeIf { other.isBlank() }, { it }, { room = it; other = ""; suggestion(d.device, it)?.let { s -> if (!typed) name = s } })
        VSpace(Space.s)
        PField("Another room", other, { other = Names.typing(it, Names.ROOM_MAX) })
        VSpace(Space.l)
        Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            PButton("Skip", { next() }, Modifier.weight(1f))
            PButton(
                if (last) "Done" else "Next",
                {
                    val id = d.device.id
                    val chosen = other.ifBlank { room }
                    val named = name
                    scope.launch {
                        if (Names.clean(named) != null && named.trim() != d.device.name) live.rename(id, named)
                        live.assignRoom(id, chosen)
                        next()
                    }
                },
                Modifier.weight(1f), ButtonKind.PRIMARY, enabled = Names.clean(name) != null,
            )
        }
    }
}

/** What a person needs at hand before pairing starts, because the device only waits so long. */
internal fun whatToHaveReady(kind: DeviceKind): String = when (kind) {
    DeviceKind.THERMOSTAT -> "Have the setup code ready (on the thermostat: Settings, HomeKit). If it is in Apple Home, remove it there first."
    DeviceKind.PRINTER_3D -> "Have the access code ready (on the printer's screen, in its network settings)."
    DeviceKind.TV, DeviceKind.MEDIA_RECEIVER -> "Have the TV on and in view: it may ask you to accept, or show a code."
    DeviceKind.SPEAKER -> "Nothing to prepare. You confirm that it is yours, once."
    else -> "This device needs a one-time setup before Patchbay can control it."
}

/** Several devices, one after the other: what to have ready, the pairing itself, then [SetupSheet] for its name and room, and on to the next. */
@Composable
internal fun PairNextSheet(live: LiveHome, setup: Setup) {
    if (setup.toPair.isEmpty() || setup.pairing.step != null || setup.placing.isNotEmpty()) return
    val devices by live.devices.collectAsState()
    val left = setup.toPair.mapNotNull { id -> devices.firstOrNull { it.device.id == id && it.needsPairing } }
    val d = left.firstOrNull() ?: run { LaunchedEffect(Unit) { setup.toPair = emptyList() }; return }
    Sheet(onBack = { setup.toPair = emptyList() }) {
        PText("Pair ${d.device.name}", Patchbay.type.title)
        PText((makeAndModel(d) + if (left.size > 1) " · ${left.size} to go" else ""), Patchbay.type.caption, Patchbay.colors.textSecondary)
        VSpace(Space.m)
        PText(whatToHaveReady(d.device.kind), Patchbay.type.body, Patchbay.colors.textSecondary)
        VSpace(Space.l)
        Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            PButton(if (left.size > 1) "Skip" else "Not now", { setup.toPair = setup.toPair - d.device.id }, Modifier.weight(1f))
            PButton("Pair", { setup.pair(d.device.id) }, Modifier.weight(1f), ButtonKind.PRIMARY)
        }
    }
}

/** "LG OLED65C3PUA", and not "ecobee ecobee Premium". */
internal fun makeAndModel(d: LiveDevice): String {
    val vendor = d.device.vendor; val model = d.device.model.orEmpty()
    return if (vendor == null || model.startsWith(vendor, ignoreCase = true)) model.ifEmpty { vendor.orEmpty() } else "$vendor $model".trim()
}

/** A better name than the maker's for a TV or printer that has none of its own: "Bedroom TV". Null for a device that already has a name. */
private fun suggestion(d: Device, room: String): String? {
    if (d.vendor == null || !d.name.startsWith("${d.vendor} ")) return null
    return when (d.kind) { DeviceKind.TV -> "$room TV"; DeviceKind.PRINTER_3D -> "$room printer"; DeviceKind.LIGHT -> "$room light"; else -> null }
}
