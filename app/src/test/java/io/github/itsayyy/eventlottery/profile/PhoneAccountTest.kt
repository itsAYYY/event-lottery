package io.github.itsayyy.eventlottery.profile

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PhoneAccountTest {
    private val firebase = PretendSignIn()

    private fun TestScope.openedPhone() = PhoneAccount(firebase, backgroundScope).also {
        it.signIn()
        runCurrent()
    }

    private fun savedAccount(email: String = "ana@example.com", isConfirmed: Boolean = true, password: String? = "secret123") {
        firebase.accounts += PretendSignIn.Saved("ana", email, password, isConfirmed)
    }

    private val twoDraws = Moving(name = "Ana", draws = 2)

    /** This phone did something, so nothing moves until they agree. */
    private fun askAbout(moving: Moving) {
        firebase.move = { agreedTo -> if (agreedTo == moving) AccountResult.Done else AccountResult.Moves(moving) }
    }

    private val PhoneAccount.current get() = state.value as SignIn.Done

    // The phone's own ID

    @Test
    fun firstOpenGivesThePhoneAnIdAndNoAccount() = runTest {
        assertEquals(SignIn.Done("phone1", account = null), openedPhone().state.value)
    }

    @Test
    fun laterOpensKeepTheIdWithoutAskingAgain() = runTest {
        val service = PretendSignIn(savedUserId = "ana")
        val phone = PhoneAccount(service, backgroundScope)
        assertEquals(SignIn.Done("ana"), phone.state.value)
        phone.signIn()
        runCurrent()
        assertEquals(0, service.phoneIds)
    }

    @Test
    fun noConnectionIsReportedAndTryingAgainWorks() = runTest {
        firebase.isOnline = false
        val phone = openedPhone()
        assertEquals(SignIn.Failed(SignIn.Reason.NoConnection), phone.state.value)
        firebase.isOnline = true
        phone.signIn()
        assertEquals(SignIn.Working, phone.state.value)
        assertEquals("phone1", phone.userId.first())
    }

    @Test
    fun askingTwiceAtOnceSignsInOnce() = runTest {
        firebase.ready = CompletableDeferred()
        val phone = openedPhone()
        phone.signIn()
        firebase.ready.complete(Unit)
        runCurrent()
        assertEquals(1, firebase.phoneIds)
    }

    // Creating an account

    @Test
    fun creatingAnAccountKeepsTheIdAndAsksToConfirm() = runTest {
        val phone = openedPhone()
        assertEquals(AccountResult.Done, phone.createAccount(" Ana@Example.com ", "secret123"))
        assertEquals(SignIn.Done("phone1", Account("ana@example.com", isConfirmed = false)), phone.state.value)
        assertEquals(1, firebase.emailsSent)
        assertFalse(phone.state.value.isVerified)
    }

    @Test
    fun confirmingTheEmailShowsWhenTheAppComesBack() = runTest {
        val phone = openedPhone()
        phone.createAccount("ana@example.com", "secret123")
        firebase.accounts.single().isConfirmed = true
        phone.signIn()
        runCurrent()
        assertTrue(phone.state.value.isVerified)
        assertEquals("phone1", phone.current.userId)
    }

    @Test
    fun anEmailWithAnAccountCannotBeUsedAgain() = runTest {
        savedAccount()
        val phone = openedPhone()
        assertEquals(AccountResult.Problem.EmailTaken, phone.createAccount("ana@example.com", "other-password"))
        assertEquals(SignIn.Done("phone1", account = null), phone.state.value)
    }

    @Test
    fun aSecondTapCreatesOnlyOneAccount() = runTest {
        val phone = openedPhone()
        firebase.ready = CompletableDeferred()
        val taps = List(2) { async { phone.createAccount("ana@example.com", "secret123") } }
        runCurrent()
        firebase.ready.complete(Unit)
        assertEquals(AccountResult.Done, taps[0].await())
        assertEquals(AccountResult.Done, taps[1].await())
        assertEquals(1, firebase.accounts.size)
    }

    @Test
    fun closingTheScreenHalfwayStillFinishes() = runTest {
        val phone = openedPhone()
        firebase.ready = CompletableDeferred()
        val screen = launch { phone.createAccount("ana@example.com", "secret123") }
        runCurrent()
        screen.cancel()
        firebase.ready.complete(Unit)
        runCurrent()
        assertEquals("ana@example.com", phone.current.account?.email)
    }

    // Logging in

    @Test
    fun loggingInSwitchesToTheOldId() = runTest {
        savedAccount()
        val phone = openedPhone()
        assertEquals(AccountResult.Done, phone.logIn("ANA@example.com", "secret123"))
        assertEquals("ana", phone.userId.first())
    }

    @Test
    fun aWrongPasswordChangesNothing() = runTest {
        savedAccount()
        val phone = openedPhone()
        assertEquals(AccountResult.Problem.WrongEmailOrPassword, phone.logIn("ana@example.com", "wrong"))
        assertEquals("phone1", phone.current.userId)
    }

    @Test
    fun anUnconfirmedEmailCannotLogInAndThePhoneKeepsItsId() = runTest {
        savedAccount(isConfirmed = false)
        val phone = openedPhone()
        assertEquals(AccountResult.Problem.EmailNotConfirmed, phone.logIn("ana@example.com", "secret123"))
        assertEquals("phone1", phone.current.userId)
    }

    @Test
    fun loggingInShowsWhatMovesFirst() = runTest {
        savedAccount()
        askAbout(twoDraws)
        val phone = openedPhone()
        assertEquals(AccountResult.Moves(twoDraws), phone.logIn("ana@example.com", "secret123"))
        assertEquals("phone1", phone.current.userId)
        assertFalse("the account is forgotten when they stop here", firebase.isChecking)
        assertEquals(AccountResult.Done, phone.logIn("ana@example.com", "secret123", agreedTo = twoDraws))
        assertEquals("ana", phone.current.userId)
    }

    @Test
    fun aWrongPasswordShowsNothingAndMovesNothing() = runTest {
        savedAccount()
        firebase.move = { error("Nothing may move") }
        val phone = openedPhone()
        assertEquals(AccountResult.Problem.WrongEmailOrPassword, phone.logIn("ana@example.com", "wrong", agreedTo = twoDraws))
        assertFalse(firebase.isChecking)
    }

    @Test
    fun thePhoneKeepsItsIdWhenMovingStopsHalfway() = runTest {
        savedAccount()
        firebase.move = { AccountResult.Problem.NoConnection }
        val phone = openedPhone()
        assertEquals(AccountResult.Problem.NoConnection, phone.logIn("ana@example.com", "secret123"))
        assertEquals("phone1", phone.current.userId)
    }

    // Google

    @Test
    fun aNewGoogleAccountKeepsTheIdAndIsVerifiedRightAway() = runTest {
        val phone = openedPhone()
        assertEquals(AccountResult.Done, phone.continueWithGoogle("ana@gmail.com"))
        assertEquals("phone1", phone.current.userId)
        assertTrue(phone.state.value.isVerified)
        assertEquals(0, firebase.emailsSent)
    }

    @Test
    fun aGoogleAccountThatIsAlreadyUsedLogsInToIt() = runTest {
        savedAccount("ana@gmail.com", password = null)
        val phone = openedPhone()
        assertEquals(AccountResult.Done, phone.continueWithGoogle("ana@gmail.com"))
        assertEquals("ana", phone.current.userId)
    }

    @Test
    fun aGoogleAccountThatIsAlreadyUsedAlsoAsksFirst() = runTest {
        savedAccount("ana@gmail.com", password = null)
        askAbout(twoDraws)
        val phone = openedPhone()
        assertEquals(AccountResult.Moves(twoDraws), phone.continueWithGoogle("ana@gmail.com"))
        assertEquals("phone1", phone.current.userId)
        phone.continueWithGoogle("ana@gmail.com", agreedTo = twoDraws)
        assertEquals("ana", phone.current.userId)
    }

    // Logging out

    @Test
    fun loggingOutGivesThePhoneANewId() = runTest {
        val phone = openedPhone()
        phone.createAccount("ana@example.com", "secret123")
        phone.logOut()
        assertEquals(SignIn.Done("phone2", account = null), phone.state.value)
    }

    @Test
    fun someoneWithoutAnAccountCannotLogOut() = runTest {
        val phone = openedPhone()
        phone.logOut()
        assertEquals("phone1", phone.current.userId)
        assertNull(phone.current.account)
    }

    // Fixing a typing mistake in the email

    @Test
    fun aMistypedEmailIsReplacedAndTheIdStays() = runTest {
        val phone = openedPhone()
        phone.createAccount("ana@exmaple.com", "secret123")
        assertEquals(AccountResult.Done, phone.changeEmail(" Ana@Example.com ", "secret123"))
        assertEquals(SignIn.Done("phone1", Account("ana@example.com", isConfirmed = false)), phone.state.value)
        assertEquals("one for each address", 2, firebase.emailsSent)
    }

    @Test
    fun typingTheSameEmailSendsItAgain() = runTest {
        val phone = openedPhone()
        phone.createAccount("ana@example.com", "secret123")
        assertEquals(AccountResult.Done, phone.changeEmail("ana@example.com", "secret123"))
        assertEquals(2, firebase.emailsSent)
        assertEquals("ana@example.com", phone.current.account?.email)
    }

    @Test
    fun aConfirmedEmailCannotBeChangedThisWay() = runTest {
        val phone = openedPhone()
        phone.createAccount("ana@example.com", "secret123")
        // The link was opened on a computer, and this phone hasn't noticed yet.
        firebase.accounts.single().isConfirmed = true
        assertEquals(AccountResult.Problem.AlreadyConfirmed, phone.changeEmail("ben@example.com", "secret123"))
        assertEquals(SignIn.Done("phone1", Account("ana@example.com", isConfirmed = true)), phone.state.value)
    }

    @Test
    fun aTakenEmailCanBeLoggedInToInstead() = runTest {
        savedAccount("ana@example.com")
        val phone = openedPhone()
        phone.createAccount("ana@exmaple.com", "secret123")
        assertEquals(AccountResult.Problem.EmailTaken, phone.changeEmail("ana@example.com", "secret123"))
        assertEquals("ana@exmaple.com", phone.current.account?.email)
        assertEquals(AccountResult.Done, phone.logIn("ana@example.com", "secret123"))
        assertEquals("ana", phone.current.userId)
    }

    // Deleting

    private val deleted = mutableListOf<String>()

    private suspend fun PhoneAccount.deleteEverything(proof: Proof?, result: AccountResult = AccountResult.Done) =
        delete(proof) { userId -> result.also { deleted += userId } }

    @Test
    fun deletingWithoutAnAccountStartsOverWithANewId() = runTest {
        val phone = openedPhone()
        assertEquals(AccountResult.Done, phone.deleteEverything(proof = null))
        assertEquals(listOf("phone1"), deleted)
        assertEquals(SignIn.Done("phone2", account = null), phone.state.value)
    }

    @Test
    fun deletingAnAccountNeedsItsPassword() = runTest {
        val phone = openedPhone()
        phone.createAccount("ana@example.com", "secret123")
        assertEquals(AccountResult.Problem.WrongEmailOrPassword, phone.deleteEverything(proof = null))
        assertEquals(AccountResult.Problem.WrongEmailOrPassword, phone.deleteEverything(Proof.Password("wrong")))
        assertEquals(emptyList<String>(), deleted)
        assertEquals(1, firebase.accounts.size)
        assertEquals(AccountResult.Done, phone.deleteEverything(Proof.Password("secret123")))
        assertEquals(0, firebase.accounts.size)
        assertEquals(SignIn.Done("phone2", account = null), phone.state.value)
    }

    @Test
    fun theAccountStaysUntilEverythingElseIsDeleted() = runTest {
        val phone = openedPhone()
        phone.createAccount("ana@example.com", "secret123")
        val result = phone.deleteEverything(Proof.Password("secret123"), AccountResult.Problem.NoConnection)
        assertEquals(AccountResult.Problem.NoConnection, result)
        assertEquals("phone1", phone.current.userId)
        assertEquals(1, firebase.accounts.size)
    }
}
