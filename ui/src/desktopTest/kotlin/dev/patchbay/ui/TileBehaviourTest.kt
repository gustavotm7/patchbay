@file:OptIn(ExperimentalTestApi::class)

package dev.patchbay.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.center
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import dev.patchbay.core.home.LiveDevice
import dev.patchbay.core.model.Capability
import dev.patchbay.core.model.CapabilityState
import dev.patchbay.core.model.Command
import dev.patchbay.core.model.DeviceId
import dev.patchbay.core.model.DeviceSnapshot
import dev.patchbay.core.model.EpochMillis
import dev.patchbay.core.model.Percent
import dev.patchbay.core.model.Reachability
import dev.patchbay.core.result.PatchbayError
import dev.patchbay.core.result.PatchbayResult
import dev.patchbay.simulators.DemoHome
import dev.patchbay.ui.designsystem.FormFactor
import dev.patchbay.ui.screens.LiveDetail
import dev.patchbay.ui.screens.LiveDeviceList
import dev.patchbay.ui.screens.RemovePanel
import dev.patchbay.ui.screens.SceneStrip
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * What the home screen does when touched: lights and plugs switch on a tap and flip back if the device doesn't confirm, anything riskier opens
 * its page, a device that needs pairing asks for it, and removal takes two taps. Run against the real screens with a fake home.
 */
class TileBehaviourTest {
    private val home = DemoHome.home()
    private val lamp = DeviceId("govee-test-1")

    private fun ComposeUiTest.tile(description: String): SemanticsNodeInteraction = onNodeWithContentDescription(description)

