package io.github.itsayyy.eventlottery.alerts

import com.google.firebase.firestore.GeoPoint
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.toObject
import io.github.itsayyy.eventlottery.PretendFirebase
import io.github.itsayyy.eventlottery.data.Entry
import io.github.itsayyy.eventlottery.data.EntryStatus
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.data.Invite
import io.github.itsayyy.eventlottery.data.InviteKind
import io.github.itsayyy.eventlottery.data.InviteStatus
import io.github.itsayyy.eventlottery.finding.EntryRepository
import io.github.itsayyy.eventlottery.finding.JoinResult
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.saved
import io.github.itsayyy.eventlottery.runForReal
import java.time.Duration
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.tasks.await
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Answering invites with the real database code and the real rules. */
@RunWith(RobolectricTestRunner::class)
class MyInviteRepositoryTest {
    @get:Rule
    val firebase = PretendFirebase()

    private val privateSwim = swim.copy(inviteOnly = true, waitingCount = 4)

    private fun given(event: Event) = firebase.given("events/swim", event)

    private fun givenInvite(
        name: String = "Ana",
        eventId: String = "swim",
        kind: InviteKind = InviteKind.WAITING_LIST,
        status: InviteStatus = InviteStatus.PENDING,
        hoursAgo: Long = 1,
    ) {
        val id = name.lowercase()
        val sentAt = (now - Duration.ofHours(hoursAgo)).saved()
        firebase.given("events/$eventId/invites/$id", Invite(id, eventId, "Learn to swim", name, kind, status, "olga", sentAt))
    }

    private val PretendFirebase.Phone.invites get() = MyInviteRepository(database, account)

    private suspend fun PretendFirebase.Phone.event() =
        database.events.document("swim").get(Source.SERVER).await().toObject<Event>()!!

    private suspend fun PretendFirebase.Phone.myEntry() =
        database.entry("swim", userId).get(Source.SERVER).await().toObject<Entry>()

    private suspend fun PretendFirebase.Phone.myInvite() =
        database.invite("swim", userId).get(Source.SERVER).await().toObject<Invite>()!!

    @Test
    fun myInvitesHasOnlyMyOwnWithTheNewestFirst() = runForReal {
        givenInvite(eventId = "chess", hoursAgo = 5)
        givenInvite(eventId = "swim", hoursAgo = 1)
        givenInvite("Ben")
        val mine = firebase.phoneOf("ana").invites.myInvites().filterIsInstance<Live.Here<List<Invite>>>().first().value
        assertEquals(listOf("swim", "chess"), mine.map(Invite::eventId))
    }

    @Test
    fun sayingYesPutsThemOnTheWaitingListAndAnswersTheInvite() = runForReal {
        given(privateSwim)
        givenInvite()
        val ana = firebase.personCalled("Ana")
        assertEquals(JoinResult.Joined, ana.invites.join("swim"))
        assertEquals(EntryStatus.WAITING, ana.myEntry()?.status)
        assertEquals(5, ana.event().waitingCount)
        assertEquals(InviteStatus.ACCEPTED, ana.myInvite().status)
        assertNotNull(ana.myInvite().answeredAt)
    }

    @Test
    fun sayingYesTwiceCountsOnce() = runForReal {
        given(privateSwim)
        givenInvite()
        val ana = firebase.personCalled("Ana")
        ana.invites.join("swim")
        assertEquals(JoinResult.AlreadyIn, ana.invites.join("swim"))
        assertEquals(5, ana.event().waitingCount)
    }

    @Test
    fun onlyOneOfTwoInvitedPeopleGetsTheLastPlace() = runForReal {
        given(privateSwim.copy(waitingListLimit = 5))
        givenInvite("Ana")
        givenInvite("Ben")
        val phones = listOf(firebase.personCalled("Ana"), firebase.personCalled("Ben"))
        val results = coroutineScope { phones.map { async { it.invites.join("swim") } }.awaitAll() }
        assertEquals(setOf(JoinResult.Joined, JoinResult.Full), results.toSet())
    }

    @Test
    fun anInviteStaysOpenWhenJoiningHasNotOpenedYet() = runForReal {
        given(privateSwim.copy(registrationOpensAt = (now + Duration.ofHours(1)).saved()))
        givenInvite()
        val ana = firebase.personCalled("Ana")
        assertEquals(JoinResult.NotOpenYet, ana.invites.join("swim"))
        assertEquals(InviteStatus.PENDING, ana.myInvite().status)
    }

