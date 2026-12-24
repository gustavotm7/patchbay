package dev.patchbay.simulators

import dev.patchbay.core.adapter.Pace
import dev.patchbay.core.adapter.PairingPrompt
import dev.patchbay.core.adapter.bambu.BambuAdapter
import dev.patchbay.core.adapter.cast.CastAdapter
import dev.patchbay.core.adapter.kasa.KasaAdapter
import dev.patchbay.core.adapter.tuya.TuyaLocalAdapter
import dev.patchbay.core.discovery.Finding
import dev.patchbay.core.home.LanHome
import dev.patchbay.core.model.Command
import dev.patchbay.core.model.DeviceKind
import dev.patchbay.core.model.Reachability
import dev.patchbay.core.net.NetGuard
import dev.patchbay.core.result.PatchbayResult
import dev.patchbay.core.store.InMemoryHomeStore
import java.io.File
import java.security.KeyStore
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

/**
 * A home having a very bad quarter of a minute: devices drop out, come back and send rubbish while the phone leaves and joins the network, the app is opened and closed,
 * and somebody keeps tapping. Afterwards everything must work as if nothing had happened, with no exception, no lasting connection and no lost device.
 */
class ChaosTest {
    private object Yes : PairingPrompt {
        override suspend fun askForCode(label: String, length: IntRange): String = if (length.last == 16) "0123456789abcdef" else "12345678"
        override suspend fun confirmFingerprint(deviceName: String, sha256: String): Boolean = true
        override suspend fun instruct(message: String) {}
    }

    private fun keystore(name: String) = KeyStore.getInstance("PKCS12").apply {
        File("src/jvmTest/resources/tls/$name").inputStream().use { load(it, "testpass".toCharArray()) }
    }

