package dev.patchbay.simulators

import dev.patchbay.core.net.NetGuard
import dev.patchbay.core.result.PatchbayResult
import java.io.File
import java.security.KeyStore
import java.util.concurrent.atomic.AtomicInteger
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

/**
 * Giving up on a connection at the very moment it succeeds (the app is closed, the phone leaves the network) must not leave it open. Coroutines drop the result
 * of a cancelled `withContext`, so without care the device would keep a connection nobody knows of. Cancelled at many different moments of the handshake.
 */
class CancelledConnectTest {
    private fun keystore(name: String) = KeyStore.getInstance("PKCS12").apply {
        File("src/jvmTest/resources/tls/$name").inputStream().use { load(it, "testpass".toCharArray()) }
    }

    @Test
    fun aConnectionCancelledWhileItOpensIsClosed(): Unit = runBlocking {
        val sim = CastSimulator("127.0.0.210", keystore("device-a.p12"), "testpass".toCharArray())
        val guard = NetGuard()
        val to = (guard.address("127.0.0.210") as PatchbayResult.Ok).value
        val r = Random(5)
        val kept = AtomicInteger()
        try {
            repeat(150) {
                val scope = CoroutineScope(Dispatchers.Default)
                scope.launch { (guard.connectTls(to, sim.port, null, "speaker") as? PatchbayResult.Ok)?.let { kept.incrementAndGet(); it.value.close() } }
                delay(r.nextLong(0, 14))
                scope.cancel()
            }
            assertTrue(kept.get() < 150, "none was cancelled in time: nothing was tested")
            try { withTimeout(6_000) { while (sim.openConnections.get() > 0) delay(20) } } catch (e: Exception) { throw AssertionError("${sim.openConnections.get()} connections left open", e) }
        } finally { sim.close() }
    }
}
