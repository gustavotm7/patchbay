package dev.patchbay.simulators

import dev.patchbay.core.adapter.DiscoveredDevice
import dev.patchbay.core.adapter.HealthState
import dev.patchbay.core.adapter.Pairing
import dev.patchbay.core.adapter.PairingPrompt
import dev.patchbay.core.adapter.webos.WebOsAdapter
import dev.patchbay.core.model.Capability
import dev.patchbay.core.model.CapabilityState
import dev.patchbay.core.model.Command
import dev.patchbay.core.model.DeviceId
import dev.patchbay.core.model.DeviceKind
import dev.patchbay.core.model.DeviceSnapshot
import dev.patchbay.core.model.Reachability
import dev.patchbay.core.model.RemoteKey
import dev.patchbay.core.net.NetGuard
import dev.patchbay.core.net.tls.PinnedTls
import dev.patchbay.core.result.PatchbayError
import dev.patchbay.core.result.PatchbayResult
import dev.patchbay.core.result.errorOrNull
import dev.patchbay.core.result.getOrNull
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.security.KeyStore
import java.security.cert.X509Certificate
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

/** Contract test: the real WebOsAdapter against a simulated TV over loopback TLS + WebSocket. */
class WebOsContractTest {
    private fun keystore(name: String) = KeyStore.getInstance("PKCS12").apply {
        File("src/jvmTest/resources/tls/$name").inputStream().use { load(it, "testpass".toCharArray()) }
    }

    private val tv = WebOsSimulator("127.0.0.10", keystore("device-a.p12"), "testpass".toCharArray())
    private val guard = NetGuard()
    private val adapter = WebOsAdapter(
        guard,
        WebOsAdapter.Config(
            ssdpTargets = listOf("127.0.0.10"), ssdpPort = tv.ssdpPort, wssPort = tv.wssPort, scanWindowMs = 500,
            replyTimeoutMs = 2_000, pairingTimeoutMs = 3_000, pollIntervalMs = 100, maxBackoffMs = 300, bindLoopbackOnly = true,
            wolTargets = listOf("127.0.0.10"), wolPort = tv.wolPort,
        ),
    )

    private class RecordingPrompt(val trust: Boolean = true) : PairingPrompt {
        var fingerprint: String? = null
        val instructions = mutableListOf<String>()
        override suspend fun askForCode(label: String, length: IntRange): String? = null
        override suspend fun confirmFingerprint(deviceName: String, sha256: String): Boolean { fingerprint = sha256; return trust }
        override suspend fun instruct(message: String) { instructions += message }
    }

    @AfterTest
    fun tearDown() {
        adapter.close(); tv.close()
    }

    private suspend fun discoverOne(): DiscoveredDevice = adapter.discover().toList().single()

    private suspend fun pairAndRestore(): DeviceId {
        val d = discoverOne()
        val p = adapter.pair(d, RecordingPrompt()).getOrNull()!!
        adapter.restore(p.deviceId, d.address, p)
        return p.deviceId
    }

    private suspend fun seen(id: DeviceId, what: (DeviceSnapshot) -> Boolean): DeviceSnapshot = withTimeout(5_000) { adapter.observe(id).first { what(it) } }

    @Test
    fun pairingLearnsTheModelAndAnOldTvSaysWhyItCannotBeUsed(): Unit = runBlocking {
        val d = discoverOne()
        val p = adapter.pair(d, RecordingPrompt()).getOrNull()!!
        assertEquals(DeviceKind.TV to "OLED55C3PUA", adapter.learned(p.deviceId))
        assertTrue(tv.requests.indexOf("system/getSystemInfo") in 0 until tv.requests.indexOf("com.webos.service.connectionmanager/getinfo"), "asked before registering, as newer sets need")

        // The oldest sets have only the unencrypted port.
        ServerSocket(0, 5, InetAddress.getByName("127.0.0.10")).use { plain ->
            val closed = ServerSocket(0, 1, InetAddress.getByName("127.0.0.10")).use { it.localPort }
            val old = WebOsAdapter(guard, WebOsAdapter.Config(wssPort = closed, oldPort = plain.localPort, replyTimeoutMs = 1_000, bindLoopbackOnly = true))
            assertTrue("unencrypted" in old.pair(d, RecordingPrompt()).errorOrNull()!!.message)
        }
    }

