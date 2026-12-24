package dev.patchbay.core.home

import dev.patchbay.core.adapter.ManualAdd
import dev.patchbay.core.adapter.PairingPrompt
import dev.patchbay.core.adapter.StreamLease
import dev.patchbay.core.discovery.Finding
import dev.patchbay.core.model.AdapterId
import dev.patchbay.core.model.Command
import dev.patchbay.core.model.Device
import dev.patchbay.core.model.DeviceId
import dev.patchbay.core.model.DeviceSnapshot
import dev.patchbay.core.model.TrendSource
import dev.patchbay.core.net.NetGuardStats
import dev.patchbay.core.result.PatchbayError
import dev.patchbay.core.result.PatchbayResult
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/** A device on the LAN plus its latest observed state. */
public data class LiveDevice(
    val device: Device,
    val snapshot: DeviceSnapshot?,
    val address: String? = null,
    /** Found, but must be paired (TV prompt, TOFU fingerprint) before it can be observed or controlled. */
    val needsPairing: Boolean = false,
    /** The device presented a different security key than the one you paired. Patchbay has stopped talking to it. */
    val trustChanged: Boolean = false,
)

/** What switching off did: [off] were on and are off now, [failed] didn't answer. */
public data class SwitchedOff(val off: Set<DeviceId>, val failed: Set<DeviceId>)

public enum class ScanState { IDLE, SCANNING, DONE, FAILED }

/** What one system found in the last scan, and what to try if it found nothing. */
public data class AdapterScan(val name: String, val found: Int, val note: String?, val discoverable: Boolean)

/**
 * The real home, as seen from this client: what discovery found and what each device currently reports.
 * Platform-free so the shared UI can use it; implemented by `LanHome` (jvm/android).
 */
public interface LiveHome {
    public val devices: StateFlow<List<LiveDevice>>
    public val scanState: StateFlow<ScanState>
    public val netStats: StateFlow<NetGuardStats>

    /** Everything that answered the last network census (mDNS/SSDP), including devices we don't manage. */
    public val census: StateFlow<List<Finding>>

    /** Last problem worth showing the user (redacted), e.g. "Govee needs UDP port 4002". */
    public val problem: StateFlow<String?>

    /** Per-system results of the last scan, so a missing device can be explained. Empty before the first scan. */
    public val scanReport: StateFlow<List<AdapterScan>>

    /** Clears the problem banner. */
    public fun dismissProblem()

    /**
     * An encrypted copy of the devices, pairings, rooms, scenes, automations and settings, as one line of text, so losing this device does not mean
     * pairing everything again. Only the passphrase opens it (at least 8 characters). Made only when asked; nothing is sent anywhere.
     */
    public suspend fun createBackup(passphrase: String): PatchbayResult<String>

    /**
     * Puts a backup back, replacing what it covers. Returns a sentence saying what was restored. A wrong passphrase or a damaged backup changes nothing.
     * The restored home is used after Patchbay is closed and opened again.
     */
    public suspend fun restoreBackup(text: String, passphrase: String): PatchbayResult<String>

    /**
     * The text behind "Copy diagnostics": what this run knows about each system and device (shapes, counters, masked identifiers, the last few
     * problems), redacted by construction and bounded. [header] is what the app shell knows (version, platform). Builds on this device only.
     */
    public fun diagnosticsReport(header: List<String> = emptyList()): String

    /** Lets the app shell add a block to the diagnostics report for something the home does not own (camera video on Windows). [lines] must hold only shapes and counters. */
    public fun addDiagnosticsSource(name: String, lines: () -> List<String>) {}

    /**
     * Whether this phone or laptop is on a local network at all. While it isn't, nothing is asked, searched for or announced; when it is again, every
     * device is asked at once. Shells that can't tell never call it.
     */
    public fun setConnected(connected: Boolean) {}

    /** Whether someone is looking at Patchbay. Coming to the front asks every device again now; in the background they are asked less often. */
    public fun setInFront(inFront: Boolean) {}

