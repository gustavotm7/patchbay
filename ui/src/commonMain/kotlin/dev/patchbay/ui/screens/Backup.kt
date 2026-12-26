package dev.patchbay.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import dev.patchbay.core.home.LiveHome
import dev.patchbay.core.result.PatchbayResult
import dev.patchbay.core.result.forPeople
import dev.patchbay.ui.designsystem.ButtonKind
import dev.patchbay.ui.designsystem.Hairline
import dev.patchbay.ui.designsystem.PButton
import dev.patchbay.ui.designsystem.PField
import dev.patchbay.ui.designsystem.PText
import dev.patchbay.ui.designsystem.Panel
import dev.patchbay.ui.designsystem.Patchbay
import dev.patchbay.ui.designsystem.Space
import dev.patchbay.ui.designsystem.VSpace
import kotlinx.coroutines.launch

// Backup: one encrypted file, and putting it back, also as the very first thing on a new phone.

/** What a shell can do with a backup file. The person picks the place in the system's own window, so no storage permission is needed. */
interface BackupFiles {
    /** Asks where to save [text] and does it. [done] gets true when it was written, false when that failed, and isn't called when the person changed their mind. */
    fun save(text: String, done: (Boolean) -> Unit)

    /** Asks for a file and hands over its text, or null when it can't be read. Not called when the person changed their mind. */
    fun open(got: (String?) -> Unit)

    /** Starts Patchbay again, which a restored backup needs. Null where the shell can't; the person is then told to. */
    val restart: (() -> Unit)?
}

val LocalBackupFiles = staticCompositionLocalOf<BackupFiles?> { null }

private const val SHORTEST = 8

/** Settings → Backup. */
@Composable
internal fun BackupPanel(live: LiveHome) {
    val c = Patchbay.colors
    val files = LocalBackupFiles.current
    val clipboard = rememberClipboard()
    val scope = rememberCoroutineScope()
    var passphrase by remember { mutableStateOf("") }
    var said by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    var restoring by remember { mutableStateOf(false) }
    fun make(then: (String) -> Unit) = scope.launch {
        when (val r = live.createBackup(passphrase)) {
            is PatchbayResult.Ok -> then(r.value)
            is PatchbayResult.Err -> said = r.error.forPeople() to false
        }
    }
    Panel(Modifier.fillMaxWidth()) {
        PText(
            "An encrypted copy of your devices, pairings, scenes and automations, for a new phone or laptop or before you reinstall Patchbay. Nobody can open it without the passphrase, including you.",
            Patchbay.type.caption, c.textSecondary,
        )
        VSpace(Space.m)
        PField("Passphrase (at least $SHORTEST characters)", passphrase, { passphrase = typed(it) }, secret = true)
        VSpace(Space.m)
        Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            val ready = passphrase.length >= SHORTEST
            if (files != null) PButton("Save to a file", { make { text -> files.save(text) { ok -> said = if (ok) "Saved. Keep the file and the passphrase somewhere safe." to true else "The file couldn't be written. Try another place." to false } } }, Modifier.weight(1f), ButtonKind.PRIMARY, enabled = ready)
            PButton("Copy", { make { text -> clipboard.write(text); said = "Copied. Paste it into a note or a file and keep it somewhere safe." to true } }, if (files != null) Modifier.weight(1f) else Modifier, enabled = ready)
        }
        said?.let { (text, ok) -> VSpace(Space.s); PText(text, Patchbay.type.caption, if (ok) c.textSecondary else c.alarm) }
        VSpace(Space.l)
        Hairline()
        VSpace(Space.l)
        if (!restoring) PButton("Restore a backup", { restoring = true }) else RestoreSteps(live) { restoring = false }
    }
}

/** The first thing to do on a new phone, over the first screen. */
@Composable
internal fun RestoreSheet(live: LiveHome, onClose: () -> Unit) = Sheet(onBack = onClose) { RestoreSteps(live, onClose) }

/** The passphrase, then the backup itself, then a restart. Nothing is changed when either is wrong. */
@Composable
private fun RestoreSteps(live: LiveHome, onClose: () -> Unit) {
    val c = Patchbay.colors
    val files = LocalBackupFiles.current
    val clipboard = rememberClipboard()
    val scope = rememberCoroutineScope()
    var passphrase by remember { mutableStateOf("") }
    var problem by remember { mutableStateOf<String?>(null) }
    var restored by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    fun restore(text: String?) {
        if (text == null) { problem = "That file can't be read."; return }
        busy = true; problem = null
        scope.launch {
            when (val r = live.restoreBackup(text.trim(), passphrase)) {
                is PatchbayResult.Ok -> restored = r.value
                is PatchbayResult.Err -> problem = r.error.forPeople()
            }
            busy = false
        }
    }
    Column {
        PText("Restore a backup", Patchbay.type.title)
        VSpace(Space.xs)
        val done = restored
        if (done != null) {
            PText(done, Patchbay.type.body)
            VSpace(Space.m)
            val restart = files?.restart
            if (restart != null) PButton("Start Patchbay again", restart, Modifier.fillMaxWidth(), ButtonKind.PRIMARY)
            else PText("Quit Patchbay completely (tray menu, Quit) and start it again to use them. Until then, changes are not saved.", Patchbay.type.body, c.attention)
            return@Column
        }
        PText("It replaces the devices, pairings, scenes and automations Patchbay has now.", Patchbay.type.caption, c.textSecondary)
        VSpace(Space.m)
        PField("The backup's passphrase", passphrase, { passphrase = typed(it) }, secret = true)
        problem?.let { VSpace(Space.s); PText(it, Patchbay.type.caption, c.alarm) }
        VSpace(Space.m)
        val ready = passphrase.isNotEmpty() && !busy
        if (files != null) {
            PButton(if (busy) "Restoring…" else "Choose the file", { files.open(::restore) }, Modifier.fillMaxWidth(), ButtonKind.PRIMARY, enabled = ready, busy = busy)
            VSpace(Space.s)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            PButton("Cancel", onClose, Modifier.weight(1f), enabled = !busy)
            PButton("Paste it", { restore(clipboard.read()) }, Modifier.weight(1f), enabled = ready)
        }
    }
}

private fun typed(s: String): String = s.filter { !it.isISOControl() }.take(128)
