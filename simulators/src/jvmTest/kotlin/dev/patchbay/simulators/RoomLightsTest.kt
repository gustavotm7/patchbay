package dev.patchbay.simulators

import dev.patchbay.core.adapter.tuya.TuyaLocalAdapter
import dev.patchbay.core.home.LanHome
import dev.patchbay.core.home.RoomLights
import dev.patchbay.core.home.Shortcut
import dev.patchbay.core.net.NetGuard
import dev.patchbay.core.result.PatchbayResult
import dev.patchbay.core.store.InMemoryHomeStore
import kotlin.system.measureTimeMillis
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
import kotlinx.serialization.json.JsonPrimitive

/** Six simulated Tuya bulbs in one room, controlled as one: found, set up with one paste, switched, dimmed and used by a scene and a shortcut. */
class RoomLightsTest {
    private val key = "0123456789abcdef"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val bulbs = buildList<TuyaSimulator> { repeat(6) { i -> add(TuyaSimulator("127.0.0.${190 + i}", id(i), key, port = firstOrNull()?.port ?: 0, version = if (i % 2 == 0) "3.3" else "3.4")) } }
    private val guard = NetGuard()
    private val adapter = TuyaLocalAdapter(guard, TuyaLocalAdapter.Config(port = bulbs[0].port, ioTimeoutMs = 900, pollIntervalMs = 200, maxBackoffMs = 1_000))
    private val home = LanHome(guard, listOf(adapter), scope, null, InMemoryHomeStore())

    private fun id(i: Int) = "bf00000000000000000$i"
    private fun lights() = RoomLights(home.devices.value, "Den")

    @AfterTest
    fun tearDown() { scope.cancel(); bulbs.forEach { it.close() } }

    private suspend fun ready() {
        bulbs.forEachIndexed { i, b -> assertIs<PatchbayResult.Ok<*>>(home.addManually(TuyaLocalAdapter.ID, b.address, id(i), "Bulb (standard)")) }
        val list = bulbs.indices.joinToString(",", "[", "]") { """{"id":"${id(it)}","key":"$key","name":"Den lamp $it"}""" }
        assertEquals(6, (home.useKeys(list) as PatchbayResult.Ok).value.ready.size)
        home.devices.value.forEach { home.assignRoom(it.device.id, "Den") }
        until("all answer") { lights().answering.size == 6 }
    }

    private suspend fun until(what: String, ok: () -> Boolean) {
        try { withTimeout(8_000) { while (!ok()) delay(20) } } catch (e: Exception) { throw AssertionError("never happened: $what", e) }
    }

    @Test
    fun aRoomIsSwitchedAndDimmedAsOne(): Unit = runBlocking {
        ready()
        assertEquals(emptySet(), home.sendEach(lights().power(false)))
        assertTrue(bulbs.all { it.dps["20"] == JsonPrimitive(false) })
        until("all shown off") { lights().lit.isEmpty() }
        // With everything off, choosing a brightness switches the room on at that level.
        assertEquals(emptySet(), home.sendEach(lights().brightness(100)))
        assertTrue(bulbs.all { it.dps["20"] == JsonPrimitive(true) && it.dps["22"] == JsonPrimitive(1000) }, bulbs.map { it.dps }.toString())
        // With one on, only that one is dimmed.
        home.sendEach(lights().power(false))
        until("all shown off again") { lights().lit.isEmpty() }
        home.sendEach(lights().power(true).filterKeys { it == adapter.idOf(id(2)) })
        until("one on") { lights().lit.size == 1 }
        assertEquals(setOf(adapter.idOf(id(2))), lights().brightness(1).keys)
        assertEquals(setOf(adapter.idOf(id(2))), lights().white(2_000).keys)
    }

    @Test
    fun oneDeadLightHoldsNobodyUp(): Unit = runBlocking {
        ready()
        assertIs<PatchbayResult.Ok<*>>(home.saveScene("Evening", home.devices.value.map { it.device.id }))
        home.sendEach(lights().power(false))
        bulbs[0].offline = true
        val scene = home.scenes.value.single()
        val took = measureTimeMillis { assertIs<PatchbayResult.Err>(home.runScene(scene.id)) }
        assertTrue(bulbs.drop(1).all { it.dps["20"] == JsonPrimitive(true) })
        // One light is given up on after its first unanswered command (0.9 s here); one after the other this took many times that.
        assertTrue(took < 3_000, "$took ms")
        until("the dead light is seen as offline") { lights().answering.size == 5 }
        assertEquals(5, lights().power(false).size, "a light known to be out of reach isn't asked")
    }

    @Test
    fun aRoomShortcutTurnsTheRoomOffThenOn(): Unit = runBlocking {
        ready()
        home.setShortcuts(listOf("room:Den"))
        until("shortcut") { home.shortcuts.value == listOf(Shortcut.Room("Den", true)) }
        assertEquals("Den lights: off", (home.runShortcut("room:Den") as PatchbayResult.Ok).value)
        assertTrue(bulbs.all { it.dps["20"] == JsonPrimitive(false) })
        assertEquals("Den lights: on", (home.runShortcut("room:Den") as PatchbayResult.Ok).value)
        assertTrue(bulbs.all { it.dps["20"] == JsonPrimitive(true) })
        home.devices.value.forEach { home.assignRoom(it.device.id, null) }
        until("a room that is gone takes its shortcut with it") { home.shortcuts.value.isEmpty() }
    }

    private fun TuyaLocalAdapter.idOf(device: String) = home.devices.value.map { it.device.id }.single { it.value.endsWith(device) }
}