    @Test
    fun opensAppsAndSaysWhatIsInFront(): Unit = runBlocking {
        tv.appPadding = 100_000 // four apps, 400 KB: more than the usual limit for one message
        val id = pairAndRestore()
        val first = seen(id) { it.state<CapabilityState.InputState>() != null }
        assertEquals("HDMI 2", first.state<CapabilityState.InputState>()!!.current)
        assertEquals(listOf("Netflix", "YouTube", "Live TV", "Web Browser"), adapter.capabilities(id).filterIsInstance<Capability.Apps>().single().names)
        assertEquals(PatchbayResult.Ok(Unit), adapter.command(id, Command.OpenApp("YouTube")))
        assertEquals("youtube.leanback.v4", tv.front)
        assertEquals("YouTube", seen(id) { it.state<CapabilityState.AppState>() != null }.state<CapabilityState.AppState>()!!.current)
        assertIs<PatchbayError.InvalidArgument>(adapter.command(id, Command.OpenApp("Nope")).errorOrNull())
        assertEquals(PatchbayResult.Ok(Unit), adapter.command(id, Command.SelectInput("PS5")))
        assertEquals("PS5", seen(id) { it.state<CapabilityState.InputState>() != null }.state<CapabilityState.InputState>()!!.current)
    }

    @Test
    fun manyTapsAtOnceShareOneConnection(): Unit = runBlocking {
        val id = pairAndRestore()
        withTimeout(5_000) { while (tv.openConnections.get() > 0) delay(10) } // the one that paired
        val answers = coroutineScope { (1..12).map { n -> async(Dispatchers.Default) { adapter.command(id, Command.SetVolume(n)) } }.awaitAll() }
        assertTrue(answers.all { it is PatchbayResult.Ok }, "$answers")
        assertEquals(1, tv.openConnections.get())
    }

    @Test
    fun pressesKeysOverOneConnection(): Unit = runBlocking {
        val id = pairAndRestore()
        seen(id) { adapter.capabilities(id).any { it is Capability.RemoteKeys } }
        for (k in listOf(RemoteKey.HOME, RemoteKey.RIGHT, RemoteKey.SELECT)) assertEquals(PatchbayResult.Ok(Unit), adapter.command(id, Command.PressKey(k)))
        withTimeout(3_000) { while (tv.pressed.size < 3) delay(10) }
        assertEquals(listOf("HOME", "RIGHT", "ENTER"), tv.pressed.toList())
        assertEquals(2, tv.openConnections.get(), "one for questions, one for keys")
        assertIs<PatchbayError.Unsupported>(adapter.command(id, Command.PressKey(RemoteKey.POWER)).errorOrNull())
        // The TV cuts the key connection: later presses arrive again.
        tv.dropKeyConnections()
        withTimeout(5_000) { while ("BACK" !in tv.pressed) { adapter.command(id, Command.PressKey(RemoteKey.BACK)); delay(50) } }
    }

    @Test
    fun aTvThatRefusesKeysOffersNone(): Unit = runBlocking {
        tv.allowsKeys = false; tv.tellsFront = false
        val id = pairAndRestore()
        withTimeout(5_000) { adapter.observe(id).filter { it.reachability == Reachability.ONLINE }.take(4).toList() }
        for (refused in listOf("getForegroundAppInfo", "getPointerInputSocket")) assertEquals(1, tv.requests.count { refused in it }, "asked once, not every few seconds")
        assertTrue(adapter.capabilities(id).none { it is Capability.RemoteKeys })
        assertTrue(adapter.command(id, Command.PressKey(RemoteKey.UP)) is PatchbayResult.Err)
        assertEquals(PatchbayResult.Ok(Unit), adapter.command(id, Command.SetVolume(9)))
    }

    @Test
    fun discoversViaSsdp(): Unit = runBlocking {
        val d = discoverOne()
        assertEquals("127.0.0.10", d.address)
        assertEquals("lg-webos-4a3b-sim-tv", adapter.deviceId(d).value)
    }

