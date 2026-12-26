@file:OptIn(ExperimentalTestApi::class)

package dev.patchbay.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ClipboardManager
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.centerLeft
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.test.swipe
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.patchbay.core.adapter.StreamLease
import dev.patchbay.core.home.KeysUsed
import dev.patchbay.core.home.OffTarget
import dev.patchbay.core.home.RoomLights
import dev.patchbay.core.model.Capability
import dev.patchbay.core.model.CapabilityState
import dev.patchbay.core.model.Command
import dev.patchbay.core.model.DeviceId
import dev.patchbay.core.model.DeviceKind
import dev.patchbay.core.model.Reachability
import dev.patchbay.core.model.RemoteKey
import dev.patchbay.core.model.StreamProtocol
import dev.patchbay.core.result.PatchbayError
import dev.patchbay.core.result.PatchbayResult
import dev.patchbay.simulators.DemoHome
import dev.patchbay.simulators.DemoLiveHome
import dev.patchbay.ui.designsystem.FormFactor
import dev.patchbay.ui.designsystem.PText
import dev.patchbay.ui.designsystem.Patchbay
import dev.patchbay.ui.designsystem.TimeField
import dev.patchbay.ui.screens.AppSettings
import dev.patchbay.ui.screens.Appearance
import dev.patchbay.ui.screens.BackupFiles
import dev.patchbay.ui.screens.CameraPlayer
import dev.patchbay.ui.screens.LanAccess
import dev.patchbay.ui.screens.LanStatus
import dev.patchbay.ui.screens.LiveDetail
import dev.patchbay.ui.screens.LocalBackHandler
import dev.patchbay.ui.screens.LocalBackupFiles
import dev.patchbay.ui.screens.LocalCameraPlayer
import dev.patchbay.ui.screens.LocalLanAccess
import dev.patchbay.ui.screens.PhoneApp
import dev.patchbay.ui.screens.PlugPanel
import dev.patchbay.ui.screens.PrintCamera
import dev.patchbay.ui.screens.SettingsScreen
import dev.patchbay.ui.screens.TvPanel
import dev.patchbay.ui.screens.tileStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking

/** The phone as someone new meets it: finding devices, the permission, pairing from far down the list, and Android's Back. */
class PhoneFirstRunTest {
    private val home = DemoHome.home()
    private val settings = AppSettings(Appearance.SYSTEM, {}, {}, "android-keystore", "On this phone", portable = false, version = "0.1.0")

    /** Android's Back stack, as the activity provides it: the last enabled handler answers. */
    private class Back {
        val handlers = mutableStateListOf<Pair<Any, () -> Unit>>()
        fun press(): Boolean = handlers.lastOrNull()?.second?.invoke() != null
    }

    private fun ComposeUiTest.phone(live: FakeLiveHome, width: Dp = 412.dp, height: Dp = 760.dp, lan: () -> LanAccess = { LanAccess() }): Back {
        val back = Back()
        show(FormFactor.PHONE) {
            CompositionLocalProvider(
                LocalLanAccess provides lan(),
                LocalBackHandler provides { enabled, onBack ->
                    val latest = rememberUpdatedState(onBack)
                    DisposableEffect(enabled) {
                        val key = Any()
                        if (enabled) back.handlers += key to { latest.value() }
                        onDispose { back.handlers.removeAll { it.first === key } }
                    }
                },
            ) { Column(Modifier.requiredSize(width, height)) { PhoneApp(live, settings, ::DemoLiveHome) } }
        }
        return back
    }

    private fun ComposeUiTest.tab(label: String) = onNode(hasText(label) and hasClickAction())

    @Test
    fun findingDevicesAsksForAccessFirstAndSearchesOnlyOnceItIsGiven(): Unit = runComposeUiTest {
        val live = FakeLiveHome(home, emptyList())
        var status by mutableStateOf(LanStatus.NEEDS_PERMISSION)
        var pending: (() -> Unit)? = null
        phone(live) { LanAccess(status) { then -> if (status == LanStatus.READY) then() else pending = then } }

        onNodeWithText("Search again").performScrollTo().performClick() // the fake has already "scanned" and found nothing
        waitForIdle()
        assertEquals(0, live.scans.get(), "nothing may be searched before Android allows it")

        status = LanStatus.READY
        pending!!.invoke()
        waitUntil(timeoutMillis = 5_000L) { live.scans.get() == 1 }
    }

