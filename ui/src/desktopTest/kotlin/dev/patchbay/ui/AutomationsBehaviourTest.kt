@file:OptIn(ExperimentalTestApi::class)

package dev.patchbay.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runComposeUiTest
import dev.patchbay.core.home.Automation
import dev.patchbay.core.home.AutomationCondition
import dev.patchbay.core.home.DayPoint
import dev.patchbay.core.home.DeviceEvent
import dev.patchbay.core.home.DeviceTrigger
import dev.patchbay.core.home.Names
import dev.patchbay.core.home.TimeWindow
import dev.patchbay.core.home.TriggerDetail
import dev.patchbay.core.model.DeviceId
import dev.patchbay.core.result.PatchbayError
import dev.patchbay.core.result.PatchbayResult
import dev.patchbay.simulators.DemoHome
import dev.patchbay.ui.designsystem.FormFactor
import dev.patchbay.ui.screens.AutomationsScreen
import dev.patchbay.ui.screens.whenText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Making an automation that starts when a device does something: what the person picks is exactly what is asked of the home. */
class AutomationsBehaviourTest {
    private val home = DemoHome.home()

    // Pages are taller than the test window, so they sit in a scroll container and every tap scrolls to its target first.
    private fun ComposeUiTest.showPage(fake: FakeLiveHome) = show(FormFactor.PHONE) { Column(Modifier.verticalScroll(rememberScrollState())) { AutomationsScreen(fake) } }
    private fun ComposeUiTest.tap(text: String) { onNodeWithText(text).performScrollTo().performClick(); waitForIdle() }

    /** The device path through the first two steps: when [device] does [event], run [scene]. */
    private fun ComposeUiTest.deviceSteps(device: String, event: String?, scene: String) {
        tap("New"); tap("When a device does something"); tap(device)
        if (event != null) tap(event)
        tap("Next"); tap(scene); tap("Next")
    }

    @Test
    fun aDeviceAutomationIsSavedWithWhatWasPickedAndANameMadeFromIt(): Unit = runComposeUiTest {
        val fake = FakeLiveHome(home)
        showPage(fake)
        deviceSteps("Floor lamp", "Turns off", "Good night")
        tap("Save")
        waitUntil(timeoutMillis = 5_000L) { fake.deviceAutomationRequests.isNotEmpty() }
        assertEquals(listOf(FakeLiveHome.DeviceAutomationRequest("Good night", "2", DemoHome.Ids.FLOOR_LAMP, DeviceEvent.TURNED_OFF)), fake.deviceAutomationRequests.toList())
        onNodeWithText("New automation").assertDoesNotExist()
    }

    @Test
    fun eachStepWaitsForItsAnswerAndBackGoesOneStepBack(): Unit = runComposeUiTest {
        val fake = FakeLiveHome(home)
        showPage(fake)
        tap("New")
        onNodeWithText("Step 1 of 3").assertExists()
        tap("When a device does something")
        onNodeWithText("Next").assertIsNotEnabled()
        tap("Floor lamp")
        onNodeWithText("Next").assertIsEnabled()
        tap("Next")
        onNodeWithText("Step 2 of 3").assertExists()
        onNodeWithText("Next").assertIsNotEnabled()
        tap("Back")
        onNodeWithText("Step 1 of 3").assertExists()
        tap("Cancel")
        onNodeWithText("Step 1 of 3").assertDoesNotExist()
        assertTrue(fake.deviceAutomationRequests.isEmpty() && fake.timeAutomationRequests.isEmpty())
    }

    @Test
    fun aRefusalFromTheHomeIsShownAndTheFormStaysOpen(): Unit = runComposeUiTest {
        val fake = FakeLiveHome(home).also { it.deviceAutomationResult = PatchbayResult.Err(PatchbayError.InvalidArgument("Floor lamp can't tell Patchbay when it turns off")) }
        showPage(fake)
        deviceSteps("Floor lamp", null, "Good night")
        tap("Save")
        waitUntil(timeoutMillis = 5_000L) { fake.deviceAutomationRequests.isNotEmpty() }
        onNodeWithText("Floor lamp can't tell Patchbay when it turns off").assertExists()
        onNodeWithText("Save").assertExists()
    }

    @Test
    fun limitsAreSentWithTheAutomation(): Unit = runComposeUiTest {
        val fake = FakeLiveHome(home)
        showPage(fake)
        deviceSteps("Floor lamp", "Turns on", "Good night")
        tap("After dark"); tap("Only at home"); tap("Save")
        waitUntil(timeoutMillis = 5_000L) { fake.deviceAutomationRequests.isNotEmpty() }
        assertEquals(AutomationCondition(TimeWindow.AFTER_DARK, whileAway = false), fake.deviceAutomationRequests.single().condition)
    }

    @Test
    fun aWindowIsPickedWithoutTypingSunTimes(): Unit = runComposeUiTest {
        val fake = FakeLiveHome(home)
        showPage(fake)
        deviceSteps("Floor lamp", "Turns on", "Good night")
        tap("Between two times")
        onAllNodes(hasText("Sunset"))[0].performScrollTo().performClick(); waitForIdle()
        repeat(2) { tap("15 min later") }
        onNodeWithText("30 min after sunset").assertExists()
        val until = onNode(hasSetTextAction() and hasContentDescription("Until (24 hour)"))
        until.performScrollTo().performTextClearance(); until.performTextInput("233")
        tap("Save")
        onNodeWithText("Finish both times, for example 18:00 and 23:00").assertExists()
        until.performTextInput("0")
        tap("Save")
        waitUntil(timeoutMillis = 5_000L) { fake.deviceAutomationRequests.isNotEmpty() }
        assertEquals(AutomationCondition(TimeWindow(DayPoint.Sun(sunset = true, offsetMinutes = 30), DayPoint.Clock(23, 30))), fake.deviceAutomationRequests.single().condition)
    }