    private fun SemanticsNodeInteraction.assertSwitch(on: Boolean): SemanticsNodeInteraction =
        assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, if (on) "on" else "off"))

    @Test
    fun aTapFlipsALightAtOnceAndAsksTheDevice(): Unit = runComposeUiTest {
        val live = FakeLiveHome(home, listOf(TestDevices.light(on = false)))
        show { LiveDeviceList(live, null, {}) }

        tile("Desk lamp, Off").assertSwitch(on = false)
        tile("Desk lamp, Off").performClick()
        waitForIdle()

        tile("Desk lamp, Off").assertSwitch(on = true) // flipped on screen although the device has not reported yet
        assertEquals(listOf(lamp to Command.SetPower(true)), live.sent.toList())
    }

    @Test
    fun aRefusedCommandFlipsTheTileBackAtOnce(): Unit = runComposeUiTest {
        val live = FakeLiveHome(home, listOf(TestDevices.light(on = false)))
        live.sendResult = { PatchbayResult.Err(PatchbayError.Unreachable("no answer")) }
        show { LiveDeviceList(live, null, {}) }

        tile("Desk lamp, Off").performClick()
        waitForIdle()

        assertEquals(1, live.sent.size)
        tile("Desk lamp, Off").assertSwitch(on = false)
    }

    @Test
    fun aTileFlipsBackWhenTheDeviceNeverConfirms(): Unit = runComposeUiTest {
        val live = FakeLiveHome(home, listOf(TestDevices.light(on = false)))
        show { LiveDeviceList(live, null, {}) }

        tile("Desk lamp, Off").performClick()
        waitForIdle()
        tile("Desk lamp, Off").assertSwitch(on = true)

        mainClock.autoAdvance = false
        mainClock.advanceTimeBy(3_500)
        waitForIdle()

        tile("Desk lamp, Off").assertSwitch(on = false)
    }

    @Test
    fun aConfirmedTileStaysOnAfterTheWaitIsOver(): Unit = runComposeUiTest {
        val live = FakeLiveHome(home, listOf(TestDevices.light(on = false)))
        show { LiveDeviceList(live, null, {}) }

        tile("Desk lamp, Off").performClick()
        waitForIdle()
        live.deviceFlow.value = listOf(TestDevices.light(on = true)) // the lamp reports that it is on
        waitForIdle()
        tile("Desk lamp, On").assertSwitch(on = true)

        mainClock.autoAdvance = false
        mainClock.advanceTimeBy(3_500)
        waitForIdle()

        tile("Desk lamp, On").assertSwitch(on = true)
    }

    @Test
    fun aTvIsNeverOneTapFromTurningOff(): Unit = runComposeUiTest {
        val live = FakeLiveHome(home, listOf(TestDevices.tv()))
        val opened = mutableListOf<DeviceId>()
        show { LiveDeviceList(live, null, { opened += it }) }

        tile("Living room TV, On").performClick()
        waitForIdle()

        assertTrue(live.sent.isEmpty(), "a tap on a TV must open its page, not send a command")
        assertEquals(listOf(DeviceId("lg-test-1")), opened)
    }

    @Test
    fun theDetailsButtonOpensTheLightInsteadOfSwitchingIt(): Unit = runComposeUiTest {
        val live = FakeLiveHome(home, listOf(TestDevices.light(on = false)))
        val opened = mutableListOf<DeviceId>()
        show { LiveDeviceList(live, null, { opened += it }) }

        onNodeWithContentDescription("Details for Desk lamp").performClick()
        waitForIdle()

        assertEquals(listOf(lamp), opened)
        assertTrue(live.sent.isEmpty())
    }

    @Test
    fun aDeviceThatNeedsPairingAsksToPairAndSendsNothing(): Unit = runComposeUiTest {
        val live = FakeLiveHome(home, listOf(TestDevices.light(needsPairing = true)))
        show { LiveDeviceList(live, null, {}) }

        tile("Desk lamp, Tap to pair").performClick()
        waitForIdle()

        assertEquals(listOf(lamp), live.pairRequests.toList())
        assertTrue(live.sent.isEmpty())
    }

    @Test
    fun aDeviceWithAChangedKeyNeverSwitchesAndIsFlaggedOnTheHomeScreen(): Unit = runComposeUiTest {
        val live = FakeLiveHome(home, listOf(TestDevices.light(trustChanged = true)))
        val opened = mutableListOf<DeviceId>()
        show { LiveDeviceList(live, null, { opened += it }) }

        onNodeWithText("Needs attention").assertExists()
        onNodeWithText("Different security key: Patchbay stopped talking to it").assertExists()
        tile("Desk lamp, Key changed").performClick()
        waitForIdle()

        assertTrue(live.sent.isEmpty(), "a light with a changed key must not be switched")
        assertEquals(listOf(lamp), opened)
    }

    @Test
    fun aSceneRunsOnATapAndSaysSo(): Unit = runComposeUiTest {
        val live = FakeLiveHome(home)
        show { SceneStrip(live) }

        onNodeWithText("Movie night").performClick()
        waitForIdle()

        assertEquals(listOf("1"), live.scenesRun.toList())
        onNodeWithText("Movie night: done").assertExists()
    }

    @Test
    fun aSceneThatPartlyFailsShowsWhy(): Unit = runComposeUiTest {
        val live = FakeLiveHome(home)
        live.runSceneResult = { PatchbayResult.Err(PatchbayError.Unreachable("1 of 2 devices didn't respond")) }
        show { SceneStrip(live) }

        onNodeWithText("Good night").performClick()
        waitForIdle()

        onNodeWithText("Good night: 1 of 2 devices didn't respond").assertExists()
        live.runSceneResult = { PatchbayResult.Ok(Unit) }
        onNodeWithText("Try again").performClick()
        waitForIdle()
        onNodeWithText("Good night: done").assertExists()
    }

    @Test
    fun allOffSaysHowManyWereSwitchedOffAndUndoPutsThemBack(): Unit = runComposeUiTest {
        val live = FakeLiveHome(home)
        show { SceneStrip(live) }

        onNodeWithText("All off").performClick()
        waitForIdle()
        onNodeWithText("Switched off 2").assertExists()
        onNodeWithText("Undo").performClick()
        waitForIdle()

        assertEquals(setOf(DemoHome.Ids.FLOOR_LAMP to Command.SetPower(true), DemoHome.Ids.SHELF_STRIP to Command.SetPower(true)), live.sent.toSet())
    }

    @Test
    fun aRoomWithSomethingOnCanBeSwitchedOffByItself(): Unit = runComposeUiTest {
        val live = FakeLiveHome(home)
        show { Column(Modifier.verticalScroll(rememberScrollState())) { LiveDeviceList(live, null, {}) } }

        onNodeWithText("2 on · Turn off").performScrollTo().performClick() // the living room; nothing is on in the bedroom, so it has no button
        waitForIdle()
        assertEquals(listOf<String?>("Living room"), live.roomsOff.toList())
        assertEquals(1, onAllNodes(hasText("Turn off", substring = true)).fetchSemanticsNodes().size)
    }

    private fun dimmable(level: Double) = LiveDevice(
        TestDevices.light().device.copy(capabilities = listOf(Capability.Power, Capability.Brightness())),
        DeviceSnapshot(lamp, Reachability.ONLINE, listOf(CapabilityState.PowerState(true), CapabilityState.BrightnessState(Percent(level))), EpochMillis(1_000)),
    )

    @Test
    fun draggingALitTileDimsItAndDoesNotSwitchIt(): Unit = runComposeUiTest {
        val live = FakeLiveHome(home, listOf(dimmable(80.0)))
        show(FormFactor.PHONE) { Column(Modifier.width(360.dp)) { LiveDeviceList(live, null, {}) } }

        onNodeWithContentDescription("Desk lamp, On · 80 %").performTouchInput { swipe(center, center.copy(x = center.x - width / 4f), 300) }
        waitForIdle()

        val sent = live.sent.map { it.second }
        assertEquals(1, sent.size, "one command, when the finger lets go: $sent")
        val level = (sent.single() as Command.SetBrightness).level.value
        assertTrue(level in 50.0..65.0, "a quarter of the tile is about 25 %: $level")
    }

    @Test
    fun aScreenReaderCanDimWithoutDragging(): Unit = runComposeUiTest {
        val live = FakeLiveHome(home, listOf(dimmable(80.0)))
        show { LiveDeviceList(live, null, {}) }
        val actions = onNodeWithContentDescription("Desk lamp, On · 80 %").fetchSemanticsNode().config[SemanticsActions.CustomActions]
        runOnIdle { actions.first { it.label == "Dimmer" }.action() }
        waitForIdle()
        assertEquals(listOf<Command>(Command.SetBrightness(Percent(60.0))), live.sent.map { it.second })
    }

    @Test
    fun aRefusedTapSaysSoAndCanBeTriedAgain(): Unit = runComposeUiTest {
        val live = FakeLiveHome(home, listOf(TestDevices.light(on = false)))
        live.sendResult = { PatchbayResult.Err(PatchbayError.Unreachable("no answer")) }
        show { LiveDeviceList(live, null, {}) }
        tile("Desk lamp, Off").performClick()
        waitForIdle()
        onNodeWithText("Desk lamp: No answer. Check that it is switched on and on this Wi-Fi.").assertExists()

        live.sendResult = { PatchbayResult.Ok(Unit) }
        onNodeWithText("Try again").performClick()
        waitForIdle()
        assertEquals(2, live.sent.size)
        onNodeWithText("Desk lamp: No answer. Check that it is switched on and on this Wi-Fi.").assertDoesNotExist()
    }

    @Test
    fun removingADeviceTakesOneTapAndUndoBringsItBack(): Unit = runComposeUiTest {
        val live = FakeLiveHome(home, listOf(TestDevices.light(), TestDevices.tv()))
        show { Column(Modifier.verticalScroll(rememberScrollState())) { LiveDeviceList(live, null, {}); RemovePanel(live, live.devices.value.first()) } }

        onNodeWithText("Remove Desk lamp").performScrollTo().performClick()
        waitForIdle()
        assertEquals(listOf(lamp), live.forgotten.toList())
        onNodeWithContentDescription("Desk lamp, Off").assertDoesNotExist()

        onNodeWithText("Undo").performClick()
        waitForIdle()
        assertTrue(live.forgotten.isEmpty())
        onNodeWithContentDescription("Desk lamp, Off").assertExists()
    }

    @Test
    fun theLightPageSwitchesThroughItsPowerToggle(): Unit = runComposeUiTest {
        val live = FakeLiveHome(home, listOf(TestDevices.light(on = false)))
        show { LiveDetail(live, lamp) }

        onNodeWithText("Power").performClick()
        waitForIdle()

        assertEquals(listOf(lamp to Command.SetPower(true)), live.sent.toList())
    }

    @Test
    fun aDeviceWithAChangedKeyShowsTheAlertAndNoControls(): Unit = runComposeUiTest {
        val live = FakeLiveHome(home, listOf(TestDevices.light(trustChanged = true)))
        show { LiveDetail(live, lamp) }

        onNodeWithText("Security alert").assertExists()
        onNodeWithText("This device is presenting a different security key.").assertExists()
        onNodeWithText("Power").assertDoesNotExist()
    }

    @Test
    fun anOfflineDeviceSaysSoInsteadOfShowingDeadControls(): Unit = runComposeUiTest {
        val live = FakeLiveHome(home, listOf(TestDevices.light(reach = Reachability.OFFLINE)))
        show { LiveDetail(live, lamp) }

        onNodeWithText("No reply from this device.").assertExists()
        onNodeWithText("Power").assertDoesNotExist()
    }
}
