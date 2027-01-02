package io.github.itsayyy.eventlottery.profile

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestoreException
import io.github.itsayyy.eventlottery.PretendFirebase
import io.github.itsayyy.eventlottery.data.Database
import io.github.itsayyy.eventlottery.organizing.DraftStore
import io.github.itsayyy.eventlottery.organizing.Saving
import io.github.itsayyy.eventlottery.runForReal
import java.time.Duration
import java.time.Instant
import java.util.Date
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.tasks.await
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * The real sign-in code, talking to the Firebase emulators with the real database rules. [PhoneAccountTest]
 * uses a pretend Firebase, so this is what shows that the real one behaves the same.
 */
@RunWith(RobolectricTestRunner::class)
class FirebaseSignInTest {
    @get:Rule
    val firebase = PretendFirebase()

    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var phone: PhoneAccount
    private lateinit var database: Database

    // Every test uses its own email, because the emulators remember the earlier ones.
    private val email = "ana-${UUID.randomUUID()}@example.com"
    private val password = "secret123"

    /** The emulator takes this in place of Google's real proof. */
    private val googleProof = """{"sub": "${UUID.randomUUID()}", "email": "$email", "email_verified": true}"""

    private val now get() = phone.state.value as SignIn.Done

    @Before
    fun openTheAppForTheFirstTime() = runForReal {
        val newPhone = firebase.newPhone()
        phone = newPhone.account
        database = newPhone.database
        phone.signIn()
        phone.userId.first()
    }

    private suspend fun createConfirmedAccount(): String {
        assertEquals(AccountResult.Done, phone.createAccount(email, password))
        firebase.openConfirmationEmail(email)
        phone.signIn()
        phone.state.first { it.isVerified }
        return now.userId
    }

    @Test
    fun aNewPhoneHasAnIdButNoAccount() = assertEquals(null, now.account)

    @Test
    fun creatingAnAccountKeepsTheId() = runForReal {
        val id = now.userId
        assertEquals(AccountResult.Done, phone.createAccount(email, password))
        assertEquals(SignIn.Done(id, Account(email, isConfirmed = false)), now)
    }

    @Test
    fun confirmingTheEmailIsNoticedAndKeepsTheId() = runForReal {
        val id = now.userId
        assertEquals(id, createConfirmedAccount())
        assertTrue(now.isVerified)
    }

    @Test
    fun loggingInAfterLoggingOutBringsTheIdBack() = runForReal {
        val id = createConfirmedAccount()
        phone.logOut()
        assertNotEquals(id, now.userId)
        assertEquals(AccountResult.Done, phone.logIn(email, password))
        assertEquals(SignIn.Done(id, Account(email, isConfirmed = true)), now)
    }

    @Test
    fun anUnconfirmedEmailCannotLogInAndThePhoneKeepsItsId() = runForReal {
        phone.createAccount(email, password)
        phone.logOut()
        val id = now.userId
        assertEquals(AccountResult.Problem.EmailNotConfirmed, phone.logIn(email, password))
        assertEquals(SignIn.Done(id, account = null), now)
    }

    @Test
    fun theLinkCanBeSentAgainWithoutLoggingIn() = runForReal {
        phone.createAccount(email, password)
        phone.logOut()
        val id = now.userId
        assertEquals(AccountResult.Problem.WrongEmailOrPassword, phone.sendConfirmationTo(email, "wrong-password"))
        assertEquals(AccountResult.Done, phone.sendConfirmationTo(email, password))
        assertEquals("still nobody's account", SignIn.Done(id, account = null), now)
        firebase.openConfirmationEmail(email)
        assertEquals(AccountResult.Done, phone.logIn(email, password))
    }

    @Test
    fun aWrongPasswordAndAnUnknownEmailLookTheSame() = runForReal {
        createConfirmedAccount()
        phone.logOut()
        assertEquals(AccountResult.Problem.WrongEmailOrPassword, phone.logIn(email, "wrong-password"))
        assertEquals(AccountResult.Problem.WrongEmailOrPassword, phone.logIn("nobody-$email", password))
    }

    @Test
    fun anEmailThatIsTakenIsRefusedAndThePhoneKeepsItsId() = runForReal {
        phone.createAccount(email, password)
        phone.logOut()
        val id = now.userId
        assertEquals(AccountResult.Problem.EmailTaken, phone.createAccount(email, "another-password"))
        assertEquals(SignIn.Done(id, account = null), now)
    }

    @Test
    fun badEmailsAndShortPasswordsAreExplained() = runForReal {
        assertEquals(AccountResult.Problem.EmailInvalid, phone.createAccount("not an email", password))
        assertEquals(AccountResult.Problem.PasswordTooWeak, phone.createAccount(email, "123"))
    }

