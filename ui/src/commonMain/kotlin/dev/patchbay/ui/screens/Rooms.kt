package dev.patchbay.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import dev.patchbay.core.home.LiveHome
import dev.patchbay.core.home.Names
import dev.patchbay.core.home.OffTarget
import dev.patchbay.core.home.RoomGuess
import dev.patchbay.core.home.RoomLights
import dev.patchbay.core.model.Command
import dev.patchbay.core.model.DeviceId
import dev.patchbay.ui.designsystem.ButtonKind
import dev.patchbay.ui.designsystem.ChoiceGrid
import dev.patchbay.ui.designsystem.Hairline
import dev.patchbay.ui.designsystem.PButton
import dev.patchbay.ui.designsystem.PField
import dev.patchbay.ui.designsystem.PSlider
import dev.patchbay.ui.designsystem.PText
import dev.patchbay.ui.designsystem.PToggle
import dev.patchbay.ui.designsystem.Patchbay
import dev.patchbay.ui.designsystem.Space
import dev.patchbay.ui.designsystem.VSpace
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// Rooms as a whole: all lights of a room as one, and putting many devices in rooms at once.

private val WHITES = listOf("Warm" to 2_700, "Neutral" to 4_000, "Cool" to 5_500)

/** Every light in a room together: on or off, how bright, how warm. */
@Composable
internal fun RoomSheet(live: LiveHome, setup: Setup) {
    val room = setup.room ?: return
    val devices by live.devices.collectAsState()
    val notices = LocalNotices.current
    val r = RoomLights(devices, room)
    if (r.all.isEmpty()) { LaunchedEffect(room) { setup.room = null }; return }
    val c = Patchbay.colors
    var dragged by remember(room) { mutableStateOf<Int?>(null) }
    LaunchedEffect(r.level) { dragged = null }
    LaunchedEffect(dragged) { if (dragged != null) { delay(3_000); dragged = null } }
    fun send(commands: (RoomLights) -> Map<DeviceId, List<Command>>) = notices.room(live, room, commands)
    Sheet(onBack = { setup.room = null }) {
        PText(room, Patchbay.type.title)
        val silent = r.all.size - r.answering.size
        PText(
            (if (r.all.size == 1) "1 light" else "${r.all.size} lights") + ", ${if (r.lit.isEmpty()) "none" else r.lit.size.toString()} on" + if (silent > 0) ". $silent not answering" else "",
            Patchbay.type.caption, c.textSecondary,
        )
        VSpace(Space.m)
        PToggle("All lights", r.lit.isNotEmpty(), { on -> send { it.power(on) } })
        if (r.canDim) {
            val level = dragged ?: r.level ?: 0
            VSpace(Space.m)
            PText(if (level > 0) "Brightness · $level %" else "Brightness", Patchbay.type.bodyStrong)
            PSlider("Brightness of all lights in $room", level, { v, done -> dragged = v.coerceAtLeast(1); if (done) send { it.brightness(v) } })
        }
        if (r.canWhite) {
            VSpace(Space.m)
            PText("White", Patchbay.type.bodyStrong)
            VSpace(Space.xs)
            Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                for ((name, kelvin) in WHITES) PButton(name, { send { it.white(kelvin) } }, Modifier.weight(1f))
            }
        }
        if (r.lit.isNotEmpty()) { VSpace(Space.m); OffTimer(live, OffTarget.Room(room)) }
        VSpace(Space.l)
        PButton("Done", { setup.room = null }, Modifier.fillMaxWidth())
    }
}

/** Many devices without a room: the ones whose name says where they are in one tap, the rest room by room. */
@Composable
internal fun PlaceManySheet(live: LiveHome, setup: Setup) {
    if (!setup.placingMany) return
    val devices by live.devices.collectAsState()
    val leaving by live.leaving.collectAsState()
    val rooms by live.rooms.collectAsState()
    val c = Patchbay.colors
    val scope = LocalNotices.current.scope
    val left = devices.filter { it.device.roomId == null && !it.needsPairing && it.device.id !in leaving }
    if (left.isEmpty()) { LaunchedEffect(Unit) { setup.placingMany = false }; return }
    var room by remember { mutableStateOf<String?>(null) }
    var other by remember { mutableStateOf("") }
    var ticked by remember { mutableStateOf<Set<DeviceId>>(emptySet()) }
    val target = Names.clean(other, Names.ROOM_MAX) ?: room
    val guesses = left.mapNotNull { d -> RoomGuess.of(d.device.name, rooms)?.let { it to d.device } }.groupBy({ it.first }, { it.second })
    fun place(placed: Map<String, List<DeviceId>>) = scope.launch { placed.forEach { (r, ids) -> ids.forEach { live.assignRoom(it, r) } } }
    Sheet(onBack = { setup.placingMany = false }) {
        PText("Put devices in rooms", Patchbay.type.title)
        PText(if (left.size == 1) "1 device has no room yet." else "${left.size} devices have no room yet.", Patchbay.type.caption, c.textSecondary)
        VSpace(Space.m)
        if (guesses.isNotEmpty()) {
            PText("From their names", Patchbay.type.bodyStrong)
            for ((r, ds) in guesses) PText("$r: ${ds.joinToString(", ") { it.name }}", Patchbay.type.body, c.textSecondary)
            VSpace(Space.s)
            PButton("Use these", { place(guesses.mapValues { (_, ds) -> ds.map { it.id } }) }, Modifier.fillMaxWidth(), ButtonKind.PRIMARY)
            VSpace(Space.l)
            Hairline()
            VSpace(Space.l)
        }
        PText("Choose a room", Patchbay.type.bodyStrong)
        VSpace(Space.xs)
        ChoiceGrid(suggestedRooms(rooms), room.takeIf { other.isBlank() }, { it }, { room = it; other = "" })
        VSpace(Space.s)
        PField("Another room", other, { other = Names.typing(it, Names.ROOM_MAX) })
        if (target != null) {
            VSpace(Space.m)
            PText("What is in ${target}?", Patchbay.type.bodyStrong)
            left.forEach { d -> PToggle(d.device.name, d.device.id in ticked, { on -> ticked = if (on) ticked + d.device.id else ticked - d.device.id }) }
        }
        VSpace(Space.l)
        val chosen = left.map { it.device.id }.filter { it in ticked }
        Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            PButton("Close", { setup.placingMany = false }, Modifier.weight(1f))
            PButton(
                if (chosen.isEmpty() || target == null) "Put in room" else "Put ${chosen.size} in room",
                { target?.let { place(mapOf(it to chosen)) }; ticked = emptySet(); other = ""; room = null },
                Modifier.weight(1f), if (guesses.isEmpty()) ButtonKind.PRIMARY else ButtonKind.SECONDARY, enabled = target != null && chosen.isNotEmpty(),
            )
        }
    }
}
