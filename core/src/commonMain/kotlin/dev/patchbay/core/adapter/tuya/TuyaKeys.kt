package dev.patchbay.core.adapter.tuya

import dev.patchbay.core.result.PatchbayError
import dev.patchbay.core.result.PatchbayResult
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * Local keys for many devices at once, as the owner copied them: a JSON list with "id", "key" (or "local_key") and "name", which is what tinytuya's
 * devices.json and tuya-local-key's JSON output look like. Everything else in it is ignored. Pasted text is untrusted: bounded, and never quoted in an error.
 */
internal object TuyaKeys {
    const val MAX_CHARS = 512 * 1024
    const val MAX_KEYS = 200
    private val ID = Regex("^[A-Za-z0-9]{20,24}$")

    class Entry(val deviceId: String, val key: String, val name: String?) {
        override fun toString(): String = "Entry(redacted)"
    }

    fun parse(text: String): PatchbayResult<List<Entry>> {
        if (text.length > MAX_CHARS) return invalid("That's too much text to be a list of keys")
        val list = try {
            Json.parseToJsonElement(text.trim()) as? JsonArray
        } catch (e: SerializationException) {
            null
        } catch (e: IllegalArgumentException) {
            null
        }
        val entries = list.orEmpty().asSequence().mapNotNull { (it as? JsonObject)?.let(::entry) }.distinctBy { it.deviceId }.take(MAX_KEYS).toList()
        return if (entries.isEmpty()) invalid("There are no keys on the clipboard. Copy all of the text the key helper shows, then try again") else PatchbayResult.Ok(entries)
    }

    private fun entry(o: JsonObject): Entry? {
        fun text(name: String) = (o[name] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull
        val id = text("id")?.takeIf(ID::matches) ?: return null
        val key = (text("key") ?: text("local_key"))?.takeIf { k -> k.length == 16 && k.all { it.code in 33..126 } } ?: return null
        return Entry(id, key, text("name")?.take(200))
    }

    private fun invalid(why: String) = PatchbayResult.Err(PatchbayError.InvalidArgument(why))
}
