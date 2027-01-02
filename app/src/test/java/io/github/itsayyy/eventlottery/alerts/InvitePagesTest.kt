package io.github.itsayyy.eventlottery.alerts

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.data.Invite
import io.github.itsayyy.eventlottery.data.InviteKind
import io.github.itsayyy.eventlottery.data.InviteStatus
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.noon
import io.github.itsayyy.eventlottery.finding.openEvent
import io.github.itsayyy.eventlottery.theme.EventLotteryTheme
import java.time.Duration
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** What can be tapped while inviting people and co-organizers. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w412dp-h1200dp-mdpi")
class InvitePagesTest {
    @get:Rule
    val compose = createComposeRule()

    private val club = openEvent("club").copy(name = "Chess club", inviteOnly = true)
    private val hana = Person("hana", "Hana Jovic")
    private val happened = mutableListOf<String>()
    private var typed by mutableStateOf("")

    private fun invite(name: String, status: InviteStatus, kind: InviteKind = InviteKind.WAITING_LIST) =
        Invite(userId = name.ifEmpty { "scanned" }, eventId = "club", name = name, kind = kind, status = status)

    private fun showInvites(
        vararg invites: Invite,
        event: Event = club,
        search: SearchOutcome? = null,
        busyWith: String? = null,
        now: Instant = noon,
    ) = compose.setContent {
        val taps = InviteTaps(
            onBack = { happened += "back" },
            onType = {
                typed = it
                happened += "typed $it"
            },
            onFind = { happened += "find" },
            onInvite = { happened += "invite ${it.name}" },
            onShowCode = { happened += "code" },
            onTryAgain = { happened += "retry" },
        )
        val state = InviteState(Live.Here(EventInvites(event, invites.toList(), "olga")), search = search, busyWith = busyWith)
        EventLotteryTheme { InvitePeoplePage(state, typed, now, taps) }
    }

    @Test
    fun theKeyboardCanStartLookingToo() {
        showInvites()
        compose.onNode(hasSetTextAction()).performTextInput("Hana")
        compose.onNode(hasSetTextAction()).performImeAction()
        compose.onNodeWithText("Find them").performClick()
        assertEquals(listOf("typed Hana", "find", "find"), happened)
    }

    @Test
    fun someoneWhoIsFoundCanBeInvited() {
        showInvites(search = SearchOutcome.OnePerson(hana))
        compose.onNodeWithText("Invite").performClick()
        assertEquals(listOf("invite Hana Jovic"), happened)
    }

    @Test
    fun someoneInTheDrawHasNoButton() {
        showInvites(search = SearchOutcome.OnePerson(hana, InviteResult.AlreadyInDraw))
        compose.onNodeWithText("They're in the draw already.").assertExists()
        compose.onNodeWithText("Invite").assertDoesNotExist()
    }

    @Test
    fun afterLosingTheConnectionItCanBeTriedAgain() {
        showInvites(search = SearchOutcome.OnePerson(hana, InviteResult.NoConnection))
        compose.onNodeWithText("Invite").performClick()
        assertEquals(listOf("invite Hana Jovic"), happened)
    }

    @Test
    fun onlySomeoneWhoSaidNoCanBeAskedAgain() {
        showInvites(invite("Dev Farooq", InviteStatus.ACCEPTED), invite("Lena Olsen", InviteStatus.PENDING), invite("Marcus Pike", InviteStatus.DECLINED))
        // There's one of these, so a second one would fail here.
        compose.onNodeWithText("Ask again").performClick()
        assertEquals(listOf("invite Marcus Pike"), happened)
    }

    @Test
    fun someoneWithoutANameCannotBeAskedAgain() {
        showInvites(invite("", InviteStatus.DECLINED))
        compose.onNodeWithText("Scanned the code").assertExists()
        compose.onNodeWithText("Ask again").assertDoesNotExist()
    }

