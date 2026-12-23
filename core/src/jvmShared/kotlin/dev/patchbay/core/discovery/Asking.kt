package dev.patchbay.core.discovery

import kotlinx.coroutines.delay

/**
 * How a search asks. Wi-Fi delivers multicast and broadcast without acknowledging or repeating them, and access points hold them back for sleeping
 * devices, so a question asked once is often never heard. Every search asks [TIMES] times, spread out, and then leaves the network alone.
 */
internal object Asking {
    const val TIMES: Int = 3
    private const val GAP_MS = 800L

    /** Calls [ask] with 0, 1 and 2, pausing in between. Run it beside the listener and cancel it when the search ends. */
    suspend fun repeatedly(ask: suspend (attempt: Int) -> Unit) {
        repeat(TIMES) { attempt ->
            if (attempt > 0) delay(GAP_MS)
            ask(attempt)
        }
    }
}
