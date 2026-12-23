package dev.patchbay.core.adapter.tuya

import dev.patchbay.core.result.PatchbayError
import dev.patchbay.core.result.PatchbayResult
import java.security.GeneralSecurityException
import java.security.MessageDigest
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put

/**
 * What a Tuya device says about itself on the LAN: every few seconds it broadcasts its device id to UDP port 6666 (plain) or 6667 (sealed); devices on
 * protocol 3.5 may only answer a question sent to port 7000. The key is the same for every Tuya device and app, so this is readable by anyone and
 * proves nothing: it only saves typing an address and an id. The local key is still needed to control anything.
 *
 * Checked against the tinytuya library (tools/interop/tuya_vectors.py).
 */
internal object TuyaAnnouncement {
    val LISTEN_PORTS = listOf(6666, 6667, 7000)
    const val ASK_PORT = 7000
    const val MAX_BYTES = 2_048
    private const val CMD_ASK = 0x25
    private const val HEADER_35 = 18
    private const val IV = 12
    private const val TAG = 16
    private val ID = Regex("^[A-Za-z0-9]{20,24}$")
    private val KEY: ByteArray = MessageDigest.getInstance("MD5").digest("yGAdlopoPVldABfn".toByteArray(Charsets.US_ASCII))
    private val json = Json

    /** The device id and protocol version in [datagram]; Ok(null) for another app's question, which is not a device. */
    fun parse(datagram: ByteArray): PatchbayResult<Heard?> {
        if (datagram.size !in 16..MAX_BYTES) return violation("size")
        val plain = try {
            open(datagram) ?: return violation("frame")
        } catch (e: GeneralSecurityException) {
            return violation("not readable (${e.javaClass.simpleName})")
        }
        val o = try {
            json.parseToJsonElement(plain.toString(Charsets.UTF_8).trimEnd('\u0000')) as? JsonObject
        } catch (e: SerializationException) {
            null
        } catch (e: IllegalArgumentException) {
            null
        } ?: return violation("not an announcement")
        if (text(o, "from") == "app") return PatchbayResult.Ok(null)
        val id = text(o, "gwId")?.takeIf(ID::matches) ?: return violation("no device id")
        return PatchbayResult.Ok(Heard(id, text(o, "version")?.takeIf { v -> v.length <= 4 && v.all { it.isDigit() || it == '.' } }))
    }

    class Heard(val deviceId: String, val version: String?)

    /** "Who is there?", as the Tuya app asks it. [ownAddress] is this device's own LAN address, where answers go. [iv] is 12 fresh random bytes. */
    fun question(ownAddress: String, iv: ByteArray): ByteArray =
        TuyaSecureFrames.encode35(0, CMD_ASK, buildJsonObject { put("from", "app"); put("ip", ownAddress) }.toString().toByteArray(), KEY, iv)

    private fun text(o: JsonObject, name: String): String? = (o[name] as? JsonPrimitive)?.contentOrNull

    private fun open(d: ByteArray): ByteArray? = when {
        d[0] == 0x00.toByte() && d[1] == 0x00.toByte() && d[2] == 0x55.toByte() && d[3] == 0xAA.toByte() ->
            when (val f = TuyaProtocol.decode(d, fromDevice = true)) {
                is PatchbayResult.Err -> null
                is PatchbayResult.Ok -> f.value.payload.let { if (it.firstOrNull() == '{'.code.toByte()) it else TuyaCipher.decrypt(KEY, it) }
            }
        d[0] == 0x00.toByte() && d[1] == 0x00.toByte() && d[2] == 0x66.toByte() && d[3] == 0x99.toByte() -> {
            val length = if (d.size < HEADER_35 + IV + TAG + 4) -1 else (d[16].toInt() and 0xFF shl 8) or (d[17].toInt() and 0xFF)
            val ends = d.copyOfRange(d.size - 4, d.size).contentEquals(byteArrayOf(0, 0, 0x99.toByte(), 0x66))
            if (length != d.size - HEADER_35 - 4 || !ends) null else {
                val plain = TuyaCipher.gcmOpen(KEY, d.copyOfRange(HEADER_35, HEADER_35 + IV), d.copyOfRange(4, HEADER_35), d.copyOfRange(HEADER_35 + IV, d.size - 4))
                // Some devices put a four-byte return code first.
                if (plain.size > 4 && plain[0] != '{'.code.toByte() && plain[4] == '{'.code.toByte()) plain.copyOfRange(4, plain.size) else plain
            }
        }
        d[0] == '{'.code.toByte() -> d
        else -> TuyaCipher.decrypt(KEY, d)
    }

    private fun violation(why: String): PatchbayResult.Err = PatchbayResult.Err(PatchbayError.ProtocolViolation("tuya announcement: $why"))
}
