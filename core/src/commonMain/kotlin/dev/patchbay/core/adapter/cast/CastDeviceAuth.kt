package dev.patchbay.core.adapter.cast

import dev.patchbay.core.result.PatchbayError
import dev.patchbay.core.result.PatchbayResult

/**
 * Cast device authentication messages (`urn:x-cast:com.google.cast.tp.deviceauth`, binary protobuf), as Chromium and Open Screen send them:
 *
 * ```
 * DeviceAuthMessage { AuthChallenge challenge = 1; AuthResponse response = 2; AuthError error = 3; }
 * AuthChallenge     { SignatureAlgorithm signature_algorithm = 1; bytes sender_nonce = 2; HashAlgorithm hash_algorithm = 3; }
 * AuthResponse      { bytes signature = 1; bytes client_auth_certificate = 2; repeated bytes intermediate_certificate = 3;
 *                     SignatureAlgorithm signature_algorithm = 4; bytes sender_nonce = 5; HashAlgorithm hash_algorithm = 6; bytes crl = 7; }
 * AuthError         { ErrorType error_type = 1; }
 * SignatureAlgorithm: UNSPECIFIED = 0, RSASSA_PKCS1v15 = 1, RSASSA_PSS = 2.   HashAlgorithm: SHA1 = 0, SHA256 = 1.
 * ```
 *
 * The receiver answers a challenge by signing `sender_nonce || its TLS certificate (DER)` with its device key, and sends the device certificate.
 * The device certificate is stable for the life of the device, while the TLS certificate is short-lived; Patchbay pins the device certificate's key at
 * pairing so that a renewed TLS key can be told apart from an impostor (ADR 0019). Google's certificate chain is deliberately not checked: the pin is the
 * trust anchor (docs/protocols/cast.md). Pure and platform-free; every reply is untrusted and bounded.
 */
public object CastDeviceAuth {

    public const val NAMESPACE: String = "urn:x-cast:com.google.cast.tp.deviceauth"

    public const val SIGNATURE_RSA_PKCS1: Int = 1
    public const val SIGNATURE_RSA_PSS: Int = 2
    public const val HASH_SHA1: Int = 0
    public const val HASH_SHA256: Int = 1

    private const val MAX_SIGNATURE = 1_024
    private const val MAX_CERTIFICATE = 8_192
    private const val MAX_NONCE = 64
    private const val MAX_INTERMEDIATES = 4

    /** What the device sent back. [nonce] is null when an older receiver leaves it out; then it signed its TLS certificate alone. */
    public class Response(
        public val signature: ByteArray,
        public val deviceCertificate: ByteArray,
        public val signatureAlgorithm: Int,
        public val hashAlgorithm: Int,
        public val nonce: ByteArray?,
    ) {
        /** The bytes the device signed: the nonce it echoed (if any) followed by the TLS certificate it presented. */
        public fun signedData(tlsCertificate: ByteArray): ByteArray = (nonce ?: ByteArray(0)) + tlsCertificate
    }

    /** A DeviceAuthMessage carrying a challenge: RSASSA-PKCS1-v1_5 over SHA-256, with [nonce]. */
    public fun challenge(nonce: ByteArray): ByteArray {
        require(nonce.size in 16..MAX_NONCE) { "nonce size" }
        val inner = Writer().apply { varint(1, SIGNATURE_RSA_PKCS1.toLong()); bytes(2, nonce); varint(3, HASH_SHA256.toLong()) }.toByteArray()
        return Writer().apply { bytes(1, inner) }.toByteArray()
    }

