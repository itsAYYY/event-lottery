package io.github.itsayyy.eventlottery.finding

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.dp
import io.github.itsayyy.eventlottery.theme.EventLotteryTheme
import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w412dp-h915dp-mdpi")
class WhatsOnPageTest {
    @get:Rule
    val compose = createComposeRule()

    private val names = listOf("Garden", "Swimming", "Painting", "Disco", "Films", "Kites", "Pottery", "Trivia")
    private val all = names.mapIndexed { index, name ->
        val closes = (noon + Duration.ofDays(index + 2L)).saved()
        ListedEvent(openEvent(name).copy(name = name, registrationClosesAt = closes), isInDraw = index == 0)
    }
    private val garden = all[0]
    private val swimming = all[1]

    private var state by mutableStateOf(WhatsOnState())
    private val tapped = mutableListOf<String>()
    private val taps = WhatsOnTaps(
        onSearch = { tapped += "search" },
        onScan = { tapped += "scan" },
        onCreate = { tapped += "create" },
        onOpen = { tapped += "open $it" },
        onTurnCard = { tapped += "turn $it" },
        onJoin = { tapped += "join ${it.id}" },
        onLeave = { tapped += "leave ${it.id}" },
        onThrowAway = { tapped += "throw away" },
        onTryAgain = { tapped += "try again" },
    )

    private fun show(first: WhatsOnState) {
        state = first
        compose.setContent { EventLotteryTheme { WhatsOnPage(state, noon, taps, posterFor = { _, _ -> Live.Here(null) }) } }
    }

    private fun show(events: List<ListedEvent>) = show(WhatsOnState(Live.Here(events)))

    private fun tap(text: String) = compose.onNodeWithText(text).performClick()

    private fun card(name: String) = compose.onNodeWithContentDescription(name, substring = true)

    /** The front card covers the middle of the ones next to it. */
    private fun tapTheRightEdgeOf(name: String) = card(name).performTouchInput { click(percentOffset(0.95f, 0.5f)) }

    @Test
    fun aSpotOnlyShowsOnceTheirCardIsTurned() {
        show(listOf(garden.copy(outcome = Standing.ResultReady)))
        compose.onNodeWithText("Your result is ready").assertIsDisplayed()
        tap("Turn your card")
        state = WhatsOnState(Live.Here(listOf(garden.copy(outcome = Standing.Picked(noon + Duration.ofDays(3))))))
        compose.onNodeWithText("You got a spot").assertIsDisplayed()
        tap("Answer")
        assertEquals(listOf("turn Garden", "open Garden"), tapped)
    }

    @Test
    fun theListOpensOnTheSoonestEventTheyHaveNotJoined() {
        show(all)
        compose.onNodeWithText("3 days left").assertIsDisplayed()
        tap("Join the draw")
        assertEquals(listOf("join Swimming"), tapped)
    }

    @Test
    fun theirOwnEventIsNotTheOneItOpensOn() {
        show(listOf(garden.copy(isInDraw = false, role = OrganizerRole.Owner), swimming))
        compose.onNodeWithText("3 days left").assertIsDisplayed()
        card("Garden").performTouchInput { click(percentOffset(0.05f, 0.5f)) }
        compose.onNodeWithText("Your event, 2 days left").assertIsDisplayed()
        tap("See your event")
        assertEquals(listOf("open Garden"), tapped)
    }

    @Test
    fun swipingBringsTheNextCardToTheFront() {
        show(all)
        card("Swimming").performTouchInput { swipeLeft() }
        compose.onNodeWithText("4 days left").assertIsDisplayed()
    }

    @Test
    fun tappingASideCardBringsItForwardAndTappingTheFrontOneOpensIt() {
        show(all)
        tapTheRightEdgeOf("Painting")
        compose.onNodeWithText("4 days left").assertIsDisplayed()
        assertEquals(emptyList<String>(), tapped)
        card("Painting").performClick()
        assertEquals(listOf("open Painting"), tapped)
    }

    @Test
    fun joiningKeepsTheCardInFrontAndTurnsItIntoFoil() {
        show(all)
        state = WhatsOnState(Live.Here(all.map { if (it == swimming) it.copy(isInDraw = true) else it }))
        compose.onNodeWithContentDescription("Swimming, you're in the draw").assertIsDisplayed()
        compose.onNodeWithText("In the draw, 3 days left").assertIsDisplayed()
        tap("Leave the draw")
        assertEquals(listOf("leave Swimming"), tapped)
    }

