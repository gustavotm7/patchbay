package dev.patchbay.simulators

import dev.patchbay.core.adapter.PairingPrompt
import dev.patchbay.core.adapter.cast.CastAdapter
import dev.patchbay.core.adapter.homekit.HomeKitAdapter
import dev.patchbay.core.adapter.kasa.KasaAdapter
import dev.patchbay.core.discovery.Finding
import dev.patchbay.core.discovery.HapAdvert
import dev.patchbay.core.home.AutomationCondition
import dev.patchbay.core.home.DeviceEvent
import dev.patchbay.core.home.LanHome
import dev.patchbay.core.home.OffTarget
import dev.patchbay.core.home.TriggerDetail
import dev.patchbay.core.model.CapabilityState
import dev.patchbay.core.model.Command
import dev.patchbay.core.model.DeviceKind
import dev.patchbay.core.model.Reachability
import dev.patchbay.core.net.NetGuard
import dev.patchbay.core.result.PatchbayResult
import dev.patchbay.core.store.InMemoryHomeStore
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

/** A thermostat with a room sensor starting scenes, and things that switch themselves off. */
class SensorsAndTimersTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val ecobee = HomeKitSimulator("127.0.0.220")
    private val fan = KasaSimulator("127.0.0.221", "F".repeat(40), alias = "Fan")
    private val store = InMemoryHomeStore()
    private val guard = NetGuard()
    @Volatile private var now = 1_800_000_000_000L
    private var home = open()

    private fun open(): LanHome = LanHome(
        guard,
        listOf(
            HomeKitAdapter(guard, CastAdapter.CastFinder { listOf(Finding("127.0.0.220", emptySet(), setOf("_hap._tcp"), setOf(ecobee.port), "Hallway", "ecobee", null, HapAdvert(ecobee.port, ecobee.accessoryId, 9, true))) }, HomeKitAdapter.Config(connectTimeoutMs = 1_000, ioTimeoutMs = 2_000, pollIntervalMs = 60, maxBackoffMs = 300)),
            KasaAdapter(guard, scope, KasaAdapter.Config(scanTargets = listOf("127.0.0.221"), port = fan.port, scanWindowMs = 400, includeLocalBroadcasts = false, ioTimeoutMs = 300, pollIntervalMs = 60, maxBackoffMs = 300)),
        ),
        scope, null, store, clock = { now },
    )

    private object Prompt : PairingPrompt {
        override suspend fun askForCode(label: String, length: IntRange): String = "314-15-926"
        override suspend fun confirmFingerprint(deviceName: String, sha256: String): Boolean = true
        override suspend fun instruct(message: String) {}
    }

    @AfterTest
    fun tearDown() { scope.cancel(); ecobee.close(); fan.close() }

    private val thermostat get() = home.devices.value.single { it.device.kind == DeviceKind.THERMOSTAT }
    private val plug get() = home.devices.value.single { it.device.kind == DeviceKind.PLUG }
    private suspend fun until(what: String, ok: () -> Boolean) = try { withTimeout(8_000) { while (!ok()) delay(20) } } catch (e: Exception) { throw AssertionError("never: $what; ${home.activity.value.take(5)}", e) }
    private fun runs(name: String) = home.activity.value.filter { it.deviceName == "Automation: $name" }.map { it.event }

    /** A scene "Fan on" that is saved while the fan runs. */
    private suspend fun ready(): String {
        fan.on = true
        home.scan()
        assertIs<PatchbayResult.Ok<*>>(home.pair(thermostat.device.id, Prompt))
        until("both answer") { home.devices.value.all { it.snapshot?.reachability == Reachability.ONLINE } }
        assertIs<PatchbayResult.Ok<*>>(home.saveScene("Fan on", listOf(plug.device.id)))
        fan.on = false
        until("the fan is off") { plug.snapshot?.state<CapabilityState.PowerState>()?.on == false }
        return home.scenes.value.single().id
    }

    @Test
    fun someoneInARoomStartsASceneOnceAndLeavingStartsAnother(): Unit = runBlocking {
        val scene = ready()
        val id = thermostat.device.id
        assertIs<PatchbayResult.Err>(home.saveDeviceAutomation("Bad", scene, id, DeviceEvent.SOMEONE_THERE))
        assertIs<PatchbayResult.Err>(home.saveDeviceAutomation("Bad", scene, id, DeviceEvent.SOMEONE_THERE, detail = TriggerDetail("Cellar")))
        assertIs<PatchbayResult.Ok<*>>(home.saveDeviceAutomation("Welcome", scene, id, DeviceEvent.SOMEONE_THERE, detail = TriggerDetail("Bedroom")))
        assertIs<PatchbayResult.Ok<*>>(home.saveDeviceAutomation("Empty", scene, id, DeviceEvent.NOBODY_THERE, AutomationCondition(whileAway = true), detail = TriggerDetail("Bedroom")))
        assertEquals("someone is in Bedroom", home.automations.value.first().trigger!!.sentence)
        delay(300)
        assertEquals(emptyList(), runs("Welcome"))

        ecobee.bedroomOccupied = true
        until("the fan is on") { fan.on }
        assertEquals(listOf("Running scene Fan on because someone is in Bedroom"), runs("Welcome"))
        delay(400)
        assertEquals(1, runs("Welcome").size, "being there is not arriving again")
        ecobee.bedroomOccupied = false
        until("the other one was looked at") { runs("Empty").isNotEmpty() }
        assertTrue(runs("Empty").single().startsWith("Not run: nobody is in Bedroom, but it "), runs("Empty").toString())
    }

    @Test
    fun aTemperatureLimitCountsOncePerCrossingAndSurvivesARestart(): Unit = runBlocking {
        val scene = ready()
        val id = thermostat.device.id
        for (bad in listOf(null, 4.5, 60.0, Double.NaN)) assertIs<PatchbayResult.Err>(home.saveDeviceAutomation("Bad", scene, id, DeviceEvent.WARMER_THAN, detail = TriggerDetail("Bedroom", bad)))
        ecobee.bedroomTemp = 25.0
        assertIs<PatchbayResult.Ok<*>>(home.saveDeviceAutomation("Warm", scene, id, DeviceEvent.WARMER_THAN, detail = TriggerDetail("Bedroom", 26.0)))
        assertIs<PatchbayResult.Ok<*>>(home.saveDeviceAutomation("Hall cold", scene, id, DeviceEvent.COLDER_THAN, detail = TriggerDetail(null, 18.0)))
        delay(300)
        suspend fun reads(t: Double) { ecobee.bedroomTemp = t; until("it reads $t") { thermostat.snapshot?.state<CapabilityState.RoomTemperatureReading>()?.temperature?.value == t }; delay(150) }
        reads(26.0)
        assertEquals(0, runs("Warm").size, "26 is not warmer than 26")
        reads(26.1)
        until("it ran") { runs("Warm").size == 1 }
        // Wavering around the limit is one crossing; cooling down and warming up again is another.
        reads(25.9); reads(26.2); reads(25.8); reads(26.1)
        assertEquals(1, runs("Warm").size)
        reads(25.4); reads(26.3)
        until("it ran again") { runs("Warm").size == 2 }
        assertEquals("Running scene Fan on because Bedroom gets warmer than 26\u00A0°C", runs("Warm").first())
        ecobee.currentTemp = 17.0
        until("the thermostat's own thermometer") { runs("Hall cold").size == 1 }

        home = open()
        assertEquals(listOf(TriggerDetail("Bedroom", 26.0), TriggerDetail(null, 18.0)), home.automations.value.map { it.trigger!!.detail })
        val atStart = runs("Warm").size
        until("the thermostat is back") { thermostat.snapshot?.reachability == Reachability.ONLINE }
        delay(300)
        assertEquals(atStart, runs("Warm").size, "warm already when Patchbay started is not getting warm")
    }

    @Test
    fun aTimerSwitchesOffOnceEvenAfterARestartButNotHoursLate(): Unit = runBlocking {
        ready(); fan.on = true
        until("the fan is on") { plug.snapshot?.state<CapabilityState.PowerState>()?.on == true }
        val target = OffTarget.Device(plug.device.id)
        home.setOffTimer(target, 30)
        now += 29 * 60_000L; home.tickTimers(); delay(150)
        assertTrue(fan.on)
        home = open() // closed and opened in between
        assertEquals(setOf<OffTarget>(target), home.offTimers.value.keys)
        until("the fan answers") { plug.snapshot?.reachability == Reachability.ONLINE }
        now += 2 * 60_000L; home.tickTimers()
        until("the fan is off") { !fan.on }
        assertTrue(home.offTimers.value.isEmpty())
        until("it is in Activity") { home.activity.value.any { it.deviceName == "Fan" && it.event == "Switched off by its timer" } }

        // Switched off by hand: the timer is over, so switching it on again is safe.
        home.send(plug.device.id, Command.SetPower(true)); home.setOffTimer(target, 15)
        home.send(plug.device.id, Command.SetPower(false))
        assertTrue(home.offTimers.value.isEmpty())

        // Asleep through it: too late is too late, and it says so.
        home.send(plug.device.id, Command.SetPower(true)); home.setOffTimer(target, 15)
        now += 3 * 3_600_000L; home.tickTimers(); delay(200)
        assertTrue(fan.on && home.offTimers.value.isEmpty())
        assertTrue(home.activity.value.any { it.event.startsWith("Not switched off by its timer") })
    }
}
