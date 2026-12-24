package dev.patchbay.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.patchbay.core.home.LiveHome
import dev.patchbay.core.home.QuietHours
import dev.patchbay.core.home.RoomLights
import dev.patchbay.core.home.Shortcut
import dev.patchbay.core.lock.LockAfter
import dev.patchbay.core.model.DeviceKind
import dev.patchbay.core.result.PatchbayResult
import dev.patchbay.ui.designsystem.ButtonKind
import dev.patchbay.ui.designsystem.ChoiceGrid
import dev.patchbay.ui.designsystem.HSpace
import dev.patchbay.ui.designsystem.Hairline
import dev.patchbay.ui.designsystem.Legend
import dev.patchbay.ui.designsystem.PButton
import dev.patchbay.ui.designsystem.PField
import dev.patchbay.ui.designsystem.PText
import dev.patchbay.ui.designsystem.PToggle
import dev.patchbay.ui.designsystem.Panel
import dev.patchbay.ui.designsystem.Patchbay
import dev.patchbay.ui.designsystem.PatchbayColors
import dev.patchbay.ui.designsystem.PatchbayPalettes
import dev.patchbay.ui.designsystem.Segmented
import dev.patchbay.ui.designsystem.Shapes
import dev.patchbay.ui.designsystem.Space
import dev.patchbay.ui.designsystem.TimeField
import dev.patchbay.ui.designsystem.VSpace
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Which palette to use. System follows the OS light/dark setting; Night is the warm, very dim bedroom theme. */
enum class Appearance(val label: String) {
    SYSTEM("System"), DARK("Dark"), LIGHT("Light"), NIGHT("Night");

    fun palette(systemDark: Boolean): PatchbayColors = when (this) {
        SYSTEM -> if (systemDark) PatchbayPalettes.Dark else PatchbayPalettes.Light
        DARK -> PatchbayPalettes.Dark
        LIGHT -> PatchbayPalettes.Light
        NIGHT -> PatchbayPalettes.Night
    }

    companion object {
        fun fromName(name: String?): Appearance = entries.firstOrNull { it.name == name } ?: SYSTEM
    }
}

/** What the Settings screen shows and can change. Built by each app shell. */
class AppSettings(
    val appearance: Appearance,
    val onAppearance: (Appearance) -> Unit,
    /** Null where the app can't lock itself on demand. */
    val onLockNow: (() -> Unit)?,
    /** How the data key is protected, e.g. "windows-dpapi" or "android-keystore". */
    val keyProtection: String,
    /** Where data lives, in words a person can act on. */
    val dataLocation: String,
    /** Portable Windows build: the folder holds everything. */
    val portable: Boolean,
    val version: String,
    /** What happens to the data when the app goes, in one sentence. */
    val dataNote: String =
        if (portable) "Portable: everything is in this folder, so deleting the Patchbay folder removes all of it."
        else "Uninstalling or deleting the app does not remove this folder. Delete it too if you want everything gone.",
    /** Opens the system's share sheet with some text. Null where there is none (the text can still be copied). */
    val onShare: ((String) -> Unit)? = null,
    /** Android: asks to put the widget on the home screen, or the tile in Quick Settings. Null where there is no such thing. */
    val onAddWidget: (() -> Unit)? = null,
    val onAddTile: (() -> Unit)? = null,
    /** Android: whether screenshots are allowed outside codes and cameras (ADR 0022). Null where they can't be blocked. */
    val allowScreenshots: Boolean? = null,
    val onAllowScreenshots: ((Boolean) -> Unit)? = null,
    /** Windows only: keep running in the system tray when the window is closed. Null where there is no tray. */
    val trayMode: Boolean? = null,
    val onTrayMode: ((Boolean) -> Unit)? = null,
    /** Words for the background toggle; Windows says "tray", Android says "notification". */
    val backgroundLabel: String = "Keep running in the tray when the window is closed",
    val backgroundNote: String = "Patchbay keeps watching your devices and running automations. It locks when the window is hidden. Quit from the tray icon.",
)

/** The sections of Settings, in the order people reach for them. */
enum class SettingsPage(val label: String) {
    APPEARANCE("Appearance"), LOCK("App lock"), SCREENSHOTS("Screenshots"), SHORTCUTS("Widget and quick tile"), ALERTS("Background and alerts"), LOCATION("Home location"),
    ACTIVITY("Activity"), NETWORK("Network and privacy"), BACKUP("Backup"), HELP("Something not working?"), DEMO("Demo home"), ABOUT("About Patchbay"),
}

