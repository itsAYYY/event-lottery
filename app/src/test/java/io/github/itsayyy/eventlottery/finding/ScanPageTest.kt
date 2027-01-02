package io.github.itsayyy.eventlottery.finding

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.itsayyy.eventlottery.organizing.InviteScan
import io.github.itsayyy.eventlottery.theme.EventLotteryTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w412dp-h915dp-mdpi")
class ScanPageTest {
    @get:Rule
    val compose = createComposeRule()

    private var scanning by mutableStateOf<Scanning>(Scanning.Looking)
    private val tapped = mutableListOf<String>()
    private val taps = ScanTaps(
        onBack = { tapped += "back" },
        onAllow = { tapped += "allow" },
        onOpenSettings = { tapped += "settings" },
        onSearch = { tapped += "search" },
        onScanAgain = { tapped += "again" },
        onOpen = { tapped += "open $it" },
    )

    private fun show(camera: CameraAccess, first: Scanning = Scanning.Looking) {
        scanning = first
        compose.setContent { EventLotteryTheme { ScanPage(camera, scanning, noon, taps, picture = { Box(it) }) } }
    }

    private fun words(text: String) = compose.onNodeWithText(text)

    @Test
    fun itExplainsWhatTheCameraIsForBeforeThePhoneAsks() {
        show(CameraAccess.NotAsked)
        words("Scan a code to open its event").assertIsDisplayed()
        words("Go on").performClick()
        assertEquals(listOf("allow"), tapped)
    }

    @Test
    fun afterANoThereAreTwoWaysOn() {
        show(CameraAccess.Refused)
        words("Open settings").performClick()
        words("Search instead").performClick()
        assertEquals(listOf("settings", "search"), tapped)
    }

    @Test
    fun aCameraThatWillNotOpenLeadsToSearch() {
        show(CameraAccess.WillNotOpen)
        words("The camera won't open").assertIsDisplayed()
        words("Search instead").performClick()
        assertEquals(listOf("search"), tapped)
    }

    @Test
    fun someoneElsesCodeDoesNotStopIt() {
        show(CameraAccess.Open)
        words("Point it at the code").assertIsDisplayed()
        scanning = Scanning.NotOurs
        words("That code isn't from this app").assertIsDisplayed()
        words("Scan again").assertDoesNotExist()
    }

    @Test
    fun aCodeThatRanOutSaysHowToGetANewOne() {
        show(CameraAccess.Open, Scanning.CouldNotInvite(InviteScan.NoLongerWorks))
        words("Codes for private events change every 10 minutes. Ask the organizer to show you a new one.").assertIsDisplayed()
        words("Scan again").performClick()
        assertEquals(listOf("again"), tapped)
    }

    @Test
    fun withoutAConnectionItSaysSo() {
        show(CameraAccess.Open, Scanning.CouldNotInvite(InviteScan.NoConnection))
        words("You're offline").assertIsDisplayed()
        words("Try again").performClick()
        assertEquals(listOf("again"), tapped)
    }

    @Test
    fun aFoundCodeShowsItsCardAndThenOpensTheEventOnce() {
        show(CameraAccess.Open, Scanning.Found("swim"))
        words("Found it").assertIsDisplayed()
        assertEquals(emptyList<String>(), tapped)
        scanning = Scanning.Ready("swim", ScannedCard(ListedEvent(openEvent("swim"), isInDraw = false)))
        compose.onNodeWithContentDescription("Learn to swim").assertIsDisplayed()
        assertEquals(listOf("open swim"), tapped)
    }

    @Test
    fun anEventWithoutACardOpensAnyway() {
        show(CameraAccess.Open, Scanning.Ready("swim", card = null))
        compose.waitForIdle()
        assertEquals(listOf("open swim"), tapped)
    }
}
