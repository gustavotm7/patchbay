package dev.patchbay.simulators

import dev.patchbay.core.adapter.Pace
import dev.patchbay.core.adapter.kasa.KasaAdapter
import dev.patchbay.core.home.LanHome
import dev.patchbay.core.model.CapabilityState
import dev.patchbay.core.model.Command
import dev.patchbay.core.model.Reachability
import dev.patchbay.core.net.NetGuard
import dev.patchbay.core.result.PatchbayResult
import java.util.concurrent.CopyOnWriteArrayList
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

/** Leaving home, coming back, sleeping and opening the app: what is asked, what is shown and what is announced (ADR 0023). Real waiting times. */
class ComingAndGoingTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private fun plug(i: Int, port: Int) = KasaSimulator("127.0.0.${180 + i}", "8006ABCDEF$i".padEnd(40, '0'), alias = "Plug $i", port = port)
    private val plugs = plug(0, 0).let { first -> listOf(first) + (1 until 4).map { plug(it, first.port) } }
    private val pace = Pace()
    @Volatile private var now = 1_800_000_000_000L
    private val guard = NetGuard()
    private val home = LanHome(
        guard,
        listOf(
            KasaAdapter(
                guard, scope,
                KasaAdapter.Config(scanTargets = plugs.map { it.address }, port = plugs[0].port, scanWindowMs = 500, includeLocalBroadcasts = false, pollIntervalMs = 100, maxBackoffMs = 60_000, ioTimeoutMs = 200),
                pace = pace,
            ),
        ),
        scope, null, null, clock = { now }, pace = pace, offlineSettleMs = 600,
    )
    private val said = CopyOnWriteArrayList<String>()

    @AfterTest
    fun tearDown() { scope.cancel(); plugs.forEach { it.close() } }

    private suspend fun ready() {
        scope.launch { home.notifications.collect { said += it } }
        home.scan()
        everyone(Reachability.ONLINE)
        assertEquals(plugs.size, home.devices.value.size)
    }

    private suspend fun everyone(r: Reachability) = withTimeout(8_000) { while (home.devices.value.any { it.snapshot?.reachability != r }) delay(20) }

    @Test
    fun leavingHomeIsQuietAndComingBackIsImmediate(): Unit = runBlocking {
        ready()
        home.setConnected(false)
        plugs.forEach { it.offline = true }
        everyone(Reachability.OFFLINE)
        val asked = plugs.sumOf { it.received.size }
        assertIs<PatchbayResult.Err>(home.send(home.devices.value.first().device.id, Command.SetPower(true)))
        delay(1_500)
        assertEquals(asked, plugs.sumOf { it.received.size }, "nothing is asked while away")
        assertEquals(emptyList(), said.toList())
        assertTrue(home.activity.value.none { "offline" in it.event }, home.activity.value.toString())

        plugs.forEach { it.offline = false }
        home.setConnected(true)
        withTimeout(1_500) { while (home.devices.value.any { it.snapshot?.reachability != Reachability.ONLINE }) delay(10) }
        assertTrue(home.activity.value.none { "online" in it.event })
    }

    @Test
    fun onAnotherWifiNothingIsAnnouncedEither(): Unit = runBlocking {
        ready()
        home.setConnected(false)
        plugs.forEach { it.offline = true }
        delay(200)
        home.setConnected(true) // somebody else's network: nobody answers
        everyone(Reachability.OFFLINE)
        delay(900)
        assertEquals(emptyList(), said.toList())
    }

    @Test
    fun aPowerCutIsOneMessageAndAHiccupIsNone(): Unit = runBlocking {
        ready()
        plugs.forEach { it.offline = true }
        everyone(Reachability.OFFLINE)
        withTimeout(5_000) { while (said.isEmpty()) delay(20) }
        delay(800)
        assertEquals(1, said.size, said.toString())
        assertTrue(said.single().startsWith("4 devices stopped answering: "), said.single())
        assertEquals(4, home.activity.value.count { it.event == "Went offline" })
        plugs.forEach { it.offline = false }
        home.setInFront(true)
        everyone(Reachability.ONLINE)
        assertEquals(4, home.activity.value.count { it.event == "Back online" })
    }

    @Test
    fun openingTheAppAsksAgainInsteadOfWaitingOutTheBackOff(): Unit = runBlocking {
        ready()
        plugs[0].offline = true
        val id = home.devices.value.first { it.address == plugs[0].address }.device.id
        fun reach() = home.devices.value.first { it.device.id == id }.snapshot?.reachability
        withTimeout(8_000) { while (reach() != Reachability.OFFLINE) delay(20) }
        delay(6_000) // by now the next try is many seconds away
        plugs[0].offline = false
        home.setInFront(true)
        withTimeout(1_000) { while (reach() != Reachability.ONLINE) delay(10) }
    }

    @Test
    fun afterSleepingTheOldStateIsNotTrusted(): Unit = runBlocking {
        ready()
        val d = home.devices.value.first()
        val plug = plugs.first { it.address == d.address }
        val wasOn = d.snapshot!!.state<CapabilityState.PowerState>()!!.on
        home.setShortcuts(listOf("device:${d.device.id.value}"))
        delay(100)
        // Frozen for three hours; meanwhile somebody pressed the button. The app has not heard about it yet when the widget is tapped.
        pace.slow = true
        plug.on = !wasOn
        now += 3 * 3_600_000L
        assertIs<PatchbayResult.Ok<String>>(home.runShortcut("device:${d.device.id.value}"))
        assertEquals(wasOn, plug.on, "switched from what the plug is now, not from what it was")
        assertTrue(said.isEmpty())
    }

    @Test
    fun aDozingPhoneStillNoticesWhatHappenedMeanwhile(): Unit = runBlocking {
        ready()
        val asleep = home.devices.value.first().let { d -> plugs.first { it.address == d.address } }
        val dead = plugs.first { it !== asleep }
        fun lines() = home.activity.value.map { it.deviceName to it.event }
        // Five minutes of doze while it watches in the background: one plug is switched on, another loses power.
        pace.slow = true
        delay(300)
        asleep.on = true; dead.offline = true
        now += 5 * 60_000L
        home.setInFront(true)
        withTimeout(8_000) { while (said.isEmpty()) delay(20) }
        assertEquals(listOf("${dead.alias} stopped answering."), said.toList())
        assertTrue(lines().any { it.first == asleep.alias && it.second.startsWith("Turned on") }, lines().toString())
        // After a night, the same change is old news.
        asleep.on = false
        now += 9 * 3_600_000L
        val before = lines().size
        home.setInFront(true)
        withTimeout(5_000) { while (home.devices.value.first { it.device.name == asleep.alias }.snapshot?.let { it.reachability == Reachability.ONLINE && it.state<CapabilityState.PowerState>()?.on == false } != true) delay(20) }
        assertEquals(before, lines().size, lines().toString())
    }

    @Test
    fun inTheBackgroundDevicesAreAskedLessOften(): Unit = runBlocking {
        ready()
        home.setInFront(false)
        assertTrue(pace.slow)
        delay(300)
        val before = plugs.sumOf { it.received.size }
        delay(1_000)
        assertEquals(before, plugs.sumOf { it.received.size })
        home.setInFront(true)
        assertFalse(pace.slow)
        delay(500)
        assertTrue(plugs.sumOf { it.received.size } > before + 8)
    }
}