    @Test
    fun aNewGoogleAccountKeepsTheIdAndIsVerified() = runForReal {
        val id = now.userId
        assertEquals(AccountResult.Done, phone.continueWithGoogle(googleProof))
        assertEquals(SignIn.Done(id, Account(email, isConfirmed = true, hasPassword = false)), now)
    }

    @Test
    fun aGoogleAccountThatIsTakenLogsInToIt() = runForReal {
        phone.continueWithGoogle(googleProof)
        val id = now.userId
        phone.logOut()
        assertEquals(AccountResult.Done, phone.continueWithGoogle(googleProof))
        assertEquals(id, now.userId)
    }

    @Test
    fun googleOpensTheAccountMadeWithTheSameEmail() = runForReal {
        val id = createConfirmedAccount()
        phone.logOut()
        assertEquals(AccountResult.Done, phone.continueWithGoogle(googleProof))
        assertEquals(id, now.userId)
        phone.logOut()
        assertEquals("the password still works too", AccountResult.Done, phone.logIn(email, password))
    }

    @Test
    fun askingForANewPasswordNeverSaysWhoHasAnAccount() = runForReal {
        assertEquals(AccountResult.Done, phone.sendPasswordReset("nobody-$email"))
    }

    @Test
    fun anEventForVerifiedAccountsOpensOnceTheEmailIsConfirmed() = runForReal {
        val event = createEventAsSomeoneElse()
        saveProfile()
        assertFalse("without an account", canJoin(event))
        phone.createAccount(email, password)
        assertFalse("before confirming", canJoin(event))
        firebase.openConfirmationEmail(email)
        phone.signIn()
        phone.state.first { it.isVerified }
        assertTrue("after confirming", canJoin(event))
    }

    @Test
    fun anEventForVerifiedAccountsOpensToGoogleRightAway() = runForReal {
        val event = createEventAsSomeoneElse()
        saveProfile()
        phone.continueWithGoogle(googleProof)
        assertTrue(canJoin(event))
    }

    @Test
    fun somethingSavedRightAfterSwitchingIsNotLost() = runForReal {
        createConfirmedAccount()
        saveProfile()
        phone.logOut()
        saveProfile()
        val moving = (phone.logIn(email, password) as AccountResult.Moves).moving
        phone.logIn(email, password, agreedTo = moving)
        database.users.document(now.userId).update("wantsNotifications", false).await()
        phone.logOut()
        saveProfile()
    }

    // Fixing a typing mistake in the email

    private val mistyped = "typo-$email"

    @Test
    fun aMistypedEmailIsReplacedAndTheIdStays() = runForReal {
        val id = now.userId
        phone.createAccount(mistyped, password)
        assertEquals(AccountResult.Done, phone.changeEmail(email, password))
        assertEquals(SignIn.Done(id, Account(email, isConfirmed = false)), now)

        firebase.openConfirmationEmail(email)
        phone.signIn()
        phone.state.first { it.isVerified }
        phone.logOut()
        assertEquals("the wrong one no longer works", AccountResult.Problem.WrongEmailOrPassword, phone.logIn(mistyped, password))
        assertEquals(AccountResult.Done, phone.logIn(email, password))
        assertEquals(id, now.userId)
    }

    @Test
    fun aWrongPasswordLeavesTheEmailAsItWas() = runForReal {
        phone.createAccount(mistyped, password)
        val before = now
        assertEquals(AccountResult.Problem.WrongEmailOrPassword, phone.changeEmail(email, "wrong-password"))
        assertEquals(before, now)
    }

    @Test
    fun anEmailThatCannotBeUsedLeavesTheOldOne() = runForReal {
        phone.createAccount(mistyped, password)
        val before = now
        assertEquals(AccountResult.Problem.EmailInvalid, phone.changeEmail("not an email", password))
        assertEquals(before, now)
        assertEquals("the password still works", AccountResult.Done, phone.changeEmail(email, password))
    }

    @Test
    fun aTakenEmailCanBeLoggedInToAndEverythingMoves() = runForReal {
        val accountId = createConfirmedAccount()
        phone.logOut()
        saveProfile()
        phone.createAccount(mistyped, password)
        val before = now
        assertEquals(AccountResult.Problem.EmailTaken, phone.changeEmail(email, password))
        assertEquals(before, now)

        val moving = (phone.logIn(email, password) as AccountResult.Moves).moving
        assertEquals(AccountResult.Done, phone.logIn(email, password, agreedTo = moving))
        assertEquals(accountId, now.userId)
        assertTrue(database.users.document(accountId).get().await().exists())
    }

