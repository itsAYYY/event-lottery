package io.github.itsayyy.eventlottery.parts

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import io.github.itsayyy.eventlottery.Phone
import io.github.itsayyy.eventlottery.assertTextFits
import io.github.itsayyy.eventlottery.finding.ButtonLook
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.PageButton
import io.github.itsayyy.eventlottery.finding.Problem
import io.github.itsayyy.eventlottery.finding.openEvent
import io.github.itsayyy.eventlottery.navigation.FloatingBar
import io.github.itsayyy.eventlottery.navigation.Tab
import io.github.itsayyy.eventlottery.saveScreenshot
import io.github.itsayyy.eventlottery.theme.EventLotteryTheme
import io.github.itsayyy.eventlottery.theme.Lottery
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.ParameterizedRobolectricTestRunner.Parameters

/** What every page is made of, on a small phone, a big one, and with very large text. */
@RunWith(ParameterizedRobolectricTestRunner::class)
class PartsOnEveryPhoneTest(private val phone: Phone) {
    @get:Rule(order = 0)
    val onThisPhone = phone.onThisPhone()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private val messages = BottomMessages()

    private fun check(name: String, dark: Boolean = false, content: @Composable () -> Unit) {
        compose.setContent {
            CompositionLocalProvider(LocalBottomMessages provides messages) { EventLotteryTheme(dark, content) }
        }
        compose.waitForIdle()
        compose.onRoot().saveScreenshot("$phone-parts-$name")
        compose.assertTextFits()
    }

    @Test
    fun everyKindOfRow() {
        messages.show("Your comment is deleted.", "Undo")
        check("rows") {
            ListPage(
                title = "Delete my profile",
                onBack = {},
                foot = { PageButton("Delete my profile", ButtonLook.Dark, {}) },
            ) {
                item { Notice("You're offline, so nothing was deleted.", button = "Try again") }
                item { Notice("Too many tries. Wait a few minutes, then try again.", Modifier) }
                item { Chip("Waiting on the draw", isOn = false, onChange = {}) }
                item { Chip("Still has room", isOn = true, onChange = {}) }
                item { SectionTitle("Everyone") }
                item { PersonRow("Bartholomew Featherstonehaugh", listOf("bart@example.com", "780 555 0142"), "Runs 2 events") { Remove() } }
                item { PersonRow("", listOf("Someone without a name")) }
                item {
                    EventRow(faceOf(openEvent()), end = { Remove() }) {
                        Text("Learn to swim", style = MaterialTheme.typography.titleMedium)
                        Text("By Riverside Recreation Centre", style = MaterialTheme.typography.bodyLarge)
                    }
                }
                item { EventRow(faceOf(openEvent()), isGone = true) { Text("Removed", style = MaterialTheme.typography.bodyLarge) } }
                item { LinkRow("How the draw works") {} }
                item { LinkRow("Delete my profile", "You leave every draw, and this can't be undone") {} }
                item {
                    Column(Modifier.selectableGroup()) {
                        ChoiceRow("Hand it over", "You choose who gets asked.", isChosen = true) {}
                        ChoiceRow("Take it down", "Everyone who joined gets an alert.", isChosen = false) {}
                    }
                }
            }
        }
        repeat(3) { compose.onNode(hasScrollAction()).performTouchInput { swipeUp() } }
        compose.waitForIdle()
        compose.onRoot().saveScreenshot("$phone-parts-rows-end")
        compose.assertTextFits()
    }

    @Test
    fun aLongDoubleName() = check("long-name") {
        Page("People", onBack = {}) { PersonRow("Maximiliana Papadopoulos-Montgomery", listOf("max@example.com")) { Remove() } }
    }

    @Composable
    private fun Remove() = PageButton("Remove", ButtonLook.BlueOutline, {})

    @Test
    fun aMainScreenWithItsHero() {
        messages.show("Saved.")
        check("hero") {
            Box {
                Page("Profile", hero = { PersonCard("Aymaan Khan", 110.dp, isBig = true) }) { Text("This is your card when names are drawn.") }
                FloatingBar(Tab.Profile, {}, Modifier.align(Alignment.BottomCenter))
            }
        }
    }

    @Test
    fun theHeroInDarkMode() = check("hero-dark", dark = true) {
        Page("Profile", hero = { PersonCard("Bo", 110.dp, isBig = true) }) { Text("This is your card.", color = Lottery.colors.text) }
    }

    @Test
    fun theTabs() = check("tabs") {
        Page("Admin", onBack = {}) {
            NumberTabs(listOf("Events" to 31, "People" to 14800, "Posters" to 12, "Comments" to 63, "Messages" to null).map { (name, number) -> NumberTab(name, number) }, 3, {})
            NumberTabs(listOf("Waiting" to 1248, "Selected" to 20, "Enrolled" to 14, "Cancelled" to 3).map { (name, number) -> NumberTab(name, number) }, 0, {})
        }
    }

    @Test
    fun loading() = check("loading") { Page("Profile") { NotHereYet(Live.Loading, "your profile") {} } }

    @Test
    fun broken() = check("broken") { Page("Admin", onBack = {}) { NotHereYet(Live.Failed(Problem.SomethingElse), "your profile") {} } }

    @Test
    fun offline() = check("offline") { Page("Admin", onBack = {}) { NotHereYet(Live.Failed(Problem.NoConnection), "your profile") {} } }

    @Test
    fun aQuestion() = check("question") {
        Box(Modifier.background(Lottery.colors.raised)) {
            AskContent(
                Ask("Keep your spots if you lose this phone", "You can join draws straight away.", "Create account", "Log in", later = "Not now"),
                {},
                {},
                {},
            )
        }
    }

    @Test
    fun aQuestionBeforeRemovingSomething() = check("question-dark") {
        Box(Modifier.background(Lottery.colors.raised)) {
            AskContent(Ask("Remove Learn to swim?", "It disappears for good.", "Remove", "Keep it", ButtonLook.Dark), {}, {}, {})
        }
    }

    companion object {
        @JvmStatic
        @Parameters(name = "{0}")
        fun phones() = Phone.entries
    }
}
