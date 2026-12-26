package dev.patchbay.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.platform.ClipboardManager
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import dev.patchbay.core.adapter.Pace
import dev.patchbay.core.adapter.bambu.BambuAdapter
import dev.patchbay.core.adapter.cast.CastAdapter
import dev.patchbay.core.adapter.homekit.HomeKitAdapter
import dev.patchbay.core.adapter.kasa.KasaAdapter
import dev.patchbay.core.adapter.tuya.TuyaLocalAdapter
import dev.patchbay.core.adapter.webos.WebOsAdapter
import dev.patchbay.core.discovery.Finding
import dev.patchbay.core.discovery.HapAdvert
import dev.patchbay.core.home.LanHome
import dev.patchbay.core.home.ScanState
import dev.patchbay.core.model.DeviceKind
import dev.patchbay.core.model.Reachability
import dev.patchbay.core.net.NetGuard
import dev.patchbay.core.store.HomeStore
import dev.patchbay.core.store.InMemoryHomeStore
import dev.patchbay.simulators.BambuSimulator
import dev.patchbay.simulators.CastSimulator
import dev.patchbay.simulators.DemoLiveHome
import dev.patchbay.simulators.HomeKitSimulator
import dev.patchbay.simulators.KasaSimulator
import dev.patchbay.simulators.TuyaAnnouncer
import dev.patchbay.simulators.TuyaSimulator
import dev.patchbay.simulators.WebOsSimulator
import dev.patchbay.ui.designsystem.FormFactor
import dev.patchbay.ui.screens.AppSettings
import dev.patchbay.ui.screens.Appearance
import dev.patchbay.ui.screens.PhoneApp
import java.io.File
import java.security.KeyStore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image

/**
 * The first evening in a home with several systems: the real phone screens over the real engine, over loopback, against every simulator at once. Nothing is faked in
 * between, so this is where parts that work on their own but not together show up. With PATCHBAY_REHEARSAL set to a folder, it leaves a picture of every step there.
 */
@OptIn(ExperimentalTestApi::class)
class DressRehearsalTest {
    private val password = "testpass".toCharArray()
    private fun keys(name: String) = KeyStore.getInstance("PKCS12").apply { File("../simulators/src/jvmTest/resources/tls/$name").inputStream().use { load(it, password) } }

    /** What stands in the house. */
    private inner class House : AutoCloseable {
        val livingTv = WebOsSimulator("127.0.1.1", keys("device-a.p12"), password, uuid = "tv-living", model = "OLED65C3PUA")
        val bedroomTv = WebOsSimulator("127.0.1.2", keys("device-b.p12"), password, uuid = "tv-bedroom", model = "43UQ7590PUB", wssPort = livingTv.wssPort, ssdpPort = livingTv.ssdpPort)
        val ecobee = HomeKitSimulator("127.0.1.3")
        val printer = BambuSimulator("127.0.1.4", "0948AD4A0B00001", "12345678", keys("device-a.p12"), password)
        val kitchen = CastSimulator("127.0.1.5", keys("device-a.p12"), password, friendlyName = "Kitchen speaker").also { it.appRunning = false }
        val plug = KasaSimulator("127.0.1.6", "A".repeat(40), model = "KP115(US)", alias = "Coffee machine", meter = "mw")
        val strip = KasaSimulator("127.0.1.7", "B".repeat(40), model = "HS300(US)", alias = "Desk strip", outlets = 3, port = plug.port)
        private fun light(i: Int, port: Int = 0) = TuyaSimulator("127.0.1.${20 + i}", "bf00000000000000000$i", "0123456789abcde$i", port = port, version = if (i % 2 == 0) "3.4" else "3.3")
        val lights = light(0).let { first -> listOf(first) + (1..4).map { light(it, first.port) } }
        private val announcer = TuyaAnnouncer(lights)

        fun engine(scope: CoroutineScope, store: HomeStore): LanHome {
            val guard = NetGuard(); val pace = Pace()
            val seen = CastAdapter.CastFinder {
                listOf(
                    Finding(ecobee.address, emptySet(), setOf("_hap._tcp"), setOf(ecobee.port), "Hallway", "ecobee Premium", null, HapAdvert(ecobee.port, ecobee.accessoryId, 9, true)),
                    Finding(kitchen.address, emptySet(), setOf("_googlecast._tcp"), setOf(kitchen.port), "Kitchen speaker", "Google Nest Mini", null, null, mapOf("_googlecast._tcp" to "9f1c2d3e4b5a69788796a5b4c3d2e1f0")),
                )
            }
            val tvs = listOf(livingTv.address, bedroomTv.address)
            return LanHome(
                guard,
                listOf(
                    WebOsAdapter(guard, WebOsAdapter.Config(ssdpTargets = tvs, ssdpPort = livingTv.ssdpPort, wssPort = livingTv.wssPort, scanWindowMs = 600, replyTimeoutMs = 2_000, pairingTimeoutMs = 5_000, pollIntervalMs = 150, bindLoopbackOnly = true, wolTargets = emptyList(), wolPort = livingTv.wolPort), pace = pace),
                    HomeKitAdapter(guard, seen, HomeKitAdapter.Config(pollIntervalMs = 200), pace = pace),
                    CastAdapter(guard, seen, CastAdapter.Config(port = kitchen.port, heartbeatMs = 500), pace = pace),
                    BambuAdapter(guard, BambuAdapter.Config(ssdpTargets = listOf(printer.address), ssdpPorts = listOf(printer.ssdpPort), mqttPort = printer.mqttPort, scanWindowMs = 600, bindLoopbackOnly = true, notifyPort = 0), pace = pace),
                    KasaAdapter(guard, scope, KasaAdapter.Config(scanTargets = listOf(plug.address, strip.address), port = plug.port, scanWindowMs = 600, includeLocalBroadcasts = false, pollIntervalMs = 150), pace = pace),
                    TuyaLocalAdapter(guard, TuyaLocalAdapter.Config(port = lights[0].port, ioTimeoutMs = 1_500, pollIntervalMs = 150, scanWindowMs = 900, listenPorts = listOf(announcer.port), askTargets = emptyList(), bindLoopbackOnly = true), pace = pace),
                ),
                scope, null, store, pace = pace,
            )
        }

        override fun close() { announcer.close(); listOf(livingTv, bedroomTv, ecobee, printer, kitchen, plug, strip).forEach { it.close() }; lights.forEach { it.close() } }
    }

