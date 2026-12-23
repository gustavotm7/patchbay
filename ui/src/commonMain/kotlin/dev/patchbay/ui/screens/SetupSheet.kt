package dev.patchbay.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import dev.patchbay.core.home.LiveHome
import dev.patchbay.core.home.Names
import dev.patchbay.ui.designsystem.ButtonKind
import dev.patchbay.ui.designsystem.ChoiceGrid
import dev.patchbay.ui.designsystem.PButton
import dev.patchbay.ui.designsystem.PField
import dev.patchbay.ui.designsystem.PText
import dev.patchbay.ui.designsystem.Patchbay
import dev.patchbay.ui.designsystem.Space
import dev.patchbay.ui.designsystem.VSpace
import kotlinx.coroutines.launch

private val COMMON_ROOMS = listOf("Living room", "Bedroom", "Kitchen", "Office", "Hallway", "Bathroom")

/** The owner's rooms first, then common ones, so the first device doesn't start from an empty list. */
internal fun suggestedRooms(existing: List<String>): List<String> =
    (existing + COMMON_ROOMS.filter { r -> existing.none { it.equals(r, ignoreCase = true) } }).take(maxOf(6, existing.size))

/** Straight after a device is paired or found: what do you call it, and where is it? One device at a time; skipping is always fine. */
@Composable
internal fun SetupSheet(live: LiveHome, setup: Setup) {
    val devices by live.devices.collectAsState()
    val rooms by live.rooms.collectAsState()
    val queue = setup.placing
    val d = queue.firstNotNullOfOrNull { id -> devices.firstOrNull { it.device.id == id } } ?: return
    val scope = rememberCoroutineScope()
    var name by remember(d.device.id) { mutableStateOf(d.device.name) }
    var room by remember(d.device.id) { mutableStateOf(d.device.roomId?.value) }
    var other by remember(d.device.id) { mutableStateOf("") }
    val last = queue.size <= 1
    val next = { setup.placing = queue - d.device.id }
    Sheet(onBack = { setup.placing = emptyList() }) {
        PText(if (last) "Name it and place it" else "Name it and place it (${queue.size} left)", Patchbay.type.title)
        PText(listOfNotNull(d.device.vendor, d.device.model).joinToString(" "), Patchbay.type.caption, Patchbay.colors.textSecondary)
        VSpace(Space.m)
        PField("Name", name, { name = Names.typing(it) })
        VSpace(Space.m)
        PText("Room", Patchbay.type.bodyStrong)
        VSpace(Space.xs)
        ChoiceGrid(suggestedRooms(rooms), room.takeIf { other.isBlank() }, { it }, { room = it; other = "" })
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
