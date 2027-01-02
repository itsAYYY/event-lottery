package io.github.itsayyy.eventlottery.profile

import io.github.itsayyy.eventlottery.alerts.Person
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.Problem
import io.github.itsayyy.eventlottery.finding.noon
import io.github.itsayyy.eventlottery.finding.openEvent
import io.github.itsayyy.eventlottery.finding.saved
import io.github.itsayyy.eventlottery.organizing.HandOverStage
import java.time.Clock
import java.time.Duration
import java.time.ZoneOffset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Olga deletes her profile. She runs the swimming lessons with Omar and Priya, and chess on her own. */
@OptIn(ExperimentalCoroutinesApi::class)
class DeleteProfileViewModelTest {
    @Before
    fun doEverythingRightAway() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun stopDoingThat() = Dispatchers.resetMain()

    private val omar = Person("omar", "Omar Diaz")
    private val priya = Person("priya", "Priya Raman")
    private val swim = OwnEvent(openEvent("swim").copy(organizerIds = listOf("olga", "omar", "priya")), listOf(omar, priya))
    private val chess = OwnEvent(openEvent("chess").copy(name = "Chess club"), emptyList())

    private var found: OwnEvents = OwnEvents.Found(listOf(swim, chess))
    private var answer: AccountResult = AccountResult.Done
    private val tries = mutableListOf<Pair<Proof?, Map<String, EventPlan>>>()
    private val words = object : HandoverWords {
        override fun takeDown(event: Event) = "${event.name} is off"

        override fun ask(event: Event, hoursEach: Int) = "Take over ${event.name}? $hoursEach hours"

        override fun refused(event: Event) = "Nobody took over ${event.name}"
    }

    private fun model(account: Account? = null) = DeleteProfileViewModel(
        MutableStateFlow(SignIn.Done("olga", account)),
        findEvents = { found },
        delete = { proof, plans ->
            tries += proof to plans
            answer
        },
        clock = Clock.fixed(noon, ZoneOffset.UTC),
    )

    /** Chess comes down, and the swimming lessons go to Omar. */
    private fun DeleteProfileViewModel.decideEverything() {
        takeDown("chess")
        handOver(swim)
        pick(omar)
        keepPicks()
    }

    private val DeleteProfileViewModel.choosing get() = stage() as HandOverStage.Choosing

    @Test
    fun nothingIsDeletedBeforeEveryEventHasAChoice() {
        val model = model()
        model.takeDown("chess")
        assertFalse(model.askToDelete())
        assertFalse(model.state.isAsking)
        model.takeDown("swim")
        assertTrue(model.askToDelete())
        assertTrue(model.state.isAsking)
        assertEquals("not before they say yes", 0, tries.size)
    }

    @Test
    fun theChoicesAreCarriedOutInTheWordsOfTheScreen() {
        val model = model()
        model.takeDown("chess")
        model.handOver(swim)
        model.pick(priya)
        model.pick(omar)
        model.setHours(12)
        model.keepPicks()
        assertNull(model.state.picking)
        assertEquals(EventChoice.HandOver(listOf(priya, omar), 12), model.state.choices["swim"])

        model.askToDelete()
        model.deleteIt(words)
        val (proof, plans) = tries.single()
        assertNull("without an account there's nothing to prove", proof)
        assertEquals(EventPlan.TakeDown("Chess club is off"), plans["chess"])
        val plan = (plans["swim"] as EventPlan.HandOver).to
        assertEquals(listOf("priya", "omar"), plan.people)
        assertEquals(12, plan.hoursEach)
        assertEquals("Take over Learn to swim? 12 hours", plan.askText)
        assertEquals("Nobody took over Learn to swim", plan.refusedText)
        assertTrue(model.state.isGone)
    }

    @Test
    fun goingBackFromPickingChangesNothing() {
        val model = model()
        model.takeDown("swim")
        model.handOver(swim)
        model.pick(omar)
        model.stopPicking()
        assertNull(model.stage())
        assertEquals(EventChoice.TakeDown, model.state.choices["swim"])
    }

