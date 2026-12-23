package dev.patchbay.simulators

import dev.patchbay.core.adapter.govee.GoveeLanAdapter
import dev.patchbay.core.home.DeviceEvent
import dev.patchbay.core.home.LanHome
import dev.patchbay.core.home.Shortcut
import dev.patchbay.core.model.CapabilityState
import dev.patchbay.core.model.DeviceId
import dev.patchbay.core.model.Reachability
import dev.patchbay.core.net.NetGuard
import dev.patchbay.core.result.PatchbayResult
import dev.patchbay.core.result.errorOrNull
import dev.patchbay.core.store.InMemoryHomeStore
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

/** What a person does every day and then changes their mind about: room switches, undo, editing, shortcuts. End to end against simulated lights. */
class EverydayUseTest {
    private class Setup(hosts: Pair<String, String>) {
        val lamp = GoveeSimulator(hosts.first, "1F:80:C5:32:32:36:72:4E", "H6076", replyPort = 0)
        val strip = GoveeSimulator(hosts.second, "AA:BB:CC:DD:EE:FF:00:11", "H619A", replyPort = 0, lamp.scanPort, lamp.commandPort)
        val store = InMemoryHomeStore()
        private val scopes = ArrayList<CoroutineScope>()
        private val adapters = ArrayList<GoveeLanAdapter>()

        fun open(): LanHome {
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO).also { scopes += it }
            val guard = NetGuard()
            val adapter = GoveeLanAdapter(
                guard, scope,
                GoveeLanAdapter.Config(
                    scanTargets = listOf(lamp.address, strip.address), listenPort = 0, bindLoopbackOnly = true,
                    scanPort = lamp.scanPort, commandPort = lamp.commandPort, scanWindowMs = 500, statusTimeoutMs = 400, pollIntervalMs = 100, minCommandGapMs = 20,
                ),
            )
            adapters += adapter
            val port = (adapter.start() as PatchbayResult.Ok).value
            lamp.replyPort = port; strip.replyPort = port
            return LanHome(guard, listOf(adapter), scope, null, store)
        }