    @Test
    fun googleReplacesAnEmailThatWasNeverConfirmed() = runForReal {
        val id = now.userId
        phone.createAccount(mistyped, password)
        assertEquals(AccountResult.Done, phone.continueWithGoogle(googleProof))
        assertEquals(SignIn.Done(id, Account(email, isConfirmed = true, hasPassword = false)), now)
    }

    // Deleting

    private fun profiles() = ProfileRepository(database, phone, DraftStore(folder.root))

    @Test
    fun deletingWithTheWrongPasswordDeletesNothing() = runForReal {
        createConfirmedAccount()
        saveProfile()
        val before = now
        assertEquals(AccountResult.Problem.WrongEmailOrPassword, profiles().delete(Proof.Password("wrong-password")))
        assertEquals(before, now)
        assertTrue(database.users.document(now.userId).get().await().exists())
    }

    @Test
    fun aDeletedAccountIsGoneAndItsEmailIsFree() = runForReal {
        val id = createConfirmedAccount()
        assertEquals(Saving.Done, profiles().save(Details("Ana", email)))
        assertEquals(AccountResult.Done, profiles().delete(Proof.Password(password)))
        assertNotEquals(id, now.userId)
        assertEquals(null, now.account)
        assertEquals(AccountResult.Problem.WrongEmailOrPassword, phone.logIn(email, password))
        assertEquals(AccountResult.Done, phone.createAccount(email, password))
    }

    @Test
    fun aGoogleAccountIsDeletedByPickingItAgain() = runForReal {
        phone.continueWithGoogle(googleProof)
        val id = now.userId
        val someoneElse = """{"sub": "${UUID.randomUUID()}", "email": "ben-$email", "email_verified": true}"""
        assertEquals(AccountResult.Problem.WrongEmailOrPassword, profiles().delete(Proof.Google(someoneElse)))
        assertEquals(AccountResult.Done, profiles().delete(Proof.Google(googleProof)))
        assertNotEquals(id, now.userId)
    }

    @Test
    fun deletingWithoutAnAccountGivesThePhoneANewId() = runForReal {
        val id = now.userId
        saveProfile()
        assertEquals(AccountResult.Done, profiles().delete())
        assertNotEquals(id, now.userId)
    }

    // The database, the way the rules want it

    private suspend fun saveProfile() {
        val profile = mapOf(
            "name" to "Ana", "email" to email, "phone" to null, "wantsNotifications" to true,
            "createdAt" to FieldValue.serverTimestamp(),
        )
        database.users.document(now.userId).set(profile).await()
    }

    private suspend fun createEventAsSomeoneElse(): String {
        // Only someone with an account can log out, and then the phone starts over as a new person.
        phone.createAccount("olga-$email", password)
        return createEvent(verifiedOnly = true).also { phone.logOut() }
    }

    private suspend fun createEvent(verifiedOnly: Boolean): String {
        saveProfile()
        fun later(days: Long) = Date.from(Instant.now() + Duration.ofDays(days))
        val event = database.events.document()
        event.set(
            mapOf(
                "name" to "Learn to swim", "description" to "", "place" to "Rec centre",
                "startsAt" to later(10), "endsAt" to null, "repeatsWeekly" to false, "priceCents" to 0,
                "ownerId" to now.userId, "ownerName" to "Ana", "organizerIds" to listOf(now.userId),
                "inviteOnly" to false, "verifiedOnly" to verifiedOnly,
                "registrationOpensAt" to later(-1), "registrationClosesAt" to later(1),
                "spots" to 20, "waitingListLimit" to null, "needsLocation" to false, "answerDays" to 3,
                "waitingCount" to 0, "takenSpots" to 0, "drawnAt" to null, "drawnFrom" to 0, "drawnNames" to 0,
                "hasPoster" to false, "removed" to false, "createdAt" to FieldValue.serverTimestamp(),
            ),
        ).await()
        return event.id
    }

    private suspend fun canJoin(eventId: String): Boolean {
        val entry = mapOf(
            "userId" to now.userId, "eventId" to eventId, "name" to "Ana", "email" to email,
            "status" to "WAITING", "joinedAt" to FieldValue.serverTimestamp(), "location" to null,
            "selectedAt" to null, "answeredAt" to null, "cancelledBy" to null,
            "seenDrawAt" to null,
        )
        return try {
            database.firestore.runBatch { batch ->
                batch.set(database.entry(eventId, now.userId), entry)
                batch.update(database.events.document(eventId), "waitingCount", FieldValue.increment(1))
            }.await()
            true
        } catch (refused: FirebaseFirestoreException) {
            if (refused.code != FirebaseFirestoreException.Code.PERMISSION_DENIED) fail("Unexpected: $refused")
            false
        }
    }
}
