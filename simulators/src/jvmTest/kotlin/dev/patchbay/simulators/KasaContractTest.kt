package dev.patchbay.simulators

import dev.patchbay.core.adapter.PairingPrompt
import dev.patchbay.core.adapter.kasa.KasaAdapter
import dev.patchbay.core.model.Capability
import dev.patchbay.core.model.CapabilityState
import dev.patchbay.core.model.Command
import dev.patchbay.core.model.DeviceId
import dev.patchbay.core.model.DeviceKind
import dev.patchbay.core.model.Percent
import dev.patchbay.core.model.Reachability
import dev.patchbay.core.net.NetGuard
import dev.patchbay.core.result.PatchbayError
import dev.patchbay.core.result.PatchbayResult
import dev.patchbay.core.result.errorOrNull
import dev.patchbay.core.result.getOrNull
import java.net.InetAddress
import java.net.ServerSocket
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

/** Contract test: the real KasaAdapter against simulated plugs over real loopback UDP and TCP. */
class KasaContractTest {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val guard = NetGuard()
    private lateinit var adapter: KasaAdapter
    private lateinit var lamp: KasaSimulator
    private lateinit var fan: KasaSimulator
    private lateinit var bulb: KasaSimulator
    private lateinit var strip: KasaSimulator

    private val lampKey = "80060000000000000000000000000000000000aa"
    private val fanKey = "80060000000000000000000000000000000000bb"
    private val lampId = KasaAdapter.deviceIdFor(lampKey)

    private val noPrompt = object : PairingPrompt {
        override suspend fun askForCode(label: String, length: IntRange): String? = null
        override suspend fun confirmFingerprint(deviceName: String, sha256: String): Boolean = false
        override suspend fun instruct(message: String) {}
    }

    @BeforeTest
    fun setUp() {
        lamp = KasaSimulator("127.0.0.2", lampKey)
        fan = KasaSimulator("127.0.0.3", fanKey, model = "KP115(US)", alias = "Fan", port = lamp.port)
        bulb = KasaSimulator("127.0.0.4", "80060000000000000000000000000000000000cc", type = "IOT.SMARTBULB", port = lamp.port)
        strip = KasaSimulator("127.0.0.5", "80060000000000000000000000000000000000dd", model = "HS300(US)", outlets = 3, alias = "Strip", port = lamp.port)
        adapter = KasaAdapter(
            guard, scope,
            KasaAdapter.Config(
                scanTargets = listOf("127.0.0.2", "127.0.0.3", "127.0.0.4", "127.0.0.5"), port = lamp.port, includeLocalBroadcasts = false,
                scanWindowMs = 600, ioTimeoutMs = 500, pollIntervalMs = 100, maxBackoffMs = 400,
            ),
        )
    }

    @AfterTest
    fun tearDown() {
        listOf(lamp, fan, bulb, strip).forEach { it.close() }
        scope.cancel()
    }

    private suspend fun discoverAll() = adapter.discover().toList()

    @Test
    fun discoversPlugsAndEveryOutletOfAStripAndSkipsBulbs(): Unit = runBlocking {
        val found = discoverAll().associateBy { it.key }
        assertEquals(setOf(lampKey, fanKey) + (1..3).map { "${strip.deviceId}-$it" }, found.keys)
        val d = found.getValue(lampKey)
        assertEquals("127.0.0.2", d.address)
        assertEquals(DeviceKind.PLUG, d.kind)
        assertEquals("Desk lamp", d.displayName)
        assertEquals("KP115(US)", found.getValue(fanKey).model)
        // The bulb answered but is unsupported, not "malformed".
        assertEquals(0L, adapter.rejectedMessages)
    }

    @Test
    fun pairStoresNoSecret(): Unit = runBlocking {
        val d = discoverAll().first { it.key == lampKey }
        val p = adapter.pair(d, noPrompt).getOrNull()!!
        assertEquals(0, p.secret.size)
        assertEquals(lampId, p.deviceId)
    }

    @Test
    fun powerCommandsSwitchTheRightPlug(): Unit = runBlocking {
        discoverAll()
        assertTrue(adapter.command(lampId, Command.SetPower(true)) is PatchbayResult.Ok)
        assertEquals(true, lamp.on)
        assertEquals(false, fan.on)
        assertEquals(true, adapter.status(lampId).getOrNull()!!.relayOn)
        assertTrue(adapter.command(lampId, Command.SetPower(false)) is PatchbayResult.Ok)
        assertEquals(false, adapter.status(lampId).getOrNull()!!.relayOn)
    }