/**
 * Settings as a short list; each line says how it is set now and opens its own page. [elsewhere] are sections this shell shows in its own
 * navigation. All of it is behind [SensitiveGate]: security, backups and history live here.
 */
@Composable
fun SettingsScreen(s: AppSettings, live: LiveHome, modifier: Modifier = Modifier, elsewhere: Set<SettingsPage> = emptySet(), onOpenDemo: (() -> Unit)? = null) = SensitiveGate {
    var page by rememberSaveable { mutableStateOf<SettingsPage?>(null) }
    LocalBackHandler.current(page != null) { page = null }
    val lock = currentLock()
    val pages = SettingsPage.entries.filter {
        it !in elsewhere && when (it) {
            SettingsPage.LOCK -> lock != null
            SettingsPage.SCREENSHOTS -> s.allowScreenshots != null
            SettingsPage.SHORTCUTS -> s.onAddWidget != null
            SettingsPage.DEMO -> onOpenDemo != null
            else -> true
        }
    }
    val c = Patchbay.colors
    when (val p = page) {
        null -> ScrollPage {
            Column(modifier) {
                PText("Settings", Patchbay.type.largeTitle)
                VSpace(Space.l)
                Column(Modifier.fillMaxWidth().clip(Shapes.panel).background(c.surface, Shapes.panel)) {
                    pages.forEachIndexed { i, it ->
                        if (i > 0) Hairline(Modifier.padding(horizontal = Space.l))
                        SettingsRow(it.label, settingNow(it, s, live, lock)) { if (it == SettingsPage.DEMO) onOpenDemo?.invoke() else page = it }
                    }
                }
            }
        }
        else -> Column(Modifier.fillMaxSize()) {
            BackBar("Settings") { page = null }
            ScrollPage {
                Column(modifier) {
                    // These two have their own titles.
                    if (p != SettingsPage.ACTIVITY && p != SettingsPage.NETWORK) { PText(p.label, Patchbay.type.largeTitle); VSpace(Space.l) }
                    when (p) {
                        SettingsPage.APPEARANCE -> AppearancePanel(s)
                        SettingsPage.LOCK -> LockPanel(s, lock!!)
                        SettingsPage.SCREENSHOTS -> ScreenshotsPanel(s)
                        SettingsPage.SHORTCUTS -> ShortcutsPanel(s, live)
                        SettingsPage.ALERTS -> { BackgroundPanel(s); QuietHoursPanel(live) }
                        SettingsPage.LOCATION -> HomeLocationPanel(live)
                        SettingsPage.ACTIVITY -> ActivityScreen(live)
                        SettingsPage.NETWORK -> NetworkScreen(live)
                        SettingsPage.BACKUP -> BackupPanel(live)
                        SettingsPage.HELP -> DiagnosticsPanel(s, live)
                        SettingsPage.DEMO -> {}
                        SettingsPage.ABOUT -> AboutPanels(s)
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsRow(label: String, now: String?, onClick: () -> Unit) {
    val c = Patchbay.colors
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).defaultMinSize(minHeight = 60.dp).padding(horizontal = Space.l, vertical = Space.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            PText(label, Patchbay.type.bodyStrong)
            if (now != null) PText(now, Patchbay.type.caption, c.textSecondary)
        }
        HSpace(Space.m)
        PText("›", Patchbay.type.title, c.textSecondary)
    }
}

/** How a section is set right now, in a few words, or what it is for. */
@Composable
private fun settingNow(p: SettingsPage, s: AppSettings, live: LiveHome, lock: LockController?): String? = when (p) {
    SettingsPage.APPEARANCE -> s.appearance.label
    SettingsPage.LOCK -> lock?.choice?.collectAsState()?.value?.label
    SettingsPage.SCREENSHOTS -> if (s.allowScreenshots == true) "Allowed, except codes and cameras" else "Blocked"
    SettingsPage.SHORTCUTS -> live.shortcuts.collectAsState().value.joinToString(", ") { it.label }.ifEmpty { "Scenes and lights without opening the app" }
    SettingsPage.ALERTS -> listOf(if (s.trayMode == true) "On in the background" else "Only while open", live.quietHours.collectAsState().value?.let { "quiet ${it.text().replace("-", " to ")}" }).filterNotNull().joinToString(", ")
    SettingsPage.LOCATION -> live.location.collectAsState().value?.let { it.label ?: "Set" } ?: "For sunrise and sunset"
    SettingsPage.ACTIVITY -> "What changed and when"
    SettingsPage.NETWORK -> "What Patchbay talks to: ${live.netStats.collectAsState().value.let { if (it.denied == 0L) "your home only" else "${it.denied} refused" }}"
    SettingsPage.BACKUP -> "For a new phone or laptop"
    SettingsPage.HELP -> "Make a report to share"
    SettingsPage.DEMO -> "Look around with pretend devices"
    SettingsPage.ABOUT -> s.version
}

@Composable
private fun AppearancePanel(s: AppSettings) = Panel(Modifier.fillMaxWidth()) {
    Segmented(Appearance.entries, s.appearance, { it.label }, s.onAppearance, Modifier.fillMaxWidth())
    VSpace(Space.s)
    PText("System follows your device. Night is a warm, very dim theme for a dark bedroom.", Patchbay.type.caption, Patchbay.colors.textSecondary)
}

@Composable
private fun LockPanel(s: AppSettings, lock: LockController) = Panel(Modifier.fillMaxWidth()) {
    val choice by lock.choice.collectAsState()
    PText("Ask again", Patchbay.type.bodyStrong)
    VSpace(Space.s)
    ChoiceGrid(LockAfter.entries, choice, { it.label }, lock::choose, columns = 1)
    VSpace(Space.s)
    PText(
        if (choice == LockAfter.SENSITIVE_ONLY) "Anyone holding this unlocked device can switch your lights and see your home. Settings and cameras still ask, after a minute away."
        else "How long Patchbay can be out of sight before it asks. It always asks when it starts.",
        Patchbay.type.caption, Patchbay.colors.textSecondary,
    )
    s.onLockNow?.let { VSpace(Space.l); PButton("Lock now", it) }
}

@Composable
private fun ScreenshotsPanel(s: AppSettings) = Panel(Modifier.fillMaxWidth()) {
    PToggle("Allow screenshots", s.allowScreenshots == true, { s.onAllowScreenshots?.invoke(it) })
    VSpace(Space.s)
    PText(
        "Codes, passwords, pairing and cameras are always blocked. While this is on, an app that records your screen can see the rest, such as your rooms, your devices and their addresses. Turn it off again when you're done.",
        Patchbay.type.caption, Patchbay.colors.textSecondary,
    )
}

/** Up to four things for the widget; the first one is also what the Quick Settings tile does. */
@Composable
private fun ShortcutsPanel(s: AppSettings, live: LiveHome) = Panel(Modifier.fillMaxWidth()) {
    val c = Patchbay.colors
    val chosen by live.shortcuts.collectAsState()
    val scenes by live.scenes.collectAsState()
    val devices by live.devices.collectAsState()
    val scope = rememberCoroutineScope()
    val keys = chosen.map { it.key }
    val rooms by live.rooms.collectAsState()
    val offered = scenes.map { Shortcut.RunScene(it.id, it.name) } + Shortcut.AllOff +
        rooms.filter { RoomLights(devices, it).all.isNotEmpty() }.map { Shortcut.Room(it, null) } +
        devices.filter { !it.trustChanged && (it.device.kind == DeviceKind.LIGHT || it.device.kind == DeviceKind.PLUG) }.map { Shortcut.Switch(it.device.id, it.device.name, null) }
    PText("Pick up to ${Shortcut.MAX}. The first one is also what the Quick Settings tile does.", Patchbay.type.body, c.textSecondary)
    VSpace(Space.s)
    offered.sortedBy { sc -> keys.indexOf(sc.key).let { if (it < 0) keys.size else it } }.forEach { sc ->
        val at = keys.indexOf(sc.key)
        PToggle(if (at >= 0) "${at + 1}. ${sc.label}" else sc.label, at >= 0, { on -> if (!on || keys.size < Shortcut.MAX) scope.launch { live.setShortcuts(if (on) keys + sc.key else keys - sc.key) } })
    }
    VSpace(Space.m)
    Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
        s.onAddWidget?.let { PButton("Add widget", it, Modifier.weight(1f), ButtonKind.PRIMARY, enabled = keys.isNotEmpty()) }
        s.onAddTile?.let { PButton("Add tile", it, Modifier.weight(1f), enabled = keys.isNotEmpty()) }
    }
    VSpace(Space.s)
    PText("These work whenever this phone is unlocked, without Patchbay's own lock. Anyone who can see your home screen can read their names.", Patchbay.type.caption, c.textSecondary)
}

@Composable
private fun BackgroundPanel(s: AppSettings) {
    if (s.trayMode == null || s.onTrayMode == null) return
    Panel(Modifier.fillMaxWidth()) {
        PToggle(s.backgroundLabel, s.trayMode, s.onTrayMode)
        PText(s.backgroundNote, Patchbay.type.caption, Patchbay.colors.textSecondary)
    }
    VSpace(Space.m)
}

@Composable
private fun AboutPanels(s: AppSettings) {
    val c = Patchbay.colors
    Panel(Modifier.fillMaxWidth()) {
        PText("Patchbay ${s.version}", Patchbay.type.bodyStrong)
        VSpace(Space.xs)
        PText("Local only: no account, no analytics, no updater, and no connection to anything outside your home network. Devices are reached directly on your Wi-Fi.", Patchbay.type.body, c.textSecondary)
    }
    VSpace(Space.m)
    Panel(Modifier.fillMaxWidth()) {
        Legend("Your data")
        VSpace(Space.xs)
        PText(s.dataLocation, Patchbay.type.mono, c.text)
        VSpace(Space.xs)
        PText(s.dataNote, Patchbay.type.caption, c.textSecondary)
        VSpace(Space.s)
        PText("Encrypted at rest. Key protection: ${s.keyProtection}.", Patchbay.type.caption, c.textSecondary)
    }
    VSpace(Space.m)
    Panel(Modifier.fillMaxWidth()) {
        Legend("Thanks to")
        VSpace(Space.xs)
        PText("Town list: GeoNames, geonames.org, under CC BY 4.0. Patchbay is built with the open-source work below; tap a licence to read it.", Patchbay.type.caption, c.textSecondary)
        for (licence in Licence.entries) {
            var open by rememberSaveable(licence) { mutableStateOf(false) }
            VSpace(Space.m)
            Hairline()
            VSpace(Space.m)
            for (p in PARTS.filter { it.licence == licence }) {
                PText(p.name, Patchbay.type.bodyStrong)
                PText(p.by + (p.where?.let { " · only in the $it app" } ?: ""), Patchbay.type.caption, c.textSecondary)
                VSpace(Space.s)
            }
            PButton(if (open) "Hide" else licence.label, { open = !open })
            if (open) { VSpace(Space.s); PText(licence.text, Patchbay.type.caption, c.textSecondary) }
        }
    }
}

/**
 * One button for the first pass on real devices: copies a report of what each system and device has been doing (settings, counters, the last
 * problems). It has no names, passwords, codes or readings, and it is only copied when asked; you can read it first.
 */
@Composable
private fun DiagnosticsPanel(s: AppSettings, live: LiveHome) {
    val c = Patchbay.colors
    val scope = rememberCoroutineScope()
    var shown by remember { mutableStateOf<String?>(null) }
    val header = listOf("Patchbay ${s.version}", "Key protection: ${s.keyProtection}", "Portable build: ${s.portable}")
    suspend fun report(): String = withContext(Dispatchers.Default) { live.diagnosticsReport(header) }
    @Composable fun ReadFirst() = PButton(if (shown == null) "Read it first" else "Hide", { if (shown == null) scope.launch { shown = report() } else shown = null })
    Panel(Modifier.fillMaxWidth()) {
        PText(
            "Send this report with a line about what you did. It has settings, counters and the last problems: no names, passwords, codes or readings. It goes nowhere unless you send it.",
            Patchbay.type.caption, c.textSecondary,
        )
        VSpace(Space.s)
        Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            s.onShare?.let { share -> PButton("Share report", { scope.launch { share(report()) } }, kind = ButtonKind.PRIMARY) }
            CopyButton("Copy diagnostics") { report() }
            if (s.onShare == null) ReadFirst()
        }
        if (s.onShare != null) { VSpace(Space.s); ReadFirst() }
        shown?.let { text ->
            VSpace(Space.s)
            Column(Modifier.fillMaxWidth().heightIn(max = 280.dp).verticalScroll(rememberScrollState())) {
                PText(text, Patchbay.type.mono, c.textSecondary)
            }
        }
    }
}

/**
 * Losing this phone or laptop should not mean pairing everything again. The backup is one line of text, encrypted with a passphrase typed here
 * (only that opens it), copied to the clipboard when asked and read back from it when asked. Restoring replaces what is saved, so it takes a second tap.
 */
@Composable
private fun BackupPanel(live: LiveHome) {
    val c = Patchbay.colors
    val clipboard = rememberClipboard()
    val scope = rememberCoroutineScope()
    var passphrase by remember { mutableStateOf("") }
    var confirmingRestore by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var failed by remember { mutableStateOf(false) }
    fun show(r: PatchbayResult<String>, success: (String) -> String) {
        failed = r is PatchbayResult.Err
        message = when (r) { is PatchbayResult.Ok -> success(r.value); is PatchbayResult.Err -> r.error.message }
    }
    Panel(Modifier.fillMaxWidth()) {
        PText(
            "An encrypted copy of your devices, pairings, scenes and automations, for a new phone or laptop. Copy it, paste it somewhere safe, and copy it again to restore. Without the passphrase nobody can open it, including you.",
            Patchbay.type.caption, c.textSecondary,
        )
        VSpace(Space.s)
        PField("Passphrase (at least 8 characters)", passphrase, { passphrase = it.filter { ch -> !ch.isISOControl() }.take(128); confirmingRestore = false }, secret = true)
        VSpace(Space.s)
        Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            PButton("Copy backup", {
                scope.launch {
                    val r = live.createBackup(passphrase)
                    if (r is PatchbayResult.Ok) clipboard.write(r.value)
                    show(r) { "Copied. Paste it into a note or a file and keep it somewhere safe." }
                }
            }, enabled = passphrase.length >= 8)
            if (!confirmingRestore) {
                PButton("Restore", { confirmingRestore = true; message = null }, enabled = passphrase.isNotEmpty())
            }
        }
        if (confirmingRestore) {
            VSpace(Space.s)
            PText("This replaces your saved devices, pairings, scenes and automations with the ones in the backup on the clipboard.", Patchbay.type.caption, c.attention)
            VSpace(Space.xs)
            Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                PButton("Confirm restore", {
                    confirmingRestore = false
                    scope.launch { show(live.restoreBackup(clipboard.read(), passphrase)) { it } }
                }, kind = ButtonKind.DESTRUCTIVE)
                PButton("Cancel", { confirmingRestore = false })
            }
        }
        message?.let {
            VSpace(Space.s)
            PText(it, Patchbay.type.caption, if (failed) c.alarm else c.textSecondary)
        }
    }
}

