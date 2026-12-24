package dev.patchbay.core.adapter

import dev.patchbay.core.model.AdapterId
import dev.patchbay.core.model.Capability
import dev.patchbay.core.model.Command
import dev.patchbay.core.model.ControlPath
import dev.patchbay.core.model.DeviceId
import dev.patchbay.core.model.DeviceKind
import dev.patchbay.core.model.DeviceSnapshot
import dev.patchbay.core.model.EpochMillis
import dev.patchbay.core.model.StreamProtocol
import dev.patchbay.core.result.PatchbayError
import dev.patchbay.core.result.PatchbayResult
import kotlinx.coroutines.flow.Flow

/**
 * The contract every device adapter implements (brief §3). Adapters get all their sockets from
 * NetGuard (Phase 1), treat everything a device sends as untrusted, and convert units to SI at
 * this boundary. Each adapter has a simulator in `:simulators` and a contract test against it.
 */
public interface DeviceAdapter {
    public val id: AdapterId

    /** True when a device must be paired (TV prompt, access code, TOFU) before [observe]/[command] work. */
    public val requiresPairing: Boolean get() = false

    /** True when a paired device presented a different security key than the one pinned at pairing (ADR 0005). Cheap; no I/O. */
    public fun trustChanged(device: DeviceId): Boolean = false

    /** Plain name for this system in scan results ("Govee lights"). */
    public val systemName: String get() = id.value

    /** What to try when a scan of this system finds nothing. Shown on the Network screen. */
    public val discoveryNote: String? get() = null

    /** False for systems that never announce themselves (cameras): they are added by address instead. */
    public val discoverable: Boolean get() = true

    /**
     * Completes a manual add once the address is known, by asking the device who it is. The default accepts [found] as is.
     * Adapters that can learn the real identity (a Kasa plug's device ID and name) override this. May touch the network.
     */
    public suspend fun resolveManual(found: DiscoveredDevice): PatchbayResult<DiscoveredDevice> = PatchbayResult.Ok(found)

    /** What else is behind the address of a device that was just added by hand (the other outlets of a strip). Opens no connection. */
    public fun alsoThere(found: DiscoveredDevice): List<DiscoveredDevice> = emptyList()

    /** Non-null when a device can be added by typing its address, for networks where discovery fails. */
    public val manualAdd: ManualAdd? get() = null

    /**
     * Builds the [DiscoveredDevice] for a manual add: the LAN [address] and an adapter-specific [key]
     * (a serial number, say). Validates both; opens no connection. Pairing proceeds as for a scanned device.
     */
    public fun manualDevice(address: String, key: String, choice: String? = null): PatchbayResult<DiscoveredDevice> =
        PatchbayResult.Err(PatchbayError.Unsupported("this system can't be added by address"))

    /** True when each device needs its own key and the owner can paste them all at once ([readKeys]). */
    public val takesKeyList: Boolean get() = false

    /** The keys in a [text] the owner pasted. Opens no connection. */
    public fun readKeys(text: String): PatchbayResult<List<PastedKey>> = PatchbayResult.Err(PatchbayError.Unsupported("this system has no list of keys"))

    /** Finds candidate devices on the LAN. The flow completes when the scan window ends. */
    public fun discover(): Flow<DiscoveredDevice>

    /**
     * Pairs with a discovered device. Interactive steps (on-screen PIN, access code, TOFU
     * fingerprint confirmation) go through [prompt]; secrets returned in [Pairing] are stored
     * encrypted by the caller and never logged.
     */
    public suspend fun pair(device: DiscoveredDevice, prompt: PairingPrompt): PatchbayResult<Pairing>

    /**
     * Called when the user removes a paired device, before the local pairing is deleted. Adapters whose devices keep a record of
     * us (HomeKit) ask the device to forget us too, so it can be paired again. Best effort: never throws, and the local removal goes ahead regardless.
     */
    public suspend fun unpair(device: DeviceId) {}

    /** The stable [DeviceId] this adapter uses for a discovered device (adapters own their ID scheme). */
    public fun deviceId(found: DiscoveredDevice): DeviceId

    public fun capabilities(device: DeviceId): List<Capability>

    /** What pairing found out the device is, when discovery could not tell: its kind and model. Null when discovery was right. */
    public fun learned(device: DeviceId): Pair<DeviceKind, String>? = null

    /**
     * Re-registers a device known from storage at [address], without a scan. [pairing] is what [pair]
     * returned earlier (secret + pinned fingerprint), or null for adapters that don't pair.
     */
    public fun restore(device: DeviceId, address: String, pairing: Pairing?): PatchbayResult<Unit>

