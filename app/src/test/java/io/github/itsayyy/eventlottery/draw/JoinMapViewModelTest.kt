package io.github.itsayyy.eventlottery.draw

import io.github.itsayyy.eventlottery.data.Entry
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.Problem
import io.github.itsayyy.eventlottery.finding.openEvent
import io.github.itsayyy.eventlottery.profile.SignIn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class JoinMapViewModelTest {
    private val swimming = openEvent()
    private val ana = entryOf("Ana")
    private val event = MutableStateFlow<Live<Event?>>(Live.Here(swimming))
    private val people = MutableStateFlow<Live<List<Entry>>>(Live.Here(listOf(ana)))

    @Before
    fun useTheTestsOwnTime() = Dispatchers.setMain(StandardTestDispatcher())

    @After
    fun stopUsingIt() = Dispatchers.resetMain()

    private fun TestScope.shown(): Live<JoinPlaces> {
        val model = JoinMapViewModel(event, people, MutableStateFlow(SignIn.Done("olga")), signInAgain = {})
        backgroundScope.launch { model.state.collect {} }
        runCurrent()
        return model.state.value
    }

    @Test
    fun theMapHasTheEventAndWhoSharedAPlace() = runTest { assertEquals(Live.Here(JoinPlaces(swimming, listOf(ana))), shown()) }

    @Test
    fun whatThePhoneSavedEarlierIsNotEnough() = runTest {
        people.value = Live.Here(listOf(ana), isOld = true)
        assertEquals(Live.Failed(Problem.NoConnection), shown())
    }

    @Test
    fun peopleThatWillNotLoadAreAProblem() = runTest {
        people.value = Live.Failed(Problem.NotAllowed)
        assertEquals(Live.Failed(Problem.NotAllowed), shown())
    }

    @Test
    fun anEventThatIsGoneWillNotLoad() = runTest {
        event.value = Live.Here(null)
        assertEquals(Live.Failed(Problem.SomethingElse), shown())
    }
}