    @Test
    fun refusedCommandAndUnsupportedCommandsAreErrors(): Unit = runBlocking {
        discoverAll()
        lamp.errCode = -1
        assertIs<PatchbayError.Unreachable>(adapter.command(lampId, Command.SetPower(true)).errorOrNull())
        lamp.errCode = 0
        assertIs<PatchbayError.Unsupported>(adapter.command(lampId, Command.SetVolume(3)).errorOrNull())
        assertIs<PatchbayError.Unreachable>(adapter.command(DeviceId("kasa-unknown"), Command.SetPower(true)).errorOrNull())
    }

    @Test
    fun addByAddressLearnsTheRealIdentityAndWorksWithoutAScan(): Unit = runBlocking {
        val placeholder = adapter.manualDevice("127.0.0.2", "", null).getOrNull()!!
        val resolved = adapter.resolveManual(placeholder).getOrNull()!!
        assertEquals(lampKey, resolved.key)
        assertEquals("Desk lamp", resolved.displayName)
        assertEquals(lampId, adapter.deviceId(resolved))
        assertTrue(adapter.command(lampId, Command.SetPower(true)) is PatchbayResult.Ok)
        assertEquals(true, lamp.on)
        assertIs<PatchbayError.NetGuardDenied>(adapter.manualDevice("8.8.8.8", "", null).errorOrNull())
    }

    @Test
    fun addByAddressExplainsNewerFirmwareVersusWrongAddress(): Unit = runBlocking {
        // 127.0.0.60 answers on the "web port" but not on the Kasa port: the signature of a KLAP-only plug.
        val web = ServerSocket(0, 5, InetAddress.getByName("127.0.0.60"))
        try {
            val klap = KasaAdapter(guard, scope, KasaAdapter.Config(port = lamp.port, webPort = web.localPort, ioTimeoutMs = 500))
            val e1 = klap.resolveManual(klap.manualDevice("127.0.0.60", "", null).getOrNull()!!).errorOrNull()
            assertIs<PatchbayError.Unsupported>(e1)
            assertTrue(e1.message.contains("newer firmware"), e1.message)
            // 127.0.0.61 answers on neither port.
            val e2 = klap.resolveManual(klap.manualDevice("127.0.0.61", "", null).getOrNull()!!).errorOrNull()
            assertIs<PatchbayError.Unreachable>(e2)
            assertTrue(e2.message.contains("Check the IP"), e2.message)
        } finally {
            web.close()
        }
    }

    @Test
    fun aPlugThatMissesTheFirstDatagramIsStillFoundByTheRepeats(): Unit = runBlocking {
        // The simulator ignores the first request it gets, like a plug that missed a broadcast.
        lamp.dropNextUdp = 1
        assertEquals(setOf(lampKey, fanKey) + (1..3).map { "${strip.deviceId}-$it" }, discoverAll().map { it.key }.toSet())
    }

    @Test
    fun restoreWorksWithoutAScan(): Unit = runBlocking {
        assertTrue(adapter.restore(lampId, "127.0.0.2", null) is PatchbayResult.Ok)
        assertTrue(adapter.command(lampId, Command.SetPower(true)) is PatchbayResult.Ok)
        assertTrue(adapter.restore(lampId, "8.8.8.8", null) is PatchbayResult.Err) // NetGuard refuses non-LAN
    }

    @Test
    fun observeReportsOnlineThenBacksOffWhenOffline(): Unit = runBlocking {
        discoverAll()
        lamp.on = true
        val snaps = withTimeout(10_000) {
            val first = adapter.observe(lampId).take(1).toList().single()
            lamp.offline = true
            first to adapter.observe(lampId).take(3).toList()
        }
        assertEquals(Reachability.ONLINE, snaps.first.reachability)
        assertEquals(CapabilityState.PowerState(true), snaps.first.states.single())
        assertEquals(listOf(Reachability.DEGRADED, Reachability.DEGRADED, Reachability.OFFLINE), snaps.second.map { it.reachability })
    }

    @Test
    fun malformedAndOversizeRepliesAreRejectedNotCrashing(): Unit = runBlocking {
        discoverAll()
        lamp.malformedReplies = true
        assertTrue(adapter.status(lampId) is PatchbayResult.Err)
        lamp.malformedReplies = false
        lamp.oversizeFrame = true
        assertIs<PatchbayError.ProtocolViolation>(adapter.status(lampId).errorOrNull())
        lamp.oversizeFrame = false
        assertTrue(adapter.status(lampId) is PatchbayResult.Ok) // still works afterwards
        assertTrue(adapter.rejectedMessages >= 1)
    }