    @Test
    fun aSunsetAutomationAsksForATownOnlyWhenNoneIsSet(): Unit = runComposeUiTest {
        val fake = FakeLiveHome(home).also { it.location.value = null }
        showPage(fake)
        tap("New"); tap("At sunset")
        onNodeWithText("Next").assertIsNotEnabled()
        onNode(hasSetTextAction() and hasContentDescription("Your town, or the nearest one")).performScrollTo().performTextInput("zurich")
        waitForIdle()
        tap("Zürich, Switzerland")
        assertEquals("Zürich, Switzerland", fake.location.value?.label)
        repeat(3) { tap("15 min earlier") }
        onNodeWithText("Next").assertIsEnabled()
        tap("Next"); tap("Movie night"); tap("Next"); tap("Save")
        waitUntil(timeoutMillis = 5_000L) { fake.timeAutomationRequests.isNotEmpty() }
        fake.timeAutomationRequests.single().let { assertEquals("sunset" to -45, it.sun to it.offset) }
    }

    @Test
    fun changingAnAutomationStartsFromWhatItIsAndSavesOverIt(): Unit = runComposeUiTest {
        val fake = FakeLiveHome(home)
        showPage(fake)
        tap("Bedtime")
        onNodeWithText("Edit automation").assertExists()
        onNodeWithText("23:00").assertExists()
        onNodeWithText("Weekdays").assertExists()
        onNodeWithContentDescription("Friday").performScrollTo().performClick()
        tap("Next"); tap("Next"); tap("Only away"); tap("Save")
        waitUntil(timeoutMillis = 5_000L) { fake.timeAutomationRequests.isNotEmpty() }
        assertEquals(FakeLiveHome.TimeAutomationRequest("Bedtime", "2", 23, 0, setOf(1, 2, 3, 4), null, 0, AutomationCondition(whileAway = true), "a2"), fake.timeAutomationRequests.single())
    }

    @Test
    fun changingASceneKeepsWhatItSavedUnlessAskedToTakeItAfresh(): Unit = runComposeUiTest {
        val fake = FakeLiveHome(home)
        showPage(fake)
        onNodeWithText("2 devices").performScrollTo().performClick(); waitForIdle()
        onNodeWithText("Edit scene").assertExists()
        tap("Bedside")
        tap("Save scene")
        waitUntil(timeoutMillis = 5_000L) { fake.sceneRequests.isNotEmpty() }
        assertEquals(FakeLiveHome.SceneRequest("Movie night", setOf(DemoHome.Ids.FLOOR_LAMP, DemoHome.Ids.SHELF_STRIP, DemoHome.Ids.BEDSIDE), "1", recapture = false), fake.sceneRequests.single())
    }

    @Test
    fun aDeviceAutomationRowSaysWhenItRunsAndAForgottenDeviceIsNamedAsRemoved(): Unit = runComposeUiTest {
        val fake = FakeLiveHome(home)
        showPage(fake)
        onNodeWithText("When Floor lamp turns on · Good night").assertExists()

        val orphan = Automation("x", "Orphan", "1", "Movie night", 0, 0, (1..7).toSet(), true, trigger = DeviceTrigger(DeviceId("gone"), null, DeviceEvent.PRINT_FINISHED))
        assertEquals("When a removed device print finishes", whenText(orphan))
        assertEquals("07:30 · Weekdays", whenText(Automation("t", "Morning", "1", "Movie night", 7, 30, setOf(1, 2, 3, 4, 5), true)))
    }

    @Test
    fun aRowSaysWhatRestrictsIt() {
        val dark = Automation("c", "Dark", "1", "Movie night", 0, 0, (1..7).toSet(), true, trigger = DeviceTrigger(DemoHome.Ids.FLOOR_LAMP, "Floor lamp", DeviceEvent.TURNED_ON), condition = AutomationCondition(TimeWindow.AFTER_DARK, false))
        assertEquals("When Floor lamp turns on · only after dark, when at home", whenText(dark))
        val morning = Automation("m", "Morning", "1", "Movie night", 7, 30, setOf(1, 2, 3, 4, 5), true, condition = AutomationCondition(whileAway = true))
        assertEquals("07:30 · Weekdays · only while away", whenText(morning))
    }

    @Test
    fun aRoomSensorAndATemperatureArePickedStepByStep(): Unit = runComposeUiTest {
        val fake = FakeLiveHome(home)
        showPage(fake)
        tap("New"); tap("When a device does something"); tap("Hall thermostat")
        tap("Someone is in the room"); tap("Workshop")
        onNodeWithText("When someone is in Workshop", substring = true).assertExists()
        tap("Gets warmer than…"); tap("Bedroom"); tap("Warmer"); tap("Warmer")
        onNodeWithText("When Bedroom gets warmer than 26\u00A0°C", substring = true).assertExists()
        tap("Next"); tap("Good night"); tap("Next"); tap("Save")
        waitUntil(timeoutMillis = 5_000L) { fake.deviceAutomationRequests.isNotEmpty() }
        val r = fake.deviceAutomationRequests.single()
        assertEquals(DeviceEvent.WARMER_THAN to TriggerDetail("Bedroom", 26.0), r.event to r.detail)
        assertTrue(Names.clean(r.name) != null, r.name)
    }
}
