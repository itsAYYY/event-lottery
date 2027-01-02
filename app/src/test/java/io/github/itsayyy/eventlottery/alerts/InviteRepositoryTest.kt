package io.github.itsayyy.eventlottery.alerts

import com.google.firebase.firestore.Source
import com.google.firebase.firestore.toObject
import io.github.itsayyy.eventlottery.PretendFirebase
import io.github.itsayyy.eventlottery.data.Alert
import io.github.itsayyy.eventlottery.data.AlertKind
import io.github.itsayyy.eventlottery.data.AlertLogLine
import io.github.itsayyy.eventlottery.data.Audience
import io.github.itsayyy.eventlottery.data.EntryStatus
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.data.Invite
import io.github.itsayyy.eventlottery.data.InviteKind
import io.github.itsayyy.eventlottery.data.InviteStatus
import io.github.itsayyy.eventlottery.finding.Problem
import io.github.itsayyy.eventlottery.finding.saved
import io.github.itsayyy.eventlottery.organizing.Saving
import io.github.itsayyy.eventlottery.runForReal
import java.time.Duration
import kotlinx.coroutines.tasks.await
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Finding and inviting people with the real database code and the real rules. */
@RunWith(RobolectricTestRunner::class)
class InviteRepositoryTest {
    @get:Rule
    val firebase = PretendFirebase()

    private val ana = Person("ana", "Ana")
    private val privateSwim = swim.copy(inviteOnly = true)

    private fun given(event: Event) = firebase.given("events/swim", event)

    private val PretendFirebase.Phone.invites get() = InviteRepository(database, account)

    private suspend fun PretendFirebase.Phone.inviteAna() = invites.inviteToWaitingList("swim", ana, "Come swim with us.")

    private suspend fun PretendFirebase.Phone.savedInvite() =
        database.invite("swim", "ana").get(Source.SERVER).await().toObject<Invite>()

    @Test
    fun peopleAreFoundByNameEmailOrPhone() = runForReal {
        firebase.given("contacts/name:ana osei/people/ana", mapOf("name" to "Ana Osei"))
        firebase.given("contacts/email:ana@example.com/people/ana", mapOf("name" to "Ana Osei"))
        firebase.given("contacts/phone:+17805550100/people/ana", mapOf("name" to "Ana Osei"))
        val olga = firebase.personCalled("Olga").invites
        val found = PeopleSearch.Found(listOf(Person("ana", "Ana Osei")))
        assertEquals(found, olga.findPeople("Ana Osei"))
        assertEquals(found, olga.findPeople("Ana@example.com"))
        assertEquals(found, olga.findPeople("780 555 0100"))
    }

    @Test
    fun everyoneWithTheSameNameIsFound() = runForReal {
        firebase.given("contacts/name:ana/people/ana", mapOf("name" to "Ana"))
        firebase.given("contacts/name:ana/people/ana2", mapOf("name" to "Ana"))
        val found = firebase.personCalled("Olga").invites.findPeople("ana") as PeopleSearch.Found
        assertEquals(setOf("ana", "ana2"), found.people.map(Person::userId).toSet())
    }

    @Test
    fun someoneFoundInTwoWaysIsListedOnce() = runForReal {
        firebase.given("contacts/name:ana@example.com/people/ana", mapOf("name" to "ana@example.com"))
        firebase.given("contacts/email:ana@example.com/people/ana", mapOf("name" to "ana@example.com"))
        val found = firebase.personCalled("Olga").invites.findPeople("ana@example.com")
        assertEquals(PeopleSearch.Found(listOf(Person("ana", "ana@example.com"))), found)
    }

    @Test
    fun findingNobodyIsNotTheSameAsHavingNoConnection() = runForReal {
        val olga = firebase.personCalled("Olga")
        assertEquals(PeopleSearch.Found(emptyList()), olga.invites.findPeople("Nobody"))
        olga.database.firestore.disableNetwork().await()
        assertEquals(PeopleSearch.Failed(Problem.NoConnection), olga.invites.findPeople("Nobody"))
    }

    @Test
    fun anInviteIsSavedForThePerson() = runForReal {
        given(privateSwim)
        val olga = firebase.personCalled("Olga")
        assertEquals(InviteResult.Invited, olga.inviteAna())
        val saved = olga.savedInvite()!!
        val expected = Invite("ana", "swim", "Learn to swim", "Ana", InviteKind.WAITING_LIST, invitedBy = "olga", invitedAt = saved.invitedAt)
        assertEquals(expected, saved)
    }