    @Test
    fun withoutWifiOrPermissionTheHomeScreenSaysWhy(): Unit = runComposeUiTest {
        var status by mutableStateOf(LanStatus.NO_NETWORK)
        phone(FakeLiveHome(home)) { LanAccess(status) {} }
        onNodeWithText("You're not on Wi-Fi").assertIsDisplayed()

        status = LanStatus.NEEDS_PERMISSION
        waitForIdle()
        onNodeWithText("Patchbay can't see your home network").assertIsDisplayed()
        onNodeWithText("Allow").assertIsDisplayed()

        status = LanStatus.READY
        waitForIdle()
        onNodeWithText("Allow").assertDoesNotExist()
    }

    @Test
    fun pairingIsInViewWhenStartedFromTheBottomOfTheList(): Unit = runComposeUiTest {
        val live = FakeLiveHome(home)
        live.pairing = { it.instruct("Accept on the camera"); CompletableDeferred<Unit>().await(); PatchbayResult.Ok(Unit) }
        val back = phone(live)

        onNodeWithContentDescription("Front door, Tap to pair").performScrollTo().performClick()
        waitForIdle()
        onNodeWithText("Accept on the camera").assertIsDisplayed()

        assertTrue(back.press(), "Back must answer the pairing sheet, not leave the app")
        waitForIdle()
        onNodeWithText("Accept on the camera").assertDoesNotExist()
        tab("Home").assertIsSelected()
    }

    @Test
    fun aFailedPairingSaysWhyAndABackedOutOneSaysNothing(): Unit = runComposeUiTest {
        val live = FakeLiveHome(home)
        live.pairing = { PatchbayResult.Err(PatchbayError.Unauthorized("Wrong login")) }
        phone(live)
        onNodeWithContentDescription("Front door, Tap to pair").performScrollTo().performClick()
        waitForIdle()
        onNodeWithText("Wrong login").assertIsDisplayed()
        onNodeWithText("Close").performClick()

        live.pairing = { p -> if (p.confirmFingerprint("Front door", "AB CD")) PatchbayResult.Ok(Unit) else PatchbayResult.Err(PatchbayError.Cancelled("no")) }
        onNodeWithContentDescription("Front door, Tap to pair").performScrollTo().performClick()
        waitForIdle()
        onNodeWithText("Cancel").performClick()
        waitForIdle()
        onNodeWithText("Pairing").assertDoesNotExist()
    }

    @Test
    fun backClosesADeviceThenReturnsToTheFirstTabThenLeaves(): Unit = runComposeUiTest {
        val back = phone(FakeLiveHome(home))
        onNodeWithContentDescription("LG OLED, On · HDMI 2").performScrollTo().performClick()
        waitForIdle()
        onNodeWithText("Turn off").assertExists()
        assertTrue(back.press())
        waitForIdle()
        onNodeWithText("Turn off").assertDoesNotExist()

        tab("Automations").performClick()
        waitForIdle()
        assertTrue(back.press())
        waitForIdle()
        tab("Home").assertIsSelected()
        assertTrue(!back.press(), "on the first tab, Back belongs to Android")
    }

    @Test
    fun theDemoCanBeOpenedBeforeAnyDeviceIsFoundAndLeftAgain(): Unit = runComposeUiTest {
        phone(FakeLiveHome(home, emptyList()))
        onNodeWithText("Look around a demo home").performScrollTo().performClick()
        waitForIdle()
        onNodeWithText("Demo home: pretend devices, try anything.").assertIsDisplayed()
        onNodeWithContentDescription("Bedside, Off").performScrollTo().performClick()
        waitForIdle()
        onNodeWithContentDescription("Bedside, On · 30 %").assertExists()
        assertEquals(0, onAllNodes(hasText("Settings") and hasClickAction()).fetchSemanticsNodes().size)
        onNodeWithText("Leave").performClick()
        waitForIdle()
        onNodeWithText("Look around a demo home").assertExists()
    }