    @Test
    fun theFrontCardStaysWhenAnEarlierEventCloses() {
        show(all)
        state = WhatsOnState(Live.Here(all.drop(1)))
        compose.onNodeWithText("3 days left").assertIsDisplayed()
    }

    @Test
    fun theButtonSaysItIsBusyAndCannotBeTappedAgain() {
        show(WhatsOnState(Live.Here(all), Action.Working, actingOn = "Swimming"))
        tap("One moment…")
        assertEquals(emptyList<String>(), tapped)
    }

    @Test
    fun theRestIsBelowWithAPlaceForTheirOwn() {
        show(all)
        val list = compose.onNode(hasScrollToNodeAction())
        list.performScrollToNode(hasText("Create an event"))
        card("Trivia").performClick()
        tap("Create an event")
        assertEquals(listOf("open Trivia", "create"), tapped)
        compose.onNodeWithText("More events").assertExists()
    }

    @Test
    fun aShortListHasNoMoreEvents() {
        show(all.take(6))
        compose.onNodeWithText("More events").assertDoesNotExist()
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Create an event"))
    }

    @Test
    fun anUnfinishedEventCanBeFinishedOrThrownAway() {
        show(WhatsOnState(Live.Here(all), hasUnfinishedEvent = true))
        compose.onNodeWithText("Your event isn't out yet. We kept it.").assertExists()
        tap("Finish it")
        tap("Throw it away")
        assertEquals(listOf("create", "throw away"), tapped)
    }

    @Test
    fun withoutAConnectionTheSavedListHasNoJoinButton() {
        show(WhatsOnState(Live.Here(all, isOld = true)))
        compose.onNodeWithText("You're offline. This list was saved earlier.").assertExists()
        compose.onNodeWithText("Join the draw").assertDoesNotExist()
    }

    @Test
    fun nothingToJoinOffersToCreateAnEvent() {
        show(emptyList())
        compose.onNodeWithText("Nothing to join right now").assertIsDisplayed()
        tap("Create an event")
        assertEquals(listOf("create"), tapped)
    }

    @Test
    fun aListThatWillNotLoadSaysWhyAndCanBeTriedAgain() {
        show(WhatsOnState(Live.Failed(Problem.NoConnection)))
        compose.onNodeWithText("You're offline").assertIsDisplayed()
        state = WhatsOnState(Live.Failed(Problem.SomethingElse))
        compose.onNodeWithText("The events won't load").assertIsDisplayed()
        tap("Try again")
        assertEquals(listOf("try again"), tapped)
    }

    @Test
    fun anOldEmptyListIsNotTheSameAsNothingToJoin() {
        show(WhatsOnState(Live.Here(emptyList(), isOld = true)))
        compose.onNodeWithText("You're offline").assertIsDisplayed()
    }

    @Test
    fun theEventsShowUpOnceTheyHaveLoaded() {
        show(WhatsOnState())
        compose.onNodeWithText("Getting the events").assertIsDisplayed()
        compose.mainClock.advanceTimeBy(500)
        state = WhatsOnState(Live.Here(all))
        compose.onNodeWithText("Join the draw").assertIsDisplayed()
        card("Swimming").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w320dp-h568dp-mdpi")
    fun onASmallPhoneJoinIsAboveTheBar() = joinIsAboveTheBar(screenHeight = 568)

    @Test
    @Config(qualifiers = "w360dp-h640dp-mdpi", fontScale = 2f)
    fun withLargeTextJoinIsAboveTheBar() = joinIsAboveTheBar(screenHeight = 640)

    private fun joinIsAboveTheBar(screenHeight: Int) {
        show(all)
        val barTop = (screenHeight - 22 - 64).dp
        assertTrue(compose.onNodeWithText("Join the draw").getUnclippedBoundsInRoot().bottom <= barTop)
    }

    @Test
    fun theNeighboursJumpOnceAndLandAgain() {
        assertEquals(0f, jumpAt(0f))
        assertEquals(1f, jumpAt(169f), 0.01f)
        assertEquals(0f, jumpAt(338f), 0.01f)
        assertEquals(0f, jumpAt(450f))
    }
}
