package io.github.itsayyy.eventlottery.finding

import com.google.firebase.firestore.GeoPoint
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.toObject
import io.github.itsayyy.eventlottery.PretendFirebase
import io.github.itsayyy.eventlottery.alerts.MyInviteRepository
import io.github.itsayyy.eventlottery.data.Entry
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.data.Invite
import io.github.itsayyy.eventlottery.data.InviteCode
import io.github.itsayyy.eventlottery.data.InviteKind
import io.github.itsayyy.eventlottery.data.InviteStatus
import io.github.itsayyy.eventlottery.data.Profile
import io.github.itsayyy.eventlottery.data.ScannedInvite
import io.github.itsayyy.eventlottery.organizing.InviteCodeRepository
import io.github.itsayyy.eventlottery.organizing.InviteScan
import io.github.itsayyy.eventlottery.runForReal
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.tasks.await
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Tapping Join on the page of an event, with an invite or without, against the real rules. */
@RunWith(RobolectricTestRunner::class)
class JoinFromPageTest {
    @get:Rule
    val firebase = PretendFirebase()

    private val now = Instant.now()
    private val privateSwim = openEvent("swim", now).copy(inviteOnly = true)

    @Before
    fun anaHasAProfile() = firebase.given("users/ana", Profile("Ana", "ana@example.com", createdAt = now.saved()))

    private fun givenInvite(status: InviteStatus = InviteStatus.PENDING, kind: InviteKind = InviteKind.WAITING_LIST) =
        firebase.given("events/swim/invites/ana", Invite("ana", "swim", privateSwim.name, "Ana", kind, status, "olga", now.saved()))

    private suspend fun PretendFirebase.Phone.join(location: GeoPoint? = null) =
        joinFromPage("swim", location, EntryRepository(database, account), MyInviteRepository(database, account))

    private suspend fun PretendFirebase.Phone.waitingCount() =
        database.events.document("swim").get(Source.SERVER).await().toObject<Event>()?.waitingCount

    private suspend fun PretendFirebase.Phone.myInvite() =
        database.invite("swim", userId).get(Source.SERVER).await().toObject<Invite>()

    @Test
    fun someoneWhoScannedAPrivateEventsCodeCanJoin() = runForReal {
        firebase.given("events/swim", privateSwim)
        val secret = "Qw3rTyUiOpAsDfGhJkL9"
        firebase.given("events/swim/codes/$secret", InviteCode("olga", privateSwim.name, now.saved()))
        val ana = firebase.phoneOf("ana")
        assertEquals(InviteScan.Invited, InviteCodeRepository(ana.database, ana.account).scan(ScannedInvite("swim", secret)))

        assertEquals(JoinResult.Joined, ana.join())
        assertEquals(1, ana.waitingCount())
        assertEquals(InviteStatus.ACCEPTED, ana.myInvite()?.status)
    }

    @Test
    fun someoneWithAnInviteCanLeaveAndComeBack() = runForReal {
        firebase.given("events/swim", privateSwim)
        givenInvite()
        val ana = firebase.phoneOf("ana")
        assertEquals(JoinResult.Joined, ana.join())
        assertEquals(LeaveResult.Left, EntryRepository(ana.database, ana.account).leave("swim"))
        assertEquals(JoinResult.Joined, ana.join())
        assertEquals(1, ana.waitingCount())
    }

    @Test
    fun aLocationIsSavedWithAnInviteToo() = runForReal {
        firebase.given("events/swim", privateSwim.copy(needsLocation = true))
        givenInvite()
        val ana = firebase.phoneOf("ana")
        val riverside = GeoPoint(53.5, -113.5)
        assertEquals(JoinResult.NeedsLocation, ana.join())
        assertEquals(JoinResult.Joined, ana.join(riverside))
        assertEquals(riverside, ana.database.entry("swim", "ana").get(Source.SERVER).await().toObject<Entry>()?.location)
    }

    @Test
    fun anInviteDoesNotOpenAnEventThatClosed() = runForReal {
        firebase.given("events/swim", privateSwim.copy(registrationClosesAt = (now - Duration.ofMinutes(1)).saved()))
        givenInvite()
        val ana = firebase.phoneOf("ana")
        assertEquals(JoinResult.Closed, ana.join())
        assertEquals("the invite stays open", InviteStatus.PENDING, ana.myInvite()?.status)
    }

    @Test
    fun someoneWhoSaidNoNeedsANewInvite() = runForReal {
        firebase.given("events/swim", privateSwim)
        givenInvite(InviteStatus.DECLINED)
        assertEquals(JoinResult.NeedsInvite, firebase.phoneOf("ana").join())
    }

    @Test
    fun havingHelpedOrganizeIsNotAnInviteToTheDraw() = runForReal {
        firebase.given("events/swim", privateSwim)
        givenInvite(InviteStatus.ACCEPTED, InviteKind.CO_ORGANIZER)
        assertEquals(JoinResult.NeedsInvite, firebase.phoneOf("ana").join())
    }

    @Test
    fun aPublicEventNeedsNoInvite() = runForReal {
        firebase.given("events/swim", privateSwim.copy(inviteOnly = false))
        assertEquals(JoinResult.Joined, firebase.phoneOf("ana").join())
    }
}
