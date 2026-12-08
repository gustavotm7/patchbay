package dev.patchbay.simulators

import dev.patchbay.core.adapter.DiscoveredDevice
import dev.patchbay.core.adapter.HealthState
import dev.patchbay.core.adapter.Pairing
import dev.patchbay.core.adapter.PairingPrompt
import dev.patchbay.core.adapter.cast.CastAdapter
import dev.patchbay.core.discovery.Finding
import dev.patchbay.core.model.DeviceSnapshot
import dev.patchbay.core.model.Reachability
import dev.patchbay.core.net.NetGuard
import dev.patchbay.core.result.getOrNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Contract test for Cast device authentication (ADR 0019): a Cast device that renews its TLS key is still trusted when it proves it holds the
 * device certificate pinned at pairing; every other key change stays a loud, sticky trust alert.
 */
class CastDeviceAuthContractTest {
    private val password = "testpass".toCharArray()
    private val deviceCert = CastSimulator.Identity.generate("Living room TV device")
    private val sims = CopyOnWriteArrayList<CastSimulator>()

    private fun sim(tls: CastSimulator.Identity, device: CastSimulator.Identity?, port: Int = 0) =
        CastSimulator(ADDRESS, tls.keyStore(password), password, port = port, deviceCertificate = device).also { sims += it }

    private fun adapterFor(port: Int) = CastAdapter(
        NetGuard(), { listOf(Finding(ADDRESS, setOf("tv.local"), setOf("_googlecast._tcp"), setOf(port), "Living room TV", "Chromecast", null)) },
        CastAdapter.Config(port = port, connectTimeoutMs = 2_000, heartbeatMs = 300, minEmitGapMs = 0, maxBackoffMs = 300, deviceAuthTimeoutMs = 2_000),
    )

    private object Trusting : PairingPrompt {
        override suspend fun askForCode(label: String, length: IntRange): String? = null
        override suspend fun confirmFingerprint(deviceName: String, sha256: String): Boolean = true
        override suspend fun instruct(message: String) {}
    }

    @AfterTest
    fun tearDown() { sims.forEach { it.close() } }

    /** Pairs with a device holding [device] (or none) and returns the stored pairing and the port, with that device switched off afterwards. */
    private suspend fun pairWith(device: CastSimulator.Identity?): Pair<Pairing, Int> {
        val first = sim(CastSimulator.Identity.generate("tls 1"), device)
        val adapter = adapterFor(first.port)
        val found: DiscoveredDevice = adapter.discover().toList().single()
        val pairing = adapter.pair(found, Trusting).getOrNull()!!
        first.close()
        return pairing to first.port
    }

    /** A fresh adapter (an app restart) restored from [pairing], then observed until it settles. */
    private suspend fun restartAndObserve(pairing: Pairing, port: Int): Pair<CastAdapter, DeviceSnapshot> {
        val adapter = adapterFor(port)
        adapter.restore(pairing.deviceId, ADDRESS, pairing)
        val snap = withTimeout(8_000) { adapter.observe(pairing.deviceId).first { it.reachability == Reachability.ONLINE || adapter.trustChanged(pairing.deviceId) } }
        return adapter to snap
    }

    @Test
    fun aRenewedTlsKeySignedByThePairedDeviceCertificateIsAccepted(): Unit = runBlocking {
        val (pairing, port) = pairWith(deviceCert)
        assertTrue(pairing.secret.isNotEmpty(), "the device certificate key is stored with the pairing")
        val renewed = sim(CastSimulator.Identity.generate("tls 2"), deviceCert, port)

        val (adapter, snap) = restartAndObserve(pairing, port)
        assertEquals(Reachability.ONLINE, snap.reachability)
        assertFalse(adapter.trustChanged(pairing.deviceId))
        assertEquals(1, renewed.authChallenges, "one challenge, on the connection that saw the new key")
        assertTrue(adapter.diagnostics(pairing.deviceId).any { "device certificate pinned: true" in it && "accepted after device authentication: 1" in it }, adapter.diagnostics(pairing.deviceId).toString())
    }

    @Test
    fun aDeviceThatLeavesTheNonceOutIsAcceptedWhenItSignsThisConnectionsCertificate(): Unit = runBlocking {
        val (pairing, port) = pairWith(deviceCert)
        sim(CastSimulator.Identity.generate("tls 2"), deviceCert, port).echoNonce = false
        val (adapter, snap) = restartAndObserve(pairing, port)
        assertEquals(Reachability.ONLINE, snap.reachability)
        assertFalse(adapter.trustChanged(pairing.deviceId))
    }

    @Test
    fun aRenewedTlsKeyFromADifferentDeviceCertificateIsTrustChanged(): Unit = runBlocking {
        val (pairing, port) = pairWith(deviceCert)
        sim(CastSimulator.Identity.generate("impostor tls"), CastSimulator.Identity.generate("impostor device"), port)
        val (adapter, snap) = restartAndObserve(pairing, port)
        assertEquals(Reachability.DEGRADED, snap.reachability)
        assertEquals(HealthState.TRUST_CHANGED, adapter.health(pairing.deviceId).state)
    }

    @Test
    fun aReplayedDeviceCertificateWithoutTheMatchingSignatureIsTrustChanged(): Unit = runBlocking {
        val (pairing, port) = pairWith(deviceCert)
        // The impostor has a copy of the real device certificate but not its key: it can't sign this connection's certificate.
        sim(CastSimulator.Identity.generate("impostor tls"), deviceCert, port).badDeviceSignature = true
        val (adapter, _) = restartAndObserve(pairing, port)
        assertTrue(adapter.trustChanged(pairing.deviceId))
    }

    @Test
    fun aDeviceThatDoesNotAuthenticateKeepsTheOldBehaviour(): Unit = runBlocking {
        val (pairing, port) = pairWith(device = null)
        assertTrue(pairing.secret.isEmpty(), "nothing extra is pinned when the device didn't authenticate at pairing")
        sim(CastSimulator.Identity.generate("tls 2"), deviceCert, port)
        val (adapter, _) = restartAndObserve(pairing, port)
        assertTrue(adapter.trustChanged(pairing.deviceId), "without a pinned device certificate any key change is an alert")
    }

    @Test
    fun anAlertAfterARenewalStaysThroughARestoreOfTheSamePairing(): Unit = runBlocking {
        val (pairing, port) = pairWith(deviceCert)
        val renewed = sim(CastSimulator.Identity.generate("tls 2"), deviceCert, port)
        val (adapter, snap) = restartAndObserve(pairing, port)
        assertEquals(Reachability.ONLINE, snap.reachability)

        // Now an impostor with neither key takes the address.
        renewed.close()
        sim(CastSimulator.Identity.generate("impostor tls"), CastSimulator.Identity.generate("impostor device"), port)
        val alert = withTimeoutOrNull(8_000) { adapter.observe(pairing.deviceId).first { adapter.trustChanged(pairing.deviceId) } }
        assertEquals(Reachability.DEGRADED, alert?.reachability)
        assertTrue(adapter.trustChanged(pairing.deviceId))

        // Restoring the same stored pairing (as the app does at start) must not clear it; only removing the device does.
        adapter.restore(pairing.deviceId, ADDRESS, pairing)
        assertTrue(adapter.trustChanged(pairing.deviceId))
        adapter.unpair(pairing.deviceId)
        assertFalse(adapter.trustChanged(pairing.deviceId))
    }

    private companion object {
        const val ADDRESS = "127.0.0.180"
    }
}
