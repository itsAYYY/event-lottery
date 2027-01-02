package io.github.itsayyy.eventlottery.draw

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import io.github.itsayyy.eventlottery.Phone
import io.github.itsayyy.eventlottery.assertTextFits
import io.github.itsayyy.eventlottery.data.Entry
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.Problem
import io.github.itsayyy.eventlottery.finding.noon
import io.github.itsayyy.eventlottery.finding.openEvent
import io.github.itsayyy.eventlottery.finding.saved
import io.github.itsayyy.eventlottery.saveScreenshot
import io.github.itsayyy.eventlottery.theme.EventLotteryTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.ParameterizedRobolectricTestRunner.Parameters

/** The draw with a few people and with hundreds, on a small phone, a big one, and with very large text. */
@RunWith(ParameterizedRobolectricTestRunner::class)
class DrawOnEveryPhoneTest(private val phone: Phone) {
    @get:Rule(order = 0)
    val onThisPhone = phone.onThisPhone()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private val closed = openEvent().copy(registrationClosesAt = noon.saved(), needsLocation = true)

    private var state by mutableStateOf(DrawState())

    private fun someone(number: Int): Entry {
        val first = listOf("Amara", "Daniel", "Mei-Ling", "Priya", "Tomas", "Joanne", "Liam", "Sofia")[number % 8]
        val last = listOf("Osei", "Kowalski", "Tran", "Raman", "Herrera", "Cardinal", "Brandt")[number % 7]
        return Entry("person$number", "swim", "$first $last", "${first.lowercase()}.$number@example.com", joinedAt = noon.saved())
    }

    private fun people(count: Int) = EventPeople(waiting = List(count, ::someone))

    private fun before(event: Event, people: EventPeople) = DrawState(Live.Here(EventWithPeople(event, people, noon)))

    private fun show(first: DrawState, dark: Boolean = false, moves: Boolean = false) {
        state = first
        compose.setContent { EventLotteryTheme(dark) { DrawPage(state, DrawTaps({}, {}, {}, {}, {}, {}, {}, {}), moves) } }
    }

    private fun save(name: String) {
        compose.waitForIdle()
        compose.onRoot().saveScreenshot("$phone-draw-$name")
        compose.assertTextFits()
    }

    private fun DrawState.done(count: Int) = copy(drawing = Drawing.Done(List(count) { "person${it * 2}" }, Telling.Done))

    @Test
    fun aFewPeople() {
        show(before(closed.copy(spots = 3), people(6)))
        save("few")
        state = state.done(3)
        save("few-done")
    }

    @Test
    fun aNormalEvent() {
        show(before(closed.copy(spots = 20), people(48)))
        save("normal")
        state = state.done(20)
        save("normal-done")
    }

    @Test
    fun hundredsOfPeople() {
        show(before(closed.copy(spots = 100, name = "Watercolour painting for complete beginners"), people(500)))
        save("many")
        state = state.done(100)
        save("many-done")
    }

    @Test
    fun everyoneGetsASpot() {
        show(before(closed.copy(spots = 25), people(12)))
        save("everyone")
        state = state.copy(drawing = Drawing.Done(List(12) { "person$it" }, Telling.Done))
        save("everyone-done")
    }

    @Test
    fun theShuffleAndTheDeal() {
        compose.mainClock.autoAdvance = false
        show(before(closed.copy(spots = 20), people(48)), moves = true)
        compose.mainClock.advanceTimeBy(2_000)
        compose.onRoot().saveScreenshot("$phone-draw-moving-1-fan")
        compose.mainClock.advanceTimeBy(1_500)
        compose.onNodeWithContentDescription("Everyone who's waiting, as face-down cards").performTouchInput { down(Offset(width * 0.4f, height * 0.75f)) }
        // With a stopped clock, nothing else tells the table about the finger.
        Snapshot.sendApplyNotifications()
        compose.mainClock.advanceTimeBy(300)
        compose.onRoot().saveScreenshot("$phone-draw-moving-2-finger")
        compose.onNodeWithContentDescription("Everyone who's waiting, as face-down cards").performTouchInput { up() }
        state = state.copy(drawing = Drawing.Shuffling)
        compose.mainClock.advanceTimeBy(700)
        compose.onRoot().saveScreenshot("$phone-draw-moving-3-split")
        state = state.done(20)
        compose.mainClock.advanceTimeBy(3_400)
        compose.onRoot().saveScreenshot("$phone-draw-moving-4-dealing")
        compose.mainClock.advanceTimeBy(600)
        compose.onRoot().saveScreenshot("$phone-draw-moving-5-dealing")
    }

    @Test
    fun whenItCannotBeDrawn() {
        show(before(openEvent(), people(30)))
        save("early")
        state = before(closed.copy(takenSpots = 20, drawnAt = noon.saved()), people(28))
        save("full")
        state = before(closed.copy(takenSpots = 17, drawnAt = noon.saved()), people(28))
        save("again")
        state = before(closed, EventPeople())
        save("nobody")
        state = before(closed, people(48)).copy(drawing = Drawing.Failed(Problem.NoConnection))
        save("failed")
        state = DrawState(Live.Failed(Problem.NoConnection))
        save("offline")
    }

    @Test
    fun inDarkMode() {
        show(before(closed.copy(spots = 20), people(48)).done(20), dark = true)
        save("dark")
    }

    companion object {
        @JvmStatic
        @Parameters(name = "{0}")
        fun phones() = Phone.entries
    }
}