    private fun patient() = WebOsAdapter(
        guard,
        WebOsAdapter.Config(ssdpTargets = listOf("127.0.0.10"), ssdpPort = tv.ssdpPort, wssPort = tv.wssPort, scanWindowMs = 2_400, replyTimeoutMs = 2_000, bindLoopbackOnly = true),
    )

    @Test
    fun aTvThatMissesTheFirstTwoSearchesIsStillFound(): Unit = runBlocking {
        tv.missSearches = 4 // two questions each time
        patient().use { a -> assertEquals("lg-webos-4a3b-sim-tv", a.deviceId(a.discover().toList().single()).value) }
    }

    @Test
    fun aTvThatOnlyAnswersTheCastingSearchIsFoundByItsControlPort(): Unit = runBlocking {
        tv.onlyAnswersDial = true
        val d = discoverOne()
        assertEquals("lg-webos-ip-127-0-0-10", adapter.deviceId(d).value)
        assertNotNull(adapter.pair(d, RecordingPrompt()).getOrNull())
        // Known at that address already: it stays that TV when it later answers properly.
        tv.onlyAnswersDial = false
        assertEquals(d.key, discoverOne().key)
    }

    @Test
    fun aTvAddedByAddressHasTheIdentityItAnnounces(): Unit = runBlocking {
        val added = adapter.resolveManual(adapter.manualDevice("127.0.0.10", "Den TV", null).getOrNull()!!).getOrNull()!!
        assertEquals("Den TV", added.displayName)
        assertEquals("lg-webos-4a3b-sim-tv", adapter.deviceId(added).value)
        assertNotNull(adapter.pair(added, RecordingPrompt()).getOrNull())
    }

    @Test
    fun aTvThatNeverAnswersSearchesCanBeAddedAndIsNotFoundTwiceLater(): Unit = runBlocking {
        tv.missSearches = 1
        val added = adapter.resolveManual(adapter.manualDevice("127.0.0.10", "", null).getOrNull()!!).getOrNull()!!
        assertEquals("lg-webos-ip-127-0-0-10", adapter.deviceId(added).value)
        assertEquals(0, tv.issuedKeys.size, "nothing is asked of the TV before pairing")
        assertEquals(added.key, discoverOne().key)

        assertIs<PatchbayError.Unreachable>(adapter.resolveManual(adapter.manualDevice("127.0.0.78", "", null).getOrNull()!!).errorOrNull())
    }

    @Test
    fun pairingShowsFingerprintThenAsksUserToAcceptOnTv(): Unit = runBlocking {
        val d = discoverOne()
        val prompt = RecordingPrompt()
        val p = adapter.pair(d, prompt).getOrNull()
        assertNotNull(p)
        assertNotNull(prompt.fingerprint)
        assertEquals(p.pinnedFingerprint, prompt.fingerprint!!.replace(" ", ""))
        assertTrue(prompt.instructions.single().contains("TV"))
        assertTrue(p.secret.decodeToString().substringBefore('\n') in tv.issuedKeys)
    }

    @Test
    fun rejectingTheFingerprintSendsNothing(): Unit = runBlocking {
        val d = discoverOne()
        assertIs<PatchbayError.Cancelled>(adapter.pair(d, RecordingPrompt(trust = false)).errorOrNull())
        assertEquals(0, tv.issuedKeys.size)
        assertEquals(0, tv.requests.size)
    }

    @Test
    fun declinedOnTheTv(): Unit = runBlocking {
        tv.userAccepts = false
        val d = discoverOne()
        assertIs<PatchbayError.Unauthorized>(adapter.pair(d, RecordingPrompt()).errorOrNull())
    }

    @Test
    fun observesAndCommandsAfterPairing(): Unit = runBlocking {
        val id = pairAndRestore()
        val snap = withTimeout(5_000) { adapter.observe(id).first() }
        assertEquals(Reachability.ONLINE, snap.reachability)
        assertEquals(CapabilityState.VolumeState(14, false), snap.state<CapabilityState.VolumeState>())
        assertEquals(true, snap.state<CapabilityState.PowerState>()?.on)

        assertTrue(adapter.command(id, Command.SetVolume(22)) is PatchbayResult.Ok)
        assertTrue(adapter.command(id, Command.SetMute(true)) is PatchbayResult.Ok)
        assertTrue(adapter.command(id, Command.SelectInput("PS5")) is PatchbayResult.Ok)
        assertEquals(22, tv.volume)
        assertEquals(true, tv.muted)
        assertEquals("HDMI_3", tv.input)
        assertTrue(adapter.command(id, Command.SetPower(false)) is PatchbayResult.Ok)
        assertEquals(false, tv.on)
        // Wake-on-LAN with the MAC learned over the authenticated session.
        assertTrue(adapter.command(id, Command.SetPower(true)) is PatchbayResult.Ok)
        withTimeout(2_000) { while (!tv.on) delay(20) }
    }