    private val pictures = System.getenv("PATCHBAY_REHEARSAL")?.let(::File)?.also { it.mkdirs() }
    private var step = 0

    private fun ComposeUiTest.picture(name: String) {
        waitForIdle()
        val dir = pictures ?: return
        val png = Image.makeFromBitmap(onRoot().captureToImage().asSkiaBitmap()).encodeToData(EncodedImageFormat.PNG)!!.bytes
        File(dir, "%02d_%s.png".format(++step, name)).writeBytes(png)
    }

    private fun ComposeUiTest.waitFor(text: String, substring: Boolean = false, ms: Long = 15_000) =
        try { waitUntil(timeoutMillis = ms) { onAllNodesWithText(text, substring).fetchSemanticsNodes().isNotEmpty() } } catch (e: Throwable) { picture("stuck"); throw AssertionError("never saw \"$text\"", e) }

    private fun ComposeUiTest.button(text: String): SemanticsNodeInteraction = onNode(hasText(text) and hasClickAction())
    /** The bar at the top of a page; the TV has a Home key too, and so do the tabs. */
    private fun ComposeUiTest.back() { onAllNodes(hasText("Home") and hasClickAction()).onFirst().performClick(); waitForIdle() }

    /** A tile says its name and state in one breath. */
    private fun ComposeUiTest.tile(name: String): SemanticsNodeInteraction = onNode(hasContentDescription("$name, ", substring = true))
    private fun ComposeUiTest.tap(text: String) { waitFor(text); button(text).apply { runCatching { performScrollTo() } }.performClick(); waitForIdle() }