    /** Sends every device its own commands, all devices at the same time. Returns those that didn't take one. */
    public suspend fun sendEach(commands: Map<DeviceId, List<Command>>): Set<DeviceId> =
        atOnce(commands.keys.toList()) { id -> commands.getValue(id).all { send(id, it) is PatchbayResult.Ok } }

    /** What switches itself off, and when (epoch milliseconds). */
    public val offTimers: StateFlow<Map<OffTarget, Long>> get() = NO_TIMERS

    /**
     * Switches [target] off in [minutes], or calls that off with null. It needs Patchbay to be running then, like automations do; at most half an hour late,
     * after that it is dropped and Activity says so. Switching the device off yourself also ends it.
     */
    public suspend fun setOffTimer(target: OffTarget, minutes: Int?) {}

    /** Systems that can be added by typing an address when discovery doesn't find them. */
    public val manualAdd: List<ManualAdd>

    /** Adds a device by LAN address and adapter-specific key, then it pairs like a scanned one. */
    public suspend fun addManually(adapter: AdapterId, address: String, key: String, choice: String? = null): PatchbayResult<DeviceId>

    /** Systems whose waiting devices can all be paired at once with [useKeys]. */
    public val keyLists: Set<AdapterId> get() = emptySet()

    /**
     * Pairs every waiting device that the pasted [text] has a key for, a few at a time, and gives each the name it has there. Devices that are
     * already paired are left alone.
     */
    public suspend fun useKeys(text: String): PatchbayResult<KeysUsed> = PatchbayResult.Err(PatchbayError.Unsupported("nothing here takes a list of keys"))

    /** What changed and when, newest first (bounded). Kept on this device only. */
    public val activity: StateFlow<List<LedgerEntry>>

    /** A short local-time label for an activity entry ("Today 19:30", "Yesterday 08:12", "3 Nov 08:12"). */
    public fun timeLabel(epochMillis: Long): String

    /** The activity as CSV text, for the explicit "Copy as CSV" action. */
    public fun activityCsv(): String

    /** Removes a device and its saved pairing. It reappears on the next scan, unpaired. */
    public suspend fun forget(device: DeviceId)

    /** Removes a device as [forget] does, but only after [graceMillis], so it can be undone with [keep]. Until then it is in [leaving]. */
    public fun forgetSoon(device: DeviceId, graceMillis: Long = 8_000)

    /** Calls off [forgetSoon]. */
    public fun keep(device: DeviceId)

    /** Devices that are about to be removed: screens leave them out. */
    public val leaving: StateFlow<Set<DeviceId>>

    /** Switches off every light and plug that is on, in the whole home or in one [room]. Says which, so it can be undone. */
    public suspend fun allOff(room: String? = null): SwitchedOff

    /** Rooms in use, sorted. A room exists while at least one device is in it. */
    public val rooms: StateFlow<List<String>>

    /** Puts a device in a room (created on first use), or takes it out with null. Invalid names are ignored. */
    public suspend fun assignRoom(device: DeviceId, room: String?)

    public val scenes: StateFlow<List<Scene>>

    /**
     * Saves the current state of the given devices as a scene (replacing one of the same name). With [id], changes that scene instead: devices already
     * in it keep what was saved for them unless [recapture], and new ones are saved as they are now.
     */
    public suspend fun saveScene(name: String, devices: List<DeviceId>, id: String? = null, recapture: Boolean = true): PatchbayResult<Unit>

    /** What the widget and the Quick Settings tile offer, in order. */
    public val shortcuts: StateFlow<List<Shortcut>>

    /** Chooses them by [Shortcut.key], at most [Shortcut.MAX]. */
    public suspend fun setShortcuts(keys: List<String>)

    /** Does what a shortcut says. Answers with a few words, or why it didn't work. Keys that aren't set are refused. */
    public suspend fun runShortcut(key: String): PatchbayResult<String>

    public val automations: StateFlow<List<Automation>>

    /** Schedules a scene, or changes the automation [id]. [days] are ISO weekdays 1 to 7. Runs only while Patchbay is open or in the tray. */
    public suspend fun saveAutomation(
        name: String, sceneId: String, hour: Int, minute: Int, days: Set<Int>, sun: String? = null, offsetMinutes: Int = 0, condition: AutomationCondition? = null,
        id: String? = null,
    ): PatchbayResult<Unit>

