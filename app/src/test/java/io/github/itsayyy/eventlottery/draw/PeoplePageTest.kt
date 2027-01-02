package io.github.itsayyy.eventlottery.draw

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.itsayyy.eventlottery.data.CancelledBy
import io.github.itsayyy.eventlottery.data.EntryStatus
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.finding.Live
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
class PeoplePageTest {
    @get:Rule
    val compose = createComposeRule()

    private val closed = openEvent().copy(registrationClosesAt = noon.saved(), spots = 4)
    private val drawn = closed.copy(drawnAt = noon.saved(), takenSpots = 3, answerDays = 3)

    private fun picked(name: String, daysAgo: Long) =
        entryOf(name, EntryStatus.SELECTED).copy(selectedAt = (noon - Duration.ofDays(daysAgo)).saved())

    private fun gone(name: String, by: CancelledBy) = entryOf(name, EntryStatus.CANCELLED).copy(cancelledBy = by)

    private val everyone = EventPeople(
        waiting = listOf(entryOf("Ana"), entryOf("Ben")),
        selected = listOf(picked("Cara", daysAgo = 4), picked("Dev", daysAgo = 1)),
        enrolled = listOf(entryOf("Eli", EntryStatus.ENROLLED)),
        cancelled = listOf(gone("Fay", CancelledBy.ENTRANT), gone("Gus", CancelledBy.NO_ANSWER), gone("Hana", CancelledBy.ORGANIZER)),
    )

    private var state by mutableStateOf(PeopleState())
    private val tapped = mutableListOf<String>()
    private val taps = PeopleTaps(
        onBack = { tapped += "back" },
        onMessage = { tapped += "message $it" },
        onMap = { tapped += "map" },
        onDraw = { tapped += "draw" },
        onTakeBack = { tapped += "take back ${it.name}" },
        onSaveFile = { tapped += "save" },
        onTryAgain = { tapped += "try again" },
    )

    private fun stateOf(event: Event = drawn, people: EventPeople = everyone, isOld: Boolean = false) =
        PeopleState(Live.Here(EventWithPeople(event, people, noon), isOld))

    private fun show(first: PeopleState) {
        state = first
        compose.setContent { EventLotteryTheme { PeoplePage(state, taps) } }
    }

    private fun words(text: String) = compose.onNodeWithText(text)

    private fun tap(text: String) = words(text).performClick()

    private fun open(tab: String) = compose.onNode(hasText(tab) and isSelectable()).performClick()

    @Test
    fun theListOpensOnWhoeverStillHasToAnswer() {
        show(stateOf())
        words("Cara").assertIsDisplayed()
        words("The time to answer is over").assertIsDisplayed()
        words("2 days left").assertIsDisplayed()
    }

    @Test
    fun beforeTheDrawItOpensOnTheWaitingList() {
        show(stateOf(closed, EventPeople(waiting = everyone.waiting)))
        words("Ana").assertIsDisplayed()
        tap("Give everyone a spot")
        assertEquals(listOf("draw"), tapped)
    }

    @Test
    fun answeringDoesNotMoveThemToAnotherList() {
        show(stateOf())
        state = stateOf(people = everyone.copy(selected = emptyList()))
        words("People show up here once their name is drawn, until they answer.").assertIsDisplayed()
    }

    @Test
    fun aMessageIsForTheListThatIsOpen() {
        show(stateOf())
        tap("Message")
        open("Cancelled")
        tap("Message")
        assertEquals(listOf("message Selected", "message Cancelled"), tapped)
    }

    @Test
    fun takingBackASpotAsksFirst() {
        show(stateOf())
        compose.onAllNodesWithText("Take back").onFirst().performClick()
        words("Take back Cara's spot?").assertIsDisplayed()
        tap("Keep it")
        assertEquals(emptyList<String>(), tapped)
        compose.onAllNodesWithText("Take back").onFirst().performClick()
        tap("Take it back")
        assertEquals(listOf("take back Cara"), tapped)
    }

    @Test
    fun theFinalListCanBeSaved() {
        show(stateOf())
        open("Enrolled")
        words("Eli").assertIsDisplayed()
        tap("Save the list as a file")
        assertEquals(listOf("save"), tapped)
    }

    @Test
    fun cancelledPeopleSayWhyAndTheirSpotsCanBeDrawnAgain() {
        show(stateOf())
        open("Cancelled")
        words("Gave up their spot").assertIsDisplayed()
        words("Didn't answer in time").assertIsDisplayed()
        words("An organizer took back their spot").assertIsDisplayed()
        // One is free, and Cara let her time run out.
        words("2 spots are free again. You can draw them from the 2 people still waiting.").assertIsDisplayed()
        tap("Draw 2 more names")
        assertEquals(listOf("draw"), tapped)
    }

    @Test
    fun whileJoiningIsOpenItSaysWhenNamesCanBeDrawn() {
        show(stateOf(openEvent(), EventPeople(waiting = everyone.waiting)))
        words("Joining closes in 1 day. You can draw the names after that.").assertIsDisplayed()
    }

    @Test
    fun anOldListCanBeReadButNotChanged() {
        show(stateOf(isOld = true))
        words("You're offline. This list was saved earlier.").assertIsDisplayed()
        words("Dev").assertIsDisplayed()
        compose.onAllNodesWithText("Take back").assertCountEquals(0)
    }

    @Test
    fun someoneWithoutANameIsStillThere() {
        show(stateOf(closed, EventPeople(waiting = listOf(entryOf("Ana").copy(name = "")))))
        words("No name yet").assertIsDisplayed()
    }

    @Test
    fun anEventsNameBecomesAFileName() {
        assertEquals("Food Drinks who knows , who is going.csv", fileNameFor("Food/Drinks: who knows?, who is going.csv"))
    }
}
