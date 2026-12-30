package io.github.itsayyy.eventlottery.alerts

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import io.github.itsayyy.eventlottery.Phone
import io.github.itsayyy.eventlottery.assertTextFits
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.Problem
import io.github.itsayyy.eventlottery.finding.noon
import io.github.itsayyy.eventlottery.navigation.FloatingBar
import io.github.itsayyy.eventlottery.navigation.Tab
import io.github.itsayyy.eventlottery.parts.AskContent
import io.github.itsayyy.eventlottery.saveScreenshot
import io.github.itsayyy.eventlottery.theme.EventLotteryTheme
import io.github.itsayyy.eventlottery.theme.Lottery
import kotlinx.coroutines.flow.flowOf
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.ParameterizedRobolectricTestRunner.Parameters

private val nothing = AlertsList(emptyList(), emptyList(), emptyList())

/** The list of alerts at every moment, on a small phone, a big one, and with very large text. */
@RunWith(ParameterizedRobolectricTestRunner::class)
class AlertsOnEveryPhoneTest(private val phone: Phone) {
    @get:Rule(order = 0)
    val onThisPhone = phone.onThisPhone()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private var shown by mutableStateOf<@Composable () -> Unit>({})
    private var isStarted = false

    private fun check(name: String, dark: Boolean = false, content: @Composable () -> Unit) {
        shown = { key(name) { content() } }
        if (!isStarted) compose.setContent { EventLotteryTheme(dark) { shown() } }
        isStarted = true
        compose.waitForIdle()
        compose.onRoot().saveScreenshot("$phone-alerts-$name")
        compose.assertTextFits()
    }

    private fun checkPage(name: String, list: Live<AlertsList>, isOnHere: Boolean = true, dark: Boolean = false) = check(name, dark) {
        Box(Modifier.fillMaxSize()) {
            AlertsPage(AlertsState(list), noon, isOnHere, { flowOf() }, AlertsTaps({}, {}, {}, {}, {}, { _, _ -> }, {}, {}))
            FloatingBar(Tab.Alerts, {}, Modifier.align(Alignment.BottomCenter))
        }
    }

    private fun checkFurtherDown(name: String, times: Int) = repeat(times) {
        compose.onNode(hasScrollAction()).performTouchInput { swipeUp(startY = height * 0.75f, endY = height * 0.25f) }
        compose.waitForIdle()
        compose.onRoot().saveScreenshot("$phone-alerts-$name-${it + 1}")
        compose.assertTextFits()
    }

    private fun checkSheet(name: String, content: @Composable () -> Unit) = check(name) {
        Box(Modifier.fillMaxSize().background(Lottery.colors.page), Alignment.BottomCenter) {
            Box(Modifier.background(Lottery.colors.raised)) { content() }
        }
    }

    @Test
    fun theWholeList() {
        checkPage("list", Live.Here(exampleAlerts))
        checkFurtherDown("list", times = 10)
    }

    @Test
    fun theWholeListInDarkMode() {
        checkPage("dark", Live.Here(exampleAlerts), isOnHere = false, dark = true)
        checkFurtherDown("dark", times = 2)
    }

    @Test
    fun everyOtherMoment() {
        checkPage("loading", Live.Loading)
        checkPage("failed", Live.Failed(Problem.SomethingElse))
        checkPage("no-connection", Live.Failed(Problem.NoConnection))
        checkPage("none", Live.Here(nothing))
        checkPage("offline", Live.Here(exampleAlerts, isOld = true))
        checkPage("off", Live.Here(exampleAlerts), isOnHere = false)
    }

    @Test
    fun everySheet() {
        checkSheet("settings") { AlertSettingsContent(isOn = true, {}, {}) }
        for (loss in listOf(HelpResult.LeavesDraw, HelpResult.GivesUpSpot, HelpResult.LeavesUnseenResult)) {
            checkSheet("sheet-$loss") { AskContent(AlertQuestion.LeaveDraw(exampleWaiting[2], loss).words(), {}, {}, {}) }
        }
        checkSheet("sheet-refuse") { AskContent(AlertQuestion.RefuseEvent(exampleWaiting[3]).words(), {}, {}, {}) }
    }

    @Test
    fun slidingOneAway() {
        checkPage("slide", Live.Here(nothing.copy(earlier = exampleEarlier)))
        val row = compose.onNodeWithText("You're going")
        row.performTouchInput { down(center) }
        for ((step, name) in listOf(60 to "a-bit", 80 to "short", 120 to "far")) {
            row.performTouchInput { moveBy(Offset(-step * density, 0f), delayMillis = 100) }
            compose.waitForIdle()
            compose.onRoot().saveScreenshot("$phone-alerts-slide-$name")
        }
    }

    companion object {
        @JvmStatic
        @Parameters(name = "{0}")
        fun phones() = Phone.entries
    }
}