/** The town used for sunrise and sunset. */
@Composable
private fun HomeLocationPanel(live: LiveHome) = Panel(Modifier.fillMaxWidth()) {
    PText("For automations at sunrise and sunset. You pick it here, so Patchbay never needs location access.", Patchbay.type.body, Patchbay.colors.textSecondary)
    VSpace(Space.m)
    LocationPicker(live)
}

/** Alerts (offline, print finished) stay silent between two times; a changed device key still gets through. */
@Composable
private fun QuietHoursPanel(live: LiveHome) {
    val c = Patchbay.colors
    val quiet by live.quietHours.collectAsState()
    val scope = rememberCoroutineScope()
    var from by remember(quiet) { mutableStateOf(quiet?.text()?.substringBefore('-') ?: "22:00") }
    var to by remember(quiet) { mutableStateOf(quiet?.text()?.substringAfter('-') ?: "07:00") }
    var error by remember { mutableStateOf<String?>(null) }
    Panel(Modifier.fillMaxWidth()) {
        PToggle(
            "Quiet hours", quiet != null,
            { on -> scope.launch { live.setQuietHours(if (on) QuietHours.parse("$from-$to") ?: QuietHours(22 * 60, 7 * 60) else null) } },
        )
        VSpace(Space.xs)
        PText("No alerts in these hours, except a changed security key. Everything is still in Activity.", Patchbay.type.caption, c.textSecondary)
        if (quiet != null) {
            VSpace(Space.s)
            Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                TimeField("From", from, { from = it }, Modifier.weight(1f))
                TimeField("Until", to, { to = it }, Modifier.weight(1f))
            }
            error?.let { VSpace(Space.xs); PText(it, Patchbay.type.caption, c.alarm) }
            VSpace(Space.s)
            PButton("Save times", {
                val q = QuietHours.parse("$from-$to")
                if (q == null) error = "Use 24-hour times like 22:00 and 07:00, and make them different"
                else { error = null; scope.launch { live.setQuietHours(q) } }
            })
        }
    }
}
