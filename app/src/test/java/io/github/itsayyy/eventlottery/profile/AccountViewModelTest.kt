package io.github.itsayyy.eventlottery.profile

import io.github.itsayyy.eventlottery.profile.AccountResult.Problem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AccountViewModelTest {
    private val service = PretendSignIn(savedUserId = "phone")

    @Before
    fun useTheTestsOwnTime() = Dispatchers.setMain(StandardTestDispatcher())

    @After
    fun stopUsingIt() = Dispatchers.resetMain()

    private fun TestScope.model(email: String = "") = AccountViewModel(PhoneAccount(service, backgroundScope), email)

    private fun haveAccount(isConfirmed: Boolean = true) =
        service.accounts.add(PretendSignIn.Saved("ana", "ana@example.com", "secret", isConfirmed))

    @Test
    fun everyMistakeShowsAtOnceAndGoesAwayWhenFixed() = runTest {
        val model = model()
        model.type(email = "ana@", password = "abc", passwordAgain = "abd")
        model.createAccount()
        assertEquals(setOf(AccountMistake.EmailInvalid, AccountMistake.PasswordShort, AccountMistake.PasswordsDiffer), model.form.mistakes)
        model.type(password = "secret", passwordAgain = "secret")
        assertEquals(setOf(AccountMistake.EmailInvalid), model.form.mistakes)
        assertEquals(0, service.accounts.size)
    }

    @Test
    fun creatingAnAccountSendsTheLink() = runTest {
        val model = model()
        model.type("Ana@Example.com ", "secret", "secret")
        model.createAccount()
        model.createAccount()
        runCurrent()
        assertEquals(AccountDone.LinkSent("ana@example.com"), model.form.done)
        assertEquals("a second tap does nothing", 1, service.emailsSent)
    }

    @Test
    fun anEmailWithAnAccountOffersToLogIn() = runTest {
        haveAccount()
        val model = model()
        model.type("ana@example.com", "another", "another")
        model.createAccount()
        runCurrent()
        assertEquals(Problem.EmailTaken, model.form.problem)
        model.type(email = "ana.osei@example.com")
        assertNull("gone once they type something else", model.form.problem)
    }

    @Test
    fun loggingInAsksBeforeAnythingMoves() = runTest {
        haveAccount()
        val agreed = mutableListOf<Moving?>()
        val moving = Moving(name = "Ana", draws = 2)
        service.move = { agreedTo -> agreed += agreedTo; if (agreedTo == null) AccountResult.Moves(moving) else AccountResult.Done }
        val model = model("ana@example.com")
        model.type(password = "secret")
        model.logIn()
        runCurrent()
        assertEquals(moving, model.form.moving)
        assertNull(model.form.done)

        model.moveEverything()
        runCurrent()
        assertEquals(AccountDone.LoggedIn(hasMoved = true), model.form.done)
        assertEquals(listOf(null, moving), agreed)
    }

    @Test
    fun somethingThatChangedMeanwhileIsAskedAgain() = runTest {
        haveAccount()
        val now = Moving(spots = 1)
        service.move = { agreedTo -> if (agreedTo == now) AccountResult.Done else AccountResult.Moves(if (agreedTo == null) Moving(draws = 1) else now) }
        val model = model("ana@example.com")
        model.type(password = "secret")
        model.logIn()
        runCurrent()
        assertEquals(false, model.form.hasChanged)
        model.moveEverything()
        runCurrent()
        assertEquals(now, model.form.moving)
        assertTrue(model.form.hasChanged)
        model.moveEverything()
        runCurrent()
        assertEquals(AccountDone.LoggedIn(hasMoved = true), model.form.done)
    }

    @Test
    fun someoneElsesPhoneStaysAsItWas() = runTest {
        haveAccount()
        service.move = { AccountResult.Moves(Moving(draws = 1)) }
        val model = model("ana@example.com")
        model.type(password = "secret")
        model.logIn()
        runCurrent()
        model.notMyPhone()
        runCurrent()
        assertNull(model.form.moving)
        assertEquals("phone", service.current?.userId)
        assertEquals("what they typed is still there", "secret", model.form.password)
    }

    @Test
    fun googleGoesThroughTheSameQuestion() = runTest {
        haveAccount()
        service.move = { agreedTo -> if (agreedTo == null) AccountResult.Moves(Moving(draws = 1)) else AccountResult.Done }
        val model = model()
        model.continueWithGoogle("ana@example.com")
        runCurrent()
        assertEquals(Moving(draws = 1), model.form.moving)
        model.moveEverything()
        runCurrent()
        assertEquals("ana", service.current?.userId)
    }

    @Test
    fun anEmailThatWasNeverConfirmedCanBeSentAgain() = runTest {
        haveAccount(isConfirmed = false)
        val model = model("ana@example.com")
        model.type(password = "secret")
        model.logIn()
        runCurrent()
        assertEquals(Problem.EmailNotConfirmed, model.form.problem)
        assertEquals(AccountResult.Done, model.sendConfirmationAgain())
        assertEquals(1, service.emailsSent)
    }

    @Test
    fun aForgottenPasswordNeedsAnEmailFirst() = runTest {
        val model = model()
        assertNull(model.forgotPassword())
        assertEquals(setOf(AccountMistake.EmailInvalid), model.form.mistakes)
        model.type(email = "ana@example.com")
        assertEquals(AccountResult.Done, model.forgotPassword())
    }

    @Test
    fun theRightEmailReplacesTheWrongOne() = runTest {
        val model = model()
        model.type("ann@example.com", "secret", "secret")
        model.createAccount()
        runCurrent()
        val fix = model()
        fix.type(email = "ana@example.com", password = "wrong")
        fix.changeEmail()
        runCurrent()
        assertEquals(Problem.WrongEmailOrPassword, fix.form.problem)
        fix.type(password = "secret")
        fix.changeEmail()
        runCurrent()
        assertEquals(AccountDone.LinkSent("ana@example.com"), fix.form.done)
        assertEquals("ana@example.com", service.current?.account?.email)
    }
}
