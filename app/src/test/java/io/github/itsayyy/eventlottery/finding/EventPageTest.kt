package io.github.itsayyy.eventlottery.finding

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import io.github.itsayyy.eventlottery.data.CancelledBy
import io.github.itsayyy.eventlottery.data.Comment
import io.github.itsayyy.eventlottery.data.Entry
import io.github.itsayyy.eventlottery.data.EntryStatus
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.profile.Account
import io.github.itsayyy.eventlottery.theme.EventLotteryTheme
import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w412dp-h915dp-mdpi")
class EventPageTest {
    @get:Rule
    val compose = createComposeRule()

    private val swim = openEvent()
    private val closed = swim.copy(registrationClosesAt = noon.saved())
    private val drawn = closed.copy(drawnAt = noon.saved())
    private val waiting = Entry("ana", "swim")
    private val picked = waiting.copy(status = EntryStatus.SELECTED, selectedAt = noon.saved())

    private var state by mutableStateOf(EventPageState())
    private val tapped = mutableListOf<PageTap>()
    private var edits = 0

    private fun stateOf(event: Event, entry: Entry?) = EventPageState(Live.Here(EventDetails(event, event.standingOf("ana", entry, noon))))

    private fun show(event: Event, entry: Entry? = null) = show(stateOf(event, entry))

    private fun show(first: EventPageState) {
        state = first
        compose.setContent { EventLotteryTheme { EventPage(state, noon, EventPageTaps({}, { edits++ }, {}, {}, tapped::add)) } }
    }

    private fun tap(text: String) = compose.onNodeWithText(text).performClick()

    @Test
    fun joiningTurnsTheCardIntoFoil() {
        show(swim)
        tap("Join the draw")
        assertEquals(listOf(PageTap.Join), tapped)
        state = stateOf(swim, waiting)
        compose.onNodeWithContentDescription("Learn to swim, you're in the draw").assertIsDisplayed()
        compose.onNodeWithText("In the draw").assertIsDisplayed()
    }

    @Test
    fun leavingWhileItIsOpenCanBeUndone() {
        show(swim, waiting)
        tap("Leave the draw")
        state = stateOf(swim, null)
        compose.onNodeWithText("You left the draw").assertIsDisplayed()
        tap("Undo")
        assertEquals(listOf(PageTap.Leave, PageTap.Join), tapped)
    }

    @Test
    fun leavingForGoodAsksFirst() {
        show(closed, waiting)
        tap("Leave the draw")
        assertEquals(emptyList<PageTap>(), tapped)
        tap("Stay in the draw")
        compose.onNodeWithText("In the draw").assertIsDisplayed()
        tap("Leave the draw")
        tap("Leave the draw")
        assertEquals(listOf(PageTap.Leave), tapped)
    }

    @Test
    fun decliningAsksFirst() {
        show(drawn, picked)
        tap("Decline")
        assertEquals(emptyList<PageTap>(), tapped)
        tap("Give it up")
        assertEquals(listOf(PageTap.Decline), tapped)
    }

    @Test
    fun aFailedJoinSaysSoAndCanBeTriedAgain() {
        show(swim)
        state = state.copy(action = Action.CouldNotJoin(JoinResult.NoConnection))
        compose.onNodeWithText("That didn't work. Check your connection and try again.").assertIsDisplayed()
        tap("Join the draw")
        assertEquals(listOf(PageTap.Join), tapped)
    }

    @Test
    fun someoneWithoutAnInviteHearsHowToGetOne() {
        show(stateOf(swim.copy(inviteOnly = true), null).copy(action = Action.CouldNotJoin(JoinResult.NeedsInvite)))
        compose.onNodeWithText("You need an invite to join. Ask the organizer for one.").assertIsDisplayed()
    }

    private fun placeOf(button: String) = compose.onNodeWithText(button).getUnclippedBoundsInRoot()

    @Test
    fun wordsAndTheirButtonShareALineWhenTheyFit() {
        show(swim)
        assertTrue(placeOf("1 day left").right < placeOf("Join the draw").left)
    }

    @Test
    @Config(qualifiers = "w320dp-h568dp-mdpi")
    fun onASmallPhoneTheButtonGoesUnderTheWords() {
        show(swim.copy(registrationClosesAt = (noon + Duration.ofDays(12)).saved()))
        val words = placeOf("12 days left")
        val button = placeOf("Join the draw")
        assertTrue(words.bottom < button.top)
        assertEquals(280.dp, button.width)
    }

    @Test
    @Config(qualifiers = "w320dp-h568dp-mdpi")
    fun onASmallPhoneTheLongerButtonGetsMoreRoom() {
        show(drawn, picked)
        val decline = placeOf("Decline")
        val accept = placeOf("Accept my spot")
        assertEquals(decline.top, accept.top)
        assertEquals(decline.height, accept.height)
        assertTrue(accept.width > decline.width)
    }

