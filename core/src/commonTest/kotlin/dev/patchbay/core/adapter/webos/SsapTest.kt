package dev.patchbay.core.adapter.webos

import dev.patchbay.core.adapter.webos.Ssap.Incoming
import dev.patchbay.core.model.RemoteKey
import dev.patchbay.core.result.PatchbayError
import dev.patchbay.core.result.PatchbayResult
import dev.patchbay.core.result.errorOrNull
import dev.patchbay.core.result.getOrNull
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

class SsapTest {
    private fun obj(s: String) = Json.parseToJsonElement(s).jsonObject

    @Test
    fun registerCarriesKeyOnlyWhenKnownAndRequestsMinimalPermissions() {
        val first = obj(Ssap.register(null))
        assertEquals("register", first["type"].toString().trim('"'))
        assertFalse("client-key" in (first["payload"] as JsonObject))
        val again = Ssap.register("abcdef0123456789")
        assertTrue("\"client-key\":\"abcdef0123456789\"" in again)
        // We don't ask for what we don't use: no settings, channels, notifications of others, text input or screen control.
        for (p in listOf("WRITE_SETTINGS", "READ_SETTINGS", "READ_NOTIFICATIONS", "CONTROL_INPUT_TEXT", "CONTROL_DISPLAY", "CONTROL_TV_SCREEN", "READ_TV_CHANNEL_LIST", "APP_TO_APP", "TEST_SECURE", "CLOSE")) assertFalse(p in Ssap.PERMISSIONS, p)
    }

    @Test
    fun requestUrisAreValidated() {
        assertTrue("\"uri\":\"ssap://audio/setVolume\"" in Ssap.setVolume("v1", 12))
        assertFailsWith<IllegalArgumentException> { Ssap.request("x", "audio/setVolume\"injected") }
    }

    @Test
    fun parsesPairingSequence() {
        assertIs<Incoming.Hello>(Ssap.parse("""{"type":"hello","id":"hello","payload":{"protocolVersion":1}}""").getOrNull())
        assertIs<Incoming.PromptShown>(Ssap.parse("""{"type":"response","id":"register_0","payload":{"pairingType":"PROMPT","returnValue":true}}""").getOrNull())
        val reg = Ssap.parse("""{"type":"registered","id":"register_0","payload":{"client-key":"0123456789abcdef0123456789abcdef"}}""").getOrNull()
        assertIs<Incoming.Registered>(reg)
        assertEquals("0123456789abcdef0123456789abcdef", reg.clientKey)
        assertFalse("0123456789abcdef" in reg.toString())
    }

    @Test
    fun rejectsMalformed() {
        listOf("", "[]", "{}", """{"type":1}""",
            """{"type":"registered","payload":{"client-key":"bad key with spaces"}}""", """{"type":"response","payload":[]}""", """{"type":"weird"}""")
            .forEach { assertIs<PatchbayError.ProtocolViolation>(Ssap.parse(it).errorOrNull(), it) }
        // Some sets accept a known key without repeating it.
        assertEquals(null, ((Ssap.parse("""{"type":"registered","payload":{}}""") as PatchbayResult.Ok).value as Ssap.Incoming.Registered).clientKey)
    }

    @Test
    fun volumeShapesOldAndNew() {
        assertEquals(Ssap.VolumeStatus(14, false), Ssap.volume(obj("""{"volume":14,"muted":false,"returnValue":true}""")))
        assertEquals(Ssap.VolumeStatus(9, true), Ssap.volume(obj("""{"volumeStatus":{"volume":9,"muteStatus":true}}""")))
        assertNull(Ssap.volume(obj("""{"volume":"14"}""")))
        assertNull(Ssap.volume(obj("""{"volume":400}""")))
    }

    @Test
    fun powerAndInputs() {
        assertEquals(true, Ssap.powerOn(obj("""{"state":"Active"}""")))
        assertEquals(false, Ssap.powerOn(obj("""{"state":"Active Standby"}""")))
        assertEquals(listOf(Ssap.Input("HDMI_1", "HDMI 1", "com.webos.app.hdmi1"), Ssap.Input("HDMI_2", "PS5", null)), Ssap.inputs(obj("""{"devices":[{"id":"HDMI_1","label":"HDMI 1","appId":"com.webos.app.hdmi1"},{"id":"HDMI_2","label":"PS5"},{"nope":1}]}""")))
    }

    @Test
    fun appsAndKeys() {
        assertEquals(
            listOf(Ssap.App("netflix", "Netflix"), Ssap.App("b", "x".repeat(40))),
            Ssap.apps(obj("""{"launchPoints":[{"id":"netflix","title":" Netflix\n"},{"id":"netflix2","title":"Netflix"},{"id":"a b","title":"Bad id"},{"id":"no.title"},7,{"id":"b","title":"${"x".repeat(90)}"}]}""")),
        )
        assertEquals("netflix", Ssap.foreground(obj("""{"appId":"netflix"}""")))
        assertEquals(null, Ssap.foreground(obj("""{"appId":""}""")))
        // Only the path counts: a reply can't send the keys, or the connection, anywhere else.
        assertEquals("/resources/4f1c/netinput.pointer.sock", Ssap.keySocketPath(obj("""{"socketPath":"wss://203.0.113.9:3001/resources/4f1c/netinput.pointer.sock"}""")))
        for (bad in listOf("""{}""", """{"socketPath":"/x"}""", """{"socketPath":"http://1.2.3.4/x"}""", """{"socketPath":"wss://1.2.3.4"}""", """{"socketPath":"wss://1.2.3.4/x y"}""", """{"socketPath":"wss://1.2.3.4/x\r\nHost: y"}""")) assertEquals(null, Ssap.keySocketPath(obj(bad)), bad)
        assertEquals("type:button\nname:ENTER\n\n", Ssap.press(Ssap.buttonFor(RemoteKey.SELECT)!!))
        assertEquals(setOf(RemoteKey.PLAY_PAUSE, RemoteKey.POWER), RemoteKey.entries.filter { Ssap.buttonFor(it) == null }.toSet())
    }

    @Test
    fun neverThrowsOnMutatedInput() {
        val seed = """{"type":"response","id":"v1","payload":{"volumeStatus":{"volume":9,"muteStatus":true},"devices":[{"id":"HDMI_1"}],"launchPoints":[{"id":"a","title":"A"}],"appId":"a","socketPath":"wss://1.2.3.4:3001/a/b"}}"""
        val rnd = Random(0x5A9)
        repeat(20_000) {
            val c = seed.toCharArray()
            repeat(rnd.nextInt(1, 6)) { c[rnd.nextInt(c.size)] = (32 + rnd.nextInt(95)).toChar() }
            Ssap.parse(c.concatToString()).getOrNull()?.let { m -> if (m is Incoming.Response) { Ssap.apps(m.payload); Ssap.keySocketPath(m.payload); Ssap.foreground(m.payload); Ssap.volume(m.payload); Ssap.inputs(m.payload); Ssap.powerOn(m.payload) } }
        }
    }
}