    @Test
    fun aDeviceCanBeCalledAnnasLampAndItsSettingsStayFoldedUntilWanted(): Unit = runComposeUiTest {
        val renamed = mutableListOf<String>()
        val live = object : FakeLiveHome(home) {
            override suspend fun rename(device: DeviceId, name: String): PatchbayResult<Unit> { renamed += name; return PatchbayResult.Ok(Unit) }
        }
        phone(live)
        onNodeWithContentDescription("LG OLED, On · HDMI 2").performScrollTo().performClick()
        waitForIdle()
        onNodeWithText("Remove LG OLED").assertDoesNotExist()

        onNodeWithText("Name, room and removal").performScrollTo().performClick()
        waitForIdle()
        val name = onNode(hasSetTextAction() and hasContentDescription("Name"))
        name.performScrollTo().performTextClearance()
        name.performTextInput("Anna's lamp")
        onNodeWithText("Save").performClick()
        waitUntil(timeoutMillis = 5_000L) { renamed.isNotEmpty() }
        assertEquals(listOf("Anna's lamp"), renamed)
    }

    @Test
    fun aTimeIsTypedWithDigitsAloneAndIsOnlyATimeWhenComplete(): Unit = runComposeUiTest {
        var value by mutableStateOf("")
        show(FormFactor.PHONE) { Column(Modifier.requiredWidth(200.dp).requiredHeight(100.dp)) { TimeField("Time", value, { value = it }) } }
        val field = onNode(hasSetTextAction())
        field.performTextInput("073")
        assertEquals("073", value)
        field.performTextInput("09")
        assertEquals("07:30", value)
        onNodeWithText("07:30").assertExists()
    }

    @Test
    fun afterPairingTheDeviceIsNamedAndPlaced(): Unit = runComposeUiTest {
        val live = FakeLiveHome(home)
        phone(live)
        onNodeWithContentDescription("Front door, Tap to pair").performScrollTo().performClick()
        waitForIdle()
        onNodeWithText("Name it and place it").assertIsDisplayed()
        onNodeWithText("Hallway").performScrollTo().performClick()
        onNodeWithText("Done").performScrollTo().performClick()
        waitForIdle()
        assertEquals(listOf<Pair<DeviceId, String?>>(DemoHome.Ids.CAMERA to "Hallway"), live.placed.toList())
        onNodeWithText("Name it and place it").assertDoesNotExist()
    }

    @Test
    fun newDevicesFromASearchAreOfferedOnce(): Unit = runComposeUiTest {
        val live = object : FakeLiveHome(home, listOf(TestDevices.light())) {
            override suspend fun scan(): PatchbayResult<Int> { deviceFlow.value += TestDevices.tv(); return super.scan() }
        }
        phone(live)
        onNodeWithText("Scan").performClick()
        waitForIdle()
        onNodeWithText("Living room TV has no room yet").assertIsDisplayed()
        onNodeWithText("Not now").performClick()
        waitForIdle()
        onNodeWithText("Living room TV has no room yet").assertDoesNotExist()
    }

    @Test
    fun onItsSideTheTabsMoveToTheEdgeAndATabletShowsTheDeviceBesideTheList(): Unit = runComposeUiTest {
        var tablet by mutableStateOf(false)
        show(FormFactor.PHONE) {
            Column(if (tablet) Modifier.requiredSize(1000.dp, 700.dp) else Modifier.requiredSize(800.dp, 380.dp)) { PhoneApp(FakeLiveHome(home), settings, ::DemoLiveHome) }
        }
        val home = onNode(hasText("Home") and hasClickAction()).fetchSemanticsNode().boundsInRoot
        val automations = tab("Automations").fetchSemanticsNode().boundsInRoot
        assertTrue(automations.top >= home.bottom && automations.left == home.left, "tabs are one above the other")

        tablet = true
        waitForIdle()
        onNodeWithContentDescription("LG OLED, On · HDMI 2").performScrollTo().performClick()
        waitForIdle()
        onNodeWithText("Turn off").assertExists()
        onNodeWithContentDescription("LG OLED, On · HDMI 2").assertExists()
    }

    @Test
    fun aVolumeSliderSendsOnceWhenLetGo(): Unit = runComposeUiTest {
        val live = FakeLiveHome(home)
        phone(live)
        onNodeWithContentDescription("LG OLED, On · HDMI 2").performScrollTo().performClick()
        waitForIdle()
        onNode(hasContentDescription("Volume") and hasProgressBarRangeInfo(ProgressBarRangeInfo(14f, 0f..100f, 9))).performScrollTo()
            .performTouchInput { swipe(centerLeft.copy(x = width * 0.14f), centerLeft.copy(x = width * 0.4f), 300) }
        waitForIdle()
        val sent = live.sent.map { it.second }.filterIsInstance<Command.SetVolume>()
        assertEquals(1, sent.size, "$sent")
        assertTrue(sent.single().level in 38..42, "$sent")
    }