    /**
     * Runs a scene whenever [device] does [event] (see [DeviceEvent.availableFor]; room sensors and temperatures also need [detail]). Runs while Patchbay is open, in the tray or watching in the
     * background. Nothing starts within 30 seconds of another automation running, so automations can't start each other. With [id], changes that one.
     */
    public suspend fun saveDeviceAutomation(
        name: String, sceneId: String, device: DeviceId, event: DeviceEvent, condition: AutomationCondition? = null, id: String? = null, detail: TriggerDetail = TriggerDetail(),
    ): PatchbayResult<Unit>

    /** Recent history for the little graphs (a day of temperature, humidity and printer heat). */
    public val trends: TrendSource

    /** The daily window when alerts stay silent, or null for none. */
    public val quietHours: StateFlow<QuietHours?>
    public suspend fun setQuietHours(quiet: QuietHours?)

    /** The home location the owner typed (for sunrise and sunset), or null. */
    public val location: StateFlow<HomeLocation?>

    /** [label] is the town it was picked as, for showing it back. */
    public suspend fun setLocation(latitude: Double, longitude: Double, label: String? = null): PatchbayResult<Unit>

    public val favourites: StateFlow<Set<DeviceId>>

    public suspend fun setFavourite(device: DeviceId, on: Boolean)

    /** Gives a device a name of your own. */
    public suspend fun rename(device: DeviceId, name: String): PatchbayResult<Unit>

    /** Short messages worth interrupting for (a changed security key, a device going offline). The tray shows them as notifications. */
    public val notifications: Flow<String>

    public suspend fun setAutomationEnabled(id: String, enabled: Boolean)

    public suspend fun deleteAutomation(id: String)

    /** Lights whose white colour follows the day. */
    public val adaptive: StateFlow<Set<DeviceId>>

    public suspend fun setAdaptive(device: DeviceId, on: Boolean)

    public val away: StateFlow<AwayState>

    /** Turns away mode on or off. Turning it on switches everything off; [simulate] lights imitate presence in the evening. */
    public suspend fun setAway(active: Boolean, simulate: Set<DeviceId>)

    /** Applies a scene. Fails with a count if some devices didn't respond. */
    public suspend fun runScene(id: String): PatchbayResult<Unit>

    public suspend fun deleteScene(id: String)

    /** Runs discovery on every adapter and the network census. Returns the number of managed devices afterwards. */
    public suspend fun scan(): PatchbayResult<Int>

    /** Runs the adapter's pairing flow through [prompt]; on success the secret and pin are stored encrypted. */
    public suspend fun pair(device: DeviceId, prompt: PairingPrompt): PatchbayResult<Unit>

    /** A handle for playing a camera's stream, issued when the user opens it (ADR 0008). Holds credentials in memory only. */
    public suspend fun streamLease(device: DeviceId): PatchbayResult<StreamLease>

    /** Validates against the device's capabilities, then sends. */
    public suspend fun send(device: DeviceId, command: Command): PatchbayResult<Unit>
}

/** What [LiveHome.useKeys] did: names of the devices now ready, names of those that did not accept their key, and how many keys were for devices not found. */
public data class KeysUsed(val ready: List<String>, val refused: List<String>, val notFound: Int)

/** Does [work] for every device side by side, a bounded number at a time so a big home doesn't flood its Wi-Fi. Returns those for which it answered false. */
internal suspend fun atOnce(devices: List<DeviceId>, work: suspend (DeviceId) -> Boolean): Set<DeviceId> = coroutineScope {
    val gate = Semaphore(DEVICES_AT_ONCE)
    devices.distinct().map { d -> async { gate.withPermit { if (work(d)) null else d } } }.awaitAll().filterNotNull().toSet()
}

private const val DEVICES_AT_ONCE = 8

private val NO_TIMERS: StateFlow<Map<OffTarget, Long>> = MutableStateFlow(emptyMap())

/** One device, or every light in a room. */
public sealed interface OffTarget {
    public data class Device(val id: DeviceId) : OffTarget
    public data class Room(val name: String) : OffTarget
}
