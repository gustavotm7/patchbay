@file:Suppress("DEPRECATION") // LocalClipboardManager: its replacement has no way to make a plain-text entry in shared code yet. Used only here.

package dev.patchbay.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import dev.patchbay.core.model.DeviceSnapshot
import dev.patchbay.core.model.Reachability
import dev.patchbay.ui.designsystem.FormFactor
import dev.patchbay.ui.designsystem.HSpace
import dev.patchbay.ui.designsystem.PButton
import dev.patchbay.ui.designsystem.PText
import dev.patchbay.ui.designsystem.Panel
import dev.patchbay.ui.designsystem.Patchbay
import dev.patchbay.ui.designsystem.Shapes
import dev.patchbay.ui.designsystem.Space
import dev.patchbay.ui.designsystem.StatusTag
import dev.patchbay.ui.designsystem.Tone
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// Small pieces every screen shares, so each exists once.

/** The system Back gesture, provided by the Android shell (does nothing on desktop). The innermost enabled handler wins. */
val LocalBackHandler = staticCompositionLocalOf<@Composable (enabled: Boolean, onBack: () -> Unit) -> Unit> { { _, _ -> } }

/** Whether this device can reach the home network right now. */
enum class LanStatus { READY, NEEDS_PERMISSION, NO_NETWORK }

/** What the shell knows about reaching the home network, and how to ask for it. [request] runs [onGranted] once access is there. */
class LanAccess(val status: LanStatus = LanStatus.READY, val request: (onGranted: () -> Unit) -> Unit = { it() })

val LocalLanAccess = compositionLocalOf { LanAccess() }

/** A back affordance at the top of a pushed page. */
@Composable
internal fun BackBar(label: String, onBack: () -> Unit) {
    val c = Patchbay.colors
    Row(
        Modifier.padding(start = Space.s, top = Space.s).clip(Shapes.pill)
            .clickable(role = Role.Button, onClickLabel = "Back to $label", onClick = onBack).defaultMinSize(minHeight = Space.touchTarget).padding(horizontal = Space.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PText("‹", Patchbay.type.title, c.textSecondary)
        HSpace(Space.s)
        PText(label, Patchbay.type.bodyStrong, c.textSecondary)
    }
}

/** A full page that scrolls. */
@Composable
internal fun ScrollPage(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val pad = if (Patchbay.formFactor == FormFactor.PHONE) Space.l else Space.xl
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(pad), content = content)
}

/** A device page's heading: its name, a line about it, and its status. */
@Composable
internal fun DeviceHeader(name: String, details: List<String?>, status: String? = null, tone: Tone = Tone.NEUTRAL) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            PText(name, Patchbay.type.title)
            details.filterNotNull().filter { it.isNotBlank() }.takeIf { it.isNotEmpty() }?.let {
                PText(it.joinToString(" · "), Patchbay.type.caption, Patchbay.colors.textSecondary)
            }
        }
        if (status != null) StatusTag(status, tone)
    }
}

/** Copies text to the clipboard when tapped (the only way anything leaves the app by copying), says so, and is ready again two seconds later. */
@Composable
internal fun CopyButton(label: String, modifier: Modifier = Modifier, text: suspend () -> String) {
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) { if (copied) { delay(2_000); copied = false } }
    PButton(if (copied) "Copied" else label, { scope.launch { clipboard.setText(AnnotatedString(text())); copied = true } }, modifier)
}

/** Reads and writes the clipboard for the backup panel, whose copy can fail and whose restore reads back. */
@Composable
internal fun rememberClipboard(): TextClipboard {
    val clipboard = LocalClipboardManager.current
    return remember(clipboard) { TextClipboard({ clipboard.setText(AnnotatedString(it)) }, { clipboard.getText()?.text.orEmpty() }) }
}

internal class TextClipboard(val write: (String) -> Unit, val read: () -> String)

/** When background things run, in the words of this kind of device. */
@Composable
internal fun whileRunning(): String =
    if (Patchbay.formFactor == FormFactor.PHONE) "while Patchbay is open, or watching in the background (Settings)" else "while Patchbay is open or in the tray"

/** A device's status tag: how it can be reached, or [online] when it answers. */
internal fun reachStatus(s: DeviceSnapshot?, online: () -> Pair<String, Tone>): Pair<String, Tone> = when (s?.reachability) {
    null, Reachability.NEVER_CONNECTED -> "Connecting" to Tone.NEUTRAL
    Reachability.OFFLINE -> "Offline" to Tone.ALARM
    Reachability.DEGRADED -> "No reply" to Tone.ATTENTION
    Reachability.ONLINE -> online()
}

internal fun onOff(on: Boolean): Pair<String, Tone> = if (on) "On" to Tone.ACTIVE else "Off" to Tone.NEUTRAL

/**
 * Something that needs an answer, over whatever screen asked: at the bottom on a phone, in the middle on a desktop. Taps outside do nothing, so a
 * code half typed isn't lost to a stray touch. Back answers like Cancel.
 */
@Composable
internal fun Sheet(onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    LocalBackHandler.current(true, onBack)
    val phone = Patchbay.formFactor == FormFactor.PHONE
    Box(
        Modifier.fillMaxSize().background(Patchbay.colors.background.copy(alpha = 0.72f)).pointerInput(Unit) { detectTapGestures { } },
        contentAlignment = if (phone) Alignment.BottomCenter else Alignment.Center,
    ) {
        Panel(
            Modifier.padding(Space.l).widthIn(max = 480.dp).fillMaxWidth().border(Space.hair, Patchbay.colors.outline, Shapes.panel)
                .clip(Shapes.panel).background(Patchbay.colors.surface).verticalScroll(rememberScrollState()),
            content = content,
        )
    }
}