    @Test
    @Suppress("DEPRECATION")
    fun lightsThatNeedKeysAreSetUpWithOnePaste(): Unit = runComposeUiTest {
        val live = FakeLiveHome(home)
        val waiting = live.deviceFlow.value.first { it.needsPairing }
        live.keyLists = setOf(waiting.device.adapter!!)
        val others = live.deviceFlow.value.map { if (it === waiting) it else it.copy(needsPairing = false) }
        live.deviceFlow.value = others
        var pasted = ""
        var answer = KeysUsed(emptyList(), listOf("Tuya device"), 0)
        live.onKeys = { text ->
            pasted = text
            if (answer.ready.isNotEmpty()) live.deviceFlow.value = others.map { it.copy(needsPairing = false) }
            PatchbayResult.Ok(answer)
        }
        val clipboard = object : ClipboardManager {
            var held = "the keys"
            override fun setText(annotatedString: AnnotatedString) { held = annotatedString.text }
            override fun getText(): AnnotatedString = AnnotatedString(held)
        }
        show(FormFactor.PHONE) {
            CompositionLocalProvider(LocalClipboardManager provides clipboard) {
                Box(Modifier.requiredSize(412.dp, 760.dp)) { PhoneApp(live, settings, ::DemoLiveHome) }
            }
        }
        onNodeWithText("1 light needs its key").assertExists()
        onNodeWithText("Paste keys").performScrollTo().performClick()
        waitForIdle()
        assertEquals("the keys", pasted)
        onNodeWithText("Didn't accept the key: Tuya device", substring = true).assertExists()
        assertEquals("the keys", clipboard.held, "still needed")

        answer = KeysUsed(listOf("Desk lamp"), emptyList(), 0)
        onNodeWithText("Paste keys").performScrollTo().performClick()
        waitForIdle()
        onNodeWithText("Desk lamp is ready.").assertExists()
        assertEquals("", clipboard.held, "keys don't stay on the clipboard")
        onNodeWithText("Done").performScrollTo().performClick()
        waitForIdle()
        onNodeWithText("Desk lamp is ready.").assertDoesNotExist()
    }

    @Test
    fun manyDevicesGoIntoRoomsTogetherAndARoomIsControlledAsOne(): Unit = runComposeUiTest {
        val live = DemoLiveHome()
        val lights = live.devices.value.filter { it.device.kind == DeviceKind.LIGHT }
        runBlocking {
            live.devices.value.forEach { live.assignRoom(it.device.id, null) }
            lights.forEachIndexed { i, d -> live.rename(d.device.id, if (i < 2) "Kitchen lamp $i" else "Lamp $i") }
        }
        show(FormFactor.PHONE) { Column(Modifier.requiredSize(412.dp, 760.dp)) { PhoneApp(live, settings, ::DemoLiveHome) } }
        onNodeWithText("Choose rooms").performScrollTo().performClick()
        waitForIdle()
        onNodeWithText("Kitchen: ", substring = true).assertExists()
        onNodeWithText("Use these").performClick()
        waitForIdle()
        assertEquals(lights.take(2).map { it.device.id }.toSet(), RoomLights(live.devices.value, "Kitchen").all.map { it.device.id }.toSet())

        // The rest by hand: choose a room, tick what is in it.
        onNodeWithText("Office").performScrollTo().performClick()
        waitForIdle()
        onAllNodesWithText("Lamp 2").onLast().performScrollTo().performClick()
        onNodeWithText("Put 1 in room").performScrollTo().performClick()
        waitForIdle()
        assertEquals("Office", live.devices.value.first { it.device.name == "Lamp 2" }.device.roomId?.value)
        onNodeWithText("Close").performScrollTo().performClick()
        waitForIdle()

        onNode(hasText("Kitchen") and hasClickAction()).performScrollTo().performClick()
        waitForIdle()
        onNodeWithText("All lights").assertExists()
        fun kitchen() = RoomLights(live.devices.value, "Kitchen")
        val wasOn = kitchen().lit.isNotEmpty()
        onNodeWithText("All lights").performClick()
        waitForIdle()
        assertEquals(if (wasOn) 0 else 2, kitchen().lit.size)
        onNodeWithText("Warm").performClick()
        waitForIdle()
        assertEquals(2, kitchen().lit.size, "choosing a white switches a dark room on")
        onNodeWithText("Done").performClick()
        waitForIdle()
        onNodeWithText("All lights").assertDoesNotExist()
    }