        fun stop() { adapters.forEach { it.close() }; scopes.forEach { it.cancel() }; adapters.clear(); scopes.clear() }
        fun close() { adapters.forEach { it.close() }; scopes.forEach { it.cancel() }; lamp.close(); strip.close() }
    }

    private fun LanHome.device(id: DeviceId) = devices.value.first { it.device.id == id }
    private fun LanHome.on(id: DeviceId) = device(id).snapshot?.state<CapabilityState.PowerState>()?.on
    private suspend fun until(what: String, condition: () -> Boolean) = withTimeout(8_000) { while (!condition()) delay(30) }.also { check(condition()) { what } }
    private suspend fun LanHome.ready() { scan(); until("online") { devices.value.size == 2 && devices.value.all { it.snapshot?.reachability == Reachability.ONLINE } } }

    @Test
    fun aRoomSwitchesOffAloneAndSaysWhichSoItCanBeUndone(): Unit = runBlocking {
        val s = Setup("127.0.0.60" to "127.0.0.61")
        try {
            s.lamp.on = true; s.strip.on = true
            val home = s.open(); home.ready()
            val (lamp, strip) = home.devices.value.map { it.device.id }.sortedBy { it.value != home.devices.value.first { d -> d.device.model == "H6076" }.device.id.value }
            until("both on") { home.on(lamp) == true && home.on(strip) == true }
            home.assignRoom(lamp, "Den")

            val r = home.allOff("Den")
            assertEquals(setOf(lamp), r.off); assertTrue(r.failed.isEmpty())
            until("the lamp is off") { !s.lamp.on }
            assertTrue(s.strip.on, "a light in another room stays on")
            assertTrue(home.allOff("Nowhere").off.isEmpty())
        } finally { s.close() }
    }

    @Test
    fun removingWaitsAndCanBeCalledOff(): Unit = runBlocking {
        val s = Setup("127.0.0.62" to "127.0.0.63")
        try {
            val home = s.open(); home.ready()
            val id = home.devices.value.first().device.id
            home.forgetSoon(id, 400)
            assertEquals(setOf(id), home.leaving.value)
            home.keep(id); delay(700)
            assertTrue(home.leaving.value.isEmpty() && home.devices.value.any { it.device.id == id })

            home.forgetSoon(id, 200)
            until("it is gone") { home.devices.value.none { it.device.id == id } && home.leaving.value.isEmpty() }
        } finally { s.close() }
    }

    @Test
    fun editingASceneKeepsWhatWasSavedUnlessAskedToTakeItAfresh(): Unit = runBlocking {
        val s = Setup("127.0.0.64" to "127.0.0.65")
        try {
            s.lamp.on = true; s.strip.on = false
            val home = s.open(); home.ready()
            val lamp = home.devices.value.first { it.device.model == "H6076" }.device.id
            val strip = home.devices.value.first { it.device.model == "H619A" }.device.id
            until("lamp on") { home.on(lamp) == true && home.on(strip) == false }
            home.saveScene("Evening", listOf(lamp)); home.saveScene("Other", listOf(strip))
            val id = home.scenes.value.first { it.name == "Evening" }.id
            assertIs<PatchbayResult.Ok<Unit>>(home.saveAutomation("At seven", id, 19, 0, (1..7).toSet()))

            s.lamp.on = false; until("lamp off") { home.on(lamp) == false }
            assertIs<PatchbayResult.Ok<Unit>>(home.saveScene("Movie", listOf(lamp, strip), id, recapture = false))
            assertEquals(listOf("Movie", "Other"), home.scenes.value.map { it.name }, "an edited scene keeps its place")
            assertEquals("Movie", home.automations.value.single().sceneName, "its automations show the new name at once")
            home.runScene(id); until("the saved 'on' was kept") { s.lamp.on }

            s.lamp.on = false; until("lamp off again") { home.on(lamp) == false }
            home.saveScene("Movie", listOf(lamp), id, recapture = true)
            s.lamp.on = true; until("lamp on again") { home.on(lamp) == true }
            home.runScene(id); until("now it was saved as off") { !s.lamp.on }

            assertTrue(home.saveScene("other", listOf(lamp), id).errorOrNull()!!.message.contains("already called"))
            assertTrue(home.saveScene("X", listOf(lamp), "gone").errorOrNull() != null)
        } finally { s.close() }
    }

    @Test
    fun editingAnAutomationReplacesItAndKeepsItSwitchedOff(): Unit = runBlocking {
        val s = Setup("127.0.0.66" to "127.0.0.67")
        try {
            val home = s.open(); home.ready()
            val lamp = home.devices.value.first().device.id
            home.saveScene("Evening", listOf(lamp)); val scene = home.scenes.value.single().id
            home.saveAutomation("First", scene, 19, 0, (1..7).toSet()); home.saveAutomation("Second", scene, 20, 0, setOf(1))
            val id = home.automations.value.first().id
            home.setAutomationEnabled(id, false)

            assertIs<PatchbayResult.Ok<Unit>>(home.saveDeviceAutomation("Changed", scene, lamp, DeviceEvent.TURNED_OFF, id = id))
            assertEquals(listOf("Changed", "Second"), home.automations.value.map { it.name })
            assertTrue(!home.automations.value.first().enabled && home.automations.value.first().trigger != null)
            assertIs<PatchbayResult.Ok<Unit>>(home.saveAutomation("Back", scene, 7, 5, setOf(6), id = id))
            assertTrue(home.automations.value.first().let { it.trigger == null && it.hour == 7 && it.days == setOf(6) })
            assertTrue(home.saveAutomation("Lost", scene, 7, 5, setOf(6), id = "gone").errorOrNull() != null)
            assertEquals(2, home.automations.value.size)
        } finally { s.close() }
    }

    @Test
    fun aShortcutWorksInAnAppThatWasJustStartedAndOnlyIfItWasSet(): Unit = runBlocking {
        val s = Setup("127.0.0.68" to "127.0.0.69")
        try {
            s.lamp.on = false
            val first = s.open(); first.ready()
            val lamp = first.devices.value.first { it.device.model == "H6076" }.device.id
            first.saveScene("Evening", listOf(lamp)); val scene = first.scenes.value.single().id
            val keys = listOf("device:${lamp.value}", "scene:$scene", "all-off", "device:unknown", "x")
            first.setShortcuts(keys)
            until("listed") { first.shortcuts.value.size == 3 }

            s.stop()
            val second = s.open() // as when a widget starts the app: nothing has reported yet
            val r = second.runShortcut("device:${lamp.value}")
            assertTrue((r as PatchbayResult.Ok).value.endsWith(": on"), r.value)
            until("the lamp is on") { s.lamp.on }
            assertTrue(second.runShortcut("scene:nope").errorOrNull() != null)
            assertTrue(second.runShortcut("device:other").errorOrNull() != null)

            second.setShortcuts(listOf("all-off"))
            assertTrue(second.runShortcut("device:${lamp.value}").errorOrNull() != null, "one that was taken off no longer works")
            until("only all off is left") { second.shortcuts.value == listOf(Shortcut.AllOff) }
        } finally { s.close() }
    }
}
