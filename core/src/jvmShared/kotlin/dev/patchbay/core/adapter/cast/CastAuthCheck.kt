package dev.patchbay.core.adapter.cast

import dev.patchbay.core.net.tls.PinnedTls
import dev.patchbay.core.result.PatchbayError
import dev.patchbay.core.result.PatchbayResult
import java.security.GeneralSecurityException
import java.security.MessageDigest
import java.security.Signature
import java.security.cert.CertificateException
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.interfaces.RSAPublicKey
import java.security.spec.MGF1ParameterSpec
import java.security.spec.PSSParameterSpec

/**
 * Checks a Cast device-authentication reply against the TLS certificate the device presented (ADR 0019). The device certificate's own chain to
 * Google is not checked (docs/protocols/cast.md): what matters is that it is the device certificate pinned at pairing and that its key signed this
 * connection's TLS certificate (and our nonce, when the device echoes it).
 */
internal object CastAuthCheck {

    private const val MIN_RSA_BITS = 2048

    /** Why a reply was not accepted. [definite] is true when it proves something is wrong (as opposed to a reply that never came). */
    class Failure(val reason: String, val definite: Boolean)

    /**
     * Returns the SHA-256 of the device certificate's public key (hex, as [PinnedTls.spkiSha256]) when [response] is a valid signature over
     * [tlsCertificate] by that certificate, the nonce matches [sentNonce] (if echoed) and, when [pinned] is given, the certificate is the pinned one.
     */
    fun verify(response: CastDeviceAuth.Response, sentNonce: ByteArray, tlsCertificate: ByteArray, pinned: String?): PatchbayResult<String> {
        response.nonce?.let { if (!MessageDigest.isEqual(it, sentNonce)) return fail("the device answered a different challenge") }
        val cert = try {
            CertificateFactory.getInstance("X.509").generateCertificate(response.deviceCertificate.inputStream()) as X509Certificate
        } catch (e: CertificateException) {
            return fail("the device certificate does not parse")
        } catch (e: ClassCastException) {
            return fail("the device certificate is not X.509")
        }
        val key = cert.publicKey as? RSAPublicKey ?: return fail("the device key is not RSA")
        if (key.modulus.bitLength() < MIN_RSA_BITS) return fail("the device key is too short")
        val spki = PinnedTls.spkiSha256(cert)
        if (pinned != null && !MessageDigest.isEqual(spki.lowercase().encodeToByteArray(), pinned.lowercase().encodeToByteArray())) {
            return fail("a different device certificate than the one pinned at pairing")
        }
        val verifier = try {
            signatureFor(response.signatureAlgorithm, response.hashAlgorithm) ?: return fail("an unsupported signature scheme")
        } catch (e: GeneralSecurityException) {
            return PatchbayResult.Err(PatchbayError.Unsupported("this platform cannot check the device's signature (${e.javaClass.simpleName})"))
        }
        val good = try {
            verifier.initVerify(key)
            verifier.update(response.signedData(tlsCertificate))
            verifier.verify(response.signature)
        } catch (e: GeneralSecurityException) {
            false
        }
        return if (good) PatchbayResult.Ok(spki) else fail("the signature does not match this connection's certificate")
    }

    private fun signatureFor(algorithm: Int, hash: Int): Signature? = when (algorithm) {
        CastDeviceAuth.SIGNATURE_RSA_PKCS1 -> Signature.getInstance(if (hash == CastDeviceAuth.HASH_SHA256) "SHA256withRSA" else "SHA1withRSA")
        CastDeviceAuth.SIGNATURE_RSA_PSS -> if (hash != CastDeviceAuth.HASH_SHA256) null else pss()
        else -> null
    }

    /** RSASSA-PSS with SHA-256, MGF1-SHA-256 and a 32-byte salt. The JDK names it "RSASSA-PSS" (parameters set separately); Android also knows "SHA256withRSA/PSS". */
    private fun pss(): Signature = try {
        Signature.getInstance("RSASSA-PSS").apply { setParameter(PSSParameterSpec("SHA-256", "MGF1", MGF1ParameterSpec.SHA256, 32, 1)) }
    } catch (e: GeneralSecurityException) {
        Signature.getInstance("SHA256withRSA/PSS")
    }

    private fun fail(why: String): PatchbayResult.Err = PatchbayResult.Err(PatchbayError.Unauthorized(why))
}