    @Test
    fun anInviteIsTooLateOnceJoiningCloses() = runForReal {
        given(privateSwim.copy(registrationClosesAt = (now - Duration.ofSeconds(1)).saved()))
        givenInvite()
        assertEquals(JoinResult.Closed, firebase.personCalled("Ana").invites.join("swim"))
    }

    @Test
    fun anInviteToARemovedEventSaysTheEventIsGone() = runForReal {
        given(privateSwim.copy(removed = true))
        givenInvite()
        assertEquals(JoinResult.NoEvent, firebase.personCalled("Ana").invites.join("swim"))
    }

    @Test
    fun someoneWithoutAnInviteCannotJoin() = runForReal {
        given(privateSwim)
        assertEquals(JoinResult.NeedsInvite, firebase.personCalled("Ana").invites.join("swim"))
    }

    @Test
    fun anInviteToHelpOrganizeDoesNotLetThemJoin() = runForReal {
        given(privateSwim)
        givenInvite(kind = InviteKind.CO_ORGANIZER)
        assertEquals(JoinResult.NeedsInvite, firebase.personCalled("Ana").invites.join("swim"))
    }

    @Test
    fun aLocationIsNeededAndSavedWhenTheOrganizerAsks() = runForReal {
        given(privateSwim.copy(needsLocation = true))
        givenInvite()
        val ana = firebase.personCalled("Ana")
        assertEquals(JoinResult.NeedsLocation, ana.invites.join("swim"))
        assertEquals(JoinResult.Joined, ana.invites.join("swim", GeoPoint(53.5, -113.5)))
        assertEquals(GeoPoint(53.5, -113.5), ana.myEntry()?.location)
    }

    @Test
    fun aLocationNobodyAskedForIsNotSaved() = runForReal {
        given(privateSwim)
        givenInvite()
        val ana = firebase.personCalled("Ana")
        assertEquals(JoinResult.Joined, ana.invites.join("swim", GeoPoint(53.5, -113.5)))
        assertNull(ana.myEntry()?.location)
    }

    @Test
    fun someoneWithoutAProfileIsAskedForOne() = runForReal {
        given(privateSwim)
        givenInvite()
        assertEquals(JoinResult.NeedsProfile, firebase.phoneOf("ana").invites.join("swim"))
    }

    @Test
    fun sayingNoAnswersTheInviteAndNothingElse() = runForReal {
        given(privateSwim)
        givenInvite()
        val ana = firebase.personCalled("Ana")
        assertEquals(DeclineResult.Declined, ana.invites.decline("swim"))
        assertEquals(InviteStatus.DECLINED, ana.myInvite().status)
        assertNull(ana.myEntry())
        assertEquals(4, ana.event().waitingCount)
    }

    @Test
    fun anInviteCanOnlyBeAnsweredOnce() = runForReal {
        given(privateSwim)
        givenInvite()
        val ana = firebase.personCalled("Ana")
        ana.invites.decline("swim")
        assertEquals(DeclineResult.NoInvite, ana.invites.decline("swim"))
        assertEquals(JoinResult.NeedsInvite, ana.invites.join("swim"))
    }

    @Test
    fun aNoCanBeTakenBackAndThenAnsweredWithYes() = runForReal {
        given(privateSwim)
        givenInvite()
        val ana = firebase.personCalled("Ana")
        ana.invites.decline("swim")
        assertEquals(TakeBackResult.OpenAgain, ana.invites.takeBackNo("swim"))
        assertEquals(InviteStatus.PENDING, ana.myInvite().status)
        assertNull(ana.myInvite().answeredAt)
        assertEquals(JoinResult.Joined, ana.invites.join("swim"))
    }

    @Test
    fun aYesCannotBeTakenBackLikeANo() = runForReal {
        given(privateSwim)
        givenInvite()
        val ana = firebase.personCalled("Ana")
        ana.invites.join("swim")
        assertEquals(TakeBackResult.NoInvite, ana.invites.takeBackNo("swim"))
        assertEquals(InviteStatus.ACCEPTED, ana.myInvite().status)
    }

