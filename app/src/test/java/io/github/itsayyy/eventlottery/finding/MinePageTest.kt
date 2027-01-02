package io.github.itsayyy.eventlottery.finding

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.theme.EventLotteryTheme
import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w412dp-h1600dp-mdpi")
class MinePageTest {
    @get:Rule
    val compose = createComposeRule()

    private val owner = Standing.Organizer(OrganizerRole.Owner, canTakeDown = true)
    private val helper = Standing.Organizer(OrganizerRole.CoOrganizer, canTakeDown = false)
    private val closed = openEvent().copy(registrationClosesAt = noon.saved())

    private var state by mutableStateOf(MineState())
    private val tapped = mutableListOf<String>()
    private val taps = MineTaps(
        onOpen = { tapped += "open $it" },
        onTurnCard = { tapped += "turn $it" },
        onCreate = { tapped += "create" },
        onSeeWhatsOn = { tapped += "what's on" },
        onOnlyWaiting = { tapped += "only waiting $it" },
        onTryAgain = { tapped += "try again" },
    )

    private fun card(name: String, standing: Standing, event: Event = openEvent()) = EventDetails(event.copy(id = name, name = name), standing)

    private fun show(first: MineState) {
        state = first
        compose.setContent { EventLotteryTheme { MinePage(state, noon, taps, posterFor = { _, _ -> Live.Here(null) }) } }
    }

    private fun show(cards: MyCards, onlyWaiting: Boolean = false, isOld: Boolean = false) = show(MineState(Live.Here(cards, isOld), onlyWaiting))

    private fun showRunning(event: Event, standing: Standing = owner) = show(MyCards(running = listOf(card("Swimming", standing, event))))

    private fun tap(text: String) = compose.onNodeWithText(text).performClick()

    private fun words(text: String) = compose.onNodeWithText(text)

    @Test
    fun aResultNobodyTurnedOverIsFaceDownAndOpensTheResult() {
        show(MyCards(joined = listOf(card("Swimming", Standing.ResultReady))))
        words("Your result is ready").assertIsDisplayed()
        tap("Swimming")
        assertEquals(listOf("turn Swimming"), tapped)
    }

    @Test
    fun everyJoinedCardSaysWhereSomeoneStands() {
        val picked = Standing.Picked(noon + Duration.ofDays(3))
        show(
            MyCards(
                joined = listOf(
                    card("Pottery", picked),
                    card("Swimming", Standing.InDraw(canComeBack = true)),
                    card("Disco", Standing.NotPicked),
                    card("Kites", Standing.Going),
                ),
            ),
        )
        words("Answer by Jan\u00A07").assertIsDisplayed()
        words("In the draw").assertIsDisplayed()
        words("Still in the draw").assertIsDisplayed()
        words("You're going").assertIsDisplayed()
        compose.onNodeWithContentDescription("Pottery, you got a spot").performClick()
        assertEquals(listOf("open Pottery"), tapped)
    }

    @Test
    fun anEventTheyRunSaysHowManyAreWaiting() {
        showRunning(openEvent().copy(waitingCount = 48))
        words("48 waiting").assertIsDisplayed()
    }

    @Test
    fun anEventTheyRunSaysWhenItIsTimeToDraw() {
        showRunning(closed.copy(waitingCount = 48), helper)
        words("Time to draw").assertIsDisplayed()
    }

    @Test
    fun anEventNobodyJoinedHasNothingToDraw() {
        showRunning(closed)
        words("Nobody joined").assertIsDisplayed()
    }

    @Test
    fun anEventTheyRunSaysHowManySpotsAreTakenAfterTheDraw() {
        showRunning(closed.copy(drawnAt = noon.saved(), takenSpots = 18))
        words("18 of 20 spots taken").assertIsDisplayed()
    }

    @Test
    fun anEventTheyRunSaysWhenJoiningOpens() {
        showRunning(openEvent().copy(registrationOpensAt = (noon + Duration.ofDays(2)).saved()))
        words("Joining opens Wednesday").assertIsDisplayed()
    }

    @Test
    fun anEventTheyHelpWithSaysSo() {
        showRunning(openEvent(), helper)
        words("Co-organizer").assertIsDisplayed()
    }

    @Test
    fun earlierSaysHowItEnded() {
        show(
            MyCards(
                earlier = listOf(
                    card("Pottery", Standing.Going),
                    card("Swimming", Standing.NotPicked),
                    card("Disco", Standing.DidNotAnswer),
                    card("Kites", Standing.GaveUpSpot(canUndo = false)),
                    card("Yoga", Standing.Removed),
                    card("Films", owner),
                    card("Trivia", Standing.InDraw(canComeBack = false)),
                ),
            ),
        )
        listOf("You had a spot", "Not picked", "You didn't answer in time", "You gave up your spot", "Removed", "It's over", "No names were drawn")
            .forEach { words(it).assertIsDisplayed() }
    }

    @Test
    fun thereIsAlwaysAPlaceForAnEventOfTheirOwn() {
        show(MyCards(joined = listOf(card("Swimming", Standing.Going))))
        tap("Create an event")
        assertEquals(listOf("create"), tapped)
        words("Earlier").assertDoesNotExist()
    }

    @Test
    fun theFilterOnlyLeavesDrawsThatAreWaiting() {
        val cards = MyCards(
            joined = listOf(card("Swimming", Standing.InDraw(canComeBack = true)), card("Kites", Standing.Going)),
            running = listOf(card("Disco", owner)),
        )
        show(cards)
        words("Waiting on the draw").assertIsOff().performClick()
        assertEquals(listOf("only waiting true"), tapped)
        state = MineState(Live.Here(cards), onlyWaiting = true)
        compose.onNodeWithContentDescription("Swimming, you're in the draw").assertIsDisplayed()
        words("You're going").assertDoesNotExist()
        words("Events you run").assertDoesNotExist()
    }

    @Test
    fun whenNothingIsWaitingThereIsAWayBack() {
        show(MyCards(joined = listOf(card("Kites", Standing.Going))), onlyWaiting = true)
        words("Nothing is waiting").assertIsDisplayed()
        tap("Show all of it")
        assertEquals(listOf("only waiting false"), tapped)
    }

    @Test
    fun someoneWhoOnlyRunsEventsHasNoFilter() {
        showRunning(openEvent())
        words("Waiting on the draw").assertDoesNotExist()
    }

    @Test
    fun someoneWithoutCardsHearsHowToGetOne() {
        show(MyCards())
        words("No cards yet").assertIsDisplayed()
        tap("See what's on")
        assertEquals(listOf("what's on"), tapped)
    }

    @Test
    fun anOldEmptyCopyIsNotTheSameAsNoCards() {
        show(MyCards(), isOld = true)
        words("You're offline").assertIsDisplayed()
        words("No cards yet").assertDoesNotExist()
    }

    @Test
    fun savedCardsStillShowWithoutAConnection() {
        show(MyCards(joined = listOf(card("Swimming", Standing.InDraw(canComeBack = true)))), isOld = true)
        words("You're offline. This was saved earlier.").assertIsDisplayed()
        words("In the draw").assertIsDisplayed()
    }

    @Test
    fun cardsThatWillNotLoadCanBeTriedAgain() {
        show(MineState())
        words("Getting your cards").assertIsDisplayed()
        state = MineState(Live.Failed(Problem.SomethingElse))
        words("Your cards won't load").assertIsDisplayed()
        tap("Try again")
        assertEquals(listOf("try again"), tapped)
    }
}