    @Test
    @Suppress("DEPRECATION")
    fun theFirstEvening(): Unit = runComposeUiTest {
        val house = House(); val store = InMemoryHomeStore()
        var scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        var live by mutableStateOf(house.engine(scope, store))
        val clipboard = object : ClipboardManager {
            var held = ""
            override fun setText(annotatedString: AnnotatedString) { held = annotatedString.text }
            override fun getText(): AnnotatedString = AnnotatedString(held)
        }
        val settings = AppSettings(Appearance.SYSTEM, {}, {}, "android-keystore", "On this phone", portable = false, version = "rehearsal")
        try {
            show(FormFactor.PHONE) {
                CompositionLocalProvider(LocalClipboardManager provides clipboard) {
                    Column(Modifier.requiredSize(412.dp, 760.dp)) { key(live) { PhoneApp(live, settings, ::DemoLiveHome) } }
                }
            }
            picture("first")
            tap("Find my devices")
            waitFor("5 devices need pairing")
            waitUntil(timeoutMillis = 10_000) { live.devices.value.size >= 14 }
            picture("found")
            assertEquals(14, live.devices.value.size)

            // Pairing, one after the other, without going back to the list.
            tap("Pair them")
            picture("pair_first")
            for (name in live.devices.value.filter { it.needsPairing && it.device.adapter !in live.keyLists }.map { it.device.name }) {
                waitFor("Pair $name")
                tap("Pair")
                // Whatever it asks, in whatever order it asks it.
                val code = mapOf("Hallway" to "31415926", "Workshop H2D" to "12345678")[name]
                var asked = ""
                while (true) {
                    fun sees(text: String) = onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
                    try { waitUntil(timeoutMillis = 15_000) { (sees("” yours?") && asked != "trust") || (sees("code") && onAllNodesWithText("OK").fetchSemanticsNodes().isNotEmpty() && asked != "code") || sees("Name it and place it") || sees("That didn't work") } } catch (e: Throwable) { picture("stuck"); throw AssertionError("$name stopped after \"$asked\"", e) }
                    if (sees("Name it and place it")) break
                    if (sees("That didn't work")) { picture("failed"); throw AssertionError("$name did not pair") }
                    if (sees("” yours?")) { picture("trust_" + name.takeLast(4)); tap("Trust"); asked = "trust" } else {
                        picture("code_" + name.take(4))
                        onAllNodes(hasSetTextAction()).onFirst().performTextInput(code!!); tap("OK"); asked = "code"
                    }
                }
                waitFor("Name it and place it")
                picture("named_" + name.replace(' ', '_'))
                val room = if (name.startsWith("LG")) (if (name.endsWith("2")) "Bedroom" else "Living room") else null
                if (room != null) tap(room)
                tap("Done")
                waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Name it and place it").fetchSemanticsNodes().isEmpty() }
            }
            picture("all_paired")
            assertEquals(setOf("Living room TV", "Bedroom TV"), live.devices.value.filter { it.device.kind == DeviceKind.TV }.map { it.device.name }.toSet())

            // The lights: one paste, one key wrong (a light that was added to its app again since).
            val names = listOf("Living room lamp left", "Living room lamp right", "Bedroom ceiling", "Bedside lamp", "Kitchen strip")
            fun list(wrong: Int?) = names.withIndex().joinToString(",", "[", "]") { (i, n) -> """{"id":"${house.lights[i].deviceId}","key":"${if (i == wrong) "ffffffffffffffff" else "0123456789abcde$i"}","name":"$n"}""" }
            clipboard.held = list(wrong = 3)
            tap("Paste keys")
            waitFor("4 lights are ready.", substring = true, ms = 30_000)
            waitFor("Didn't accept the key: Bedside lamp", substring = true)
            picture("one_key_wrong")
            clipboard.held = list(wrong = null)
            tap("Paste keys")
            waitFor("Bedside lamp is ready.", substring = true)
            assertEquals("", clipboard.held)
            picture("keys_done")
            tap("Done")

            // Rooms for the rest: those whose name says it in one tap.
            tap("Set up")
            picture("rooms")
            tap("Use these")
            waitUntil(timeoutMillis = 5_000) { live.devices.value.count { it.device.roomId?.value == "Living room" } == 3 }
            picture("rooms_left")
            tap("Close")
            picture("home")
            println("REHEARSAL " + live.devices.value.joinToString("; ") { "${it.device.name} [${it.device.model}] pair=${it.needsPairing} room=${it.device.roomId?.value} ${it.snapshot?.reachability}" })

            // Living with it: a tap on a tile reaches the lamp at once.
            val ceiling = house.lights[2]
            assertTrue(ceiling.lit)
            val t0 = System.nanoTime()
            tile("Bedroom ceiling").performScrollTo().performClick()
            waitUntil(timeoutMillis = 3_000) { !ceiling.lit }
            println("REHEARSAL tap to lamp: ${(System.nanoTime() - t0) / 1_000_000} ms")
            // A whole room.
            tap("Living room")
            picture("room")
            onNode(hasContentDescription("All lights") or (hasText("All lights") and hasClickAction())).performClick()
            waitUntil(timeoutMillis = 5_000) { house.lights.take(2).none { it.lit } }
            tap("Done")
            // The TV: its remote and its apps. Which of the two sets it is depends on which answered the search first; its model says so.
            val model = live.devices.value.first { it.device.name == "Bedroom TV" }.device.model
            val (bedroom, other) = listOf(house.livingTv, house.bedroomTv).partition { it.model == model }.let { (a, b) -> a.single() to b.single() }
            tile("Bedroom TV").performScrollTo().performClick()
            waitFor("Navigate")
            picture("tv")
            tap("OK"); tap("Netflix")
            waitUntil(timeoutMillis = 5_000) { bedroom.pressed.toList() == listOf("ENTER") && bedroom.front == "netflix" }
            assertEquals("com.webos.app.hdmi2", other.front, "the other TV is left alone")
            back()
            // The thermostat and the printer.
            tile("Hallway").performScrollTo().performClick()
            waitFor("+0.5"); picture("thermostat")
            onAllNodesWithText("+0.5").onFirst().performScrollTo().performClick()
            waitUntil(timeoutMillis = 5_000) { house.ecobee.writes.isNotEmpty() }
            back()
            tile("Workshop H2D").performScrollTo().performClick()
            waitFor("Temperatures"); picture("printer")
            back()

            // The next morning: a new process, the same storage. Nothing is asked again, and everything is there within moments.
            val before = live.devices.value.map { it.device.name to it.device.roomId?.value }.toSet()
            scope.cancel()
            scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            val t1 = System.nanoTime()
            live = house.engine(scope, store)
            waitUntil(timeoutMillis = 10_000) { live.devices.value.size == 14 && live.devices.value.all { it.snapshot?.reachability == Reachability.ONLINE } }
            println("REHEARSAL everything back after ${(System.nanoTime() - t1) / 1_000_000} ms")
            assertEquals(before, live.devices.value.map { it.device.name to it.device.roomId?.value }.toSet())
            picture("next_morning")
            tap("Scan")
            waitUntil(timeoutMillis = 10_000) { live.scanState.value == ScanState.DONE }
            picture("scanned_again")
            assertEquals(14, live.devices.value.size, "a second search finds the same devices")
            assertTrue(onAllNodesWithText("need", substring = true).fetchSemanticsNodes().isEmpty(), "nothing left to set up")
        } finally { scope.cancel(); house.close() }
    }