    @Test
    fun aTvThatDoesNotRepeatItsKeyAndHangsUpWhenSwitchedOffWorks(): Unit = runBlocking {
        val id = pairAndRestore()
        tv.repeatsKey = false; tv.hangsUpOnTurnOff = true
        val snap = withTimeout(5_000) { adapter.observe(id).first() }
        assertEquals(Reachability.ONLINE, snap.reachability)
        assertTrue(adapter.command(id, Command.SetVolume(9)) is PatchbayResult.Ok)
        assertEquals(9, tv.volume)
        assertTrue(adapter.command(id, Command.SetPower(false)) is PatchbayResult.Ok, "it is off, which is what was asked")
        assertEquals(false, tv.on)
    }

    @Test
    fun macLearnedAtPairingSurvivesRestartForPowerOn(): Unit = runBlocking {
        val d = discoverOne()
        val p = adapter.pair(d, RecordingPrompt()).getOrNull()!!
        assertTrue(p.secret.decodeToString().endsWith("\n" + tv.mac))
        // A fresh adapter (as after an app restart) with only the stored pairing, and the TV in standby.
        tv.on = false
        val restarted = WebOsAdapter(guard, WebOsAdapter.Config(wssPort = tv.wssPort, bindLoopbackOnly = true, wolTargets = listOf("127.0.0.10"), wolPort = tv.wolPort))
        restarted.restore(p.deviceId, d.address, p)
        assertTrue(restarted.command(p.deviceId, Command.SetPower(true)) is PatchbayResult.Ok)
        withTimeout(2_000) { while (!tv.on) delay(20) }
    }

    @Test
    fun powerOnWithoutAnyKnownMacExplainsWhy(): Unit = runBlocking {
        val d = discoverOne()
        val p = adapter.pair(d, RecordingPrompt()).getOrNull()!!
        val keyOnly = Pairing(p.deviceId, p.secret.decodeToString().substringBefore('\n').encodeToByteArray(), p.pinnedFingerprint)
        adapter.restore(p.deviceId, d.address, keyOnly) // e.g. paired by an older build
        val err = adapter.command(p.deviceId, Command.SetPower(true)).errorOrNull()
        assertIs<PatchbayError.Unsupported>(err)
        assertTrue("remote" in err.message)
    }

    @Test
    fun changedTvKeyIsTrustChangedNotSilentlyAccepted(): Unit = runBlocking {
        // Paired with the real TV (key A)…
        val d = discoverOne()
        val pairing = adapter.pair(d, RecordingPrompt()).getOrNull()!!
        assertEquals(pinOf("device-a.p12"), pairing.pinnedFingerprint)
        // …then something else answers at the same address with key B (spoofed TV, or a factory reset).
        val impostor = WebOsSimulator("127.0.0.11", keystore("device-b.p12"), "testpass".toCharArray())
        impostor.issuedKeys += pairing.secret.decodeToString() // even if it "knows" our client key
        try {
            val a2 = WebOsAdapter(guard, WebOsAdapter.Config(wssPort = impostor.wssPort, replyTimeoutMs = 2_000, bindLoopbackOnly = true))
            a2.restore(pairing.deviceId, "127.0.0.11", pairing)
            assertIs<PatchbayError.TrustChanged>(a2.command(pairing.deviceId, Command.SetVolume(5)).errorOrNull())
            assertEquals(HealthState.TRUST_CHANGED, a2.health(pairing.deviceId).state)
            assertEquals(0, impostor.requests.size) // nothing, not even the client key, reached it
        } finally {
            impostor.close()
        }
    }

    private fun pinOf(name: String): String =
        PinnedTls.spkiSha256(keystore(name).getCertificate("device") as X509Certificate)
}
