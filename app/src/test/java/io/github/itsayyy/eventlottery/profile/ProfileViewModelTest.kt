package io.github.itsayyy.eventlottery.profile

import io.github.itsayyy.eventlottery.data.Profile
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.Problem
import io.github.itsayyy.eventlottery.organizing.Saving
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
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
class ProfileViewModelTest {
    private val ana = Profile("Ana", "ana@example.com", "7805550100")
    private val profile = MutableStateFlow<Live<Profile?>>(Live.Here(ana))
    private val service = PretendSignIn(savedUserId = "ana")

    @Before
    fun useTheTestsOwnTime() = Dispatchers.setMain(StandardTestDispatcher())

    @After
    fun stopUsingIt() = Dispatchers.resetMain()

    private fun TestScope.model(save: suspend (Details) -> Saving = { error("Nobody saves in this test") }): Pair<ProfileViewModel, PhoneAccount> {
        val account = PhoneAccount(service, backgroundScope)
        val model = ProfileViewModel(account, profile, flowOf(Live.Here(true)), save, saveWantsAlerts = {})
        backgroundScope.launch { model.state.collect {} }
        runCurrent()
        return model to account
    }

    @Test
    fun theFieldsStartWithWhatIsSaved() = runTest {
        val (model) = model()
        assertEquals(Details("Ana", "ana@example.com", "7805550100"), model.state.value.saved)
        assertNull(model.form.typed)
        assertTrue(model.state.value.isAdmin)
    }

    @Test
    fun someoneNewWithAnAccountDoesNotTypeTheirEmailTwice() = runTest {
        profile.value = Live.Here(null)
        val (model, account) = model()
        account.createAccount("ana@example.com", "secret")
        runCurrent()
        assertEquals(Details("", "ana@example.com"), model.state.value.saved)
    }

    @Test
    fun savingShowsEveryMistakeAndJumpsToTheFirst() = runTest {
        val (model) = model()
        model.change(Details("", "ana@", "12"))
        assertEquals("not while they type", emptySet<DetailProblem>(), model.form.mistakes)
        model.save()
        assertEquals(setOf(DetailProblem.NameMissing, DetailProblem.EmailInvalid, DetailProblem.PhoneInvalid), model.form.mistakes)
        assertEquals(1, model.form.jumps)
        model.change(Details("Ana", "ana@", "12"))
        assertEquals("fixed", setOf(DetailProblem.EmailInvalid, DetailProblem.PhoneInvalid), model.form.mistakes)
    }

    @Test
    fun leavingAFieldOnlySaysWhatIsWrongWithThatOne() = runTest {
        val (model) = model()
        model.change(Details("", "ana@", "12"))
        model.leave(DetailField.Email)
        assertEquals(setOf(DetailProblem.EmailInvalid), model.form.mistakes)
        model.leave(DetailField.Name)
        assertEquals("an empty one may still be filled in", setOf(DetailProblem.EmailInvalid), model.form.mistakes)
    }

    @Test
    fun aSecondTapDoesNotSaveTwice() = runTest {
        val saved = mutableListOf<Details>()
        val answer = CompletableDeferred<Saving>()
        val (model) = model(save = { saved += it; answer.await() })
        model.change(Details("Ana Osei", "ana@example.com"))
        model.save()
        model.save()
        runCurrent()
        assertEquals(ProfileSaving.Busy, model.form.saving)
        answer.complete(Saving.Done)
        runCurrent()
        assertEquals(ProfileSaving.Saved, model.form.saving)
        assertEquals(listOf(Details("Ana Osei", "ana@example.com")), saved)
    }

    @Test
    fun whatWasTypedStaysWhenSavingFails() = runTest {
        val (model) = model(save = { Saving.Failed(Saving.Reason.NoConnection) })
        model.change(Details("Ana Osei", "ana@example.com"))
        model.save()
        runCurrent()
        assertEquals(ProfileSaving.NoConnection, model.form.saving)
        assertEquals("Ana Osei", model.form.typed?.name)
    }

    @Test
    fun whatWasTypedGoesAwayWithThePerson() = runTest {
        val (model, account) = model()
        account.createAccount("ana@example.com", "secret")
        model.change(Details("Ana Osei", "ana@example.com"))
        account.logOut()
        runCurrent()
        assertNull(model.form.typed)
    }

    @Test
    fun aPhoneThatNeverGotItsIdSaysSoAndCanTryAgain() = runTest {
        val offline = PretendSignIn().apply { isOnline = false }
        val account = PhoneAccount(offline, backgroundScope)
        val model = ProfileViewModel(account, profile, flowOf(Live.Loading), { Saving.Done }, {})
        backgroundScope.launch { model.state.collect {} }
        account.signIn()
        runCurrent()
        assertEquals(Live.Failed(Problem.NoConnection), model.state.value.profile)
        offline.isOnline = true
        model.tryAgain()
        runCurrent()
        assertEquals(Live.Here(ana), model.state.value.profile)
    }
}
