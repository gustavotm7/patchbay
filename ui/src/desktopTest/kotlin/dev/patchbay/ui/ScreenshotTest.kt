package dev.patchbay.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.patchbay.core.home.Automation
import dev.patchbay.core.home.DeviceEvent
import dev.patchbay.core.home.DeviceTrigger
import dev.patchbay.core.home.ScanState
import dev.patchbay.core.home.TriggerDetail
import dev.patchbay.simulators.DemoHome
import dev.patchbay.simulators.DemoLiveHome
import dev.patchbay.ui.designsystem.FormFactor
import dev.patchbay.ui.designsystem.PatchbayColors
import dev.patchbay.ui.designsystem.PatchbayPalettes
import dev.patchbay.ui.designsystem.PatchbayTheme
import dev.patchbay.ui.screens.ActivityScreen
import dev.patchbay.ui.screens.AppSettings
import dev.patchbay.ui.screens.Appearance
import dev.patchbay.ui.screens.AutomationEditor
import dev.patchbay.ui.screens.AutomationsScreen
import dev.patchbay.ui.screens.BackupFiles
import dev.patchbay.ui.screens.DesignSheet
import dev.patchbay.ui.screens.DesktopApp
import dev.patchbay.ui.screens.LanAccess
import dev.patchbay.ui.screens.LanStatus
import dev.patchbay.ui.screens.LiveDetail
import dev.patchbay.ui.screens.LiveDeviceList
import dev.patchbay.ui.screens.LocalBackupFiles
import dev.patchbay.ui.screens.LocalLanAccess
import dev.patchbay.ui.screens.NetworkScreen
import dev.patchbay.ui.screens.NoticeHost
import dev.patchbay.ui.screens.PairingDialogState
import dev.patchbay.ui.screens.PairingSheet
import dev.patchbay.ui.screens.PhoneApp
import dev.patchbay.ui.screens.PlaceManySheet
import dev.patchbay.ui.screens.RoomSheet
import dev.patchbay.ui.screens.SceneEditor
import dev.patchbay.ui.screens.Section
import dev.patchbay.ui.screens.SettingsScreen
import dev.patchbay.ui.screens.Setup
import dev.patchbay.ui.screens.SetupSheet
import dev.patchbay.ui.screens.rememberSetup
import java.io.File
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.fail
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image

/**
 * Renders the key screens in every theme at phone and desktop sizes, from simulator data.
 * Output: build/screenshots-actual/<name>.png; when goldens exist in docs/design/screens/ they
 * are compared (tolerant of tiny antialiasing differences). `./gradlew :ui:recordScreens` rewrites them.
 */
class ScreenshotTest {

    private val actualDir = File(System.getProperty("patchbay.screens.actual") ?: "build/screenshots-actual")
    private val goldenDir = File(System.getProperty("patchbay.screens.golden") ?: "../docs/design/screens")
    private val record = System.getProperty("patchbay.screens.record") == "true"

    private val home = DemoHome.home()

    private data class Size(val w: Int, val h: Int, val density: Float)

    // Phone: 412 × 915 dp (typical 6.x" Android) at 2×. Desktop: 1440 × 900 dp at 1×.
    private val phone = Size(412, 915, 2f)
    private val phoneTall = Size(412, 1480, 2f)
    private val desktop = Size(1440, 900, 1f)
    private val sheet = Size(1440, 1040, 1f)

    private val failures = mutableListOf<String>()


