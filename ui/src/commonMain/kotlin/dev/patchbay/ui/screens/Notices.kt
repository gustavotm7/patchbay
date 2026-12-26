package dev.patchbay.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.patchbay.core.home.LiveDevice
import dev.patchbay.core.home.LiveHome
import dev.patchbay.core.home.RoomLights
import dev.patchbay.core.home.Scene
import dev.patchbay.core.model.Command
import dev.patchbay.core.model.DeviceId
import dev.patchbay.core.result.errorOrNull
import dev.patchbay.core.result.forPeople
import dev.patchbay.ui.designsystem.HSpace
import dev.patchbay.ui.designsystem.PText
import dev.patchbay.ui.designsystem.Patchbay
import dev.patchbay.ui.designsystem.Shapes
import dev.patchbay.ui.designsystem.Space
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** A short message at the bottom of the screen, with at most one thing to do about it ("Undo", "Try again"). */
class Notice(val text: String, val action: String?, val onAction: () -> Unit)

/**
 * Where every screen says what just happened, close to the thumb and in view wherever a page is scrolled. The latest message replaces the one before.
 * [scope] outlives the page that started something, so "Try again" still works after leaving it.
 */
class Notices(val scope: CoroutineScope) {
    var current: Notice? by mutableStateOf(null)
        private set

    fun show(text: String, action: String? = null, onAction: () -> Unit = {}) { current = Notice(text, action, onAction) }

    fun dismiss(n: Notice) { if (current === n) current = null }

    /** Sends [command]; if it doesn't work, says so and offers to try again. */
    fun send(live: LiveHome, d: LiveDevice, command: Command) {
        scope.launch {
            live.send(d.device.id, command).errorOrNull()?.let { e -> show("${d.device.name}: ${e.forPeople()}", "Try again") { send(live, d, command) } }
        }
    }

    /** Something for every light of [room] at once, worked out from how they are at that moment. */
    fun room(live: LiveHome, room: String, commands: (RoomLights) -> Map<DeviceId, List<Command>>) {
        scope.launch {
            val lights = RoomLights(live.devices.value, room)
            val failed = if (lights.answering.isEmpty()) lights.all.size else live.sendEach(commands(lights)).size
            if (failed > 0) show(if (lights.all.size == 1) "The light in $room didn't respond" else "$failed of ${lights.all.size} lights in $room didn't respond", "Try again") { room(live, room, commands) }
        }
    }

    fun runScene(live: LiveHome, scene: Scene) {
        scope.launch {
            val problem = live.runScene(scene.id).errorOrNull()?.forPeople()
            if (problem == null) show("${scene.name}: done") else show("${scene.name}: $problem", "Try again") { runScene(live, scene) }
        }
    }

    /** Everything off, in the home or one room, with a way back. */
    fun allOff(live: LiveHome, room: String? = null) {
        scope.launch {
            val r = live.allOff(room)
            val said = when {
                r.off.isEmpty() && r.failed.isEmpty() -> "Everything is already off"
                r.failed.isEmpty() -> "Switched off ${r.off.size}"
                else -> "Switched off ${r.off.size}, ${r.failed.size} didn't respond"
            }
            if (r.off.isEmpty()) show(said) else show(said, "Undo") { scope.launch { live.sendEach(r.off.associateWith { listOf(Command.SetPower(true)) }) } }
        }
    }

    fun remove(live: LiveHome, d: LiveDevice) {
        live.forgetSoon(d.device.id)
        show("Removed ${d.device.name}", "Undo") { live.keep(d.device.id) }
    }
}

val LocalNotices = staticCompositionLocalOf<Notices> { error("no NoticeHost") }

/** Provides [LocalNotices] to [content] and shows them over its bottom edge. */
@Composable
fun NoticeHost(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val scope = rememberCoroutineScope()
    val notices = remember { Notices(scope) }
    CompositionLocalProvider(LocalNotices provides notices) {
        Box(modifier) {
            content()
            NoticeBar(notices, Modifier.align(Alignment.BottomCenter))
        }
    }
}

@Composable
private fun NoticeBar(notices: Notices, modifier: Modifier) {
    val c = Patchbay.colors
    val m = Patchbay.motion
    val now = notices.current
    LaunchedEffect(now) { if (now != null) { delay(if (now.action == null) 4_000 else 7_000); notices.dismiss(now) } }
    AnimatedContent(
        now, modifier,
        transitionSpec = { (slideInVertically(tween(m.medium, easing = m.easing)) { it } + fadeIn(tween(m.medium))) togetherWith fadeOut(tween(m.short)) },
        contentAlignment = Alignment.BottomCenter, label = "notice",
    ) { n ->
        if (n != null) Row(
            Modifier.padding(Space.m).widthIn(max = 560.dp).fillMaxWidth().background(c.inverse, Shapes.control).padding(start = Space.l)
                .semantics { liveRegion = LiveRegionMode.Polite },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PText(n.text, Patchbay.type.body, c.onInverse, Modifier.weight(1f).padding(vertical = Space.l))
            if (n.action != null) Box(
                Modifier.defaultMinSize(minHeight = Space.touchTarget).clip(Shapes.control)
                    .clickable(role = Role.Button) { notices.dismiss(n); n.onAction() }.padding(horizontal = Space.l),
                contentAlignment = Alignment.Center,
            ) { PText(n.action, Patchbay.type.bodyStrong, c.onInverse, Modifier.drawUnderline(c.onInverse)) }
            else HSpace(Space.l)
        }
    }
}

/** An underline marks the action without a second colour on the inverse bar. */
private fun Modifier.drawUnderline(color: Color): Modifier = drawBehind {
    val w = 1.dp.toPx()
    drawLine(color, Offset(0f, size.height), Offset(size.width, size.height), w)
}
