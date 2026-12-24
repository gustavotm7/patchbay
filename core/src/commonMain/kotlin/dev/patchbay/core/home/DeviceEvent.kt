package dev.patchbay.core.home

import dev.patchbay.core.model.Capability
import dev.patchbay.core.model.DeviceId

/**
 * Something a device does that can start a scene. Only events Patchbay can see from what the device reports are listed, and only for devices that
 * report the thing involved: power for [TURNED_ON] and [TURNED_OFF], a print job for [PRINT_FINISHED] and [PRINT_FAILED], playback for
 * [STARTED_PLAYING] and [STOPPED_PLAYING], a presence sensor for [SOMEONE_THERE] and [NOBODY_THERE], a thermometer for [WARMER_THAN] and [COLDER_THAN].
 * The last four need a [TriggerDetail].
 */
public enum class DeviceEvent(public val label: String) {
    TURNED_ON("turns on"),
    TURNED_OFF("turns off"),
    PRINT_FINISHED("print finishes"),
    PRINT_FAILED("print fails"),
    STARTED_PLAYING("starts playing"),
    STOPPED_PLAYING("stops playing"),
    SOMEONE_THERE("someone is in the room"),
    NOBODY_THERE("nobody is in the room"),
    WARMER_THAN("gets warmer than"),
    COLDER_THAN("gets colder than"),
    ;

    public val isPresence: Boolean get() = this == SOMEONE_THERE || this == NOBODY_THERE
    public val isTemperature: Boolean get() = this == WARMER_THAN || this == COLDER_THAN

    public companion object {
        /** The events a device with these [capabilities] can produce, in the order the screen offers them. */
        public fun availableFor(capabilities: List<Capability>): List<DeviceEvent> = buildList {
            if (capabilities.any { it is Capability.Power }) { add(TURNED_ON); add(TURNED_OFF) }
            if (capabilities.any { it is Capability.PrintJob }) { add(PRINT_FINISHED); add(PRINT_FAILED) }
            if (capabilities.any { it is Capability.MediaTransport }) { add(STARTED_PLAYING); add(STOPPED_PLAYING) }
            if (capabilities.any { it is Capability.OccupancySensor }) { add(SOMEONE_THERE); add(NOBODY_THERE) }
            if (thermometers(capabilities).isNotEmpty()) { add(WARMER_THAN); add(COLDER_THAN) }
        }

        /** The presence sensors among [capabilities]. */
        public fun presenceSensors(capabilities: List<Capability>): List<String> = capabilities.filterIsInstance<Capability.OccupancySensor>().map { it.sensorName }

        /** The thermometers among [capabilities]: null is the device's own, the others are room sensors. */
        public fun thermometers(capabilities: List<Capability>): List<String?> = buildList {
            if (capabilities.any { it is Capability.Thermostat || it is Capability.TemperatureSensor }) add(null)
            addAll(capabilities.filterIsInstance<Capability.RoomTemperature>().map { it.sensorName })
        }
    }
}

/** Which sensor, and for a temperature the limit in °C. [sensor] is null for the device's own thermometer. */
public data class TriggerDetail(val sensor: String? = null, val celsius: Double? = null) {
    public companion object {
        public const val COLDEST: Double = 5.0
        public const val WARMEST: Double = 35.0

        /** How far a temperature must go back before the same limit counts again, so a reading that wavers around it doesn't start something every time. */
        public const val SWING: Double = 0.5
    }
}

/** "When [deviceName] [event]". [deviceName] is null when the device was forgotten (the automation then does nothing). */
public data class DeviceTrigger(val device: DeviceId, val deviceName: String?, val event: DeviceEvent, val detail: TriggerDetail = TriggerDetail()) {
    /** What has to happen, to follow "When": "Floor lamp turns on", "someone is in Bedroom", "Bedroom gets warmer than 26 °C". */
    public val sentence: String get() = sentence(deviceName ?: "a removed device", event, detail)

    public companion object {
        public fun sentence(deviceName: String, event: DeviceEvent, detail: TriggerDetail): String = when (event) {
            DeviceEvent.SOMEONE_THERE -> "someone is in ${detail.sensor ?: "the room"}"
            DeviceEvent.NOBODY_THERE -> "nobody is in ${detail.sensor ?: "the room"}"
            DeviceEvent.WARMER_THAN, DeviceEvent.COLDER_THAN -> "${detail.sensor ?: deviceName} ${event.label} ${detail.celsius?.let(::degrees) ?: "…"}"
            else -> "$deviceName ${event.label}"
        }

        /** "26 °C", "20.5 °C". */
        public fun degrees(celsius: Double): String = (celsius.toString().removeSuffix(".0")) + "\u00A0°C"
    }
}
