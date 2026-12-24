package dev.patchbay.core.adapter.kasa

import dev.patchbay.core.result.PatchbayError
import dev.patchbay.core.result.PatchbayResult
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject

/**
 * TP-Link Kasa "legacy" local protocol (docs/protocols/kasa.md): JSON on TCP/UDP 9999, obfuscated with an
 * XOR autokey stream (initial key 171). It is not encryption and has no authentication; it only hides
 * the JSON from casual capture. Newer firmware speaks KLAP and needs the owner's TP-Link account hash.
 * That is out of scope until an ADR approves storing it, so such plugs are simply not found here.
 *
 * Pure and platform-free. Every inbound message is untrusted: size-bounded, type- and range-checked,
 * rejected (never clamped) when out of spec. Unknown fields are ignored.
 */
public object KasaProtocol {

    public const val PORT: Int = 9999
    public const val MAX_MESSAGE_BYTES: Int = 4_096
    private const val INITIAL_KEY: Int = 171
    private const val MAX_TEXT = 64

    private val json = Json { isLenient = false }

    // ---- obfuscation ----------------------------------------------------------------------------

    public fun scramble(plain: ByteArray): ByteArray {
        var key = INITIAL_KEY
        return ByteArray(plain.size) { i ->
            val out = key xor (plain[i].toInt() and 0xFF)
            key = out
            out.toByte()
        }
    }

    public fun unscramble(cipher: ByteArray): ByteArray {
        var key = INITIAL_KEY
        return ByteArray(cipher.size) { i ->
            val c = cipher[i].toInt() and 0xFF
            val out = key xor c
            key = c
            out.toByte()
        }
    }

    /** TCP framing: 4-byte big-endian length, then the scrambled JSON. */
    public fun frame(message: String): ByteArray {
        val body = scramble(message.encodeToByteArray())
        require(body.size <= MAX_MESSAGE_BYTES) { "message too large" }
        val n = body.size
        return byteArrayOf((n ushr 24).toByte(), (n ushr 16).toByte(), (n ushr 8).toByte(), n.toByte()) + body
    }

    /** Reads the declared length from a TCP header. Rejects anything over [MAX_MESSAGE_BYTES]. */
    public fun frameLength(header: ByteArray): PatchbayResult<Int> {
        if (header.size != 4) return violation("short header")
        val n = ((header[0].toInt() and 0xFF) shl 24) or ((header[1].toInt() and 0xFF) shl 16) or
            ((header[2].toInt() and 0xFF) shl 8) or (header[3].toInt() and 0xFF)
        return if (n in 2..MAX_MESSAGE_BYTES) PatchbayResult.Ok(n) else violation("declared length out of range")
    }

    // ---- outbound -------------------------------------------------------------------------------

    public const val GET_SYSINFO: String = """{"system":{"get_sysinfo":{}}}"""

    /** Switches the plug, or one [outlet] of a strip. */
    public fun setRelay(on: Boolean, outlet: String? = null): String {
        require(outlet == null || OUTLET_ID.matches(outlet)) { "invalid outlet id" }
        val which = if (outlet == null) "" else """"context":{"child_ids":["$outlet"]},"""
        return """{$which"system":{"set_relay_state":{"state":${if (on) 1 else 0}}}}"""
    }

    /** Asks what goes through the plug, or one [outlet] of a strip. */
    public fun readMeter(outlet: String? = null): String {
        require(outlet == null || OUTLET_ID.matches(outlet)) { "invalid outlet id" }
        return """{${if (outlet == null) "" else """"context":{"child_ids":["$outlet"]},"""}"emeter":{"get_realtime":{}}}"""
    }

