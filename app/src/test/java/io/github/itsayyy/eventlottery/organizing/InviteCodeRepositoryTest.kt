package io.github.itsayyy.eventlottery.organizing

import com.google.firebase.Timestamp
import com.google.firebase.firestore.toObject
import io.github.itsayyy.eventlottery.PretendFirebase
import io.github.itsayyy.eventlottery.alerts.MyInviteRepository
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.data.Invite
import io.github.itsayyy.eventlottery.data.InviteCode
import io.github.itsayyy.eventlottery.data.InviteKind
import io.github.itsayyy.eventlottery.data.InviteStatus
import io.github.itsayyy.eventlottery.data.ScannedInvite
import io.github.itsayyy.eventlottery.data.inviteIn
import io.github.itsayyy.eventlottery.finding.JoinResult
import io.github.itsayyy.eventlottery.runForReal
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.tasks.await
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class InviteCodeRepositoryTest {
    @get:Rule
    val firebase = PretendFirebase()

    private val swim = swimDraft.copy(inviteOnly = true).toEvent("olga", "Olga")

    private fun PretendFirebase.Phone.codes() = InviteCodeRepository(database, account)

    private suspend fun PretendFirebase.Phone.shownCode() = codes().codesFor("swim").first { it != ShownCode.Making }

    /** Shows a code and reads it the way a scanner does. */
    private suspend fun PretendFirebase.Phone.showCode(): ScannedInvite = inviteIn((shownCode() as ShownCode.Works).link)!!

    private suspend fun PretendFirebase.Phone.myInvite(): Invite? = database.invite("swim", userId).get().await().toObject<Invite>()

    /** A code that an organizer showed a while ago. */
    private fun givenCode(age: Duration, by: String = "olga"): ScannedInvite {
        val shownAt = Instant.now() - age
        firebase.given("events/swim/codes/Qw3rTyUiOpAsDfGhJkL9", InviteCode(by, swim.name, Timestamp(shownAt.epochSecond, 0)))
        return ScannedInvite("swim", "Qw3rTyUiOpAsDfGhJkL9")
    }

    @Test
    fun scanningACodeInTimeLeadsAllTheWayIntoTheDraw() = runForReal {
        firebase.given("events/swim", swim)
        firebase.given("users/ana", ana)
        val code = firebase.phoneOf("olga").showCode()
        val phone = firebase.phoneOf("ana")

        assertEquals(InviteScan.Invited, phone.codes().scan(code))

        val invite = phone.myInvite()!!
        val expected = Invite("ana", "swim", "Learn to swim", "Ana", invitedBy = "olga", invitedAt = invite.invitedAt, code = code.secret)
        assertEquals(expected, invite)
        assertEquals("Learn to swim", phone.database.events.document("swim").get().await().toObject<Event>()?.name)
        assertEquals(JoinResult.Joined, MyInviteRepository(phone.database, phone.account).join("swim"))
    }

    @Test
    fun everyCodeIsNewAndAnEarlierOneKeepsWorking() = runForReal {
        firebase.given("events/swim", swim)
        val olga = firebase.phoneOf("olga")
        val first = olga.showCode()
        val second = olga.showCode()

        assertNotEquals(first.secret, second.secret)
        assertEquals(InviteScan.Invited, firebase.phoneOf("ana").codes().scan(first))
        assertEquals(InviteScan.Invited, firebase.phoneOf("ben").codes().scan(second))
    }

    @Test
    fun someoneWithoutAProfileIsInvitedToo() = runForReal {
        firebase.given("events/swim", swim)
        val code = firebase.phoneOf("olga").showCode()
        val phone = firebase.phoneOf("ana")

        assertEquals(InviteScan.Invited, phone.codes().scan(code))
        assertEquals("", phone.myInvite()?.name)
    }

    @Test
    fun aCodeStopsAfterTenMinutes() = runForReal {
        firebase.given("events/swim", swim)
        val code = givenCode(age = Duration.ofMinutes(10))
        val phone = firebase.phoneOf("ana")

        assertEquals(InviteScan.NoLongerWorks, phone.codes().scan(code))
        assertEquals(null, phone.myInvite())
    }

    @Test
    fun anOldCodeStillOpensTheEventForSomeoneWhoWasInvited() = runForReal {
        firebase.given("events/swim", swim)
        firebase.given("events/swim/invites/ana", Invite("ana", "swim", "Learn to swim", "Ana", invitedBy = "olga"))
        val code = givenCode(age = Duration.ofDays(1))

        assertEquals(InviteScan.CanAlreadySee, firebase.phoneOf("ana").codes().scan(code))
    }

    @Test
    fun someoneWhoSaidNoIsInvitedAgain() = runForReal {
        firebase.given("events/swim", swim)
        firebase.given("events/swim/invites/ana", Invite("ana", "swim", "Learn to swim", "Ana", status = InviteStatus.DECLINED, invitedBy = "olga"))
        val phone = firebase.phoneOf("ana")

        assertEquals(InviteScan.NoLongerWorks, phone.codes().scan(givenCode(age = Duration.ofMinutes(11))))
        assertEquals(InviteScan.Invited, phone.codes().scan(firebase.phoneOf("olga").showCode()))
        assertEquals(InviteStatus.PENDING, phone.myInvite()?.status)
    }

    @Test
    fun someoneWhoUsedToHelpOrganizeCanBeInvited() = runForReal {
        firebase.given("events/swim", swim)
        val helped = Invite("ana", "swim", "Learn to swim", "Ana", InviteKind.CO_ORGANIZER, InviteStatus.ACCEPTED, "olga")
        firebase.given("events/swim/invites/ana", helped)

        assertEquals(InviteScan.Invited, firebase.phoneOf("ana").codes().scan(givenCode(age = Duration.ofMinutes(1))))
    }

    @Test
    fun organizersWhoScanTheirOwnCodeJustSeeTheEvent() = runForReal {
        firebase.given("events/swim", swim)
        val phone = firebase.phoneOf("olga")
        assertEquals(InviteScan.CanAlreadySee, phone.codes().scan(phone.showCode()))
    }

    @Test
    fun aCodeForAnEventThatWentPublicStillOpensIt() = runForReal {
        firebase.given("events/swim", swim.copy(inviteOnly = false))
        assertEquals(InviteScan.CanAlreadySee, firebase.phoneOf("ana").codes().scan(givenCode(age = Duration.ofMinutes(1))))
    }

    @Test
    fun aMadeUpCodeDoesNothing() = runForReal {
        firebase.given("events/swim", swim)
        val madeUp = ScannedInvite("swim", "AAAAAAAAAAAAAAAAAAAA")
        assertEquals(InviteScan.NoLongerWorks, firebase.phoneOf("ana").codes().scan(madeUp))
    }

    @Test
    fun aCoOrganizerCanShowACodeAndAPublicEventHasNone() = runForReal {
        firebase.given("events/swim", swim.copy(organizerIds = listOf("olga", "omar")))
        val code = firebase.phoneOf("omar").showCode()
        assertEquals(InviteScan.Invited, firebase.phoneOf("ana").codes().scan(code))

        firebase.given("events/swim", swim.copy(inviteOnly = false))
        assertEquals(ShownCode.Missing(Saving.Reason.EventChanged), firebase.phoneOf("olga").shownCode())
    }

    @Test
    fun someoneWhoIsOnlyInvitedCannotShowACode() = runForReal {
        firebase.given("events/swim", swim)
        firebase.given("events/swim/invites/ana", Invite("ana", "swim", "Learn to swim", "Ana", invitedBy = "olga"))
        assertEquals(ShownCode.Missing(Saving.Reason.SomethingElse), firebase.phoneOf("ana").shownCode())
    }
}
