package dev.patchbay.core.home

import dev.patchbay.core.model.DeviceId

/**
 * Something that can be done without opening the app, from a home screen widget or the Quick Settings tile: run a scene, switch one light or
 * plug, switch the lights of a room, or switch everything off. Nothing else can be one (no TV power, printer, thermostat or camera).
 */
public sealed interface Shortcut {
    /** How it is saved and named in an intent. */
    public val key: String
    public val label: String

    /** For something that switches: what was last reported, or null when that isn't known. */
    public val on: Boolean? get() = null

    public data class RunScene(val id: String, override val label: String) : Shortcut { override val key: String get() = "scene:$id" }

    public data class Switch(val device: DeviceId, override val label: String, override val on: Boolean?) : Shortcut { override val key: String get() = "device:${device.value}" }

    /** Every light in a room: off when any is on, otherwise on. */
    public data class Room(val room: String, override val on: Boolean?) : Shortcut {
        override val key: String get() = "room:$room"
        override val label: String get() = "$room lights"
    }

    public data object AllOff : Shortcut {
        override val key: String get() = "all-off"
        override val label: String get() = "All off"
    }

    public companion object { public const val MAX: Int = 4 }
}