    @Test
    fun takingBackANoWithoutAConnectionSaysSo() = runForReal {
        val ana = firebase.personCalled("Ana")
        val answer = withoutConnection { MyInviteRepository(it, ana.account).takeBackNo("swim") }
        assertEquals(TakeBackResult.NoConnection, answer)
    }

    // One answer per test. Firestore tries several times before it gives up, and three answers in a row
    // could take longer than a test may.
    @Test
    fun sayingYesWithoutAConnectionSaysSo() = runForReal {
        val ana = firebase.personCalled("Ana")
        val answer = withoutConnection { MyInviteRepository(it, ana.account).join("swim") }
        assertEquals(JoinResult.NoConnection, answer)
    }

    @Test
    fun sayingNoWithoutAConnectionSaysSo() = runForReal {
        val ana = firebase.personCalled("Ana")
        val answer = withoutConnection { MyInviteRepository(it, ana.account).decline("swim") }
        assertEquals(DeclineResult.NoConnection, answer)
    }

    @Test
    fun sayingYesToHelpingWithoutAConnectionSaysSo() = runForReal {
        val ana = firebase.personCalled("Ana")
        val answer = withoutConnection { MyInviteRepository(it, ana.account).helpOrganize("swim") }
        assertEquals(HelpResult.NoConnection, answer)
    }

    private fun givenInviteToHelp(name: String = "Ana") = givenInvite(name, kind = InviteKind.CO_ORGANIZER)

    @Test
    fun sayingYesToHelpingMakesThemAnOrganizer() = runForReal {
        given(swim)
        givenInviteToHelp()
        val ana = firebase.personCalled("Ana")
        assertEquals(HelpResult.NowOrganizer, ana.invites.helpOrganize("swim"))
        assertEquals(listOf("olga", "ana"), ana.event().organizerIds)
        assertEquals(InviteStatus.ACCEPTED, ana.myInvite().status)
    }

    @Test
    fun aNewOrganizerLeavesTheWaitingListAndCannotJoinAgain() = runForReal {
        given(swim.copy(waitingCount = 4))
        firebase.givenEntry("Ana")
        givenInviteToHelp()
        val ana = firebase.personCalled("Ana")
        ana.invites.helpOrganize("swim", agreedTo = HelpResult.LeavesDraw)
        assertNull(ana.myEntry())
        assertEquals(3, ana.event().waitingCount)
        assertEquals(JoinResult.OwnEvent, EntryRepository(ana.database, ana.account).join("swim"))
    }

    @Test
    fun aNewOrganizerWhoWasPickedGivesTheirSpotBack() = runForReal {
        given(swim.copy(waitingCount = 4, takenSpots = 2))
        firebase.givenEntry("Ana", EntryStatus.SELECTED)
        givenInviteToHelp()
        val ana = firebase.personCalled("Ana")
        assertEquals(HelpResult.NowOrganizer, ana.invites.helpOrganize("swim", agreedTo = HelpResult.GivesUpSpot))
        assertEquals(1, ana.event().takenSpots)
        assertEquals(4, ana.event().waitingCount)
    }

    @Test
    fun aNewOrganizerWhoHadCancelledChangesNoCounts() = runForReal {
        given(swim.copy(waitingCount = 4, takenSpots = 2))
        firebase.givenEntry("Ana", EntryStatus.CANCELLED)
        givenInviteToHelp()
        val ana = firebase.personCalled("Ana")
        assertEquals(HelpResult.NowOrganizer, ana.invites.helpOrganize("swim"))
        assertEquals(2, ana.event().takenSpots)
        assertEquals(4, ana.event().waitingCount)
    }

    @Test
    fun someoneInTheDrawIsWarnedBeforeTheyLeaveIt() = runForReal {
        given(swim.copy(waitingCount = 4))
        firebase.givenEntry("Ana")
        givenInviteToHelp()
        val ana = firebase.personCalled("Ana")
        assertEquals(HelpResult.LeavesDraw, ana.invites.helpOrganize("swim"))
        assertEquals(EntryStatus.WAITING, ana.myEntry()?.status)
        assertEquals(InviteStatus.PENDING, ana.myInvite().status)
    }

