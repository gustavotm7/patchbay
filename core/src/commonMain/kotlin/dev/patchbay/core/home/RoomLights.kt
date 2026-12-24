package dev.patchbay.core.home

import dev.patchbay.core.model.Capability
import dev.patchbay.core.model.CapabilityState
import dev.patchbay.core.model.Command
import dev.patchbay.core.model.DeviceId
import dev.patchbay.core.model.DeviceKind
import dev.patchbay.core.model.Kelvin
import dev.patchbay.core.model.Percent
import dev.patchbay.core.model.Reachability
import kotlin.math.roundToInt

/**
 * The lights of one room as if they were one light: what they show together, and which commands each needs for something to happen to all of them.
 * Lights that don't answer are left out of the commands, so one that is switched off at the wall doesn't make every change fail.
 */
public class RoomLights(devices: List<LiveDevice>, public val room: String) {
    public val all: List<LiveDevice> = devices.filter { it.device.kind == DeviceKind.LIGHT && it.device.roomId?.value == room && !it.needsPairing && !it.trustChanged }
    public val answering: List<LiveDevice> = all.filter { it.snapshot?.reachability == Reachability.ONLINE }
    public val lit: List<LiveDevice> = answering.filter { it.snapshot?.state<CapabilityState.PowerState>()?.on == true }

    /** The average brightness of the lights that are on, or null when none is or none can say. */
    public val level: Int? = lit.mapNotNull { it.snapshot?.state<CapabilityState.BrightnessState>()?.level?.value }.takeIf { it.isNotEmpty() }?.average()?.roundToInt()?.coerceIn(1, 100)
    public val canDim: Boolean = answering.any { it.device.capability<Capability.Brightness>() != null }
    public val canWhite: Boolean = answering.any { it.device.capability<Capability.ColourTemperature>() != null }

    public fun power(on: Boolean): Map<DeviceId, List<Command>> = answering.associate { it.device.id to listOf(Command.SetPower(on)) }

    /** Dims the lights that are on. With none on, all of them come on at that level. */
    public fun brightness(level: Int): Map<DeviceId, List<Command>> =
        adjust { if (it.device.capability<Capability.Brightness>() == null) null else Command.SetBrightness(Percent(level.coerceIn(1, 100).toDouble())) }

    /** Each light as close to [kelvin] as it goes. */
    public fun white(kelvin: Int): Map<DeviceId, List<Command>> =
        adjust { d -> d.device.capability<Capability.ColourTemperature>()?.let { Command.SetColourTemperature(Kelvin(kelvin.coerceIn(it.warmest.value, it.coolest.value))) } }

    private fun adjust(change: (LiveDevice) -> Command?): Map<DeviceId, List<Command>> =
        (lit.ifEmpty { answering }).associate { d -> d.device.id to listOfNotNull(if (lit.isEmpty()) Command.SetPower(true) else null, change(d)) }.filterValues { it.isNotEmpty() }
}

/** Which room a device is probably in, from its name: "Living room lamp left" is in the living room. */
public object RoomGuess {
    /** Offered to a home that has no rooms yet, and recognised in names. */
    public val COMMON: List<String> = listOf("Living room", "Bedroom", "Kitchen", "Office", "Hallway", "Bathroom")
    private val ALSO = listOf("Dining room", "Guest room", "Kids room", "Laundry room", "Family room", "Garage", "Basement", "Attic", "Entrance", "Stairs", "Patio", "Balcony", "Garden", "Closet")
    private val separators = Regex("[^\\p{L}\\p{N}]+")

    /** The longest room whose words are in [name] in that order, preferring the owner's own [rooms] ("Guest bedroom" beats "Bedroom"). Null when no room is named. */
    public fun of(name: String, rooms: List<String>): String? {
        val words = words(name)
        fun best(of: List<String>) = of.filter { r -> words(r).let { w -> w.isNotEmpty() && words.windowed(w.size).any { it == w } } }.maxByOrNull { it.length }
        val own = best(rooms); val other = best(COMMON + ALSO)
        return if (own != null && (other == null || own.length >= other.length)) own else other
    }

    private fun words(s: String): List<String> = s.lowercase().split(separators).filter { it.isNotEmpty() }
}