    /** Codes mistyped, a "No" on the TV, and a change of mind halfway: each says what happened, and trying again works from where you are. */
    @Test
    fun anEveningOfMistakes(): Unit = runComposeUiTest {
        val house = House(); val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val live = house.engine(scope, InMemoryHomeStore())
        val settings = AppSettings(Appearance.SYSTEM, {}, {}, "android-keystore", "On this phone", portable = false, version = "rehearsal")
        fun sees(text: String) = onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
        fun failure(what: String) {
            waitFor("That didn't work")
            println("MISTAKE $what: " + onAllNodesWithText("", substring = true).fetchSemanticsNodes().flatMap { n -> n.config.getOrElse(androidx.compose.ui.semantics.SemanticsProperties.Text) { emptyList() }.map { it.text } }.let { all -> all.getOrNull(all.indexOf("That didn't work") + 1) })
            picture("failed_$what"); tap("Close")
        }
        fun pairOnly(name: String) { while (true) { waitFor("Pair ", substring = true); waitForIdle(); if (sees("Pair $name") && !onAllNodesWithText("Pair $name").fetchSemanticsNodes().isEmpty()) return; tap("Skip") } }
        fun type(code: String) { waitUntil(timeoutMillis = 10_000) { onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isNotEmpty() }; onAllNodes(hasSetTextAction()).onFirst().performTextInput(code); tap("OK") }
        try {
            show(FormFactor.PHONE) { Column(Modifier.requiredSize(412.dp, 760.dp)) { PhoneApp(live, settings, ::DemoLiveHome) } }
            tap("Find my devices")
            waitFor("5 devices need pairing")
            waitUntil(timeoutMillis = 10_000) { live.scanState.value == ScanState.DONE }

            tap("Pair them"); pairOnly("Hallway")
            tap("Pair"); type("11122333"); failure("thermostat_code")
            waitFor("Pair Hallway")
            tap("Pair"); type("31415926"); waitFor("yours?", substring = true); tap("Trust"); waitFor("Name it and place it"); tap("Skip")

            house.livingTv.userAccepts = false; house.bedroomTv.userAccepts = false
            pairOnly("LG webOS TV")
            tap("Pair"); waitFor("yours?", substring = true); tap("Cancel")
            waitFor("Pair LG webOS TV") // nothing to complain about: it was the owner's choice
            tap("Pair"); waitFor("yours?", substring = true); tap("Trust"); failure("tv_said_no")
            house.livingTv.userAccepts = true; house.bedroomTv.userAccepts = true
            tap("Pair"); waitFor("yours?", substring = true); tap("Trust"); waitFor("Name it and place it"); tap("Skip")

            while (!sees("Pair Workshop H2D") || onAllNodesWithText("Pair Workshop H2D").fetchSemanticsNodes().isEmpty()) { if (sees("Not now") && !sees("to go") && !sees("Skip")) break; tap("Skip") }
            tap("Pair"); waitFor("yours?", substring = true); tap("Trust"); type("87654321"); failure("printer_code")
            tap("Pair"); waitFor("yours?", substring = true); tap("Trust"); type("12345678"); waitFor("Name it and place it"); tap("Done")
            // Switched off between the search and the pairing.
            house.kitchen.close()
            waitForIdle()
            println("MISTAKE left: " + live.devices.value.filter { it.needsPairing && it.device.adapter !in live.keyLists }.map { it.device.name })
        } finally { scope.cancel(); house.close() }
    }
}
