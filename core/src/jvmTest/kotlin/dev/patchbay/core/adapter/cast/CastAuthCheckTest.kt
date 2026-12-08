package dev.patchbay.core.adapter.cast

import dev.patchbay.core.net.tls.ClientIdentity
import dev.patchbay.core.net.tls.PinnedTls
import dev.patchbay.core.result.PatchbayError
import dev.patchbay.core.result.PatchbayResult
import java.security.KeyFactory
import java.security.PrivateKey
import java.security.Signature
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.spec.MGF1ParameterSpec
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.PSSParameterSpec
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class CastAuthCheckTest {

    private class Device(val certificate: ByteArray, val key: PrivateKey) {
        val spki: String = PinnedTls.spkiSha256(CertificateFactory.getInstance("X.509").generateCertificate(certificate.inputStream()) as X509Certificate)
    }

    private fun device(): Device {
        val b = ClientIdentity.generate("cast device").toBytes() // 2-byte length, certificate DER, PKCS#8 key
        val n = ((b[0].toInt() and 0xff) shl 8) or (b[1].toInt() and 0xff)
        return Device(b.copyOfRange(2, 2 + n), KeyFactory.getInstance("RSA").generatePrivate(PKCS8EncodedKeySpec(b.copyOfRange(2 + n, b.size))))
    }

    private val tlsCertificate = ByteArray(300) { (it * 7).toByte() }
    private val nonce = ByteArray(16) { (it + 40).toByte() }

    private fun sign(key: PrivateKey, data: ByteArray, algorithm: String = "SHA256withRSA"): ByteArray =
        Signature.getInstance(algorithm).run {
            if (algorithm == "RSASSA-PSS") setParameter(PSSParameterSpec("SHA-256", "MGF1", MGF1ParameterSpec.SHA256, 32, 1))
            initSign(key); update(data); sign()
        }

    private fun response(d: Device, signature: ByteArray, echo: ByteArray? = nonce, alg: Int = CastDeviceAuth.SIGNATURE_RSA_PKCS1, hash: Int = CastDeviceAuth.HASH_SHA256) =
        CastDeviceAuth.Response(signature, d.certificate, alg, hash, echo)

    @Test
    fun aSignatureOverTheNonceAndThisConnectionsCertificateIsAccepted() {
        val d = device()
        val ok = CastAuthCheck.verify(response(d, sign(d.key, nonce + tlsCertificate)), nonce, tlsCertificate, pinned = null)
        assertEquals(d.spki, (ok as PatchbayResult.Ok).value)
        assertIs<PatchbayResult.Ok<String>>(CastAuthCheck.verify(response(d, sign(d.key, nonce + tlsCertificate)), nonce, tlsCertificate, pinned = d.spki.uppercase()))
    }

    @Test
    fun theOtherSchemesARealDeviceMayUseAreAccepted() {
        val d = device()
        val sha1 = response(d, sign(d.key, nonce + tlsCertificate, "SHA1withRSA"), hash = CastDeviceAuth.HASH_SHA1)
        assertIs<PatchbayResult.Ok<String>>(CastAuthCheck.verify(sha1, nonce, tlsCertificate, d.spki))
        val pss = response(d, sign(d.key, nonce + tlsCertificate, "RSASSA-PSS"), alg = CastDeviceAuth.SIGNATURE_RSA_PSS)
        assertIs<PatchbayResult.Ok<String>>(CastAuthCheck.verify(pss, nonce, tlsCertificate, d.spki))
        val noNonce = response(d, sign(d.key, tlsCertificate), echo = null)
        assertIs<PatchbayResult.Ok<String>>(CastAuthCheck.verify(noNonce, nonce, tlsCertificate, d.spki))
    }

    @Test
    fun everythingElseIsUnauthorized() {
        val d = device()
        val other = device()
        val good = sign(d.key, nonce + tlsCertificate)
        val cases = listOf(
            response(d, good) to d.spki.replaceRange(0, 1, if (d.spki[0] == '0') "1" else "0"), // not the pinned device certificate
            response(other, good) to null, // a signature by a different key than the certificate's
            response(d, sign(d.key, nonce + tlsCertificate.copyOf(299))) to null, // signed some other TLS certificate
            response(d, good, echo = ByteArray(16)) to null, // answered another challenge
            response(d, sign(d.key, nonce + tlsCertificate, "SHA1withRSA")) to null, // says SHA-256, signed SHA-1
            response(d, good, alg = CastDeviceAuth.SIGNATURE_RSA_PSS, hash = CastDeviceAuth.HASH_SHA1) to null, // PSS with SHA-1 is not a scheme devices use
            CastDeviceAuth.Response(good, ByteArray(50) { 1 }, 1, 1, nonce) to null, // not a certificate
            response(d, ByteArray(256)) to null,
        )
        for ((r, pin) in cases) assertIs<PatchbayError.Unauthorized>((CastAuthCheck.verify(r, nonce, tlsCertificate, pin) as PatchbayResult.Err).error)
    }
}