    @Test
    fun awayFromHomeSilentDevicesAreNotAProblem(): Unit = runComposeUiTest {
        val live = FakeLiveHome(home)
        live.deviceFlow.value = live.deviceFlow.value.map { d -> d.copy(trustChanged = false, snapshot = d.snapshot?.copy(reachability = Reachability.OFFLINE)) }
        var status by mutableStateOf(LanStatus.NO_NETWORK)
        phone(live) { LanAccess(status) }
        onNodeWithText("You're not on Wi-Fi").assertExists()
        onNodeWithText("Needs attention").assertDoesNotExist()
        status = LanStatus.READY
        waitForIdle()
        onNodeWithText("Needs attention").assertExists()
    }

    @Test
    fun aLightCanBeToldToTurnOffLater(): Unit = runComposeUiTest {
        val live = FakeLiveHome(home)
        val lamp = OffTarget.Device(DemoHome.Ids.FLOOR_LAMP)
        show(FormFactor.PHONE) { Column(Modifier.verticalScroll(rememberScrollState())) { LiveDetail(live, DemoHome.Ids.FLOOR_LAMP) } }
        onNodeWithText("30 min").performScrollTo().performClick()
        waitForIdle()
        assertEquals(listOf<Pair<OffTarget, Int?>>(lamp to 30), live.timersSet.toList())
        onNodeWithText("Turns off today 19:60").assertExists() // the fake's own clock
        onNodeWithText("Cancel timer").performScrollTo().performClick()
        waitForIdle()
        assertTrue(live.offTimers.value.isEmpty())
        onNodeWithText("Turn off in").assertExists()
    }

    private class Files(var content: String?) : BackupFiles {
        var saved: String? = null
        var restarts = 0
        override fun save(text: String, done: (Boolean) -> Unit) { saved = text; done(true) }
        override fun open(got: (String?) -> Unit) = got(content)
        override val restart: () -> Unit = { restarts++ }
    }

    @Test
    fun aBackupIsRestoredFromTheVeryFirstScreen(): Unit = runComposeUiTest {
        val live = FakeLiveHome(home, emptyList())
        val files = Files("THE FILE\n")
        show(FormFactor.PHONE) { CompositionLocalProvider(LocalBackupFiles provides files) { Column(Modifier.requiredSize(412.dp, 760.dp)) { PhoneApp(live, settings, ::DemoLiveHome) } } }
        onNodeWithText("Restore a backup").performScrollTo().performClick()
        waitForIdle()
        onNodeWithText("Choose the file").assertIsNotEnabled()
        onNodeWithContentDescription("The backup's passphrase").performTextInput("a passphrase")
        live.restoreResult = PatchbayResult.Err(PatchbayError.InvalidArgument("That passphrase doesn't open this backup"))
        onNodeWithText("Choose the file").performClick()
        waitForIdle()
        onNodeWithText("That passphrase doesn't open this backup").assertExists()
        live.restoreResult = PatchbayResult.Ok("Restored 3 devices and 2 pairings.")
        onNodeWithText("Choose the file").performClick()
        waitForIdle()
        assertEquals("restore:THE FILE" to "a passphrase", live.backupRequests.last())
        onNodeWithText("Restored 3 devices and 2 pairings.").assertExists()
        onNodeWithText("Start Patchbay again").performClick()
        assertEquals(1, files.restarts)
    }

    @Test
    fun aBackupIsSavedToAFileFromSettings(): Unit = runComposeUiTest {
        val live = FakeLiveHome(home)
        val files = Files(null)
        show(FormFactor.PHONE) { CompositionLocalProvider(LocalBackupFiles provides files) { Column(Modifier.requiredSize(412.dp, 760.dp)) { SettingsScreen(settings, live) } } }
        onNodeWithText("Backup").performScrollTo().performClick()
        waitForIdle()
        onNodeWithText("Save to a file").assertIsNotEnabled()
        onNodeWithContentDescription("Passphrase (at least 8 characters)").performTextInput("a passphrase")
        onNodeWithText("Save to a file").performScrollTo().performClick()
        waitForIdle()
        assertEquals("PATCHBAY-BACKUP-1:AAAA", files.saved)
        onNodeWithText("Saved.", substring = true).assertExists()
    }

