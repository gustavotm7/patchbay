package dev.patchbay.core.adapter.tuya

import dev.patchbay.core.model.Capability
import dev.patchbay.core.model.CapabilityState
import dev.patchbay.core.model.Command
import dev.patchbay.core.model.DeviceKind
import dev.patchbay.core.result.PatchbayError
import dev.patchbay.core.result.PatchbayResult
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull

/** What a Tuya device type may be sent and read (ADR 0007). Implementations are explicit allowlists of data points. */
public interface TuyaProfile {
    public val id: String
    public val label: String
    public val kind: DeviceKind
    public val capabilities: List<Capability>

    /** True when a first reading looks like this device type (used to catch a wrong choice at pairing). */
    public fun recognises(dps: Map<String, JsonPrimitive>): Boolean

    /**
     * The data point numbers this device type uses, or null when they are not known in advance. Devices that must be asked for data points by number ("device22")
     * are asked for these; for null, a set of ranges is tried once and the numbers that answered are remembered.
     */
    public val requestDps: List<String>? get() = null

    /** What to write for [command]. [now] is the last known reading, for what depends on it (a coloured light keeps its brightness in its colour). */
    public fun toDps(command: Command, now: Map<String, JsonPrimitive> = emptyMap()): PatchbayResult<Map<String, JsonPrimitive>>
    public fun states(dps: Map<String, JsonPrimitive>): List<CapabilityState>
}

/**
 * Read-only: connects, reads every data point the device reports and shows them, so the model's real data-point list can be
 * learned without guessing (a robot vacuum's start/pause/dock data points differ per model, and a wrong write moves a motor).
 * Nothing is ever written.
 */
public object TuyaLearnProfile : TuyaProfile {
    override val id: String = "learn"
    override val label: String = "Robot vacuum or other (read-only: shows its data points)"
    override val kind: DeviceKind = DeviceKind.APPLIANCE
    override val capabilities: List<Capability> = emptyList()
    private const val MAX_ENTRIES = 64
    private const val MAX_VALUE = 48

    override fun recognises(dps: Map<String, JsonPrimitive>): Boolean = dps.isNotEmpty()

    override fun toDps(command: Command, now: Map<String, JsonPrimitive>): PatchbayResult<Map<String, JsonPrimitive>> =
        PatchbayResult.Err(PatchbayError.Unsupported("This device is in read-only mode: Patchbay shows its data points but sends it nothing."))

    override fun states(dps: Map<String, JsonPrimitive>): List<CapabilityState> {
        val entries = dps.entries
            .sortedWith(compareBy({ it.key.toIntOrNull() ?: Int.MAX_VALUE }, { it.key }))
            .take(MAX_ENTRIES)
            .associate { (k, v) -> k.take(8) to v.content.filter { !it.isISOControl() }.take(MAX_VALUE) }
        return listOf(CapabilityState.DiagnosticValues("Data points", entries))
    }
}

public object TuyaProfiles {
    public val ALL: List<TuyaProfile> = TuyaBulbProfile.ALL + TuyaLearnProfile
    public fun byId(id: String): TuyaProfile? = ALL.firstOrNull { it.id == id }
    /**
     * The device type for a device that announced itself, from its first reading. Only a clear match becomes a light: data point 1 is also the switch of a
     * plug or the start button of a vacuum, so an unclear device stays read-only and nothing is ever written to it.
     */
    public fun recognise(dps: Map<String, JsonPrimitive>): TuyaProfile {
        fun switch(dp: String) = dps[dp]?.let { !it.isString && it.booleanOrNull != null } == true
        fun number(dp: String) = dps[dp]?.let { !it.isString && it.intOrNull != null } == true
        fun lightMode(dp: String) = dps[dp]?.let { it.isString && (it.content == "white" || it.content == "colour" || it.content.startsWith("scene")) } == true
        return when {
            switch("20") && (lightMode("21") || number("22")) -> TuyaBulbProfile.V2
            switch("1") && lightMode("2") && number("3") -> TuyaBulbProfile.V1
            else -> TuyaLearnProfile
        }
    }

    public fun byLabel(label: String?): TuyaProfile? = ALL.firstOrNull { it.label == label }
}
