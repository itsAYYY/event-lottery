package io.github.itsayyy.eventlottery.draw

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import io.github.itsayyy.eventlottery.Phone
import io.github.itsayyy.eventlottery.assertTextFits
import io.github.itsayyy.eventlottery.finding.Action
import io.github.itsayyy.eventlottery.finding.Standing
import io.github.itsayyy.eventlottery.finding.noon
import io.github.itsayyy.eventlottery.finding.openEvent
import io.github.itsayyy.eventlottery.finding.saved
import io.github.itsayyy.eventlottery.saveScreenshot
import io.github.itsayyy.eventlottery.theme.EventLotteryTheme
import java.time.Duration
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.ParameterizedRobolectricTestRunner.Parameters

/** The result from the trick to the answer, on a small phone, a big one, and with very large text. */
@RunWith(ParameterizedRobolectricTestRunner::class)
class ResultOnEveryPhoneTest(private val phone: Phone) {
    @get:Rule(order = 0)
    val onThisPhone = phone.onThisPhone()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private val answerBy = noon + Duration.ofDays(3)
    private val garden = openEvent().copy(name = "Balcony garden", place = "Riverside Rec Centre, rooftop", priceCents = 1500, spots = 14)
    private val spot = DrawnCard(noon.saved(), hasSpot = true, answerBy, DrawSize(names = 52, picked = 14), isFirstRound = true)
    private val noSpot = spot.copy(hasSpot = false)

    private var shown by mutableStateOf(ResultDetails(garden, spot, isTurned = false, Standing.ResultReady))
    private var action by mutableStateOf<Action>(Action.None)

    private fun show(details: ResultDetails, dark: Boolean = false, moves: Boolean = true) {
        shown = details
        compose.setContent { EventLotteryTheme(dark) { ResultPage(shown, action, ResultTaps({}, {}), moves) } }
    }

    private fun save(name: String) = compose.onRoot().saveScreenshot("$phone-result-$name")

    private fun saveAtTheEnd(name: String) {
        compose.waitForIdle()
        save(name)
        compose.assertTextFits()
    }

    private fun turned(card: DrawnCard, standing: Standing) = ResultDetails(garden, card, isTurned = true, standing)

    @Test
    fun theTrick() {
        compose.mainClock.autoAdvance = false
        show(ResultDetails(garden, spot, isTurned = false, Standing.ResultReady))
        compose.mainClock.advanceTimeBy(900)
        save("trick-1-swirl")
        compose.assertTextFits()
        compose.mainClock.advanceTimeBy(800)
        save("trick-2-tight")
        compose.mainClock.advanceTimeBy(416)
        save("trick-3-blast")
        compose.mainClock.advanceTimeBy(160)
        save("trick-4-card")
        compose.mainClock.advanceTimeBy(480)
        save("trick-5-burning")
        compose.mainClock.advanceTimeBy(2_500)
        save("trick-6-ready")
        compose.assertTextFits()
        compose.onNodeWithContentDescription("Turn over your card").performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(850)
        save("trick-7-holding")
    }

    private fun framesOf(name: String, card: DrawnCard, vararg pauses: Long) {
        compose.mainClock.autoAdvance = false
        show(ResultDetails(garden, card, isTurned = false, Standing.ResultReady))
        compose.mainClock.advanceTimeBy(100)
        compose.onNodeWithContentDescription("Skip ahead").performClick()
        compose.mainClock.advanceTimeBy(400)
        // Right away, like a screen reader does it, because holding takes a different time in every run.
        compose.onNodeWithContentDescription("Turn over your card").performSemanticsAction(SemanticsActions.OnClick)
        shown = turned(card, if (card.hasSpot) Standing.Picked(answerBy) else Standing.NotPicked)
        pauses.forEachIndexed { index, pause ->
            compose.mainClock.advanceTimeBy(pause)
            save("$name-${index + 1}")
        }
    }

    @Test
    fun winning() = framesOf("win", spot, 150, 200, 260, 100, 200, 700, 1_200)

    @Test
    fun notBeingPicked() = framesOf("lose", noSpot, 150, 200, 260, 300, 1_200, 700)

    @Test
    fun aSpot() {
        show(turned(spot, Standing.Picked(answerBy)))
        saveAtTheEnd("spot")
        action = Action.CouldNotAnswer(AnswerResult.NoConnection)
        saveAtTheEnd("spot-offline")
        action = Action.None
        shown = turned(spot, Standing.Going)
        saveAtTheEnd("going")
    }

    @Test
    fun aSpotInDarkMode() {
        show(turned(spot, Standing.Picked(answerBy)), dark = true)
        saveAtTheEnd("spot-dark")
    }

    @Test
    fun noSpot() {
        show(turned(noSpot, Standing.NotPicked))
        saveAtTheEnd("no-spot")
    }

    @Test
    fun noSpotInDarkMode() {
        show(turned(noSpot, Standing.NotPicked), dark = true)
        saveAtTheEnd("no-spot-dark")
    }

    @Test
    fun aLongName() {
        val long = garden.copy(name = "Watercolour painting for complete beginners", place = "The Old Firehall Community Arts Centre, second floor")
        show(ResultDetails(long, spot, isTurned = true, Standing.Picked(answerBy)))
        saveAtTheEnd("long-name")
    }

    @Test
    fun withoutAnimations() {
        show(ResultDetails(garden, spot, isTurned = false, Standing.ResultReady), moves = false)
        saveAtTheEnd("still")
    }

    companion object {
        @JvmStatic
        @Parameters(name = "{0}")
        fun phones() = Phone.entries
    }
}
