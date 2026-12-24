package dev.patchbay.simulators

import dev.patchbay.core.adapter.PairingPrompt
import dev.patchbay.core.adapter.tuya.TuyaLocalAdapter
import dev.patchbay.core.home.KeysUsed
import dev.patchbay.core.home.LanHome
import dev.patchbay.core.model.Capability
import dev.patchbay.core.model.Command
import dev.patchbay.core.model.DeviceKind
import dev.patchbay.core.model.Reachability
import dev.patchbay.core.net.NetGuard
import dev.patchbay.core.result.PatchbayResult
import dev.patchbay.core.store.InMemoryHomeStore
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import kotlin.concurrent.thread
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonPrimitive

/** From a broadcast on the LAN to a light that switches, with only the local key typed in. */
class TuyaDiscoveryTest {
    private val devId = "bf1234567890abcdef12"
    private val key = "0123456789abcdef"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val bulb = TuyaSimulator("127.0.0.170", devId, key, version = "3.4")
    private val port = DatagramSocket(InetSocketAddress(InetAddress.getLoopbackAddress(), 0)).use { it.localPort }
    private val guard = NetGuard()
    private val store = InMemoryHomeStore()
    private val adapter = TuyaLocalAdapter(
        guard,
        TuyaLocalAdapter.Config(
            port = bulb.port, ioTimeoutMs = 800, pollIntervalMs = 100, maxBackoffMs = 400, scanWindowMs = 900, listenPorts = listOf(port), askTargets = emptyList(), bindLoopbackOnly = true,
        ),
    )
    private val home = LanHome(guard, listOf(adapter), scope, null, store)

    /** The plain form, which needs no codec here; the sealed forms are checked against the reference library's bytes in core. */
    private val announcer = DatagramSocket(InetSocketAddress(InetAddress.getByName("127.0.0.170"), 0)).also { s ->
        thread(isDaemon = true) {
            val b = """{"ip":"192.168.77.77","gwId":"$devId","version":"3.4"}""".toByteArray()
            while (!s.isClosed) { runCatching { s.send(DatagramPacket(b, b.size, InetAddress.getLoopbackAddress(), port)) }; Thread.sleep(100) }
        }
    }

    private object Prompt : PairingPrompt {
        override suspend fun askForCode(label: String, length: IntRange): String = "0123456789abcdef"
        override suspend fun confirmFingerprint(deviceName: String, sha256: String): Boolean = false
        override suspend fun instruct(message: String) {}
    }

    @AfterTest
    fun tearDown() { announcer.close(); bulb.close(); scope.cancel() }

    @Test
    fun aLightIsFoundOnceAndBecomesALightWhenPaired(): Unit = runBlocking {
        home.scan()
        val found = home.devices.value.single()
        assertEquals("127.0.0.170", found.address, "the sender's address, not the one it claims")
        assertTrue(found.needsPairing)
        assertEquals(DeviceKind.UNKNOWN, found.device.kind)

        assertIs<PatchbayResult.Ok<Unit>>(home.pair(found.device.id, Prompt))
        val paired = home.devices.value.single()
        assertFalse(paired.needsPairing)
        assertEquals(DeviceKind.LIGHT, paired.device.kind)
        assertTrue(Capability.Power in paired.device.capabilities)
        assertIs<PatchbayResult.Ok<Unit>>(home.send(found.device.id, Command.SetPower(false)))
        assertEquals(JsonPrimitive(false), bulb.dps["20"])

        home.scan()
        assertEquals(DeviceKind.LIGHT to "bulb-v2", store.devices().single().let { it.kind to it.model }, "still a light after a restart")
        assertEquals(1, home.devices.value.size)
        assertEquals(DeviceKind.LIGHT, home.devices.value.single().device.kind)
    }

    @Test
    fun onePastePairsAndNamesWhatIsWaitingAndSaysWhatIsMissing(): Unit = runBlocking {
        home.scan()
        val id = home.devices.value.single().device.id
        assertIs<PatchbayResult.Err>(home.useKeys("hello"))
        val wrong = home.useKeys("""[{"id":"$devId","key":"fedcba9876543210","name":"Lamp"}]""")
        assertEquals(KeysUsed(emptyList(), listOf("Tuya device"), 0), (wrong as PatchbayResult.Ok).value)
        assertTrue(home.devices.value.single().needsPairing)

        val list = """[{"id":"$devId","key":"$key","name":"Living room lamp (left)"},{"id":"bf00000000000000000000","key":"0123456789abcdef","name":"Elsewhere"}]"""
        assertEquals(KeysUsed(listOf("Living room lamp left"), emptyList(), 1), (home.useKeys(list) as PatchbayResult.Ok).value)
        assertFalse(home.devices.value.single().needsPairing)
        assertEquals("Living room lamp left", store.devices().single { it.id == id }.name)
        // Again: nothing is waiting, nothing changes.
        assertEquals(KeysUsed(emptyList(), emptyList(), 1), (home.useKeys(list) as PatchbayResult.Ok).value)
    }

    @Test
    fun aForgedAnnouncementDoesNotMoveALightThatAnswers(): Unit = runBlocking {
        home.scan()
        assertIs<PatchbayResult.Ok<Unit>>(home.pair(home.devices.value.single().device.id, Prompt))
        withTimeout(5_000) { while (home.devices.value.single().snapshot?.reachability != Reachability.ONLINE) delay(20) }
        announcer.close()
        DatagramSocket(InetSocketAddress(InetAddress.getByName("127.0.0.171"), 0)).use { s ->
            val b = """{"gwId":"$devId","version":"3.4"}""".toByteArray()
            thread(isDaemon = true) { while (!s.isClosed) { runCatching { s.send(DatagramPacket(b, b.size, InetAddress.getLoopbackAddress(), port)) }; Thread.sleep(50) } }
            home.scan()
        }
        assertEquals("127.0.0.170", home.devices.value.single().address)
        assertEquals("127.0.0.170", store.devices().single().address)
        assertIs<PatchbayResult.Ok<Unit>>(home.send(home.devices.value.single().device.id, Command.SetPower(false)))
    }

    @Test
    fun somethingThatIsNotClearlyALightIsNeverWrittenTo(): Unit = runBlocking {
        bulb.dps.clear(); bulb.dps["1"] = JsonPrimitive(false); bulb.dps["2"] = JsonPrimitive("smart")
        home.scan()
        val id = home.devices.value.single().device.id
        assertIs<PatchbayResult.Ok<Unit>>(home.pair(id, Prompt))
        assertEquals(DeviceKind.APPLIANCE, home.devices.value.single().device.kind)
        assertIs<PatchbayResult.Err>(home.send(id, Command.SetPower(true)))
        assertEquals(JsonPrimitive(false), bulb.dps["1"])
    }
}