    @Test
    fun openingItAgainShowsWhoTheyPickedBefore() {
        val model = model()
        model.decideEverything()
        model.handOver(swim)
        assertEquals(listOf(omar), model.choosing.chosen)
        model.pick(omar)
        assertEquals("a second tap takes them off", emptyList<Person>(), model.choosing.chosen)
    }

    @Test
    fun threePeopleIsTheMost() {
        val people = listOf("a", "b", "c", "d").map { Person(it, it) }
        val busy = OwnEvent(swim.event.copy(organizerIds = listOf("olga") + people.map { it.userId }), people)
        found = OwnEvents.Found(listOf(busy))
        val model = model()
        model.handOver(busy)
        assertEquals(listOf(true, true, true, false), people.map(model::pick))
        assertEquals(people.take(3), model.choosing.chosen)
    }

    @Test
    fun anEventCanOnlyBeHandedOverWhenSomeoneHasTimeToAnswer() {
        val soon = swim.copy(event = swim.event.copy(startsAt = (noon + Duration.ofMinutes(30)).saved()))
        val ownerLeft = OwnEvent(openEvent("yoga").copy(ownerId = "gone", organizerIds = listOf("olga")), listOf(Person("olga", "Olga")))
        assertNull(swim.onlyDown("olga", noon))
        assertEquals(OnlyDown.NobodyHelps, chess.onlyDown("olga", noon))
        assertEquals(OnlyDown.NoTimeLeft, soon.onlyDown("olga", noon))
        assertEquals(OnlyDown.LastOrganizer, ownerLeft.onlyDown("olga", noon))
    }

    @Test
    fun anAccountNeedsItsPassword() {
        answer = AccountResult.Problem.WrongEmailOrPassword
        val model = model(Account("olga@example.com", isConfirmed = true))
        model.decideEverything()
        model.askToDelete()
        assertEquals(DeletingProblem.PasswordMissing, model.state.problem)
        assertFalse(model.state.isAsking)

        model.typePassword("wrong")
        model.askToDelete()
        model.deleteIt(words)
        assertEquals(Proof.Password("wrong"), tries.single().first)
        assertEquals(DeletingProblem.PasswordWrong, model.state.problem)
        assertFalse(model.state.isBusy)
        assertEquals("the choices are still there", 2, model.state.choices.size)
    }

    @Test
    fun someoneWithGooglePicksTheirAccountInstead() {
        answer = AccountResult.Problem.WrongEmailOrPassword
        val model = model(Account("olga@example.com", isConfirmed = true, hasPassword = false))
        model.decideEverything()
        model.askToDelete()
        assertTrue(model.state.isAsking)
        model.deleteIt(words, idToken = "someone else")
        assertEquals(Proof.Google("someone else"), tries.single().first)
        assertEquals(DeletingProblem.OtherGoogleAccount, model.state.problem)
    }

    @Test
    fun anEventThatChangedNeedsAnotherChoice() {
        answer = AccountResult.EventsNeedPlans(setOf("swim"))
        val model = model()
        model.decideEverything()
        // Chess is down by now, and Omar just stopped helping.
        found = OwnEvents.Found(listOf(swim.copy(coOrganizers = listOf(priya))))
        model.deleteIt(words)
        assertEquals(listOf("Learn to swim"), model.state.changed)
        assertEquals(emptyMap<String, EventChoice>(), model.state.choices)
        assertEquals(listOf(listOf(priya)), (model.state.events as Live.Here).value.map { it.coOrganizers })
        assertFalse(model.state.isGone)
        assertFalse(model.state.isBusy)
        model.takeDown("swim")
        assertEquals("choosing again answers it", emptyList<String>(), model.state.changed)
    }

    @Test
    fun withoutAConnectionTheyCanTryAgain() {
        found = OwnEvents.Failed(Problem.NoConnection)
        val model = model()
        assertEquals(Live.Failed(Problem.NoConnection), model.state.events)
        found = OwnEvents.Found(emptyList())
        model.load()
        answer = AccountResult.Problem.NoConnection
        assertTrue("no events means nothing to choose", model.askToDelete())
        model.deleteIt(words)
        assertEquals(DeletingProblem.NoConnection, model.state.problem)
        answer = AccountResult.Done
        model.deleteIt(words)
        assertTrue(model.state.isGone)
    }
}