    @Test
    fun anLgTvHasItsRemoteAndItsAppsOnOnePage(): Unit = runComposeUiTest {
        val sent = mutableListOf<Command>()
        val tv = DemoLiveHome().devices.value.first { it.device.id == DemoHome.Ids.TV }
        show(FormFactor.PHONE) { Column(Modifier.verticalScroll(rememberScrollState())) { TvPanel(tv, onCommand = { sent += it }) } }
        onNodeWithText("Volume").assertExists()
        onNodeWithText("OK").performScrollTo().performClick()
        onNodeWithText("Settings").assertDoesNotExist()
        onNodeWithText("All 12 apps").performScrollTo().performClick()
        waitForIdle()
        onNodeWithText("Settings").performScrollTo().performClick()
        onNodeWithText("HDMI 1").performScrollTo().performClick()
        assertEquals(listOf(Command.PressKey(RemoteKey.SELECT), Command.OpenApp("Settings"), Command.SelectInput("HDMI 1")), sent.toList())
    }

    @Test
    fun aDeviceThatOnlyTakesKeysKeepsTheRemotePageAndATvKeepsItsOwn(): Unit = runComposeUiTest {
        show(FormFactor.PHONE) { Column(Modifier.requiredSize(412.dp, 1400.dp)) { LiveDetail(DemoLiveHome(), DemoHome.Ids.TV) } }
        onNodeWithText("Input").assertExists()
        onNodeWithText("Power toggles the TV like the power button on its remote.").assertDoesNotExist()
    }

    @Test
    fun thePrintersCameraOpensWithOneTapAndSaysWhyWhenItCannot(): Unit = runComposeUiTest {
        var asked = 0
        var answer: PatchbayResult<StreamLease> = PatchbayResult.Ok(StreamLease("rtsps://a:b@10.0.0.5:322/x", StreamProtocol.RTSPS, "ab".repeat(32)))
        val player = CameraPlayer { _, m -> PText("PICTURE", Patchbay.type.body, modifier = m) }
        var on by mutableStateOf(true)
        show(FormFactor.PHONE) { CompositionLocalProvider(LocalCameraPlayer provides player) { Column { PrintCamera(on) { asked++; answer } } } }
        assertEquals(0, asked)
        onNodeWithText("Watch the print").performClick()
        waitForIdle()
        onNodeWithText("PICTURE").assertExists()
        assertEquals(1, asked)
        onNodeWithText("Stop").performClick()
        waitForIdle()
        onNodeWithText("PICTURE").assertDoesNotExist()
        answer = PatchbayResult.Err(PatchbayError.Unreachable("no answer"))
        onNodeWithText("Watch the print").performClick()
        waitForIdle()
        onNodeWithText("No answer.", substring = true).assertExists()
        on = false
        waitForIdle()
        onNodeWithText("LAN Only Liveview", substring = true).assertExists()
    }

    @Test
    fun aPlugThatMeasuresShowsItsPowerOnTheTileAndItsPage(): Unit = runComposeUiTest {
        val lamp = DemoLiveHome().devices.value.first { it.device.kind == DeviceKind.LIGHT }
        fun plug(on: Boolean, watts: Double) = lamp.copy(
            device = lamp.device.copy(name = "Iron", kind = DeviceKind.PLUG, capabilities = listOf(Capability.Power, Capability.EnergyMeter)),
            snapshot = lamp.snapshot!!.copy(reachability = Reachability.ONLINE, states = listOf(CapabilityState.PowerState(on), CapabilityState.EnergyReading(watts, 16.323))),
        )
        assertEquals("On · 62 W", tileStatus(plug(true, 61.753)))
        assertEquals("On · 0.9 W", tileStatus(plug(true, 0.93)))
        assertEquals("On · 0 W", tileStatus(plug(true, 0.01)))
        assertEquals("Off", tileStatus(plug(false, 0.0)))
        show(FormFactor.PHONE) { PlugPanel(plug(true, 1234.0), onCommand = {}) }
        onNodeWithText("Using now").assertExists()
        onNodeWithText("16.3 kWh counted by the plug so far").assertExists()
    }
}