    @Test
    @Config(qualifiers = "w360dp-h740dp-mdpi", fontScale = 2f)
    fun withLargeTextTheMainButtonGoesOnTop() {
        show(drawn, picked)
        val decline = placeOf("Decline")
        val accept = placeOf("Accept my spot")
        assertTrue(accept.bottom < decline.top)
        assertEquals(accept.width, decline.width)
    }

    @Test
    fun theButtonSaysItIsBusyAndCannotBeTappedAgain() {
        show(swim)
        tap("Join the draw")
        state = state.copy(action = Action.Working)
        compose.onNodeWithText("One moment…").assertIsNotEnabled()
    }

    @Test
    fun theCardSaysPickedAndThenGoing() {
        show(drawn, picked)
        compose.onNodeWithContentDescription("Learn to swim, you got a spot").assertIsDisplayed()
        state = stateOf(drawn, picked.copy(status = EntryStatus.ENROLLED))
        compose.onNodeWithContentDescription("Learn to swim, you're going").assertIsDisplayed()
    }

    @Test
    fun aSpotThatSomeoneElseTookCannotBeTakenBack() {
        val gaveUp = picked.copy(status = EntryStatus.CANCELLED, cancelledBy = CancelledBy.ENTRANT)
        show(drawn.copy(takenSpots = drawn.spots), gaveUp)
        compose.onNodeWithText("Your spot is gone").assertIsDisplayed()
        compose.onNodeWithText("Undo").assertDoesNotExist()
    }

    @Test
    fun nothingCanBeTappedWithoutAConnection() {
        show(EventPageState(Live.Here(EventDetails(swim, swim.standingOf("ana", null, noon)), isOld = true)))
        compose.onNodeWithText("You're offline. You can join once you're connected.").assertIsDisplayed()
        compose.onNodeWithText("Join the draw").assertDoesNotExist()
    }

    @Test
    fun organizersCanEditTheirEvent() {
        show(EventPageState(Live.Here(EventDetails(swim, Standing.Organizer))))
        tap("Edit")
        assertEquals(1, edits)
    }

    @Test
    fun aVerifiedOnlyEventSaysSoBeforeAnyoneTapsJoin() {
        show(swim.copy(verifiedOnly = true))
        compose.onNodeWithText("Joining closes in 1 day. Only people with a verified account can join.").assertIsDisplayed()
    }

    @Test
    fun commentsReadLikeAConversationAndSayHowManyThereAre() {
        fun comment(text: String) = Comment(text, "ravi", "Ravi", text, createdAt = noon.saved())
        val newestFirst = listOf(comment("They do."), comment("Do beginners get a lane?"), comment("Where do we park?"))
        show(stateOf(swim, null).copy(comments = Live.Here(newestFirst)))
        val question = compose.onNodeWithText("Do beginners get a lane?").performScrollTo().fetchSemanticsNode().positionInRoot.y
        val answer = compose.onNodeWithText("They do.").fetchSemanticsNode().positionInRoot.y
        assertTrue(question < answer)
        compose.onNodeWithText("Where do we park?").assertDoesNotExist()
        compose.onNodeWithText("All 3 comments").assertExists()
    }

    @Test
    fun theEventShowsUpOnceItHasLoaded() {
        compose.setContent { EventLotteryTheme { EventPage(state, noon, EventPageTaps({}, {}, {}, {}, {})) } }
        compose.onNodeWithText("Getting the event").assertIsDisplayed()
        compose.mainClock.advanceTimeBy(500)
        state = stateOf(swim, null)
        compose.onNodeWithText("Join the draw").assertIsDisplayed()
    }

    @Test
    fun nothingIsAskedWhenNothingIsInTheWay() = assertNull(stateOf(swim, null).firstQuestion())

    @Test
    fun aVerifiedAccountIsAskedForBeforeALocation() {
        val strict = stateOf(swim.copy(verifiedOnly = true, needsLocation = true), null)
        assertEquals(Question.NeedsAccount, strict.firstQuestion())
        val unconfirmed = Account("ana@example.com", isConfirmed = false)
        assertEquals(Question.ConfirmEmail, strict.copy(account = unconfirmed).firstQuestion())
        assertEquals(Question.ShareLocation, strict.copy(account = unconfirmed.copy(isConfirmed = true)).firstQuestion())
    }

    @Test
    fun joiningSaysWhatIsStillMissing() {
        fun missingAfter(why: JoinResult) = stateOf(swim, null).copy(action = Action.CouldNotJoin(why)).missing()
        assertEquals(Question.NeedsProfile, missingAfter(JoinResult.NeedsProfile))
        assertEquals(Question.ShareLocation, missingAfter(JoinResult.NeedsLocation))
        assertEquals(Question.NeedsAccount, missingAfter(JoinResult.NeedsVerifiedAccount))
        assertNull(missingAfter(JoinResult.Full))
    }
}