    @Test
    fun theInvitedPersonIsToldAndItIsLogged() = runForReal {
        given(privateSwim)
        val olga = firebase.personCalled("Olga")
        olga.inviteAna()
        val alert = firebase.phoneOf("ana").myAlerts().single()
        assertEquals(AlertKind.WAITING_LIST_INVITE, alert.kind)
        assertEquals("Come swim with us.", alert.text)
        val line = olga.myLogLines().single()
        assertEquals(Audience.INVITED, line.audience)
        assertEquals(alert.logId, line.id)
    }

    @Test
    fun anInviteThatDoesNotGoThroughTellsNobody() = runForReal {
        given(swim)
        val olga = firebase.personCalled("Olga")
        olga.inviteAna()
        assertEquals(emptyList<AlertLogLine>(), olga.myLogLines())
        assertEquals(emptyList<Alert>(), firebase.phoneOf("ana").myAlerts())
    }

    @Test
    fun someoneWhoHasNotAnsweredIsNotInvitedTwice() = runForReal {
        given(privateSwim)
        val olga = firebase.personCalled("Olga")
        olga.inviteAna()
        assertEquals(InviteResult.AlreadyInvited, olga.inviteAna())
    }

    @Test
    fun someoneWhoSaidNoCanBeInvitedAgain() = runForReal {
        given(privateSwim)
        val declined = Invite("ana", "swim", "Learn to swim", "Ana", status = InviteStatus.DECLINED, invitedBy = "olga", invitedAt = now.saved(), answeredAt = now.saved())
        firebase.given("events/swim/invites/ana", declined)
        val olga = firebase.personCalled("Olga")
        assertEquals(InviteResult.Invited, olga.inviteAna())
        assertEquals(InviteStatus.PENDING, olga.savedInvite()?.status)
    }

    @Test
    fun someoneInTheDrawIsNotInvited() = runForReal {
        given(privateSwim.copy(waitingCount = 1))
        firebase.givenEntry("Ana", EntryStatus.WAITING)
        assertEquals(InviteResult.AlreadyInDraw, firebase.personCalled("Olga").inviteAna())
    }

    @Test
    fun anOrganizerIsNotInvitedToTheirOwnDraw() = runForReal {
        given(privateSwim.copy(organizerIds = listOf("olga", "ana")))
        assertEquals(InviteResult.AlreadyOrganizer, firebase.personCalled("Olga").inviteAna())
    }

    @Test
    fun invitesStopWhenJoiningCloses() = runForReal {
        given(privateSwim.copy(registrationClosesAt = (now - Duration.ofSeconds(1)).saved()))
        assertEquals(InviteResult.Closed, firebase.personCalled("Olga").inviteAna())
    }

    @Test
    fun invitesCanGoOutBeforeJoiningOpens() = runForReal {
        given(privateSwim.copy(registrationOpensAt = (now + Duration.ofHours(1)).saved()))
        assertEquals(InviteResult.Invited, firebase.personCalled("Olga").inviteAna())
    }

    @Test
    fun aPublicEventNeedsNoInvites() = runForReal {
        given(swim)
        assertEquals(InviteResult.NotPrivate, firebase.personCalled("Olga").inviteAna())
    }

    @Test
    fun aRemovedEventInvitesNobody() = runForReal {
        given(privateSwim.copy(removed = true))
        assertEquals(InviteResult.NoEvent, firebase.personCalled("Olga").inviteAna())
    }

    @Test
    fun onlyOrganizersCanInvite() = runForReal {
        given(privateSwim)
        assertEquals(InviteResult.NotAllowed, firebase.personCalled("Ben").inviteAna())
    }

    @Test
    fun invitingWithoutAConnectionSaysSo() = runForReal {
        val olga = firebase.personCalled("Olga")
        val result = withoutConnection { InviteRepository(it, olga.account).inviteToWaitingList("swim", ana, "Hi") }
        assertEquals(InviteResult.NoConnection, result)
    }

    private suspend fun PretendFirebase.Phone.askAnaToHelp() = invites.inviteCoOrganizer("swim", ana, "Help me run this?")

    @Test
    fun someoneAskedToHelpOrganizeIsTold() = runForReal {
        given(swim)
        val olga = firebase.personCalled("Olga")
        assertEquals(InviteResult.Invited, olga.askAnaToHelp())
        assertEquals(InviteKind.CO_ORGANIZER, olga.savedInvite()?.kind)
        val alert = firebase.phoneOf("ana").myAlerts().single()
        assertEquals(AlertKind.CO_ORGANIZER_INVITE, alert.kind)
        assertEquals("Help me run this?", alert.text)
        assertEquals(AlertKind.CO_ORGANIZER_INVITE, olga.myLogLines().single().kind)
    }

