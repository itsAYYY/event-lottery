package io.github.itsayyy.eventlottery.alerts

import com.google.firebase.firestore.Source
import com.google.firebase.firestore.toObject
import io.github.itsayyy.eventlottery.PretendFirebase
import io.github.itsayyy.eventlottery.data.Invite
import io.github.itsayyy.eventlottery.data.InviteStatus
import io.github.itsayyy.eventlottery.data.Profile
import io.github.itsayyy.eventlottery.finding.JoinResult
import io.github.itsayyy.eventlottery.finding.saved
import io.github.itsayyy.eventlottery.profile.isVerified
import io.github.itsayyy.eventlottery.runForReal
import java.time.Duration
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.tasks.await
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** An invite to an event that's only for people with a verified account, with the real sign-in. */
@RunWith(RobolectricTestRunner::class)
class VerifiedInviteTest {
    @get:Rule
    val firebase = PretendFirebase()

    private val strictSwim = swim.copy(inviteOnly = true, verifiedOnly = true)

    // The emulators remember earlier emails, so every test uses its own.
    private val email = "ana-${UUID.randomUUID()}@example.com"

    private suspend fun invitedPhone(): PretendFirebase.NewPhone {
        val phone = firebase.newPhone()
        phone.account.signIn()
        val ana = phone.account.userId.first()
        firebase.given("users/$ana", Profile("Ana", email, createdAt = now.saved()))
        firebase.given("events/swim/invites/$ana", Invite(ana, "swim", "Learn to swim", "Ana", invitedBy = "olga", invitedAt = now.saved()))
        return phone
    }

    private val PretendFirebase.NewPhone.invites get() = MyInviteRepository(database, account)

    private suspend fun PretendFirebase.NewPhone.inviteStatus() =
        database.invite("swim", account.userId.first()).get(Source.SERVER).await().toObject<Invite>()?.status

    @Test
    fun theInviteWaitsUntilTheEmailIsConfirmed() = runForReal {
        firebase.given("events/swim", strictSwim)
        val phone = invitedPhone()
        assertEquals("without an account", JoinResult.NeedsVerifiedAccount, phone.invites.join("swim"))

        phone.account.createAccount(email, "secret123")
        assertEquals("before confirming", JoinResult.NeedsVerifiedAccount, phone.invites.join("swim"))
        assertEquals(InviteStatus.PENDING, phone.inviteStatus())

        firebase.openConfirmationEmail(email)
        phone.account.signIn()
        phone.account.state.first { it.isVerified }
        assertEquals(JoinResult.Joined, phone.invites.join("swim"))
        assertEquals(InviteStatus.ACCEPTED, phone.inviteStatus())
    }

    @Test
    fun nobodyMakesAnAccountForAnInviteThatIsTooLate() = runForReal {
        firebase.given("events/swim", strictSwim.copy(registrationClosesAt = (now - Duration.ofSeconds(1)).saved()))
        assertEquals(JoinResult.Closed, invitedPhone().invites.join("swim"))
    }
}
