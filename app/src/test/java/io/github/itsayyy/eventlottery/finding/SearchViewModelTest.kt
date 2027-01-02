package io.github.itsayyy.eventlottery.finding

import androidx.lifecycle.SavedStateHandle
import io.github.itsayyy.eventlottery.data.Entry
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.profile.SignIn
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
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
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class SearchViewModelTest {
    private var signInsAgain = 0

    @Before
    fun useTheTestsOwnTime() = Dispatchers.setMain(StandardTestDispatcher())

    @After
    fun stopUsingIt() = Dispatchers.resetMain()

    /** The screen's ViewModel, with somebody looking at the screen. */
    private fun TestScope.search(
        events: Flow<Live<List<Event>>>,
        zone: ZoneId = ZoneOffset.UTC,
        signIn: Flow<SignIn> = flowOf(SignIn.Done("ana")),
        saved: SavedStateHandle = SavedStateHandle(),
    ): SearchViewModel {
        val model = SearchViewModel(
            publicEvents = events,
            myEntries = flowOf(Live.Here(listOf(Entry("ana", "swim")))),
            minutes = clockFrom(noon).minutes(),
            signIn = signIn,
            signInAgain = { signInsAgain++ },
            zone = zone,
            poster = { flowOf(Live.Here(null)) },
            saved = saved,
        )
        backgroundScope.launch { model.results.collect {} }
        runCurrent()
        return model
    }

    private fun SearchViewModel.found() = (results.value as Live.Here).value

    @Test
    fun typingNarrowsTheResults() = runTest {
        val model = search(flowOf(Live.Here(listOf(openEvent("swim"), openEvent("chess").copy(name = "Chess night")))))
        model.type("chess")
        runCurrent()
        assertEquals("chess", model.typed.value)
        assertEquals(listOf("chess"), model.found().map { it.event.id })
    }

    @Test
    fun fullEventsAndOnesNotOpenYetCanBeFoundButClosedOnesCannot() = runTest {
        val full = openEvent("full").copy(waitingListLimit = 5, waitingCount = 5)
        val soon = openEvent("soon").copy(registrationOpensAt = (noon + Duration.ofHours(1)).saved())
        val closed = openEvent("closed").copy(registrationClosesAt = noon.saved())
        assertEquals(listOf("full", "soon"), search(flowOf(Live.Here(listOf(full, soon, closed)))).found().map { it.event.id })
    }

    @Test
    fun eventsSomeoneJoinedAreMarked() = runTest {
        assertEquals(listOf(ListedEvent(openEvent("swim"), isInDraw = true)), search(flowOf(Live.Here(listOf(openEvent("swim"))))).found())
    }

    @Test
    fun someonesOwnEventsAreMarked() = runTest {
        val found = search(flowOf(Live.Here(listOf(openEvent("chess").copy(ownerId = "ana")))), signIn = flowOf(SignIn.Done("ana"))).found()
        assertEquals(listOf(OrganizerRole.Owner), found.map { it.role })
    }

    @Test
    fun clearingBringsEverythingBack() = runTest {
        val full = openEvent("full").copy(waitingListLimit = 5, waitingCount = 5)
        val model = search(flowOf(Live.Here(listOf(full, openEvent("swim")))))
        model.type("tennis")
        model.filterBy(Filters(stillHasRoom = true))
        model.clear()
        runCurrent()
        assertEquals("", model.typed.value)
        assertEquals(Filters(), model.filters.value)
        assertEquals(listOf("full", "swim"), model.found().map { it.event.id })
    }

    @Test
    fun whatSomeoneTypedAndChoseSurvivesWhenThePhoneClosesTheApp() = runTest {
        val saved = SavedStateHandle()
        search(flowOf(Live.Here(emptyList())), saved = saved).run {
            type("chess")
            filterBy(Filters(daysFree = setOf(DayOfWeek.FRIDAY)))
        }
        val model = search(flowOf(Live.Here(emptyList())), saved = SavedStateHandle(saved.keys().associateWith { saved[it] }))
        assertEquals("chess", model.typed.value)
        assertEquals(Filters(daysFree = setOf(DayOfWeek.FRIDAY)), model.filters.value)
    }

    @Test
    fun withoutAnIdForThePhoneItSaysWhyAndTriesAgain() = runTest {
        val signIn = MutableStateFlow<SignIn>(SignIn.Failed(SignIn.Reason.NoConnection))
        val model = search(flowOf(Live.Here(listOf(openEvent("swim")))), signIn = signIn)
        assertEquals(Live.Failed(Problem.NoConnection), model.results.value)
        model.tryAgain()
        assertEquals(1, signInsAgain)
        signIn.value = SignIn.Done("ana")
        runCurrent()
        assertEquals(listOf("swim"), model.found().map { it.event.id })
    }

    @Test
    fun filtersWorkWithNothingTyped() = runTest {
        val full = openEvent("full").copy(waitingListLimit = 5, waitingCount = 5)
        val model = search(flowOf(Live.Here(listOf(full, openEvent("swim")))))
        model.filterBy(Filters(stillHasRoom = true))
        runCurrent()
        assertEquals(Filters(stillHasRoom = true), model.filters.value)
        assertEquals(listOf("swim"), model.found().map { it.event.id })
    }

    @Test
    fun anEventHasToFitTheFiltersAndTheSearch() = runTest {
        val friday = Instant.parse("2027-01-15T19:00:00Z").saved()
        val saturday = Instant.parse("2027-01-16T19:00:00Z").saved()
        val events = listOf(
            openEvent("friday chess").copy(name = "Chess night", startsAt = friday),
            openEvent("saturday chess").copy(name = "Chess for kids", startsAt = saturday),
            openEvent("friday swim").copy(startsAt = friday),
        )
        val model = search(flowOf(Live.Here(events)))
        model.type("chess")
        model.filterBy(Filters(daysFree = setOf(DayOfWeek.FRIDAY)))
        runCurrent()
        assertEquals(listOf("friday chess"), model.found().map { it.event.id })
    }

    @Test
    fun daysFollowThePhonesTimeZone() = runTest {
        val fridayNight = openEvent("night").copy(startsAt = Instant.parse("2027-01-16T03:00:00Z").saved())
        val model = search(flowOf(Live.Here(listOf(fridayNight))), zone = ZoneOffset.ofHours(-6))
        model.filterBy(Filters(daysFree = setOf(DayOfWeek.FRIDAY)))
        runCurrent()
        assertEquals(listOf("night"), model.found().map { it.event.id })
    }

    @Test
    fun turningTheFiltersOffBringsEverythingBack() = runTest {
        val full = openEvent("full").copy(waitingListLimit = 5, waitingCount = 5)
        val model = search(flowOf(Live.Here(listOf(full, openEvent("swim")))))
        model.filterBy(Filters(stillHasRoom = true))
        runCurrent()
        model.filterBy(Filters())
        runCurrent()
        assertEquals(listOf("full", "swim"), model.found().map { it.event.id })
    }

    @Test
    fun whatSomeoneTypedSurvivesTryingAgain() = runTest {
        val answers = ArrayDeque(listOf(Live.Failed(Problem.SomethingElse), Live.Here(listOf(openEvent("swim"), openEvent("chess").copy(name = "Chess night")))))
        val model = search(flow { emit(answers.removeFirst()) })
        model.type("chess")
        model.tryAgain()
        runCurrent()
        assertEquals(listOf("chess"), model.found().map { it.event.id })
    }

    @Test
    fun filtersSurviveTryingAgain() = runTest {
        val full = openEvent("full").copy(waitingListLimit = 5, waitingCount = 5)
        val answers = ArrayDeque(listOf(Live.Failed(Problem.SomethingElse), Live.Here(listOf(full, openEvent("swim")))))
        val model = search(flow { emit(answers.removeFirst()) })
        model.filterBy(Filters(stillHasRoom = true))
        model.tryAgain()
        runCurrent()
        assertEquals(listOf("swim"), model.found().map { it.event.id })
    }
}
