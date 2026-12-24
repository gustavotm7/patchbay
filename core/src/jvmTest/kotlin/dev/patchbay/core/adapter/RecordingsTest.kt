package dev.patchbay.core.adapter

import dev.patchbay.core.adapter.bambu.BambuReport
import dev.patchbay.core.adapter.kasa.KasaProtocol
import dev.patchbay.core.model.CapabilityState
import dev.patchbay.core.result.PatchbayError
import dev.patchbay.core.result.PatchbayResult
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

/**
 * Reads recordings of real devices published by other projects, when a folder with them is given (docs/protocols/recordings.md says where they come from). Skipped otherwise:
 * nothing is downloaded, and the recordings are not part of this repository. What they taught is in the ordinary tests.
 */
class RecordingsTest {
    private fun files(variable: String): List<File> = System.getenv(variable)?.let { File(it).listFiles { f -> f.name.endsWith(".json") }!!.sorted() }.orEmpty()
    private fun json(f: File): JsonObject = Json.parseToJsonElement(f.readText()).jsonObject

    @Test
    fun everyRecordedPrinterIsUnderstood() {
        for (f in files("PATCHBAY_BAMBU_RECORDINGS")) {
            val root = json(f); val push = root["pushall"] ?: root
            val print = (BambuReport.parse(push.toString().encodeToByteArray()) as? PatchbayResult.Ok)?.value ?: throw AssertionError("${f.name}: refused")
            val st = BambuReport.toStates(print)
            val th = st.filterIsInstance<CapabilityState.PrinterThermalsState>().single(); val job = st.filterIsInstance<CapabilityState.PrintJobState>().single()
            val slots = st.filterIsInstance<CapabilityState.FilamentSlotsState>().singleOrNull()?.slots.orEmpty()
            println("${f.name}: ${job.stage} ${job.progress.value} % layer ${job.layer}/${job.totalLayers}; nozzles ${th.nozzles.map { "${it.current.value}->${it.target?.value}" }} bed ${th.bed.current.value}->${th.bed.target?.value} chamber ${th.chamber?.current?.value}; " +
                "${slots.groupBy { it.unitName }.mapValues { it.value.size }} in use ${slots.filter { it.active }.map { "${it.unitName}/${it.index} ${it.material}" }}; light ${st.filterIsInstance<CapabilityState.AuxLightState>().singleOrNull()?.on}")
        }
    }

    @Test
    fun everyRecordedPlugIsUnderstood() {
        for (f in files("PATCHBAY_KASA_RECORDINGS")) {
            val root = json(f)
            val info = (root["system"] as JsonObject)["get_sysinfo"] as JsonObject
            val r = KasaProtocol.parseSysinfo(JsonObject(mapOf("system" to JsonObject(mapOf("get_sysinfo" to info)))).toString().encodeToByteArray())
            val outlets = (info["children"] as? JsonArray)?.size ?: 0
            if ("SMARTPLUGSWITCH" in (info["type"] ?: info["mic_type"]).toString()) {
                val read = (r as? PatchbayResult.Ok)?.value ?: throw AssertionError("${f.name}: $r")
                val meter = (root["emeter"] as? JsonObject)?.get("get_realtime")
                if (read.measures && meter is JsonObject) assertTrue(KasaProtocol.parseMeter(JsonObject(mapOf("emeter" to JsonObject(mapOf("get_realtime" to meter)))).toString().encodeToByteArray()) is PatchbayResult.Ok, "${f.name}: $meter")
                assertTrue(read.outlets.size == outlets && (read.brightness != null) == ("brightness" in info), "${f.name}: $read")
            } else assertTrue((r as? PatchbayResult.Err)?.error is PatchbayError.Unsupported, "${f.name}: $r")
            println("${f.name}: ${(r as? PatchbayResult.Ok)?.value?.let { "${it.model}, outlets ${it.outlets.size}, brightness ${it.brightness}, measures ${it.measures}" } ?: "not a plug this reads"}")
        }
    }
}
