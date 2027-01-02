package io.github.itsayyy.eventlottery.organizing

import io.github.itsayyy.eventlottery.PretendFirebase
import io.github.itsayyy.eventlottery.alerts.myAlerts
import io.github.itsayyy.eventlottery.alerts.personCalled
import io.github.itsayyy.eventlottery.alerts.swim
import io.github.itsayyy.eventlottery.data.Handover
import io.github.itsayyy.eventlottery.data.Invite
import io.github.itsayyy.eventlottery.data.InviteKind
import io.github.itsayyy.eventlottery.data.InviteStatus
import io.github.itsayyy.eventlottery.finding.EventRepository as FindingEvents
import io.github.itsayyy.eventlottery.finding.saved
import io.github.itsayyy.eventlottery.runForReal
import java.time.Duration
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Olga owns the swimming lessons. Omar, Ana, Ben and Cleo help. */
@RunWith(RobolectricTestRunner::class)
class HandOverViewModelTest {
    @get:Rule
    val firebase = PretendFirebase()

    private val helpers = listOf("Omar", "Ana", "Ben", "Cleo")
    private val event = swim.copy(organizerIds = listOf("olga") + helpers.map { it.lowercase() })
    private val minutes = MutableStateFlow(now)

    @Before
    fun anEventWithCoOrganizers() {
        firebase.given("events/swim", event)
        helpers.forEach {
            val invite = Invite(it.lowercase(), "swim", event.name, it, InviteKind.CO_ORGANIZER, InviteStatus.ACCEPTED, "olga", now.saved(), now.saved())
            firebase.given("events/swim/invites/${it.lowercase()}", invite)
        }
    }

    private fun PretendFirebase.Phone.model() =
        HandOverViewModel("swim", FindingEvents(database).event("swim"), account.userId, minutes, HandoverRepository(database, account))

    private suspend inline fun <reified T : HandOverStage> HandOverViewModel.until(crossinline check: (T) -> Boolean = { true }): T =
        state.first { state -> !state.isBusy && (state.stage as? T)?.let { check(it) } == true }.stage as T

    private suspend fun HandOverViewModel.choose(vararg names: String) = names.forEach { name ->
        val before = until<HandOverStage.Choosing>()
        choose(before.people.single { it.name == name })
        until<HandOverStage.Choosing> { it.chosen != before.chosen }
    }

    /** As if she asked Omar and then Ana, this many hours ago. */
    private fun givenAskedAgo(hours: Long) = firebase.given(
        "handovers/swim",
        Handover("swim", listOf("omar", "ana"), 24, 0, (now - Duration.ofHours(hours)).saved(), "Can you?", "Nobody could.", "one"),
    )

    @Test
    fun peopleAreAskedInTheOrderTheyWereTapped() = runForReal {
        val model = firebase.personCalled("Olga").model()
        model.choose("Ben", "Omar", "Ana")
        assertEquals(listOf("Ben", "Omar", "Ana"), model.until<HandOverStage.Choosing>().chosen.map { it.name })
        assertEquals(24, model.until<HandOverStage.Choosing>().hoursEach)
        model.ask("Can you take over?", "Nobody could.")

        val asking = model.until<HandOverStage.Asking>()

        assertEquals("Ben" to listOf("Omar", "Ana"), asking.now.name to asking.next.map { it.name })
        assertEquals("Can you take over?", firebase.phoneOf("ben").myAlerts().single().text)
        assertEquals(0, firebase.phoneOf("omar").myAlerts().size)
    }

    @Test
    fun tappingSomeoneAgainMovesTheOthersUp() = runForReal {
        val model = firebase.personCalled("Olga").model()
        model.choose("Ben", "Omar", "Ben")
        assertEquals(listOf("Omar"), model.until<HandOverStage.Choosing>().chosen.map { it.name })
    }

    @Test
    fun aFourthOneDoesNotFit() = runForReal {
        val model = firebase.personCalled("Olga").model()
        model.choose("Ben", "Omar", "Ana")
        val choosing = model.until<HandOverStage.Choosing>()
        model.choose(choosing.people.single { it.name == "Cleo" })
        assertEquals(HandOverNote.ThreeIsTheMost, model.state.first { it.note != null }.note)
        assertEquals(3, model.until<HandOverStage.Choosing>().chosen.size)
    }