    /** Older plugs answer in watts and kilowatt-hours, newer ones in thousandths of a watt and watt-hours. */
    public fun parseMeter(plain: ByteArray): PatchbayResult<Energy> {
        if (plain.size > MAX_MESSAGE_BYTES) return violation("too large")
        val r = (parseObject(plain)?.get("emeter") as? JsonObject)?.get("get_realtime") as? JsonObject ?: return violation("no get_realtime")
        if ((r["err_code"].int() ?: 0) != 0) return PatchbayResult.Err(PatchbayError.Unsupported("this plug doesn't measure"))
        fun number(k: String) = (r[k] as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull
        val watts = number("power_mw")?.div(1_000) ?: number("power") ?: return violation("no power")
        // Meters read a little below zero with nothing plugged in.
        if (watts !in -5.0..20_000.0) return violation("power out of range")
        val total = (number("total_wh")?.div(1_000) ?: number("total"))?.takeIf { it in 0.0..10_000_000.0 }
        return PatchbayResult.Ok(Energy(watts.coerceAtLeast(0.0), total))
    }

    /** A dimmer's level, 1 to 100. It doesn't switch it on. */
    public fun setBrightness(percent: Int): String = """{"smartlife.iot.dimmer":{"set_brightness":{"brightness":${percent.coerceIn(1, 100)}}}}"""

    private const val MAX_OUTLETS = 8
    private val OUTLET_ID = Regex("^[A-Za-z0-9_]{1,64}$")

    /** UDP discovery datagrams carry the scrambled JSON with no length prefix. */
    public val discoveryDatagram: ByteArray = scramble(GET_SYSINFO.encodeToByteArray())

    // ---- inbound --------------------------------------------------------------------------------

    public data class Sysinfo(
        val deviceKey: String,
        val alias: String,
        val model: String,
        val firmware: String?,
        val relayOn: Boolean,
        /** The outlets of a strip or double plug, in its own order; empty for anything with one switch. */
        val outlets: List<Outlet> = emptyList(),
        /** 1 to 100 for a dimmer, also while it is off; null for anything that only switches. */
        val brightness: Int? = null,
        /** It measures power, for every outlet on its own if it is a strip. */
        val measures: Boolean = false,
    )

    public data class Energy(val watts: Double, val totalKwh: Double?)

    /** One switched outlet of a strip. [id] is what the strip wants to be told which one is meant. */
    public data class Outlet(val id: String, val alias: String, val on: Boolean)

    /** Parses a get_sysinfo reply that has already been unscrambled: plugs, switches, dimmers and strips (docs/protocols/recordings.md). */
    public fun parseSysinfo(plain: ByteArray): PatchbayResult<Sysinfo> {
        if (plain.size > MAX_MESSAGE_BYTES) return violation("too large")
        val root = parseObject(plain) ?: return violation("not a JSON object")
        val info = (root["system"] as? JsonObject)?.get("get_sysinfo") as? JsonObject ?: return violation("no get_sysinfo")
        if (info["err_code"].int() ?: 0 != 0) return violation("device reported an error")
        val type = info["type"].text() ?: info["mic_type"].text() ?: return violation("no type")
        if (type != "IOT.SMARTPLUGSWITCH") return PatchbayResult.Err(PatchbayError.Unsupported("not a Kasa plug or switch ($type)"))
        val children = (info["children"] as? JsonArray)?.takeIf { it.isNotEmpty() }
        if (children != null && children.size > MAX_OUTLETS) return violation("too many outlets")
        val outlets = children.orEmpty().map { c ->
            val o = c as? JsonObject ?: return violation("outlet is not an object")
            val state = o["state"].int()?.takeIf { it == 0 || it == 1 } ?: return violation("outlet without a state")
            Outlet(o["id"].text()?.takeIf(OUTLET_ID::matches) ?: return violation("outlet without a usable id"), o["alias"].text() ?: "", state == 1)
        }
        // A strip has no switch of its own; it counts as on while any outlet is.
        val relay = if (outlets.isNotEmpty()) (if (outlets.any { it.on }) 1 else 0) else info["relay_state"].int() ?: return violation("relay_state missing")
        if (relay != 0 && relay != 1) return violation("relay_state out of range")
        val id = info["deviceId"].text()?.takeIf { it.length == 40 && it.all(::isHex) }
            ?: info["mac"].text()?.filter { it != ':' && it != '-' }?.takeIf { it.length == 12 && it.all(::isHex) }
            ?: return violation("no usable device id")
        val model = info["model"].text() ?: return violation("model missing")
        val alias = info["alias"].text() ?: ""
        return PatchbayResult.Ok(Sysinfo(id.lowercase(), alias, model, info["sw_ver"].text(), relay == 1, outlets, info["brightness"].int()?.takeIf { it in 0..100 && outlets.isEmpty() }?.coerceAtLeast(1), "ENE" in info["feature"].text().orEmpty().split(':')))
    }

    /** Parses a set_relay_state reply. Ok only when err_code is 0. */
    public fun parseSetRelay(plain: ByteArray): PatchbayResult<Unit> = parseAnswer(plain, "system", "set_relay_state")

    public fun parseSetBrightness(plain: ByteArray): PatchbayResult<Unit> = parseAnswer(plain, "smartlife.iot.dimmer", "set_brightness")

    private fun parseAnswer(plain: ByteArray, service: String, call: String): PatchbayResult<Unit> {
        val root = parseObject(plain) ?: return violation("not a JSON object")
        val r = (root[service] as? JsonObject)?.get(call) as? JsonObject ?: return violation("no $call")
        val code = r["err_code"].int() ?: return violation("err_code missing")
        return if (code == 0) PatchbayResult.Ok(Unit) else PatchbayResult.Err(PatchbayError.Unreachable("plug refused the command (err_code $code)"))
    }

    // ---- helpers --------------------------------------------------------------------------------

    private fun parseObject(bytes: ByteArray): JsonObject? {
        if (bytes.isEmpty() || bytes.size > MAX_MESSAGE_BYTES) return null
        if (bytes.count { it == '{'.code.toByte() || it == '['.code.toByte() } > 32) return null
        return try {
            json.parseToJsonElement(bytes.decodeToString(throwOnInvalidSequence = true)).jsonObject
        } catch (e: Exception) {
            null
        }
    }

    /** Integer-valued JSON number only: rejects strings, booleans and fractions. */
    private fun JsonElement?.int(): Int? =
        (this as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull

    private fun JsonElement?.text(): String? =
        (this as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull
            ?.takeIf { it.length <= MAX_TEXT && it.none { c -> c.isISOControl() } }

    private fun isHex(c: Char): Boolean = c in '0'..'9' || c in 'a'..'f' || c in 'A'..'F'

    private fun violation(why: String): PatchbayResult.Err = PatchbayResult.Err(PatchbayError.ProtocolViolation("kasa: $why"))
}