    /** Being warned can't be how someone finds out that they were picked. */
    @Test
    fun theWarningIsTheSameForEveryoneWhoHasNotTurnedTheirCard() = runForReal {
        val drawnAt = (now - Duration.ofHours(1)).saved()
        given(swim.copy(waitingCount = 1, takenSpots = 1, drawnAt = drawnAt))
        val joinedAt = (now - Duration.ofDays(1)).saved()
        firebase.given("events/swim/entries/ana", Entry("ana", "swim", "Ana", "ana@example.com", EntryStatus.SELECTED, joinedAt = joinedAt, selectedAt = drawnAt))
        firebase.given("events/swim/entries/ben", Entry("ben", "swim", "Ben", "ben@example.com", joinedAt = joinedAt))
        for (name in listOf("Ana", "Ben")) {
            givenInviteToHelp(name)
            val person = firebase.personCalled(name)
            assertEquals(name, HelpResult.LeavesUnseenResult, person.invites.helpOrganize("swim"))
            assertEquals("$name agreed too early", HelpResult.LeavesUnseenResult, person.invites.helpOrganize("swim", HelpResult.LeavesDraw))
            assertEquals(name, HelpResult.NowOrganizer, person.invites.helpOrganize("swim", HelpResult.LeavesUnseenResult))
        }
    }

    @Test
    fun whoeverRanOutOfTimeHasNothingLeftToLose() {
        val pickedAt = (now - Duration.ofDays(4)).saved()
        val late = Entry("ana", "swim", status = EntryStatus.SELECTED, selectedAt = pickedAt)
        val drawn = swim.copy(answerDays = 3, drawnAt = pickedAt)
        assertNull(drawn.lossFromHelping(late, now))
        assertEquals(HelpResult.GivesUpSpot, drawn.lossFromHelping(late.copy(status = EntryStatus.ENROLLED), now))
    }

    @Test
    fun someoneWhoAcceptedASpotIsWarnedBeforeTheyGiveItUp() = runForReal {
        given(swim.copy(takenSpots = 1))
        firebase.givenEntry("Ana", EntryStatus.ENROLLED)
        givenInviteToHelp()
        val ana = firebase.personCalled("Ana")
        assertEquals(HelpResult.GivesUpSpot, ana.invites.helpOrganize("swim"))
        assertEquals(EntryStatus.ENROLLED, ana.myEntry()?.status)
    }

    @Test
    fun someonePickedAfterTheWarningIsWarnedAgain() = runForReal {
        given(swim.copy(takenSpots = 1))
        firebase.givenEntry("Ana", EntryStatus.SELECTED)
        givenInviteToHelp()
        val ana = firebase.personCalled("Ana")
        assertEquals(HelpResult.GivesUpSpot, ana.invites.helpOrganize("swim", agreedTo = HelpResult.LeavesDraw))
        assertEquals(EntryStatus.SELECTED, ana.myEntry()?.status)
    }

    @Test
    fun twoPeopleCanSayYesToHelpingAtOnce() = runForReal {
        given(swim)
        givenInviteToHelp("Ana")
        givenInviteToHelp("Ben")
        val phones = listOf(firebase.personCalled("Ana"), firebase.personCalled("Ben"))
        coroutineScope { phones.map { async { it.invites.helpOrganize("swim") } }.awaitAll() }
        assertEquals(setOf("olga", "ana", "ben"), phones.first().event().organizerIds.toSet())
    }

    @Test
    fun theEleventhOrganizerIsTurnedDown() = runForReal {
        given(swim.copy(organizerIds = List(9) { "helper$it" } + "olga"))
        givenInviteToHelp()
        assertEquals(HelpResult.TooManyOrganizers, firebase.personCalled("Ana").invites.helpOrganize("swim"))
    }

    @Test
    fun aRemovedEventNeedsNoHelp() = runForReal {
        given(swim.copy(removed = true))
        givenInviteToHelp()
        assertEquals(HelpResult.NoEvent, firebase.personCalled("Ana").invites.helpOrganize("swim"))
    }

    @Test
    fun anInviteToTheWaitingListDoesNotMakeAnOrganizer() = runForReal {
        given(privateSwim)
        givenInvite()
        assertEquals(HelpResult.NoInvite, firebase.personCalled("Ana").invites.helpOrganize("swim"))
    }
}
