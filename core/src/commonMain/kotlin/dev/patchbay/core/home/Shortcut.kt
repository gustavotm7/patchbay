package dev.patchbay.core.home

import dev.patchbay.core.model.DeviceId

/**
 * Something that can be done without opening the app, from a home screen widget or the Quick Settings tile: run a scene, switch one light or
 * plug, or switch everything off. Nothing else can be one (no TV power, printer, thermostat or camera).
 */
public sealed interface Shortcut {
    /** How it is saved and named in an intent. */
    public val key: String
    public val label: String

    public data class RunScene(val id: String, override val label: String) : Shortcut { override val key: String get() = "scene:$id" }

    /** [on] is what the device last reported, or null when it hasn't yet. */
    public data class Switch(val device: DeviceId, override val label: String, val on: Boolean?) : Shortcut { override val key: String get() = "device:${device.value}" }

    public data object AllOff : Shortcut {
        override val key: String get() = "all-off"
        override val label: String get() = "All off"
    }

    public companion object { public const val MAX: Int = 4 }
}
