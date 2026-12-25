package io.github.itsayyy.eventlottery.profile

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PhoneAccountTest {
    private val offline = SignIn.Failed(SignIn.Reason.NoConnection)

    private fun TestScope.accountWith(service: SignInService) = PhoneAccount(service, backgroundScope)

    @Test
    fun firstOpenGivesThePhoneAnId() = runTest {
        val account = accountWith(PretendSignIn(answers = arrayOf(SignIn.Done("ana"))))
        account.signIn()
        runCurrent()
        assertEquals(SignIn.Done("ana"), account.state.value)
    }

    @Test
    fun laterOpensKeepTheIdWithoutAskingAgain() = runTest {
        val service = PretendSignIn(savedUserId = "ana")
        val account = accountWith(service)
        assertEquals(SignIn.Done("ana"), account.state.value)
        account.signIn()
        runCurrent()
        assertEquals(0, service.requests)
    }

    @Test
    fun noConnectionIsReported() = runTest {
        val account = accountWith(PretendSignIn(answers = arrayOf(offline)))
        account.signIn()
        runCurrent()
        assertEquals(offline, account.state.value)
    }

    @Test
    fun tryingAgainAfterAFailureWorks() = runTest {
        val account = accountWith(PretendSignIn(answers = arrayOf(offline, SignIn.Done("ana"))))
        account.signIn()
        runCurrent()
        account.signIn()
        assertEquals(SignIn.Working, account.state.value)
        runCurrent()
        assertEquals(SignIn.Done("ana"), account.state.value)
    }

    @Test
    fun askingTwiceAtOnceSignsInOnce() = runTest {
        val service = PretendSignIn().apply { ready = CompletableDeferred() }
        val account = accountWith(service)
        account.signIn()
        runCurrent()
        account.signIn()
        runCurrent()
        assertEquals(1, service.requests)
    }

    @Test
    fun theIdArrivesOnceSigningInSucceeds() = runTest {
        val account = accountWith(PretendSignIn(answers = arrayOf(offline, SignIn.Done("ana"))))
        account.signIn()
        runCurrent()
        account.signIn()
        assertEquals("ana", account.userId.first())
    }
}
