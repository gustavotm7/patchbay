package dev.patchbay.simulators

import dev.patchbay.core.adapter.Pace
import dev.patchbay.core.adapter.PairingPrompt
import dev.patchbay.core.adapter.androidtv.AndroidTvRemoteAdapter
import dev.patchbay.core.adapter.bambu.BambuAdapter
import dev.patchbay.core.adapter.cast.CastAdapter
import dev.patchbay.core.adapter.govee.GoveeLanAdapter
import dev.patchbay.core.adapter.homekit.HomeKitAdapter
import dev.patchbay.core.adapter.kasa.KasaAdapter
import dev.patchbay.core.adapter.rtsp.RtspCameraAdapter
import dev.patchbay.core.adapter.tuya.TuyaLocalAdapter
import dev.patchbay.core.adapter.webos.WebOsAdapter
import dev.patchbay.core.discovery.Finding
import dev.patchbay.core.discovery.HapAdvert
import dev.patchbay.core.home.LanHome
import dev.patchbay.core.home.LiveDevice
import dev.patchbay.core.model.Celsius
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
            allWell(home, 15_000) { cast.pushStatus() }
            assertEquals(6, home.devices.value.size)

            chaos(
                home, scope,
                listOf(
                    { r -> plugs.random(r).let { it.offline = !it.offline } }, { r -> plugs.random(r).let { it.offline = !it.offline } },
                    { r -> plugs.random(r).let { it.malformedReplies = !it.malformedReplies } },
                    { r -> bulbs.random(r).let { it.offline = !it.offline } }, { r -> bulbs.random(r).let { it.garbage = !it.garbage } },
                    { _ -> cast.offline = !cast.offline }, { _ -> cast.garbageFrames = !cast.garbageFrames },
                ),
            ) { d, r -> if (d.device.kind == DeviceKind.PLUG || d.device.kind == DeviceKind.LIGHT) Command.SetPower(r.nextBoolean()) else null }

            plugs.forEach { it.offline = false; it.malformedReplies = false }
            bulbs.forEach { it.offline = false; it.garbage = false }
            cast.offline = false; cast.garbageFrames = false
            home.setConnected(false); home.setConnected(true); home.setInFront(true)
            allWell(home, 20_000) { cast.pushStatus() }
            assertEquals(6, home.devices.value.size)
            assertTrue(home.devices.value.none { it.trustChanged || it.needsPairing })
            for (d in home.devices.value.filter { it.device.kind == DeviceKind.LIGHT }) assertIs<PatchbayResult.Ok<*>>(home.send(d.device.id, Command.SetPower(true)))
            assertEquals(emptyList(), crashes.map { it.toString() })
            // One connection each, however often they were opened; and leaving the network closes them, instead of leaving them for later.
            fun open() = "speaker ${cast.openConnections.get()}, printer ${printer.openConnections.get()}"
            settles("speaker 1, printer 1", ::open)
            home.setConnected(false)
            settles("speaker 0, printer 0", ::open)
        } finally { scope.cancel(); plugs.forEach { it.close() }; bulbs.forEach { it.close() }; cast.close(); printer.close() }
    }

    /** The other half: a TV, a thermostat, a Google TV used as a remote, a camera and a Govee light. */
    @Test
    fun theTvThermostatRemoteCameraAndLampRecoverToo(): Unit = runBlocking {
        val crashes = CopyOnWriteArrayList<Throwable>()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO + CoroutineExceptionHandler { _, e -> crashes += e })
        val tv = WebOsSimulator("127.0.0.211", keystore("device-a.p12"), "testpass".toCharArray())
        val thermostat = HomeKitSimulator("127.0.0.212")
        val remote = AndroidTvSimulator("127.0.0.213", keystore("tv-a.p12"), "testpass".toCharArray())
        val camera = RtspSimulator("127.0.0.214", "patch", "s3cret!pw")
        val lamp = GoveeSimulator("127.0.0.215", "1F:80:C5:32:32:36:72:4E", "H6076", replyPort = 0)
        val guard = NetGuard()
        val pace = Pace()
        val seen = CastAdapter.CastFinder {
            listOf(
                Finding("127.0.0.212", emptySet(), setOf("_hap._tcp"), setOf(thermostat.port), "Hallway", "ecobee Premium", null, HapAdvert(thermostat.port, thermostat.accessoryId, 9, true)),
                Finding("127.0.0.213", emptySet(), setOf("_androidtvremote2._tcp"), setOf(remote.remotePort), "Google TV", "Chromecast", null),
            )
        }
        val govee = GoveeLanAdapter(
            guard, scope,
            GoveeLanAdapter.Config(
                scanTargets = listOf("127.0.0.215"), listenPort = 0, bindLoopbackOnly = true, scanPort = lamp.scanPort, commandPort = lamp.commandPort,
                scanWindowMs = 400, statusTimeoutMs = 300, pollIntervalMs = 100, maxBackoffMs = 500, minCommandGapMs = 20,
            ),
            pace = pace,
        )
        lamp.replyPort = (govee.start() as PatchbayResult.Ok).value
        val home = LanHome(
            guard,
            listOf(
                govee,
                WebOsAdapter(guard, WebOsAdapter.Config(ssdpTargets = listOf("127.0.0.211"), ssdpPort = tv.ssdpPort, wssPort = tv.wssPort, scanWindowMs = 500, replyTimeoutMs = 800, pairingTimeoutMs = 3_000, pollIntervalMs = 100, maxBackoffMs = 500, bindLoopbackOnly = true, wolTargets = listOf("127.0.0.211"), wolPort = tv.wolPort), pace = pace),
                HomeKitAdapter(guard, seen, HomeKitAdapter.Config(connectTimeoutMs = 800, ioTimeoutMs = 1_500, pollIntervalMs = 100, maxBackoffMs = 500), pace = pace),
                AndroidTvRemoteAdapter(guard, seen, AndroidTvRemoteAdapter.Config(pairingPort = remote.pairingPort, remotePort = remote.remotePort, connectTimeoutMs = 800, silentMs = 400, maxBackoffMs = 500), pace = pace),
                RtspCameraAdapter(guard, RtspCameraAdapter.Config(port = camera.port, connectTimeoutMs = 500, pollIntervalMs = 100, maxBackoffMs = 500), pace = pace),
            ),
            scope, null, InMemoryHomeStore(), pace = pace, offlineSettleMs = 200,
        )
        val answers = object : PairingPrompt {
            var asked = 0
            override suspend fun askForCode(label: String, length: IntRange): String = when {
                "TV" in label -> { withTimeout(3_000) { while (remote.displayedCode == null) delay(10) }; remote.displayedCode!! }
                "setup code" in label.lowercase() || "HomeKit" in label -> "314-15-926"
                else -> if (asked++ == 0) "patch" else "s3cret!pw"
            }
            override suspend fun confirmFingerprint(deviceName: String, sha256: String): Boolean = true
            override suspend fun instruct(message: String) {}
        }
        try {
            home.scan()
            assertIs<PatchbayResult.Ok<*>>(home.addManually(RtspCameraAdapter.ID, "127.0.0.214", "Front door"))
            home.devices.value.filter { it.needsPairing }.forEach { d -> home.pair(d.device.id, answers).let { assertIs<PatchbayResult.Ok<*>>(it, "${d.device.name}: $it") } }
            allWell(home, 15_000)
            assertEquals(5, home.devices.value.size, home.devices.value.joinToString { it.device.name })

            chaos(
                home, scope,
                listOf(
                    { _ -> tv.offline = !tv.offline; tv.dropConnections() }, { _ -> tv.dropConnections() },
                    { _ -> thermostat.offline = !thermostat.offline }, { _ -> thermostat.dropConnections() },
                    { _ -> remote.offline = !remote.offline; remote.dropConnections() }, { _ -> remote.badLength = !remote.badLength },
                    { _ -> camera.offline = !camera.offline }, { _ -> camera.garbage = !camera.garbage },
                    { _ -> lamp.offline = !lamp.offline }, { _ -> lamp.malformedReplies = !lamp.malformedReplies },
                ),
            ) { d, r ->
                when (d.device.kind) {
                    DeviceKind.LIGHT -> Command.SetPower(r.nextBoolean())
                    DeviceKind.TV -> Command.SetVolume(r.nextInt(0, 30))
                    DeviceKind.THERMOSTAT -> Command.SetSetpoints(Celsius(r.nextInt(16, 22).toDouble()), null)
                    else -> null
                }
            }

            tv.offline = false; thermostat.offline = false; remote.offline = false; remote.badLength = false
            camera.offline = false; camera.garbage = false; lamp.offline = false; lamp.malformedReplies = false
            home.setConnected(false); home.setConnected(true); home.setInFront(true)
            allWell(home, 20_000)
            assertEquals(5, home.devices.value.size)
            assertTrue(home.devices.value.none { it.trustChanged || it.needsPairing }, home.devices.value.joinToString { "${it.device.name} trust=${it.trustChanged} pair=${it.needsPairing}" })
            assertIs<PatchbayResult.Ok<*>>(home.send(home.devices.value.single { it.device.kind == DeviceKind.TV && it.device.vendor == "LG" }.device.id, Command.SetVolume(7)))
            assertEquals(7, tv.volume)
            assertEquals(emptyList(), crashes.map { it.toString() })
            fun open() = "tv ${tv.openConnections.get()}, thermostat ${thermostat.openConnections.get()}, remote ${remote.openConnections.get()}"
            settles("tv 1, thermostat 1, remote 1", ::open)
            home.setConnected(false)
            settles("tv 0, thermostat 0, remote 0", ::open)
            settles("camera 0") { "camera ${camera.openConnections.get()}" }
        } finally { scope.cancel(); govee.close(); tv.close(); thermostat.close(); remote.close(); camera.close(); lamp.close() }
    }

    /** A quarter of a minute of [breaks] in random order, mixed with the phone coming and going, searches, and [command]s from someone who keeps tapping. */
    private suspend fun chaos(home: LanHome, scope: CoroutineScope, breaks: List<(Random) -> Unit>, command: (LiveDevice, Random) -> Command?) {
        val r = Random(System.getenv("PATCHBAY_CHAOS_SEED")?.toIntOrNull() ?: 20261224)
        val until = System.nanoTime() + 15_000_000_000
        var connected = true
        var steps = 0
        while (System.nanoTime() < until) {
            steps++
            when (val n = r.nextInt(breaks.size + 5)) {
                in breaks.indices -> breaks[n](r)
                breaks.size -> { connected = !connected; home.setConnected(connected) }
                breaks.size + 1 -> home.setInFront(r.nextBoolean())
                breaks.size + 2 -> scope.launch { home.scan() }
                else -> home.devices.value.randomOrNull(r)?.let { d -> command(d, r)?.let { c -> scope.launch { home.send(d.device.id, c) } } }
            }
            delay(r.nextLong(5, 60))
        }
        assertTrue(steps > 200, "$steps steps")
    }

    private suspend fun allWell(home: LanHome, within: Long, meanwhile: () -> Unit = {}) = try {
        withTimeout(within) { while (home.devices.value.any { it.snapshot?.reachability != Reachability.ONLINE }) { meanwhile(); delay(50) } }
    } catch (e: Exception) { throw AssertionError(home.devices.value.joinToString { "${it.device.name}: ${it.snapshot?.reachability}" }, e) }

    private suspend fun settles(on: String, now: () -> String) =
        try { withTimeout(8_000) { while (now() != on) delay(50) } } catch (e: Exception) { throw AssertionError("open: ${now()}", e) }
}