    @Test
    fun renderAll() {
        val settings = AppSettings(
            Appearance.SYSTEM, {}, {}, "windows-dpapi", "C:\\Users\\you\\Desktop\\Patchbay\\PatchbayData", portable = true, version = "0.1.0",
        )
        for (palette in PatchbayPalettes.all) {
            val t = palette.name
            shot("thermostat_phone_$t", phoneTall, palette, FormFactor.PHONE) { Page(palette) { LiveDetail(DemoLiveHome(), DemoHome.Ids.THERMOSTAT) } }
            shot("printer_phone_$t", phoneTall, palette, FormFactor.PHONE) { Page(palette) { LiveDetail(DemoLiveHome(), DemoHome.Ids.PRINTER) } }
            shot("designsystem_$t", sheet, palette, FormFactor.DESKTOP) { DesignSheet() }
            shot("live_phone_$t", phone, palette, FormFactor.PHONE) { PhoneApp(FakeLiveHome(home), settings, ::DemoLiveHome) }
            shot("light_phone_$t", phone, palette, FormFactor.PHONE) { Page(palette) { LiveDetail(DemoLiveHome(), DemoHome.Ids.FLOOR_LAMP) } }
        }
        // What someone new sees: before the first search, after one that found nothing, and while pairing.
        fun empty(state: ScanState) = object : FakeLiveHome(home, emptyList()) { override val scanState: StateFlow<ScanState> = MutableStateFlow(state) }
        shot("firstrun_phone_dark", phone, PatchbayPalettes.Dark, FormFactor.PHONE) {
            CompositionLocalProvider(LocalLanAccess provides LanAccess(LanStatus.NEEDS_PERMISSION)) { CompositionLocalProvider(LocalBackupFiles provides NoFiles) { PhoneApp(empty(ScanState.IDLE), settings, ::DemoLiveHome) } }
        }
        shot("nothingfound_phone_dark", phone, PatchbayPalettes.Dark, FormFactor.PHONE) { PhoneApp(empty(ScanState.DONE), settings, ::DemoLiveHome) }
        val pairing = PairingDialogState()
        CoroutineScope(Dispatchers.Unconfined).launch { pairing.confirmFingerprint("LG OLED", "3F:9A:12:C4:55:0E:7B:21:9D:44:A0:6C:EE:18:73:02") }
        shot("pairing_phone_dark", phone, PatchbayPalettes.Dark, FormFactor.PHONE) { PhoneApp(FakeLiveHome(home), settings, ::DemoLiveHome); PairingSheet(pairing) }
        val dark = PatchbayPalettes.Dark
        shot("setup_phone_dark", phone, dark, FormFactor.PHONE) {
            NoticeHost {
                val live = remember { FakeLiveHome(home) }
                val setup = rememberSetup(live).also { it.placing = listOf(DemoHome.Ids.FLOOR_LAMP) }
                Page(dark) { LiveDeviceList(live, null, {}, setup = setup) }
                SetupSheet(live, setup)
            }
        }
        fun sheet(name: String, palette: PatchbayColors, open: (Setup) -> Unit) = shot(name, phoneTall, palette, FormFactor.PHONE) {
            NoticeHost {
                val live = remember { DemoLiveHome() }
                if (name.startsWith("place")) runBlocking { live.devices.value.drop(2).forEach { live.assignRoom(it.device.id, null) } }
                val setup = rememberSetup(live).also(open)
                Page(palette) { LiveDeviceList(live, null, {}, setup = setup) }
                PlaceManySheet(live, setup); RoomSheet(live, setup)
            }
        }
        sheet("room_phone_dark", dark) { it.room = "Living room" }
        sheet("room_phone_light", PatchbayPalettes.Light) { it.room = "Living room" }
        sheet("place_phone_dark", dark) { it.placingMany = true }
        shot("tv_phone_dark", phoneTall, dark, FormFactor.PHONE) { Page(dark) { LiveDetail(DemoLiveHome(), DemoHome.Ids.TV) } }
        shot("network_phone_dark", phoneTall, dark, FormFactor.PHONE) { Page(dark) { NetworkScreen(FakeLiveHome(home)) } }
        shot("settings_phone_dark", phone, dark, FormFactor.PHONE) { Box(Modifier.background(dark.background)) { SettingsScreen(settings.phone(), FakeLiveHome(home), onOpenDemo = {}) } }
        shot("settings_desktop_dark", desktop, dark, FormFactor.DESKTOP) { DesktopApp(FakeLiveHome(home), settings, ::DemoLiveHome, Section.SETTINGS) }
        shot("automations_phone_dark", phoneTall, dark, FormFactor.PHONE) { Page(dark) { AutomationsScreen(FakeLiveHome(home)) } }
        shot("automation_edit_phone_dark", phoneTall, dark, FormFactor.PHONE) {
            val live = FakeLiveHome(home)
            Page(dark) { AutomationEditor(live, live.automations.value[2]) {} }
        }
        shot("automation_sensor_phone_dark", phoneTall, dark, FormFactor.PHONE) {
            val live = DemoLiveHome()
            val warm = Automation("w", "Fan when warm", live.scenes.value[0].id, live.scenes.value[0].name, 0, 0, (1..7).toSet(), true, trigger = DeviceTrigger(DemoHome.Ids.THERMOSTAT, "Thermostat", DeviceEvent.WARMER_THAN, TriggerDetail("Bedroom", 26.0)))
            Page(dark) { AutomationEditor(live, warm) {} }
        }
        shot("scene_edit_phone_dark", phoneTall, dark, FormFactor.PHONE) {
            val live = FakeLiveHome(home)
            Page(dark) { SceneEditor(live, live.scenes.value[0]) {} }
        }
        shot("activity_phone_dark", phoneTall, dark, FormFactor.PHONE) { Page(dark) { ActivityScreen(FakeLiveHome(home)) } }
        shot("live_desktop_dark", desktop, dark, FormFactor.DESKTOP) { DesktopApp(FakeLiveHome(home), settings, ::DemoLiveHome) }
        shot("demo_phone_dark", phone, dark, FormFactor.PHONE) { PhoneApp(DemoLiveHome(), settings, ::DemoLiveHome) }
        shot("live_landscape_dark", Size(915, 412, 2f), dark, FormFactor.PHONE) { PhoneApp(FakeLiveHome(home), settings, ::DemoLiveHome) }
        shot("live_tablet_light", Size(1100, 760, 1.5f), PatchbayPalettes.Light, FormFactor.PHONE) { PhoneApp(FakeLiveHome(home), settings, ::DemoLiveHome) }
        // Android's largest text: nothing may be cut off or overlap.
        shot("live_phone_large_text", phoneTall, dark, FormFactor.PHONE, fontScale = 2f) { PhoneApp(FakeLiveHome(home), settings, ::DemoLiveHome) }
        shot("settings_phone_large_text", phoneTall, dark, FormFactor.PHONE, fontScale = 2f) { Box(Modifier.background(dark.background)) { SettingsScreen(settings.phone(), FakeLiveHome(home), onOpenDemo = {}) } }
        shot("automation_edit_phone_large_text", phoneTall, dark, FormFactor.PHONE, fontScale = 2f) {
            val live = FakeLiveHome(home)
            Page(dark) { AutomationEditor(live, live.automations.value[1]) {} }
        }
        if (failures.isNotEmpty()) fail("Screenshots differ from goldens:\n" + failures.joinToString("\n"))
    }

