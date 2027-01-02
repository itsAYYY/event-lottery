package io.github.itsayyy.eventlottery.draw

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.Problem
import io.github.itsayyy.eventlottery.finding.noon
import io.github.itsayyy.eventlottery.finding.openEvent
import io.github.itsayyy.eventlottery.finding.saved
import io.github.itsayyy.eventlottery.parts.breakableEmail
import io.github.itsayyy.eventlottery.theme.EventLotteryTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w412dp-h915dp-mdpi")
class DrawPageTest {
    @get:Rule
    val compose = createComposeRule()

    private val closed = openEvent().copy(registrationClosesAt = noon.saved(), spots = 2)
    private val everyone = EventPeople(waiting = listOf("Ana", "Ben", "Cara", "Dev").map { entryOf(it) })
    private val picked = listOf("cara", "ana")

    private var state by mutableStateOf(DrawState())
    private val tapped = mutableListOf<String>()
    private val taps = DrawTaps(
        onBack = { tapped += "back" },
        onMessage = { tapped += "message" },
        onMap = { tapped += "map" },
        onDraw = { tapped += "draw" },
        onTellAgain = { tapped += "tell again" },
        onSeePeople = { tapped += "people" },
        onEdit = { tapped += "edit" },
        onTryAgain = { tapped += "try again" },
    )

    private fun before(event: Event = closed, people: EventPeople = everyone, isOld: Boolean = false) =
        DrawState(Live.Here(EventWithPeople(event, people, noon), isOld))

    private fun show(first: DrawState, moves: Boolean = true) {
        state = first
        compose.setContent { EventLotteryTheme { DrawPage(state, taps, moves) } }
    }

    private fun words(text: String) = compose.onNodeWithText(text)

    private fun tap(text: String) = words(text).performClick()

    @Test
    fun theButtonSaysHowManyNamesItDraws() {
        show(before())
        words("4 waiting for 2 spots").assertIsDisplayed()
        tap("Draw 2 names")
        assertEquals(listOf("draw"), tapped)
    }

    @Test
    fun theNamesComeOutAfterTheShuffle() {
        compose.mainClock.autoAdvance = false
        show(before().copy(drawing = Drawing.Shuffling))
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
        words("Shuffling the cards").assertIsDisplayed()
        words("Skip ahead").assertIsDisplayed()
        state = state.copy(drawing = Drawing.Done(picked, Telling.Done))
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        words("They have 3 days to answer.").assertIsDisplayed()
        words(breakableEmail("cara@example.com")).assertIsDisplayed()
        words(breakableEmail("ben@example.com")).assertDoesNotExist()
        tap("See who was picked")
        assertEquals(listOf("people"), tapped)
    }

    @Test
    fun skippingShowsEveryoneRightAway() {
        compose.mainClock.autoAdvance = false
        show(before().copy(drawing = Drawing.Shuffling))
        compose.mainClock.advanceTimeBy(600)
        state = state.copy(drawing = Drawing.Done(picked, Telling.Done))
        compose.mainClock.advanceTimeBy(50)
        tap("Skip ahead")
        compose.mainClock.advanceTimeBy(100)
        words("See who was picked").assertIsDisplayed()
    }

    @Test
    fun aDrawThatDidNotWorkPutsTheCardsBack() {
        // The shuffle goes on until there's an answer, so the clock only runs on its own after that.
        compose.mainClock.autoAdvance = false
        show(before().copy(drawing = Drawing.Shuffling))
        compose.mainClock.advanceTimeBy(1_000)
        state = before().copy(drawing = Drawing.Failed(Problem.SomethingElse))
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        words("That didn't work, and nobody was picked.").assertIsDisplayed()
        words(breakableEmail("ben@example.com")).assertIsDisplayed()
        tap("Try again")
        assertEquals(listOf("draw"), tapped)
    }

    @Test
    fun withASpotForEveryoneThereIsNoShuffle() {
        val roomy = closed.copy(spots = 25)
        show(before(roomy))
        words("Give everyone a spot").assertIsDisplayed()
        state = state.copy(drawing = Drawing.Done(listOf("ana", "ben", "cara", "dev"), Telling.Done))
        compose.waitForIdle()
        words("Everyone gets a spot.").assertIsDisplayed()
    }

    @Test
    fun peopleWhoDidNotGetTheirAlertCanBeToldAgain() {
        show(before().copy(drawing = Drawing.Done(picked, Telling.Failed)), moves = false)
        words("The names are saved, but not everyone got their alert.").assertIsDisplayed()
        tap("Send the alerts again")
        assertEquals(listOf("tell again"), tapped)
    }

    @Test
    fun namesCannotBeDrawnWhilePeopleCanStillJoin() {
        show(before(openEvent().copy(spots = 2)))
        words("Joining closes in 1 day. You can draw the names after that.").assertIsDisplayed()
        words("Draw 2 names").assertIsNotEnabled()
    }

    @Test
    fun laterRoundsSayHowManySpotsOpenedUp() {
        show(before(closed.copy(takenSpots = 1, drawnAt = noon.saved())))
        words("1 spot opened up, 4 waiting").assertIsDisplayed()
        words("Draw 1 more name").assertIsEnabled()
    }

    @Test
    fun withoutFreeSpotsItSaysWhenTheyCanDrawAgain() {
        show(before(closed.copy(takenSpots = 2, drawnAt = noon.saved())))
        words("All 2 spots are taken").assertIsDisplayed()
        words("If someone declines or runs out of time, you can draw again.").assertIsDisplayed()
        words("Draw the names").assertIsNotEnabled()
    }

    @Test
    fun whenNobodyJoinedTheyCanOpenItAgain() {
        show(before(people = EventPeople()))
        words("Nobody joined").assertIsDisplayed()
        tap("Edit the event")
        assertEquals(listOf("edit"), tapped)
    }

    @Test
    fun withoutAConnectionItSaysWhy() {
        show(before(isOld = true))
        words("You're offline. You can draw the names once you're connected.").assertIsDisplayed()
        words("Draw 2 names").assertIsNotEnabled()
    }

    @Test
    fun theMapIsOnlyThereWhenTheEventAsksForALocation() {
        show(before())
        words("Map").assertDoesNotExist()
        state = before(closed.copy(needsLocation = true))
        tap("Map")
        assertEquals(listOf("map"), tapped)
    }
}