    @Test
    fun onlyTimesThatFitBeforeTheEventAreOffered() = runForReal {
        firebase.given("events/swim", event.copy(startsAt = (now + Duration.ofHours(30)).saved()))
        val model = firebase.personCalled("Olga").model()
        assertEquals(listOf(1, 6, 12, 24) to 24, model.until<HandOverStage.Choosing>().run { hoursThatFit to hoursEach })

        // With two people there are fifteen hours for each.
        model.choose("Ben", "Omar")
        assertEquals(listOf(1, 6, 12) to 12, model.until<HandOverStage.Choosing>().run { hoursThatFit to hoursEach })

        // Taking someone off brings back the time they started with.
        model.choose("Omar")
        assertEquals(24, model.until<HandOverStage.Choosing>().hoursEach)
    }

    @Test
    fun rightBeforeTheEventThereIsOnlyTimeForOne() = runForReal {
        firebase.given("events/swim", event.copy(startsAt = (now + Duration.ofMinutes(90)).saved()))
        val model = firebase.personCalled("Olga").model()
        model.choose("Ben")
        model.choose(model.until<HandOverStage.Choosing>().people.first { it.name == "Omar" })
        assertEquals(HandOverNote.NoTimeForMore, model.state.first { it.note != null }.note)
    }

    @Test
    fun withLessThanAnHourItIsTooLate() = runForReal {
        firebase.given("events/swim", event.copy(startsAt = (now + Duration.ofMinutes(30)).saved()))
        val model = firebase.personCalled("Olga").model()
        assertFalse(model.until<HandOverStage.TooLate>().hasStarted)
        minutes.value = now + Duration.ofMinutes(31)
        assertTrue(model.until<HandOverStage.TooLate> { it.hasStarted }.hasStarted)
    }

    @Test
    fun withoutCoOrganizersThereIsNobodyToAsk() = runForReal {
        firebase.given("events/swim", swim)
        firebase.personCalled("Olga").model().until<HandOverStage.Nobody>()
    }

    @Test
    fun afterTheFirstOnesTimeTheNextOneIsAsked() = runForReal {
        givenAskedAgo(hours = 2)
        val model = firebase.personCalled("Olga").model()
        assertEquals("Omar" to listOf("Ana"), model.until<HandOverStage.Asking>().run { this.now.name to next.map { it.name } })
        minutes.value = now + Duration.ofHours(23)
        assertEquals("Ana" to emptyList<String>(), model.until<HandOverStage.Asking> { it.now.name == "Ana" }.run { this.now.name to next })
        minutes.value = now + Duration.ofHours(47)
        model.until<HandOverStage.EveryoneSaidNo>()
        model.chooseAgain()
        assertNull(model.until<HandOverStage.Choosing>().stillAsked)
    }

    @Test
    fun choosingAgainSaysWhoIsStillAskedAndCanGoBack() = runForReal {
        givenAskedAgo(hours = 2)
        val model = firebase.personCalled("Olga").model()
        model.until<HandOverStage.Asking>()
        assertFalse(model.back())
        model.chooseAgain()
        assertEquals("Omar", model.until<HandOverStage.Choosing>().stillAsked?.name)
        assertTrue(model.back())
        model.until<HandOverStage.Asking>()
    }

    @Test
    fun askingCanBeStopped() = runForReal {
        givenAskedAgo(hours = 2)
        val model = firebase.personCalled("Olga").model()
        model.until<HandOverStage.Asking>()
        model.stopAsking()
        assertEquals(HandOverNote.NobodyIsAsked, model.state.first { it.note != null }.note)
        model.until<HandOverStage.Choosing>()
    }

    @Test
    fun onceSomeoneSaysYesTheOldOwnerIsACoOrganizerWhoCanStop() = runForReal {
        givenAskedAgo(hours = 2)
        val olga = firebase.personCalled("Olga")
        val model = olga.model()
        model.until<HandOverStage.Asking>()
        assertEquals(HandoverAnswer.NowOwner, firebase.personCalled("Omar").run { HandoverRepository(database, account).accept("swim") })
        assertEquals("Omar", model.until<HandOverStage.TakenOver>().owner)

        model.askToStopHelping(true)
        assertTrue(model.state.first { it.asksToStop }.asksToStop)
        model.stopHelping()

        assertEquals(HandOverNote.NotHelpingAnymore, model.state.first { it.note != null }.note)
        model.until<HandOverStage.NotYours>()
    }

    @Test
    fun aCoOrganizerWhoStoppedIsOffTheList() = runForReal {
        val model = firebase.personCalled("Olga").model()
        model.choose("Ben", "Omar")
        firebase.given("events/swim", event.copy(organizerIds = event.organizerIds - "ben"))
        assertEquals(listOf("Omar"), model.until<HandOverStage.Choosing> { it.people.size == 3 }.chosen.map { it.name })
    }

    @Test
    fun someoneElsesEventCannotBeHandedOver() = runForReal {
        firebase.personCalled("Zoe").model().until<HandOverStage.NotYours>()
    }
}
