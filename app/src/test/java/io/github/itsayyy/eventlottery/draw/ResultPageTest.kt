package io.github.itsayyy.eventlottery.draw

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.data.Registration
import io.github.itsayyy.eventlottery.finding.Action
import io.github.itsayyy.eventlottery.finding.Standing
import io.github.itsayyy.eventlottery.finding.noon
import io.github.itsayyy.eventlottery.finding.openEvent
import io.github.itsayyy.eventlottery.finding.saved
import io.github.itsayyy.eventlottery.theme.EventLotteryTheme
import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w412dp-h915dp-mdpi")
class ResultPageTest {
    @get:Rule
    val compose = createComposeRule()

    private val answerBy = noon + Duration.ofDays(3)
    private val spot = DrawnCard(noon.saved(), hasSpot = true, answerBy, DrawSize(names = 52, picked = 14), isFirstRound = true)
    private val noSpot = spot.copy(hasSpot = false)
    private val picked = Standing.Picked(answerBy)

    private var result by mutableStateOf(resultOf(spot))
    private var action by mutableStateOf<Action>(Action.None)
    private var turns = 0
    private val tapped = mutableListOf<ResultTap>()

    private fun resultOf(card: DrawnCard, standing: Standing = Standing.ResultReady, event: Event = openEvent()) =
        ResultDetails(event, card, isTurned = false, standing)

    /** What the ViewModel does when the card turns: it stays the same card, and where they stand comes out. */
    private fun turned() {
        turns++
        result = result.copy(isTurned = true, standing = if (result.card.hasSpot) picked else Standing.NotPicked)
    }

    private fun show(card: DrawnCard, moves: Boolean = true) {
        result = resultOf(card)
        compose.setContent { EventLotteryTheme { ResultPage(result, action, ResultTaps(::turned, tapped::add), moves) } }
    }

    private fun tap(text: String) = compose.onNodeWithText(text).performClick()

    private fun words(text: String) = compose.onNode(hasText(text, substring = true))

    private fun turnTheCard() {
        compose.onNodeWithContentDescription("Turn over your card").performClick()
        compose.waitForIdle()
    }

    @Test
    fun theTrickStartsWithTheNumbers() {
        compose.mainClock.autoAdvance = false
        show(spot)
        compose.mainClock.advanceTimeBy(500)
        words("52 names.\n14 spots.").assertIsDisplayed()
        compose.onNodeWithContentDescription("Turn over your card").assertDoesNotExist()
    }

    @Test
    fun aTapSkipsTheTrick() {
        compose.mainClock.autoAdvance = false
        show(spot)
        compose.mainClock.advanceTimeBy(300)
        compose.onNodeWithContentDescription("Skip ahead").performClick()
        compose.mainClock.advanceTimeBy(300)
        words("Here's\nyour card.").assertIsDisplayed()
        compose.onNodeWithContentDescription("Turn over your card").assertIsDisplayed()
    }

    @Test
    fun nothingSaysWhatTheResultIsBeforeTheCardTurns() {
        show(spot)
        compose.waitForIdle()
        words("your card.").assertIsDisplayed()
        words("Press and hold it").assertIsDisplayed()
        words("a spot").assertDoesNotExist()
        words("Accept").assertDoesNotExist()
        words("drawn from").assertDoesNotExist()
        assertEquals(0, turns)
    }

    @Test
    fun aTapIsNotEnoughToTurnTheCard() {
        show(spot)
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Turn over your card").performTouchInput {
            down(center)
            up()
        }
        compose.waitForIdle()
        assertEquals(0, turns)
        words("Press and hold it").assertIsDisplayed()
    }

    @Test
    fun holdingLongEnoughTurnsTheCard() {
        show(spot)
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        compose.onNodeWithContentDescription("Turn over your card").performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(900)
        assertEquals("nobody gets it before a second", 0, turns)
        compose.mainClock.advanceTimeBy(2_200)
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        assertEquals(1, turns)
        words("You were one of 14 drawn from 52.").assertIsDisplayed()
    }

    @Test
    fun aSpotCanBeAcceptedOrDecidedLater() {
        show(spot, moves = false)
        turnTheCard()
        tap("Accept my spot")
        tap("Decide later")
        assertEquals(listOf(ResultTap.Accept, ResultTap.SeeEvent), tapped)
        result = result.copy(standing = Standing.Going)
        words("You're going. If something comes up").assertIsDisplayed()
        tap("Undo")
        assertEquals(ResultTap.Undo, tapped.last())
    }

    @Test
    fun decliningAsksFirst() {
        show(spot, moves = false)
        turnTheCard()
        tap("Decline")
        words("Give up your spot?").assertIsDisplayed()
        tap("Keep my spot")
        tap("Decline")
        assertEquals(emptyList<ResultTap>(), tapped)
        tap("Give it up")
        assertEquals(listOf(ResultTap.Decline), tapped)
    }

    @Test
    fun withoutAConnectionTheSpotIsStillTheirs() {
        show(spot, moves = false)
        turnTheCard()
        tap("Accept my spot")
        action = Action.CouldNotAnswer(AnswerResult.NoConnection)
        words("You're offline, so that didn't go through. The spot is still yours until").assertIsDisplayed()
        tap("Try again")
        assertEquals(listOf(ResultTap.Accept, ResultTap.Accept), tapped)
    }

    @Test
    fun notBeingPickedIsNotTheEnd() {
        show(noSpot, moves = false)
        turnTheCard()
        words("Not this time.").assertIsDisplayed()
        words("But it's not over yet.").assertIsDisplayed()
        words("14 of 52 people were picked, and they have until").assertIsDisplayed()
        words("there could be a round 2, and your name will be in it.").assertIsDisplayed()
        tap("Leave the draw")
        assertEquals(emptyList<ResultTap>(), tapped)
        tap("Leave the draw")
        assertEquals(listOf(ResultTap.Leave), tapped)
        result = result.copy(standing = Standing.NotIn(Registration.Closed))
        words("You left the draw").assertIsDisplayed()
        tap("See what's on")
        assertEquals(ResultTap.SeeWhatsOn, tapped.last())
    }

    @Test
    fun aLaterRoundDoesNotCallItselfTheFirst() {
        show(noSpot.copy(size = DrawSize(38, 1), isFirstRound = false), moves = false)
        turnTheCard()
        words("1 of 38 people was picked this time").assertIsDisplayed()
        words("there could be another round").assertIsDisplayed()
    }

    @Test
    fun aSpotForEveryoneOnlySaysThatOneIsTheirs() {
        compose.mainClock.autoAdvance = false
        show(spot.copy(size = DrawSize(names = 12, picked = 12)))
        compose.mainClock.advanceTimeBy(500)
        words("12 names.\nOne is yours.").assertIsDisplayed()
    }

    @Test
    fun anotherDrawOffersTheNextCard() {
        show(noSpot, moves = false)
        turnTheCard()
        result = result.copy(standing = Standing.ResultReady)
        tap("Turn your card")
        assertEquals(listOf(ResultTap.TakeNextCard), tapped)
    }

    @Test
    fun aResultTheyAlreadyTurnedIsThereRightAway() {
        result = resultOf(spot, picked).copy(isTurned = true)
        compose.setContent { EventLotteryTheme { ResultPage(result, action, ResultTaps(::turned, tapped::add)) } }
        compose.onNodeWithText("Accept my spot").assertIsDisplayed()
        assertEquals(0, turns)
    }
}
