@file:OptIn(ExperimentalTestApi::class)

package dev.patchbay.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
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
import androidx.compose.ui.unit.dp
import dev.patchbay.core.result.PatchbayError
import dev.patchbay.core.result.PatchbayResult
import dev.patchbay.simulators.DemoHome
import dev.patchbay.ui.designsystem.FormFactor
import dev.patchbay.ui.designsystem.TimeField
import dev.patchbay.ui.screens.AppSettings
import dev.patchbay.ui.screens.Appearance
import dev.patchbay.ui.screens.LanAccess
import dev.patchbay.ui.screens.LanStatus
import dev.patchbay.ui.screens.LocalBackHandler
import dev.patchbay.ui.screens.LocalLanAccess
import dev.patchbay.ui.screens.PhoneApp
import kotlinx.coroutines.CompletableDeferred
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The phone as someone new meets it: finding devices, the permission, pairing from far down the list, and Android's Back. */
class PhoneFirstRunTest {
    private val home = DemoHome.home()
    private val settings = AppSettings(Appearance.SYSTEM, {}, {}, "android-keystore", "On this phone", portable = false, version = "0.1.0")

    /** Android's Back stack, as the activity provides it: the last enabled handler answers. */
    private class Back {
        val handlers = mutableStateListOf<Pair<Any, () -> Unit>>()
        fun press(): Boolean = handlers.lastOrNull()?.second?.invoke() != null
    }

    private fun ComposeUiTest.phone(live: FakeLiveHome, lan: () -> LanAccess = { LanAccess() }): Back {
        val back = Back()
        show(FormFactor.PHONE) {
            CompositionLocalProvider(
                LocalLanAccess provides lan(),
                LocalBackHandler provides { enabled, onBack ->
                    val latest = androidx.compose.runtime.rememberUpdatedState(onBack)
                    androidx.compose.runtime.DisposableEffect(enabled) {
                        val key = Any()
                        if (enabled) back.handlers += key to { latest.value() }
                        onDispose { back.handlers.removeAll { it.first === key } }
                    }
                },
            ) { Column(Modifier.size(412.dp, 760.dp)) { PhoneApp(home, DemoHome.trends, "19:30", live, settings) } }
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
        onNodeWithContentDescription("LG OLED, On").performScrollTo().performClick()
        waitForIdle()
        onNodeWithText("Turn off").assertExists()
        assertTrue(back.press())
        waitForIdle()
        onNodeWithText("Turn off").assertDoesNotExist()

        tab("Network").performClick()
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
        onNodeWithText("Leave the demo").performClick()
        waitForIdle()
        onNodeWithText("Look around a demo home").assertExists()
    }

    @Test
    fun aDeviceCanBeCalledAnnasLampAndItsSettingsStayFoldedUntilWanted(): Unit = runComposeUiTest {
        val renamed = mutableListOf<String>()
        val live = object : FakeLiveHome(home) {
            override suspend fun rename(device: dev.patchbay.core.model.DeviceId, name: String): PatchbayResult<Unit> { renamed += name; return PatchbayResult.Ok(Unit) }
        }
        phone(live)
        onNodeWithContentDescription("LG OLED, On").performScrollTo().performClick()
        waitForIdle()
        onNodeWithText("Remove…").assertDoesNotExist()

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
}
