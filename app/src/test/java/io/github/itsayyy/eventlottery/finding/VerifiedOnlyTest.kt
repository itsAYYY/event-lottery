package io.github.itsayyy.eventlottery.finding

import io.github.itsayyy.eventlottery.PretendFirebase
import io.github.itsayyy.eventlottery.data.Profile
import io.github.itsayyy.eventlottery.profile.isVerified
import io.github.itsayyy.eventlottery.runForReal
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Joining an event that's only for people with a verified account, with the real sign-in and the real rules. */
@RunWith(RobolectricTestRunner::class)
class VerifiedOnlyTest {
    @get:Rule
    val firebase = PretendFirebase()

    private val now = Instant.now()

    // The emulators remember earlier emails, so every test uses its own.
    private val email = "ana-${UUID.randomUUID()}@example.com"

    private suspend fun newPhoneWithAProfile(): PretendFirebase.NewPhone {
        val phone = firebase.newPhone()
        phone.account.signIn()
        firebase.given("users/${phone.account.userId.first()}", Profile("Ana", email, createdAt = now.saved()))
        return phone
    }

    private val PretendFirebase.NewPhone.entries get() = EntryRepository(database, account)

    @Test
    fun joiningWorksOnceTheEmailIsConfirmed() = runForReal {
        firebase.given("events/swim", openEvent("swim", now).copy(verifiedOnly = true))
        val phone = newPhoneWithAProfile()
        assertEquals(JoinResult.NeedsVerifiedAccount, phone.entries.join("swim"))

        phone.account.createAccount(email, "secret123")
        assertEquals(JoinResult.NeedsVerifiedAccount, phone.entries.join("swim"))

        firebase.openConfirmationEmail(email)
        phone.account.signIn()
        phone.account.state.first { it.isVerified }
        assertEquals(JoinResult.Joined, phone.entries.join("swim"))
    }

    @Test
    fun aFullEventDoesNotSendAnyoneOffToMakeAnAccount() = runForReal {
        val full = openEvent("swim", now).copy(verifiedOnly = true, waitingListLimit = 5, waitingCount = 5)
        firebase.given("events/swim", full)
        assertEquals(JoinResult.Full, newPhoneWithAProfile().entries.join("swim"))
    }
}