    /** One screen on the palette's background, scrolled to the top. */
    @Composable
    private fun Page(palette: PatchbayColors, content: @Composable () -> Unit) = NoticeHost(Modifier.fillMaxSize().background(palette.background)) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) { content() }
    }

    private object NoFiles : BackupFiles {
        override fun save(text: String, done: (Boolean) -> Unit) {}
        override fun open(got: (String?) -> Unit) {}
        override val restart: () -> Unit = {}
    }

    private fun AppSettings.phone() = AppSettings(appearance, onAppearance, onLockNow, "android-keystore", "On this phone", portable = false, version = version, onAddWidget = {}, onAddTile = {}, onShare = {}, allowScreenshots = false, onAllowScreenshots = {})

    private fun shot(name: String, size: Size, palette: PatchbayColors, ff: FormFactor, fontScale: Float = 1f, content: @Composable () -> Unit) {
        val scene = ImageComposeScene(
            width = (size.w * size.density).toInt(),
            height = (size.h * size.density).toInt(),
            density = Density(size.density, fontScale),
        ) {
            PatchbayTheme(palette, DesktopFonts.typefaces, ff) { content() }
        }
        val png = try {
            scene.render().encodeToData(EncodedImageFormat.PNG)?.bytes ?: error("PNG encode failed for $name")
        } finally {
            scene.close()
        }

        actualDir.mkdirs()
        File(actualDir, "$name.png").writeBytes(png)
        val golden = File(goldenDir, "$name.png")
        if (record) {
            goldenDir.mkdirs()
            golden.writeBytes(png)
        } else if (golden.exists()) {
            val diff = differingFraction(golden.readBytes(), png)
            if (diff > 0.002) failures += "$name: ${"%.3f".format(diff * 100)} % of pixels differ"
        }
    }

    /** Fraction of pixels whose channels differ by more than 24/255 (ignores antialiasing noise). */
    private fun differingFraction(a: ByteArray, b: ByteArray): Double {
        val ia = Image.makeFromEncoded(a)
        val ib = Image.makeFromEncoded(b)
        if (ia.width != ib.width || ia.height != ib.height) return 1.0
        val pa = org.jetbrains.skia.Bitmap.makeFromImage(ia)
        val pb = org.jetbrains.skia.Bitmap.makeFromImage(ib)
        var bad = 0L
        for (y in 0 until ia.height) for (x in 0 until ia.width) {
            val ca = pa.getColor(x, y)
            val cb = pb.getColor(x, y)
            if (ca != cb) {
                val d = maxOf(
                    abs(((ca shr 16) and 0xFF) - ((cb shr 16) and 0xFF)),
                    abs(((ca shr 8) and 0xFF) - ((cb shr 8) and 0xFF)),
                    abs((ca and 0xFF) - (cb and 0xFF)),
                )
                if (d > 24) bad++
            }
        }
        return bad.toDouble() / (ia.width.toLong() * ia.height)
    }
}