    @Test
    fun everythingRecoversAndNothingLeaks(): Unit = runBlocking {
        val crashes = CopyOnWriteArrayList<Throwable>()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO + CoroutineExceptionHandler { _, e -> crashes += e })
        val plugs = KasaSimulator("127.0.0.200", "A".repeat(40), alias = "Plug 1").let { listOf(it, KasaSimulator("127.0.0.201", "B".repeat(40), alias = "Plug 2", port = it.port)) }
        val bulbs = TuyaSimulator("127.0.0.202", "bf000000000000000001", "0123456789abcdef", version = "3.3").let { listOf(it, TuyaSimulator("127.0.0.203", "bf000000000000000002", "0123456789abcdef", port = it.port, version = "3.5")) }
        val cast = CastSimulator("127.0.0.204", keystore("device-a.p12"), "testpass".toCharArray())
        val printer = BambuSimulator("127.0.0.205", "0948AD4A0B00001", "12345678", keystore("device-a.p12"), "testpass".toCharArray())
        val guard = NetGuard()
        val pace = Pace()
        val found = listOf(Finding("127.0.0.204", emptySet(), setOf("_googlecast._tcp"), setOf(cast.port), "Speaker", "Nest", null, null, mapOf("_googlecast._tcp" to "9f1c2d3e4b5a69788796a5b4c3d2e1f0")))
        val home = LanHome(
            guard,
            listOf(
                KasaAdapter(guard, scope, KasaAdapter.Config(scanTargets = plugs.map { it.address }, port = plugs[0].port, scanWindowMs = 400, includeLocalBroadcasts = false, ioTimeoutMs = 300, pollIntervalMs = 100, maxBackoffMs = 500), pace = pace),
                TuyaLocalAdapter(guard, TuyaLocalAdapter.Config(port = bulbs[0].port, ioTimeoutMs = 600, pollIntervalMs = 100, maxBackoffMs = 500, scanWindowMs = 300, listenPorts = listOf(0), askTargets = emptyList(), bindLoopbackOnly = true), pace = pace),
                CastAdapter(guard, { found }, CastAdapter.Config(port = cast.port, connectTimeoutMs = 800, heartbeatMs = 300, minEmitGapMs = 0, maxBackoffMs = 500), pace = pace),
                BambuAdapter(guard, BambuAdapter.Config(ssdpTargets = listOf("127.0.0.205"), ssdpPorts = listOf(printer.ssdpPort), mqttPort = printer.mqttPort, scanWindowMs = 400, connectTimeoutMs = 800, idleMs = 500, minEmitGapMs = 0, bindLoopbackOnly = true, notifyPort = 0), pace = pace),
            ),
            scope, null, InMemoryHomeStore(), pace = pace, offlineSettleMs = 200,
        )
        try {
            home.scan()
            for (b in bulbs) assertIs<PatchbayResult.Ok<*>>(home.addManually(TuyaLocalAdapter.ID, b.address, b.deviceId, "Bulb (standard)"))
            home.devices.value.filter { it.needsPairing }.forEach { assertIs<PatchbayResult.Ok<*>>(home.pair(it.device.id, Yes), it.device.name) }
            suspend fun allWell(within: Long) = try {
                withTimeout(within) { while (home.devices.value.any { it.snapshot?.reachability != Reachability.ONLINE }) { cast.pushStatus(); delay(50) } }
            } catch (e: Exception) { throw AssertionError(home.devices.value.joinToString { "${it.device.name}: ${it.snapshot?.reachability}" }, e) }
            allWell(15_000)
            assertEquals(6, home.devices.value.size)

            val r = Random(System.getenv("PATCHBAY_CHAOS_SEED")?.toIntOrNull() ?: 20261224)
            val until = System.nanoTime() + 15_000_000_000
            var connected = true
            var steps = 0
            while (System.nanoTime() < until) {
                steps++
                when (r.nextInt(12)) {
                    0, 1 -> plugs.random(r).let { it.offline = !it.offline }
                    2 -> plugs.random(r).let { it.malformedReplies = !it.malformedReplies }
                    3 -> bulbs.random(r).let { it.offline = !it.offline }
                    4 -> bulbs.random(r).let { it.garbage = !it.garbage }
                    5 -> cast.offline = !cast.offline
                    6 -> cast.garbageFrames = !cast.garbageFrames
                    7 -> { connected = !connected; home.setConnected(connected) }
                    8 -> home.setInFront(r.nextBoolean())
                    9 -> scope.launch { home.scan() }
                    else -> home.devices.value.filter { it.device.kind == DeviceKind.PLUG || it.device.kind == DeviceKind.LIGHT }.randomOrNull(r)?.let { d -> scope.launch { home.send(d.device.id, Command.SetPower(r.nextBoolean())) } }
                }
                delay(r.nextLong(5, 60))
            }
            assertTrue(steps > 200, "$steps steps")

            plugs.forEach { it.offline = false; it.malformedReplies = false }
            bulbs.forEach { it.offline = false; it.garbage = false }
            cast.offline = false; cast.garbageFrames = false
            home.setConnected(false); home.setConnected(true); home.setInFront(true)
            allWell(20_000)
            assertEquals(6, home.devices.value.size)
            assertTrue(home.devices.value.none { it.trustChanged || it.needsPairing })
            for (d in home.devices.value.filter { it.device.kind == DeviceKind.LIGHT }) assertIs<PatchbayResult.Ok<*>>(home.send(d.device.id, Command.SetPower(true)))
            assertEquals(emptyList(), crashes.map { it.toString() })
            // One connection each, however often they were opened; and leaving the network closes them, instead of leaving them for later.
            fun open() = "speaker ${cast.openConnections.get()}, printer ${printer.openConnections.get()}"
            suspend fun settles(on: String) = try { withTimeout(8_000) { while (open() != on) delay(50) } } catch (e: Exception) { throw AssertionError("open: ${open()}", e) }
            settles("speaker 1, printer 1")
            home.setConnected(false)
            settles("speaker 0, printer 0")
        } finally { scope.cancel(); plugs.forEach { it.close() }; bulbs.forEach { it.close() }; cast.close(); printer.close() }
    }
}