    /** Reads a DeviceAuthMessage from a device. An AuthError, a missing response or anything malformed is an error. */
    public fun parseResponse(message: ByteArray): PatchbayResult<Response> {
        if (message.isEmpty() || message.size > CastProtocol.MAX_MESSAGE_BYTES) return violation("size")
        var response: ByteArray? = null
        var error = false
        val outer = Reader(message)
        while (outer.more()) {
            val (field, wire) = outer.tag() ?: return violation("bad tag")
            when {
                field == 2 && wire == 2 -> response = outer.bytes(CastProtocol.MAX_MESSAGE_BYTES) ?: return violation("bad response")
                field == 3 && wire == 2 -> { outer.bytes(64) ?: return violation("bad error"); error = true }
                else -> if (!outer.skip(wire)) return violation("bad field")
            }
        }
        if (error) return PatchbayResult.Err(PatchbayError.Unsupported("the device declined to authenticate"))
        val body = response ?: return violation("no response")
        var signature: ByteArray? = null
        var certificate: ByteArray? = null
        var nonce: ByteArray? = null
        var signatureAlgorithm = SIGNATURE_RSA_PKCS1 // the proto default
        var hashAlgorithm = HASH_SHA1 // the proto default
        var intermediates = 0
        val r = Reader(body)
        while (r.more()) {
            val (field, wire) = r.tag() ?: return violation("bad tag")
            when {
                field == 1 && wire == 2 -> signature = r.bytes(MAX_SIGNATURE) ?: return violation("signature")
                field == 2 && wire == 2 -> certificate = r.bytes(MAX_CERTIFICATE) ?: return violation("certificate")
                field == 3 && wire == 2 -> { r.bytes(MAX_CERTIFICATE) ?: return violation("intermediate"); if (++intermediates > MAX_INTERMEDIATES) return violation("too many intermediates") }
                field == 4 && wire == 0 -> signatureAlgorithm = r.varint()?.toInt() ?: return violation("signature algorithm")
                field == 5 && wire == 2 -> nonce = r.bytes(MAX_NONCE) ?: return violation("nonce")
                field == 6 && wire == 0 -> hashAlgorithm = r.varint()?.toInt() ?: return violation("hash algorithm")
                else -> if (!r.skip(wire)) return violation("bad field")
            }
        }
        if (signature == null || signature.isEmpty() || certificate == null || certificate.isEmpty()) return violation("signature or certificate missing")
        if (signatureAlgorithm == 0) signatureAlgorithm = SIGNATURE_RSA_PKCS1
        if (signatureAlgorithm !in SIGNATURE_RSA_PKCS1..SIGNATURE_RSA_PSS || hashAlgorithm !in HASH_SHA1..HASH_SHA256) {
            return PatchbayResult.Err(PatchbayError.Unsupported("unknown signature or hash algorithm"))
        }
        return PatchbayResult.Ok(Response(signature, certificate, signatureAlgorithm, hashAlgorithm, nonce))
    }

    private fun violation(why: String): PatchbayResult.Err = PatchbayResult.Err(PatchbayError.ProtocolViolation("device auth: $why"))

    // ---- minimal protobuf (varint and length-delimited fields; what these messages use) -------------------------------------------

    private class Writer {
        private val out = ArrayList<Byte>()
        private fun raw(v0: Long) { var v = v0; while (v >= 0x80 || v < 0) { out += ((v and 0x7F) or 0x80).toByte(); v = v ushr 7 }; out += v.toByte() }
        fun varint(field: Int, v: Long) { raw((field shl 3).toLong()); raw(v) }
        fun bytes(field: Int, b: ByteArray) { raw(((field shl 3) or 2).toLong()); raw(b.size.toLong()); b.forEach { out += it } }
        fun toByteArray(): ByteArray = out.toByteArray()
    }

    private class Reader(private val b: ByteArray) {
        private var i = 0
        fun more(): Boolean = i < b.size
        fun varint(): Long? {
            var result = 0L; var shift = 0
            while (i < b.size && shift <= 63) {
                val x = b[i++].toInt() and 0xFF
                result = result or ((x and 0x7F).toLong() shl shift)
                if (x and 0x80 == 0) return result
                shift += 7
            }
            return null
        }
        fun tag(): Pair<Int, Int>? {
            val t = varint() ?: return null
            if (t < 0 || t > Int.MAX_VALUE) return null
            val field = (t ushr 3).toInt()
            return if (field == 0) null else field to (t and 7).toInt()
        }
        fun bytes(max: Int): ByteArray? {
            val n = varint() ?: return null
            if (n < 0 || n > max || n > b.size - i) return null
            return b.copyOfRange(i, i + n.toInt()).also { i += n.toInt() }
        }
        fun skip(wire: Int): Boolean = when (wire) {
            0 -> varint() != null
            1 -> if (i + 8 <= b.size) { i += 8; true } else false
            2 -> bytes(CastProtocol.MAX_MESSAGE_BYTES) != null
            5 -> if (i + 4 <= b.size) { i += 4; true } else false
            else -> false
        }
    }
}
