package dev.patchbay.core.adapter

import kotlin.concurrent.Volatile
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withTimeoutOrNull

/**
 * How often devices are asked how they are, shared by every adapter (ADR 0023). Adapters wait with [pause] instead of `delay`, so that
 * [nudge] can end every wait at once: when someone opens the app, a device that stopped answering is asked again now, not when its back-off runs out.
 */
public class Pace {
    private val nudges = MutableStateFlow(0)

    /** True while nobody is looking and nothing depends on quick answers. */
    @Volatile public var slow: Boolean = false

    /** The time between two questions to a device that answers: [normalMs], or longer while [slow]. */
    public fun poll(normalMs: Long): Long = if (slow) maxOf(normalMs, SLOW_MS) else normalMs

    /** Waits [ms], or until [nudge], or until something arrives on [or]. */
    public suspend fun pause(ms: Long, or: ReceiveChannel<Unit>? = null) {
        val seen = nudges.value
        withTimeoutOrNull(ms) { merge(nudges.filter { it != seen }.map { }, or?.receiveAsFlow() ?: emptyFlow()).first() }
    }

    public fun nudge(): Unit = nudges.update { it + 1 }

    public companion object {
        public const val SLOW_MS: Long = 30_000
    }
}