    /**
     * A scan found an already-known device at [found].address, which differs from the address it had (a DHCP change, a router reboot).
     * Re-register it there, keeping its pairing and pinned key; [pairing] is what [pair] returned earlier, or null for adapters that don't pair.
     * The default is [restore] at the new address; adapters whose devices also change port override it.
     */
    public fun relocate(device: DeviceId, found: DiscoveredDevice, pairing: Pairing?): PatchbayResult<Unit> = restore(device, found.address, pairing)

    /**
     * Short facts about how this device has behaved, for the diagnostics report (what it announced, which variant of the protocol worked, the *shape* of what
     * it reports). Plain lines; **never** secrets (keys, codes, passwords, setup codes), never raw payloads, never titles or other content. No network I/O.
     */
    public fun diagnostics(device: DeviceId): List<String> = emptyList()

    /** The same for the adapter as a whole: counters and the last few things it could not make sense of. Same rules as [diagnostics]. */
    public fun adapterDiagnostics(): List<String> = emptyList()

    /** Hot flow of state for a paired device. Reconnects with back-off; never hammers. */
    public fun observe(device: DeviceId): Flow<DeviceSnapshot>

    /** Commands are pre-validated by [dev.patchbay.core.model.CommandValidator]. */
    public suspend fun command(device: DeviceId, command: Command): PatchbayResult<Unit>

    public suspend fun health(device: DeviceId): AdapterHealth
}

/** What discovery learned. Every field came from the network, so every field is untrusted. */
public data class DiscoveredDevice(
    val adapter: AdapterId,
    /** Stable key for this device within the adapter (MAC, serial suffix, HAP id). */
    val key: String,
    val address: String,
    val port: Int?,
    val kind: DeviceKind,
    val vendor: String?,
    val model: String?,
    val displayName: String?,
    val controlPath: ControlPath,
    val seenAt: EpochMillis,
)

public data class Pairing(
    val deviceId: DeviceId,
    /** Opaque secret material (client key, access code, LTPK…). Encrypted at rest; never logged. */
    val secret: ByteArray,
    /** SHA-256 fingerprint of the pinned certificate or key (TOFU), shown at pairing time. */
    val pinnedFingerprint: String?,
) {
    override fun equals(other: Any?): Boolean =
        other is Pairing && other.deviceId == deviceId && other.pinnedFingerprint == pinnedFingerprint &&
            other.secret.contentEquals(secret)

    override fun hashCode(): Int = deviceId.hashCode() * 31 + (pinnedFingerprint?.hashCode() ?: 0)

    override fun toString(): String = "Pairing(deviceId=$deviceId, secret=<redacted>, pinnedFingerprint=$pinnedFingerprint)"
}

/** UI hooks an adapter can use during pairing. Implemented by the app shells. */
public interface PairingPrompt {
    /** Asks for a code shown on the device (TV PIN, HAP setup code, printer access code). Masked input. */
    public suspend fun askForCode(label: String, length: IntRange): String?

    /** Shows the certificate/key fingerprint and asks the user to trust it (TOFU). */
    public suspend fun confirmFingerprint(deviceName: String, sha256: String): Boolean

    /** Tells the user to act on the device (e.g. "Accept the prompt on the TV"). */
    public suspend fun instruct(message: String)
}

public data class AdapterHealth(
    val state: HealthState,
    val lastContact: EpochMillis?,
    val detail: String?,
)

public enum class HealthState { OK, DEGRADED, UNREACHABLE, UNPAIRED, TRUST_CHANGED }

/** What the UI asks for to add a device by address: a title and the label of the adapter-specific key field. */
public data class ManualAdd(
    val adapter: AdapterId,
    val title: String,
    val keyLabel: String,
    /** When not empty, the user picks one (for example a device profile) and it is passed to [DeviceAdapter.manualDevice]. */
    val choices: List<String> = emptyList(),
    /** True when the key field may be left empty (the device supplies its own name). */
    val keyOptional: Boolean = false,
)

/**
 * A short-lived, in-memory handle for playing a device's stream. [url] may carry credentials, so it is held only
 * while the user is watching, never logged, never persisted, never displayed. [toString] redacts it.
 */
public class StreamLease(
    public val url: String,
    public val protocol: StreamProtocol,
    /** The key the device must show before anything is sent to it (hex SHA-256, as pinned at pairing). Encrypted streams always have one. */
    public val pinnedSha256: String? = null,
) {
    init {
        require(protocol != StreamProtocol.RTSPS || pinnedSha256 != null) { "an encrypted stream needs the paired key" }
    }

    override fun toString(): String = "StreamLease(protocol=$protocol, url=<redacted>)"
}

/** Implemented by adapters whose devices can be watched (ADR 0008). */
public interface StreamProvider {
    public fun streamLease(device: DeviceId): PatchbayResult<StreamLease>
}

/** One device's [key] from a pasted list, and what the list calls the device. */
public class PastedKey(public val device: DeviceId, public val key: String, public val name: String?) {
    override fun toString(): String = "PastedKey(redacted)"
}