    @Test
    fun everyOutletOfAStripIsItsOwnPlug(): Unit = runBlocking {
        val found = adapter.discover().toList().filter { it.address == strip.address }
        assertEquals(listOf("Strip 1", "Strip 2", "Strip 3"), found.map { it.displayName })
        val ids = found.map { adapter.deviceId(it) }
        assertEquals(3, ids.toSet().size)
        assertEquals(PatchbayResult.Ok(Unit), adapter.command(ids[1], Command.SetPower(true)))
        assertEquals(listOf(false, true, false), strip.outletOn.toList())
        val states = ids.map { id -> adapter.observe(id).take(1).toList().single().state<CapabilityState.PowerState>()!!.on }
        assertEquals(listOf(false, true, false), states)

        // After a restart only the address is known: the first command finds out which outlet is which.
        val again = KasaAdapter(guard, scope, KasaAdapter.Config(port = strip.port, ioTimeoutMs = 1_000))
        again.restore(ids[2], strip.address, null)
        assertEquals(PatchbayResult.Ok(Unit), again.command(ids[2], Command.SetPower(true)))
        assertEquals(listOf(false, true, true), strip.outletOn.toList())
        // Added by its address: one is what was asked for, the others come along.
        val first = (again.resolveManual((again.manualDevice(strip.address, "", null) as PatchbayResult.Ok).value) as PatchbayResult.Ok).value
        assertEquals(listOf("Strip 2", "Strip 3"), again.alsoThere(first).map { it.displayName })
        // Six devices polling one strip share its answers.
        val before = strip.received.size
        ids.forEach { adapter.observe(it).take(1).toList() }
        assertTrue(strip.received.size - before <= 1, "${strip.received.size - before} questions")
    }

    @Test
    fun aDimmerIsALightThatDims(): Unit = runBlocking {
        val dimmer = KasaSimulator("127.0.0.6", "80060000000000000000000000000000000000ee", model = "HS220(US)", alias = "Hall", dimmedTo = 35, port = lamp.port)
        try {
            val d = (adapter.resolveManual((adapter.manualDevice(dimmer.address, "", null) as PatchbayResult.Ok).value) as PatchbayResult.Ok).value
            assertEquals(DeviceKind.LIGHT, d.kind)
            val id = adapter.deviceId(d)
            assertTrue(adapter.capabilities(id).any { it is Capability.Brightness })
            assertEquals(35.0, adapter.observe(id).take(1).toList().single().state<CapabilityState.BrightnessState>()!!.level.value)
            assertEquals(PatchbayResult.Ok(Unit), adapter.command(id, Command.SetBrightness(Percent(60.0))))
            assertEquals(60, dimmer.brightness)
            assertIs<PatchbayError.Unsupported>(adapter.command(lampId.also { adapter.restore(it, lamp.address, null) }, Command.SetBrightness(Percent(60.0))).errorOrNull())
        } finally { dimmer.close() }
    }

    private suspend fun watts(a: KasaAdapter, id: DeviceId): CapabilityState.EnergyReading? = a.observe(id).take(1).toList().single().state<CapabilityState.EnergyReading>()

    @Test
    fun aPlugThatMeasuresSaysWhatItUses(): Unit = runBlocking {
        val iron = KasaSimulator("127.0.0.6", "80060000000000000000000000000000000000ff", model = "KP115(EU)", alias = "Iron", port = lamp.port, meter = "mw")
        val old = KasaSimulator("127.0.0.8", "80060000000000000000000000000000000000fe", model = "HS110(EU)", alias = "Kettle", port = lamp.port, meter = "w")
        val pair = KasaSimulator("127.0.0.9", "80060000000000000000000000000000000000fd", model = "HS300(US)", alias = "Desk", outlets = 2, port = lamp.port, meter = "mw")
        val a = KasaAdapter(guard, scope, KasaAdapter.Config(port = lamp.port, ioTimeoutMs = 1_000, meterIntervalMs = 60_000))
        try {
            suspend fun add(at: String) = (a.resolveManual((a.manualDevice(at, "", null) as PatchbayResult.Ok).value) as PatchbayResult.Ok).value
            val id = a.deviceId(add(iron.address))
            assertTrue(Capability.EnergyMeter in a.capabilities(id))
            assertEquals(CapabilityState.EnergyReading(0.0, 16.323), watts(a, id))
            // Asked again right after it is switched, otherwise only now and then.
            a.command(id, Command.SetPower(true))
            assertEquals(61.753, watts(a, id)!!.watts)
            iron.watts = 1200.0
            repeat(3) { assertEquals(61.753, watts(a, id)!!.watts) }
            assertEquals(2, iron.received.count { "get_realtime" in it })

            old.on = true
            assertEquals(CapabilityState.EnergyReading(61.753, 16.323), watts(a, a.deviceId(add(old.address))))

            val first = add(pair.address); val second = a.alsoThere(first).single()
            pair.outletOn[1] = true
            assertEquals(listOf(0.0, 61.753), listOf(first, second).map { watts(a, a.deviceId(it))!!.watts })

            // One without a meter is never asked.
            val plain = a.deviceId(add(lamp.address))
            assertEquals(null, watts(a, plain))
            assertTrue(lamp.received.none { "get_realtime" in it })
        } finally { iron.close(); old.close(); pair.close() }
    }
}
