package io.github.itsayyy.eventlottery.finding

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import io.github.itsayyy.eventlottery.data.CancelledBy
import io.github.itsayyy.eventlottery.data.Comment
import io.github.itsayyy.eventlottery.data.Entry
import io.github.itsayyy.eventlottery.data.EntryStatus
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.data.inviteLink
import io.github.itsayyy.eventlottery.organizing.Saving
import io.github.itsayyy.eventlottery.organizing.ShownCode
import io.github.itsayyy.eventlottery.theme.EventLotteryTheme
import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
    private val picked = waiting.copy(status = EntryStatus.SELECTED, selectedAt = noon.saved(), seenDrawAt = noon.saved())

    private var state by mutableStateOf(EventPageState())
    private val tapped = mutableListOf<PageTap>()
    private val runs = mutableListOf<RunTap>()
    private var edits = 0
    private var inviteCode by mutableStateOf<ShownCode>(ShownCode.Making)
    private var wasAskedForACode = false

    private fun stateOf(event: Event, entry: Entry?) = EventPageState(Live.Here(EventDetails(event, event.standingOf("ana", entry, noon))))

    private fun show(event: Event, entry: Entry? = null) = show(stateOf(event, entry))

    private fun show(first: EventPageState) {
        state = first
        val taps = EventPageTaps({}, { edits++ }, {}, {}, runs::add, tapped::add)
        val makeCode = @Composable {
            wasAskedForACode = true
            inviteCode
        }
        compose.setContent { EventLotteryTheme { EventPage(state, noon, taps, inviteCode = makeCode) } }
    }

    private fun showToOrganizer(event: Event, me: String = "olga", isOld: Boolean = false) =
        show(EventPageState(Live.Here(EventDetails(event, event.standingOf(me, null, noon)), isOld)))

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
    fun aWaitingResultGivesNothingAway() {
        val event = drawn.copy(drawnFrom = 52, drawnNames = 14)
        show(event, picked.copy(seenDrawAt = null))
        compose.onNodeWithText("Your result is ready").assertIsDisplayed()
        compose.onNodeWithText("52 names, 14 spots. Your card is waiting for you.").assertExists()
        compose.onNodeWithContentDescription("Learn to swim, you're in the draw").assertIsDisplayed()
        compose.onNodeWithText("Accept my spot").assertDoesNotExist()
        tap("Turn your card")
        assertEquals(listOf(PageTap.TurnCard), tapped)
    }

    @Test
    fun aSpotForEveryoneIsStillASecret() {
        show(drawn.copy(drawnFrom = 12, drawnNames = 12), picked.copy(seenDrawAt = null))
        compose.onNodeWithText("12 names. Your card is waiting for you.").assertExists()
    }

    @Test
    fun aResultCanBeTurnedOverWithoutAConnection() {
        val details = EventDetails(drawn, Standing.ResultReady)
        show(EventPageState(Live.Here(details, isOld = true)))
        tap("Turn your card")
        assertEquals(listOf(PageTap.TurnCard), tapped)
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
        show(EventPageState(Live.Here(EventDetails(swim, Standing.Organizer(OrganizerRole.Owner, canTakeDown = true)))))
        tap("Edit")
        assertEquals(1, edits)
    }

    private fun card() = compose.onNodeWithContentDescription("Learn to swim")

    private fun codeOnTheCard() = compose.onNodeWithContentDescription("QR code for Learn to swim")

    private fun row(name: String) = compose.onNodeWithText(name)

    @Test
    fun anOrganizersCardTurnsOverToItsCodeAndBack() {
        showToOrganizer(swim)
        codeOnTheCard().assertDoesNotExist()
        card().performClick()
        codeOnTheCard().assertIsDisplayed()
        tap("Share the code")
        assertEquals(listOf(RunTap.ShareCode), runs)
        codeOnTheCard().performClick()
        card().assertIsDisplayed()
        compose.onNodeWithText("Share the code").assertDoesNotExist()
    }

    @Test
    fun aPublicCodeWorksWithoutAConnection() {
        showToOrganizer(swim, isOld = true)
        card().performClick()
        codeOnTheCard().assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w320dp-h568dp-mdpi")
    fun showingTheCodeFromFurtherDownBringsTheCardIntoView() {
        showToOrganizer(swim)
        compose.onNodeWithText("Add a comment").performScrollTo()
        card().assertIsNotDisplayed()
        row("Show the QR code").performSemanticsAction(SemanticsActions.OnClick)
        codeOnTheCard().assertIsDisplayed()
    }

    @Test
    fun comingFromInvitingPeopleTheCardTurnsOverByItself() {
        val mine = EventPageState(Live.Here(EventDetails(swim, swim.standingOf("olga", null, noon))))
        var timesShown = 0
        compose.setContent {
            EventLotteryTheme { EventPage(mine, noon, EventPageTaps({}, {}, {}, {}, {}, {}), asksForCode = true, onCodeShown = { timesShown++ }) }
        }
        codeOnTheCard().assertIsDisplayed()
        assertEquals(1, timesShown)
    }

    @Test
    fun aPrivateCodeIsOnlyMadeWhenSomeoneWantsToSeeIt() {
        showToOrganizer(swim.copy(inviteOnly = true))
        assertFalse(wasAskedForACode)
        card().performClick()
        codeOnTheCard().assertDoesNotExist()
        assertTrue(wasAskedForACode)
        inviteCode = ShownCode.Works(inviteLink("swim", "abc"))
        codeOnTheCard().assertIsDisplayed()
        compose.onNodeWithText("This code invites whoever scans it. It changes every 10 minutes.").assertExists()
        compose.onNodeWithText("Share the code").assertDoesNotExist()
    }

    @Test
    fun aPrivateCardStaysFaceUpWithoutACodeAndSaysWhy() {
        inviteCode = ShownCode.Missing(Saving.Reason.NoConnection)
        showToOrganizer(swim.copy(inviteOnly = true))
        card().performClick()
        card().assertIsDisplayed()
        compose.onNodeWithText("You're offline, so there's no code to show. The card turns over once you're connected.").assertExists()
        inviteCode = ShownCode.Works(inviteLink("swim", "abc"))
        codeOnTheCard().assertIsDisplayed()
        inviteCode = ShownCode.Missing(Saving.Reason.NoConnection)
        card().assertIsDisplayed()
    }

    @Test
    fun theOwnerCanDoEverything() {
        showToOrganizer(swim.copy(organizerIds = listOf("olga", "carl"), needsLocation = true, inviteOnly = true))
        for ((name, tap) in listOf(
            "People" to RunTap.SeePeople,
            "Send a message" to RunTap.SendMessage,
            "Where people joined" to RunTap.SeeMap,
            "Co-organizers" to RunTap.CoOrganizers,
            "Hand it over" to RunTap.HandOver,
            "Take it down" to RunTap.TakeDown,
        )) {
            runs.clear()
            row(name).performScrollTo().performClick()
            assertEquals(listOf(tap), runs)
        }
        row("Stop co-organizing").assertDoesNotExist()
    }

    @Test
    fun aPublicEventWithoutLocationsHasAShorterList() {
        showToOrganizer(swim)
        row("Invite people").assertDoesNotExist()
        row("Where people joined").assertDoesNotExist()
    }

    @Test
    fun aCoOrganizerCanStopButNotGiveTheEventAway() {
        showToOrganizer(swim.copy(organizerIds = listOf("olga", "carl")), me = "carl")
        compose.onNodeWithText("Co-organizer").assertIsDisplayed()
        compose.onNodeWithText("Joining closes in 1 day. After that, any organizer can draw the names.").assertExists()
        listOf("Co-organizers", "Hand it over", "Take it down").forEach { row(it).assertDoesNotExist() }
        row("Stop co-organizing").performScrollTo().performClick()
        assertEquals(listOf(RunTap.StopHelping), runs)
        compose.onNodeWithText("Run by Olga. You're a co-organizer.").assertExists()
    }

    @Test
    fun theLastOrganizerOfAnEventWithoutAnOwnerCanOnlyTakeItDown() {
        showToOrganizer(swim.copy(organizerIds = listOf("carl")), me = "carl")
        row("Stop co-organizing").assertDoesNotExist()
        row("Take it down").performScrollTo().performClick()
        assertEquals(listOf(RunTap.TakeDown), runs)
    }

    @Test
    fun onceJoiningHasClosedTheButtonDrawsTheNames() {
        showToOrganizer(closed)
        tap("Draw the names")
        val full = drawn.copy(takenSpots = 18)
        state = EventPageState(Live.Here(EventDetails(full, full.standingOf("olga", null, noon))))
        compose.onNodeWithText("18 of 20 spots taken").assertExists()
        tap("See the people")
        assertEquals(listOf(PageTap.DrawNames, PageTap.SeePeople), tapped)
    }

    @Test
    fun aPrivateEventInvitesPeopleWhileJoiningIsOpen() {
        showToOrganizer(swim.copy(inviteOnly = true))
        compose.onNodeWithText("Your private event").assertIsDisplayed()
        compose.onAllNodesWithText("Invite people").onLast().performClick()
        assertEquals(listOf(PageTap.InvitePeople), tapped)
    }

    @Test
    fun peopleWhoOnlyLookDoNotGetTheList() {
        show(swim)
        compose.onNodeWithText("Run this event").assertDoesNotExist()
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
        compose.setContent { EventLotteryTheme { EventPage(state, noon, EventPageTaps({}, {}, {}, {}, {}, {})) } }
        compose.onNodeWithText("Getting the event").assertIsDisplayed()
        compose.mainClock.advanceTimeBy(500)
        state = stateOf(swim, null)
        compose.onNodeWithText("Join the draw").assertIsDisplayed()
    }
}