    @Test
    fun onePersonAtATime() {
        showInvites(invite("Marcus Pike", InviteStatus.DECLINED), busyWith = "someone else")
        compose.onNodeWithText("Ask again").assertIsNotEnabled()
    }

    @Test
    fun someoneAskedToHelpIsNotInThisList() {
        showInvites(invite("Priya Raman", InviteStatus.PENDING, InviteKind.CO_ORGANIZER))
        compose.onNodeWithText("Priya Raman").assertDoesNotExist()
    }

    @Test
    fun onceJoiningHasClosedNobodyCanBeInvited() {
        showInvites(invite("Marcus Pike", InviteStatus.DECLINED), now = noon + Duration.ofDays(3))
        compose.onNodeWithText("Joining has closed, so nobody can use an invite any more.").assertExists()
        compose.onNodeWithText("Find them").assertDoesNotExist()
        compose.onNodeWithText("Ask again").assertDoesNotExist()
    }

    private fun showCoOrganizers(vararg invites: Invite, organizers: List<String> = listOf("olga"), me: String = "olga") = compose.setContent {
        val taps = CoOrganizerTaps(
            onBack = { happened += "back" },
            onType = { happened += "typed $it" },
            onFind = { happened += "find" },
            onAsk = { happened += "ask ${it.name}" },
            onTakeOff = { happened += if (it.wasAsked) "take back ${it.person.name}" else "remove ${it.person.name}" },
            onTryAgain = { happened += "retry" },
        )
        val state = InviteState(Live.Here(EventInvites(club.copy(organizerIds = organizers), invites.toList(), me)))
        EventLotteryTheme { CoOrganizersPage(state, typed = "", taps) }
    }

    @Test
    fun whatCanBeDoneDependsOnWhatTheySaid() {
        showCoOrganizers(
            invite("Priya Raman", InviteStatus.ACCEPTED, InviteKind.CO_ORGANIZER),
            invite("Tomas Herrera", InviteStatus.PENDING, InviteKind.CO_ORGANIZER),
            invite("Grace Hollis", InviteStatus.DECLINED, InviteKind.CO_ORGANIZER),
            organizers = listOf("olga", "Priya Raman"),
        )
        compose.onNodeWithText("Remove").performClick()
        compose.onNodeWithText("Take back").performClick()
        compose.onNodeWithText("Ask again").performClick()
        assertEquals(listOf("remove Priya Raman", "take back Tomas Herrera", "ask Grace Hollis"), happened)
    }

    @Test
    fun theOwnerCannotRemoveThemselves() {
        showCoOrganizers()
        compose.onNodeWithText("You, the owner").assertExists()
        compose.onNodeWithText("Remove").assertDoesNotExist()
    }

    @Test
    fun someoneWhoStoppedHelpingIsNotInTheList() {
        showCoOrganizers(invite("Priya Raman", InviteStatus.ACCEPTED, InviteKind.CO_ORGANIZER))
        compose.onNodeWithText("Priya Raman").assertDoesNotExist()
    }

    @Test
    fun withTenOrganizersNobodyElseCanBeAsked() {
        showCoOrganizers(organizers = listOf("olga") + List(9) { "helper$it" })
        compose.onNodeWithText("An event can have ten organizers, and this one has ten.").assertExists()
        compose.onNodeWithText("Find them").assertDoesNotExist()
    }

    @Test
    fun aCoOrganizerCannotChangeWhoHelps() {
        showCoOrganizers(organizers = listOf("olga", "omar"), me = "omar")
        compose.onNodeWithText("Only the owner can change this").assertExists()
        compose.onNodeWithText("Find them").assertDoesNotExist()
    }

    @Test
    fun aPublicEventShowsItsCodeInstead() {
        showInvites(event = club.copy(inviteOnly = false))
        compose.onNodeWithText("Show the QR code").performClick()
        assertEquals(listOf("code"), happened)
    }
}
