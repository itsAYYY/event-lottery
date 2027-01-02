package io.github.itsayyy.eventlottery.organizing

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import io.github.itsayyy.eventlottery.alerts.Person
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.theme.EventLotteryTheme
import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** What can be tapped while handing over or taking down an event, and what screen readers hear. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w412dp-h915dp-mdpi")
class RunningAnEventPagesTest {
    @get:Rule
    val compose = createComposeRule()

    private val event = swimDraft.toEvent("olga", "Olga").copy(id = "swim", organizerIds = listOf("olga", "omar", "ana"))
    private val omar = Person("omar", "Omar Diaz")
    private val ana = Person("ana", "Ana")
    private val happened = mutableListOf<String>()

    private fun choosing(vararg chosen: Person, hoursEach: Int = 24) =
        HandOverStage.Choosing(listOf(omar, ana), chosen.toList(), hoursEach, listOf(1, 6, 12, 24), now + Duration.ofDays(3), hasTimeForMore = true)

    private fun show(stage: HandOverStage, isBusy: Boolean = false) = compose.setContent {
        val taps = HandOverTaps(
            onBack = { happened += "back" },
            onChoose = { happened += "chose ${it.name}" },
            onHours = { happened += "$it hours" },
            onAsk = { happened += "ask" },
            onStopAsking = { happened += "stop asking" },
            onChooseAgain = { happened += "again" },
            onStopHelping = { happened += "stop helping" },
            onAddCoOrganizer = { happened += "add" },
            onTryAgain = { happened += "retry" },
        )
        EventLotteryTheme { HandOverPage(HandOverState(stage, event, isBusy), now, taps) }
    }

    @Test
    fun screenReadersHearWhoIsAskedWhen() {
        show(choosing(ana, omar))
        compose.onNodeWithText("Ana").assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Asked first"))
        compose.onNodeWithText("Omar Diaz").assertIsOn().performClick()
        assertEquals(listOf("chose Omar Diaz"), happened)
    }

    @Test
    fun theButtonSaysWhoIsAskedFirst() {
        show(choosing(omar, ana))
        compose.onNodeWithText("Ask Omar first").performClick()
        assertEquals(listOf("ask"), happened)
    }

    @Test
    fun withOnePersonThereIsNoFirst() {
        show(choosing(omar))
        compose.onNodeWithText("Ask Omar").assertExists()
    }

    @Test
    fun someoneWithoutANameIsNotCalledNo() {
        show(choosing(Person("scanned", "")))
        compose.onNodeWithText("Ask them").assertExists()
    }

    @Test
    fun withNobodyChosenThereIsNothingToAsk() {
        show(choosing())
        compose.onNodeWithText("Choose someone first").assertIsNotEnabled()
        compose.onNodeWithText("at most", substring = true).assertDoesNotExist()
    }

    @Test
    fun itSaysHowLongItTakesAtMost() {
        show(choosing(omar, ana, hoursEach = 6))
        compose.onNodeWithText("No answer in time counts as a no. This takes 12 hours at most, and the event starts in 3 days.").assertExists()
        compose.onNodeWithText("1 day").performScrollTo().performClick()
        assertEquals(listOf("24 hours"), happened)
    }

    @Test
    fun whileAskingItCanStopOrStartOver() {
        show(HandOverStage.Asking(omar, now + Duration.ofDays(1), listOf(ana)))
        compose.onNodeWithText("Stop asking").performClick()
        compose.onNodeWithText("Choose again").performClick()
        assertEquals(listOf("stop asking", "again"), happened)
    }

    @Test
    fun theOldOwnerCanStopHelping() {
        show(HandOverStage.TakenOver("Omar Diaz"))
        compose.onNodeWithText("Omar runs it now").assertExists()
        compose.onNodeWithText("Stop co-organizing").performScrollTo().performClick()
        assertEquals(listOf("stop helping"), happened)
    }

    private fun show(state: TakeDownState) = compose.setContent {
        val taps = TakeDownTaps(
            onBack = { happened += "back" },
            onType = { happened += "typed" },
            onTakeDown = { happened += "take down" },
            onHandOver = { happened += "hand over" },
            onDone = { happened += "done" },
            onTryAgain = { happened += "retry" },
        )
        EventLotteryTheme { TakeDownPage(state, "Sorry about that.", taps) }
    }

    private val sure = TakeDownState(Live.Here(event), me = "olga", people = 26)

    @Test
    fun theOwnerCanHandItOverInstead() {
        show(sure)
        compose.onNodeWithText("Hand it over instead").performScrollTo().performClick()
        assertEquals(listOf("hand over"), happened)
    }

    @Test
    fun theLastOrganizerCannot() {
        show(sure.copy(event = Live.Here(event.copy(organizerIds = listOf("omar"))), me = "omar"))
        compose.onNodeWithText("This can't be undone").assertExists()
        compose.onNodeWithText("Hand it over instead").assertDoesNotExist()
    }

    @Test
    fun withNobodyToTellThereIsNoAlertToWrite() {
        show(sure.copy(people = 0))
        compose.onNodeWithText("Nobody has joined yet", substring = true).assertExists()
        compose.onNodeWithContentDescription("What the alert says").assertDoesNotExist()
    }

    @Test
    fun onceItIsDownBackLeavesTheEventToo() {
        show(sure.copy(event = Live.Here(event.copy(removed = true)), told = 1))
        compose.onNodeWithText("1 person got an alert.", substring = true).assertExists()
        compose.onNodeWithContentDescription("Back").performClick()
        assertEquals(listOf("done"), happened)
    }

    @Test
    fun someoneElseCannotTakeItDown() {
        show(sure.copy(me = "zoe"))
        compose.onNodeWithText("You can't change this event").assertExists()
        compose.onNodeWithText("This can't be undone").assertDoesNotExist()
    }
}