    @Test
    fun someoneInTheDrawCanBeAskedToHelp() = runForReal {
        given(swim.copy(waitingCount = 1))
        firebase.givenEntry("Ana")
        assertEquals(InviteResult.Invited, firebase.personCalled("Olga").askAnaToHelp())
    }

    @Test
    fun onlyTheOwnerCanAskSomeoneToHelp() = runForReal {
        given(swim.copy(organizerIds = listOf("olga", "omar")))
        assertEquals(InviteResult.NotAllowed, firebase.personCalled("Omar").askAnaToHelp())
    }

    @Test
    fun anEventStopsAtTenOrganizers() = runForReal {
        given(swim.copy(organizerIds = List(9) { "helper$it" } + "olga"))
        assertEquals(InviteResult.TooManyOrganizers, firebase.personCalled("Olga").askAnaToHelp())
    }

    @Test
    fun askingForHelpReplacesAnInviteToTheWaitingListButNotTheOtherWayAround() = runForReal {
        given(privateSwim)
        val olga = firebase.personCalled("Olga")
        olga.inviteAna()
        assertEquals(InviteResult.Invited, olga.askAnaToHelp())
        assertEquals(InviteKind.CO_ORGANIZER, olga.savedInvite()?.kind)
        assertEquals(InviteResult.AlreadyInvited, olga.inviteAna())
    }

    private suspend fun PretendFirebase.Phone.organizers() =
        database.events.document("swim").get(Source.SERVER).await().toObject<Event>()!!.organizerIds

    private fun givenAnaHelps() {
        given(swim.copy(organizerIds = listOf("olga", "ana", "omar")))
        val yes = Invite("ana", "swim", "Learn to swim", "Ana", InviteKind.CO_ORGANIZER, InviteStatus.ACCEPTED, "olga", now.saved(), now.saved())
        firebase.given("events/swim/invites/ana", yes)
    }

    @Test
    fun theOwnerCanRemoveACoOrganizerWhoThenHearsAboutIt() = runForReal {
        givenAnaHelps()
        val olga = firebase.personCalled("Olga")
        assertEquals(Saving.Done, olga.invites.removeCoOrganizer("swim", ana, "You're not a co-organizer any more."))
        assertEquals(listOf("olga", "omar"), olga.organizers())
        val alert = firebase.phoneOf("ana").myAlerts().single()
        assertEquals(AlertKind.MESSAGE, alert.kind)
        assertEquals("You're not a co-organizer any more.", alert.text)
    }

    @Test
    fun someoneWithoutAnInviteCanBeRemovedToo() = runForReal {
        givenAnaHelps()
        val olga = firebase.personCalled("Olga")
        assertEquals(Saving.Done, olga.invites.removeCoOrganizer("swim", Person("omar", ""), "Bye"))
        assertEquals(listOf("olga", "ana"), olga.organizers())
    }

    @Test
    fun aCoOrganizerCannotRemoveAnother() = runForReal {
        givenAnaHelps()
        val omar = firebase.personCalled("Omar")
        assertEquals(Saving.Failed(Saving.Reason.SomethingElse), omar.invites.removeCoOrganizer("swim", ana, "Bye"))
        assertEquals(listOf("olga", "ana", "omar"), omar.organizers())
    }

    @Test
    fun someoneWhoWasRemovedCanBeAskedAgain() = runForReal {
        givenAnaHelps()
        val olga = firebase.personCalled("Olga")
        olga.invites.removeCoOrganizer("swim", ana, "Bye")
        assertEquals(InviteResult.Invited, olga.askAnaToHelp())
    }

    @Test
    fun aQuestionThatWasTakenBackCannotBeAnswered() = runForReal {
        given(swim)
        val olga = firebase.personCalled("Olga")
        olga.askAnaToHelp()
        assertEquals(Saving.Done, olga.invites.takeBack("swim", ana))
        assertNull(olga.savedInvite())
        val anasPhone = firebase.personCalled("Ana")
        assertEquals(HelpResult.NoInvite, MyInviteRepository(anasPhone.database, anasPhone.account).helpOrganize("swim"))
    }

    @Test
    fun aQuestionCannotBeTakenBackAfterAYes() = runForReal {
        givenAnaHelps()
        val olga = firebase.personCalled("Olga")
        assertEquals(Saving.Failed(Saving.Reason.EventChanged), olga.invites.takeBack("swim", ana))
        assertEquals(listOf("olga", "ana", "omar"), olga.organizers())
    }
}
