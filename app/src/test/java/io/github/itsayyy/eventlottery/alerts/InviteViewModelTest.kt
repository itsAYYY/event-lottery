package io.github.itsayyy.eventlottery.alerts

import androidx.lifecycle.SavedStateHandle
import io.github.itsayyy.eventlottery.PretendFirebase
import io.github.itsayyy.eventlottery.data.Invite
import io.github.itsayyy.eventlottery.data.InviteKind
import io.github.itsayyy.eventlottery.data.InviteStatus
import io.github.itsayyy.eventlottery.finding.EventRepository
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.Problem
import io.github.itsayyy.eventlottery.finding.saved
import io.github.itsayyy.eventlottery.organizing.Saving
import io.github.itsayyy.eventlottery.runForReal
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.tasks.await
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Looking for someone, inviting them, and following what they say. */
@RunWith(RobolectricTestRunner::class)
class InviteViewModelTest {
    @get:Rule
    val firebase = PretendFirebase()

    private val ana = Person("ana", "Ana Osei")

    private fun givenAna() {
        firebase.given("contacts/name:ana osei/people/ana", mapOf("name" to "Ana Osei"))
        firebase.given("contacts/email:ana@example.com/people/ana", mapOf("name" to "Ana Osei"))
    }

    private suspend fun olgasModel(kind: InviteKind = InviteKind.WAITING_LIST): InviteViewModel {
        firebase.given("events/swim", swim.copy(inviteOnly = true))
        return firebase.personCalled("Olga").model(kind)
    }

    private fun PretendFirebase.Phone.model(kind: InviteKind = InviteKind.WAITING_LIST) = InviteViewModel(
        eventId = "swim",
        kind = kind,
        event = EventRepository(database).event("swim"),
        signIn = account.state,
        invites = InviteRepository(database, account),
        saved = SavedStateHandle(),
        signInAgain = {},
    )

    private suspend fun InviteViewModel.find(text: String): SearchOutcome? {
        type(text)
        // What was found before has to be gone, or this could be about that.
        state.first { it.search == null }
        find()
        return state.first { it.search != null }.search
    }

    private suspend fun InviteViewModel.invited(whenThey: (List<Invite>) -> Boolean) =
        state.first { now -> (now.everything as? Live.Here)?.value?.invites?.let(whenThey) == true }

    @Test
    fun someoneWhoIsFoundCanBeInvitedAndShowsUpInTheList() = runForReal {
        givenAna()
        val model = olgasModel()
        assertEquals(SearchOutcome.OnePerson(ana), model.find("ana osei"))

        model.invite(ana, "You can join the draw for Learn to swim.")

        val after = model.invited { it.isNotEmpty() }
        assertEquals("ana", (after.everything as Live.Here).value!!.invites.single().userId)
        assertEquals(InviteNote.Asked(ana, InviteResult.Invited), model.state.first { it.note != null }.note)
        // Ready for the next person.
        assertEquals("", model.typed.value)
        assertNull(model.state.value.search)
        assertEquals("You can join the draw for Learn to swim.", firebase.phoneOf("ana").myAlerts().single().text)
    }

    @Test
    fun anInviteThatDoesNotGoThroughSaysWhyUnderTheName() = runForReal {
        givenAna()
        firebase.givenEntry("Ana")
        val model = olgasModel()
        model.find("ana osei")
        model.invite(ana, "Hi")
        val after = model.state.first { (it.search as? SearchOutcome.OnePerson)?.whyNot != null }
        assertEquals(SearchOutcome.OnePerson(ana, InviteResult.AlreadyInDraw), after.search)
        assertEquals("ana osei", model.typed.value)
    }

    @Test
    fun twoPeopleWithOneNameCannotBeToldApart() = runForReal {
        givenAna()
        firebase.given("contacts/name:ana osei/people/ana2", mapOf("name" to "Ana Osei"))
        assertEquals(SearchOutcome.SeveralPeople(TypedContact.Name), olgasModel().find("Ana Osei"))
    }

    @Test
    fun someoneElseWithTheSameEmailAsksForSomethingOtherThanTheEmail() = runForReal {
        givenAna()
        firebase.given("contacts/email:ana@example.com/people/ben", mapOf("name" to "Ben"))
        assertEquals(SearchOutcome.SeveralPeople(TypedContact.Email), olgasModel().find("ana@example.com"))
    }

    @Test
    fun nobodyAndNothingTypedAreDifferent() = runForReal {
        val model = olgasModel()
        assertEquals(SearchOutcome.NothingTyped, model.find("  "))
        assertEquals(SearchOutcome.Nobody, model.find("Ana"))
    }

    @Test
    fun typingTakesAwayWhatWasFoundBefore() = runForReal {
        val model = olgasModel()
        model.find("Ana")
        model.type("An")
        assertNull(model.state.first { it.search == null }.search)
    }

    @Test
    fun withoutAConnectionNobodyIsFoundAndItSaysSo() = runForReal {
        firebase.given("events/swim", swim.copy(inviteOnly = true))
        val olga = firebase.personCalled("Olga")
        olga.database.firestore.disableNetwork().await()
        assertEquals(SearchOutcome.Failed(Problem.NoConnection), olga.model().find("Ana"))
    }

    @Test
    fun someoneWhoSaidNoCanBeAskedAgain() = runForReal {
        val no = Invite("ana", "swim", "Learn to swim", "Ana Osei", status = InviteStatus.DECLINED, invitedBy = "olga", invitedAt = now.saved(), answeredAt = now.saved())
        firebase.given("events/swim/invites/ana", no)
        val model = olgasModel()
        model.invited { it.single().status == InviteStatus.DECLINED }
        model.invite(ana, "Hi")
        model.invited { it.single().status == InviteStatus.PENDING }
        assertEquals(InviteNote.Asked(ana, InviteResult.Invited), model.state.first { it.note != null }.note)
    }

    @Test
    fun takingSomeoneOffAsksFirst() = runForReal {
        val yes = Invite("ana", "swim", "Learn to swim", "Ana Osei", InviteKind.CO_ORGANIZER, InviteStatus.ACCEPTED, "olga", now.saved(), now.saved())
        firebase.given("events/swim/invites/ana", yes)
        firebase.given("events/swim", swim.copy(organizerIds = listOf("olga", "ana")))
        val model = firebase.personCalled("Olga").model(InviteKind.CO_ORGANIZER)
        val question = TakingOff(ana, wasAsked = false)

        model.askToTakeOff(question)
        val before = model.state.first { it.question != null && it.everything is Live.Here }
        assertEquals(question, before.question)
        assertEquals(listOf("olga", "ana"), (before.everything as Live.Here).value!!.event.organizerIds)

        model.takeOff("You're not a co-organizer any more.")
        val after = model.state.first { it.note != null }
        assertEquals(InviteNote.TakenOff(ana, wasAsked = false, Saving.Done), after.note)
        assertNull(after.question)
        model.state.first { (it.everything as? Live.Here)?.value?.event?.organizerIds == listOf("olga") }
    }

    @Test
    fun someoneWhoDoesNotRunTheEventSeesNothing() = runForReal {
        firebase.given("events/swim", swim)
        val state = firebase.personCalled("Ben").model().state.first { it.everything is Live.Here }
        assertNull((state.everything as Live.Here).value)
    }
}
