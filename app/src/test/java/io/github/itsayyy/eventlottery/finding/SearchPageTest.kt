package io.github.itsayyy.eventlottery.finding

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.theme.EventLotteryTheme
import java.time.DayOfWeek
import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w412dp-h1600dp-mdpi")
class SearchPageTest {
    @get:Rule
    val compose = createComposeRule()

    private var state by mutableStateOf(SearchState())
    private val tapped = mutableListOf<Any>()
    private val taps = SearchTaps(
        onBack = { tapped += "back" },
        onType = { state = state.copy(typed = it) },
        onFilter = { state = state.copy(filters = it) },
        onClear = { tapped += "clear" },
        onOpen = { tapped += "open $it" },
        onTryAgain = { tapped += "try again" },
    )

    private fun show(first: SearchState) {
        state = first
        compose.setContent { EventLotteryTheme { SearchPage(state, noon, taps, posterFor = { _, _ -> Live.Here(null) }) } }
    }

    private fun show(vararg events: ListedEvent, typed: String = "", filters: Filters = Filters(), isOld: Boolean = false) =
        show(SearchState(Live.Here(events.toList(), isOld), typed, filters))

    private fun found(name: String, change: Event.() -> Event = { this }) =
        ListedEvent(openEvent().copy(id = name, name = name).change(), isInDraw = false)

    private fun words(text: String) = compose.onNodeWithText(text, substring = true)

    @Test
    fun aResultOpensItsEvent() {
        show(found("Swimming"), found("Chess"))
        words("2 events").assertIsDisplayed()
        words("Chess").performClick()
        assertEquals(listOf<Any>("open Chess"), tapped)
    }

    @Test
    fun everyResultSaysIfItCanBeJoined() {
        show(
            found("Swimming"),
            found("Salsa") { copy(waitingListLimit = 5, waitingCount = 5) },
            found("Candles") { copy(registrationOpensAt = (noon + Duration.ofDays(2)).saved()) },
            found("Chess").copy(isInDraw = true),
            found("Films").copy(role = OrganizerRole.Owner),
        )
        listOf("20 spots, 1\u00A0day left", "The waiting list is full", "Joining opens Wednesday", "In the draw", "Your event")
            .forEach { words(it).assertIsDisplayed() }
    }

    @Test
    fun typingAndClearing() {
        show(found("Swimming"))
        words("Clear").assertDoesNotExist()
        compose.onNodeWithContentDescription("Search events").performTextInput("swim")
        assertEquals("swim", state.typed)
        words("Clear").performClick()
        assertEquals("", state.typed)
    }

    @Test
    fun daysAreSpokenInFullAndAddUp() {
        show(found("Swimming"))
        compose.onNodeWithContentDescription("Saturday").performClick().assertIsOn()
        compose.onNodeWithContentDescription("Sunday").performClick()
        words("Still has room").performClick()
        assertEquals(Filters(setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY), stillHasRoom = true), state.filters)
        compose.onNodeWithContentDescription("Saturday").performClick()
        assertEquals(setOf(DayOfWeek.SUNDAY), state.filters.daysFree)
    }

    @Test
    fun whenNothingFitsItSaysWhyAndHasAWayBack() {
        show(typed = " tennis ")
        words("No event matches \"tennis\".").assertIsDisplayed()
        words("Clear everything").performClick()
        assertEquals(listOf<Any>("clear"), tapped)
    }

    @Test
    fun whenTheFiltersLeaveNothingItSaysSo() {
        show(filters = Filters(stillHasRoom = true))
        words("No event fits these filters.").assertIsDisplayed()
        state = state.copy(typed = "tennis")
        words("No event matches \"tennis\" with these filters.").assertIsDisplayed()
    }

    @Test
    fun noEventsAtAllIsNotTheSameAsNothingFound() {
        show()
        words("No events right now").assertIsDisplayed()
        words("Clear everything").assertDoesNotExist()
    }

    @Test
    fun anOldEmptyCopyIsNotTheSameAsNoEvents() {
        show(isOld = true)
        words("No events right now").assertDoesNotExist()
        words("We'll get the events as soon as you're connected.").assertIsDisplayed()
    }

    @Test
    fun savedEventsStillShowWithoutAConnection() {
        show(found("Swimming"), isOld = true)
        words("This list was saved earlier").assertIsDisplayed()
        words("Swimming").assertIsDisplayed()
    }

    @Test
    fun eventsThatWillNotLoadCanBeTriedAgain() {
        show(SearchState())
        words("Getting the events").assertIsDisplayed()
        state = SearchState(Live.Failed(Problem.SomethingElse))
        words("The events won't load").assertIsDisplayed()
        compose.onNodeWithText("Try again").performClick()
        assertEquals(listOf<Any>("try again"), tapped)
    }
}
