package dev.patchbay.core.adapter.cast

import dev.patchbay.core.result.PatchbayError
import dev.patchbay.core.result.PatchbayResult
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CastDeviceAuthTest {

    private fun hex(b: ByteArray) = b.joinToString("") { (it.toInt() and 0xFF).toString(16).padStart(2, '0') }
    private val nonce = ByteArray(16) { (it + 1).toByte() }

    /** A protobuf length-delimited field, built by hand. */
    private fun ld(field: Int, b: ByteArray): ByteArray {
        val len = if (b.size < 0x80) byteArrayOf(b.size.toByte()) else byteArrayOf(((b.size and 0x7F) or 0x80).toByte(), (b.size ushr 7).toByte())
        return byteArrayOf(((field shl 3) or 2).toByte()) + len + b
    }
    private fun vi(field: Int, v: Int) = byteArrayOf((field shl 3).toByte(), v.toByte())

    @Test
    fun challengeMatchesAHandBuiltProtobuf() {
        // DeviceAuthMessage{ challenge = AuthChallenge{ signature_algorithm = PKCS1 (1), sender_nonce = 01..10, hash_algorithm = SHA256 (1) } }
        // 0a 16 | 08 01 | 12 10 <16 bytes> | 18 01
        assertEquals("0a16" + "0801" + "1210" + hex(nonce) + "1801", hex(CastDeviceAuth.challenge(nonce)))
        assertFailsWith<IllegalArgumentException> { CastDeviceAuth.challenge(ByteArray(8)) }
    }

    @Test
    fun theChallengeIsFramedAsABinaryCastMessageInTheDeviceAuthNamespace() {
        val framed = CastProtocol.frameDeviceAuthChallenge(nonce)
        val body = framed.copyOfRange(4, framed.size)
        assertEquals(body.size, (CastProtocol.frameLength(framed.copyOf(4)) as PatchbayResult.Ok).value)
        // The adapter's own decoder must not take it for a text message, and the device-auth decoder hands back the payload.
        assertIs<PatchbayResult.Err>(CastProtocol.decode(body))
        assertContentEquals(CastDeviceAuth.challenge(nonce), (CastProtocol.decodeDeviceAuth(body) as PatchbayResult.Ok).value)
        assertTrue(hex(body).contains(hex(CastDeviceAuth.NAMESPACE.encodeToByteArray())))
    }

    @Test
    fun textMessagesAreNotDeviceAuthReplies() {
        val text = CastProtocol.frame(CastProtocol.Message("receiver-0", "sender-patchbay", CastProtocol.NS_HEARTBEAT, """{"type":"PING"}"""))
        assertIs<PatchbayError.Unsupported>((CastProtocol.decodeDeviceAuth(text.copyOfRange(4, text.size)) as PatchbayResult.Err).error)
    }

    @Test
    fun parsesAResponseAndBuildsTheSignedBytes() {
        val response = ld(1, ByteArray(8) { 7 }) + ld(2, ByteArray(10) { 3 }) + ld(3, ByteArray(4)) + vi(4, 2) + ld(5, nonce) + vi(6, 1) + ld(7, ByteArray(2))
        val r = (CastDeviceAuth.parseResponse(ld(2, response)) as PatchbayResult.Ok).value
        assertContentEquals(ByteArray(8) { 7 }, r.signature)
        assertContentEquals(ByteArray(10) { 3 }, r.deviceCertificate)
        assertEquals(CastDeviceAuth.SIGNATURE_RSA_PSS, r.signatureAlgorithm)
        assertEquals(CastDeviceAuth.HASH_SHA256, r.hashAlgorithm)
        assertContentEquals(nonce + byteArrayOf(9, 9), r.signedData(byteArrayOf(9, 9)))
    }

    @Test
    fun defaultsAreThoseOfTheProtoAndANonceMayBeAbsent() {
        val r = (CastDeviceAuth.parseResponse(ld(2, ld(1, ByteArray(4) { 1 }) + ld(2, ByteArray(4) { 2 }))) as PatchbayResult.Ok).value
        assertEquals(CastDeviceAuth.SIGNATURE_RSA_PKCS1, r.signatureAlgorithm)
        assertEquals(CastDeviceAuth.HASH_SHA1, r.hashAlgorithm)
        assertNull(r.nonce)
        assertContentEquals(byteArrayOf(5), r.signedData(byteArrayOf(5)))
    }

    @Test
    fun errorsAndMalformedRepliesAreRefused() {
        assertIs<PatchbayError.Unsupported>((CastDeviceAuth.parseResponse(ld(3, vi(1, 0))) as PatchbayResult.Err).error)
        assertIs<PatchbayError.Unsupported>((CastDeviceAuth.parseResponse(ld(2, ld(1, ByteArray(4)) + ld(2, ByteArray(4)) + vi(4, 9))) as PatchbayResult.Err).error)
        assertIs<PatchbayError.Unsupported>((CastDeviceAuth.parseResponse(ld(2, ld(1, ByteArray(4)) + ld(2, ByteArray(4)) + vi(6, 5))) as PatchbayResult.Err).error)
        listOf(
            ByteArray(0),
            ld(1, ByteArray(0)), // a challenge, not a response
            ld(2, ld(1, ByteArray(4))), // no certificate
            ld(2, ld(2, ByteArray(4))), // no signature
            ld(2, ld(1, ByteArray(4)) + ld(2, ByteArray(4)) + ld(5, ByteArray(100))), // nonce over the limit
            ld(2, ld(1, ByteArray(4)) + ld(2, ByteArray(4)) + ld(3, ByteArray(1)) + ld(3, ByteArray(1)) + ld(3, ByteArray(1)) + ld(3, ByteArray(1)) + ld(3, ByteArray(1))),
            byteArrayOf(0x12, 0x7f, 0x01), // length runs past the end
            byteArrayOf(0x13, 0x01), // wire type 3
        ).forEach { assertIs<PatchbayResult.Err>(CastDeviceAuth.parseResponse(it), hex(it)) }
    }

    @Test
    fun mutatedRepliesNeverThrow() {
        val rnd = Random(0x44415554)
        val reply = ld(2, ld(1, ByteArray(64) { it.toByte() }) + ld(2, ByteArray(100) { 3 }) + vi(4, 1) + ld(5, nonce) + vi(6, 1))
        val framed = byteArrayOf(0x08, 0x00) + ld(2, "receiver-0".encodeToByteArray()) + ld(3, "sender-patchbay".encodeToByteArray()) +
            ld(4, CastDeviceAuth.NAMESPACE.encodeToByteArray()) + vi(5, 1) + ld(7, reply)
        val seeds = listOf(reply, framed)
        repeat(25_000) {
            val b = seeds[it % seeds.size].copyOf()
            repeat(1 + rnd.nextInt(4)) { _ -> b[rnd.nextInt(b.size)] = rnd.nextInt(256).toByte() }
            val cut = if (rnd.nextInt(4) == 0) b.copyOf(rnd.nextInt(b.size + 1)) else b
            CastDeviceAuth.parseResponse(cut)
            CastProtocol.decodeDeviceAuth(cut)
            CastProtocol.decode(cut)
        }
        assertContentEquals(byteArrayOf(1), byteArrayOf(1))
    }
}
