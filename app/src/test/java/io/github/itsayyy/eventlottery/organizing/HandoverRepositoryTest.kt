package io.github.itsayyy.eventlottery.organizing

import com.google.firebase.firestore.Source
import com.google.firebase.firestore.toObject
import io.github.itsayyy.eventlottery.PretendFirebase
import io.github.itsayyy.eventlottery.alerts.InviteRepository
import io.github.itsayyy.eventlottery.alerts.InviteResult
import io.github.itsayyy.eventlottery.alerts.MyInviteRepository
import io.github.itsayyy.eventlottery.alerts.Person
import io.github.itsayyy.eventlottery.alerts.Sending
import io.github.itsayyy.eventlottery.alerts.givenEntry
import io.github.itsayyy.eventlottery.alerts.myAlerts
import io.github.itsayyy.eventlottery.alerts.myLogLines
import io.github.itsayyy.eventlottery.alerts.now
import io.github.itsayyy.eventlottery.alerts.personCalled
import io.github.itsayyy.eventlottery.alerts.swim
import io.github.itsayyy.eventlottery.data.AlertKind
import io.github.itsayyy.eventlottery.data.Audience
import io.github.itsayyy.eventlottery.data.EntryStatus
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.data.Handover
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.Problem
import io.github.itsayyy.eventlottery.finding.saved
import io.github.itsayyy.eventlottery.runForReal
import java.time.Clock
import java.time.Duration
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.tasks.await
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Olga owns the swimming lessons, and asks Omar and then Ana to take over. Both of them help already. */
@RunWith(RobolectricTestRunner::class)
class HandoverRepositoryTest {
    @get:Rule
    val firebase = PretendFirebase()

    private val event = swim.copy(organizerIds = listOf("olga", "omar", "ana"))
    private val plan = HandoverPlan(listOf("omar", "ana"), hoursEach = 24, askText = "Can you take over?", refusedText = "Nobody could.")

    private fun PretendFirebase.Phone.handovers() = HandoverRepository(database, account)

    private fun PretendFirebase.Phone.check() = HandoverCheck(database, account)

    private suspend fun PretendFirebase.Phone.savedEvent(): Event =
        database.events.document("swim").get(Source.SERVER).await().toObject<Event>()!!

    private suspend fun PretendFirebase.Phone.hasHandover() =
        database.handovers.document("swim").get(Source.SERVER).await().exists()

    private suspend fun PretendFirebase.Phone.alertKinds() = myAlerts().map { it.kind }

    /** As if Olga started it this many hours ago. */
    private fun givenAskedAgo(hours: Long, event: Event = this.event) {
        val askedAt = (now - Duration.ofHours(hours)).saved()
        firebase.given("events/swim", event)
        firebase.given("handovers/swim", Handover("swim", plan.people, 24, 0, askedAt, plan.askText, plan.refusedText, "one"))
    }

    private val withoutOwner = event.copy(organizerIds = listOf("omar", "ana"))

    // Starting

    @Test
    fun onlyTheFirstOneHearsAboutIt() = runForReal {
        firebase.given("events/swim", event)
        val olga = firebase.personCalled("Olga")
        assertEquals(HandoverStart.Asking, olga.handovers().start("swim", plan))

        val alert = firebase.personCalled("Omar").myAlerts().single()
        assertEquals(AlertKind.HANDOVER to "Can you take over?", alert.kind to alert.text)
        val ana = firebase.personCalled("Ana")
        assertEquals(0, ana.myAlerts().size)
        val seen = ana.handovers().handover("swim").first { it != Live.Loading }
        assertEquals("she can't see it either", Live.Failed(Problem.NotAllowed), seen)
        val line = olga.myLogLines().single()
        assertEquals(Triple(AlertKind.HANDOVER, Audience.CO_ORGANIZERS, 2), Triple(line.kind, line.audience, line.recipients))
    }

    @Test
    fun theTimeHasToFitBeforeTheEvent() = runForReal {
        firebase.given("events/swim", event.copy(startsAt = (now + Duration.ofHours(48) + Duration.ofMinutes(5)).saved()))
        val olga = firebase.personCalled("Olga")
        assertEquals(HandoverStart.DoesNotFit, olga.handovers().start("swim", plan.copy(hoursEach = 25)))
        assertFalse(olga.hasHandover())
        assertEquals(HandoverStart.Asking, olga.handovers().start("swim", plan))
    }

    @Test
    fun aWeeklyEventThatIsAlreadyRunningCanGetANewOwner() = runForReal {
        // It took place ten days and three days ago, so the next time is in four days.
        firebase.given("events/swim", event.copy(startsAt = (now - Duration.ofDays(10)).saved(), repeatsWeekly = true))
        val olga = firebase.personCalled("Olga")
        assertEquals(HandoverStart.DoesNotFit, olga.handovers().start("swim", plan.copy(hoursEach = 49)))
        assertEquals(HandoverStart.Asking, olga.handovers().start("swim", plan))
        assertEquals(HandoverAnswer.NowOwner, firebase.personCalled("Omar").handovers().accept("swim"))
    }

    @Test
    fun someoneWhoStoppedHelpingCannotBeAsked() = runForReal {
        firebase.given("events/swim", event.copy(organizerIds = listOf("olga", "ana")))
        assertEquals(HandoverStart.NotCoOrganizers, firebase.personCalled("Olga").handovers().start("swim", plan))
    }

    @Test
    fun onlyTheOwnerCanStartIt() = runForReal {
        firebase.given("events/swim", event)
        val omar = firebase.personCalled("Omar")
        assertEquals(HandoverStart.SomethingElse, omar.handovers().start("swim", plan.copy(people = listOf("ana"))))
    }

    @Test
    fun aRemovedEventCannotBeHandedOver() = runForReal {
        firebase.given("events/swim", event.copy(removed = true))
        assertEquals(HandoverStart.NoEvent, firebase.personCalled("Olga").handovers().start("swim", plan))
    }

    @Test
    fun nobodyOrFourPeopleIsAMistakeInTheApp() {
        listOf(emptyList(), listOf("a", "b", "c", "d")).forEach { people ->
            assertThrows(IllegalArgumentException::class.java) {
                runForReal { firebase.phoneOf("olga${people.size}").handovers().start("swim", plan.copy(people = people)) }
            }
        }
    }

    @Test
    fun theOwnerCanCancelUntilSomeoneAccepts() = runForReal {
        givenAskedAgo(1)
        val olga = firebase.personCalled("Olga")
        val omar = firebase.personCalled("Omar")
        assertEquals(Saving.Done, olga.handovers().cancel("swim"))
        assertEquals(HandoverAnswer.TooLate, omar.handovers().accept("swim"))
        assertEquals("olga", olga.savedEvent().ownerId)
    }

    // Answering

    @Test
    fun whoeverAcceptsIsTheOwnerAndTheOldOneStaysToHelp() = runForReal {
        givenAskedAgo(1)
        val olga = firebase.personCalled("Olga")
        val omar = firebase.personCalled("Omar")
        assertEquals(HandoverAnswer.NowOwner, omar.handovers().accept("swim"))

        val saved = omar.savedEvent()
        assertEquals("omar" to "Omar", saved.ownerId to saved.ownerName)
        assertEquals(listOf("omar", "olga", "ana"), saved.organizerIds)
        assertFalse(omar.hasHandover())
        assertEquals("Olga", omar.handovers().coOrganizers(saved).first().name)

        assertEquals(Saving.Done, olga.handovers().stopHelping("swim"))
        assertEquals(listOf("omar", "ana"), omar.savedEvent().organizerIds)
    }

    @Test
    fun theNewOwnerCanHandItBack() = runForReal {
        givenAskedAgo(1)
        val olga = firebase.personCalled("Olga")
        val omar = firebase.personCalled("Omar")
        omar.handovers().accept("swim")
        assertEquals(HandoverStart.Asking, omar.handovers().start("swim", plan.copy(people = listOf("olga"))))
        assertEquals(HandoverAnswer.NowOwner, olga.handovers().accept("swim"))
        assertEquals("olga", olga.savedEvent().ownerId)
    }

    @Test
    fun aNoAsksTheNextOneRightAway() = runForReal {
        givenAskedAgo(1)
        val omar = firebase.personCalled("Omar")
        val ana = firebase.personCalled("Ana")
        assertEquals(HandoverAnswer.TooLate, ana.handovers().accept("swim"))
        assertEquals(HandoverAnswer.SaidNo, omar.handovers().sayNo("swim"))
        assertEquals(listOf(AlertKind.HANDOVER), ana.alertKinds())
        assertEquals(HandoverAnswer.TooLate, omar.handovers().accept("swim"))
        assertEquals(HandoverAnswer.NowOwner, ana.handovers().accept("swim"))
    }

    @Test
    fun theOwnerHearsWhenEveryoneSaidNo() = runForReal {
        givenAskedAgo(25)
        val olga = firebase.personCalled("Olga")
        val ana = firebase.personCalled("Ana")
        assertEquals(HandoverAnswer.SaidNo, ana.handovers().sayNo("swim"))
        val alert = olga.myAlerts().single()
        assertEquals(AlertKind.HANDOVER_REFUSED to "Nobody could.", alert.kind to alert.text)
        assertFalse(olga.savedEvent().removed)

        olga.check().run()
        assertEquals("only once", 1, olga.myAlerts().size)
        assertFalse(olga.hasHandover())
    }

    @Test
    fun aNewOwnerNeedsAProfile() = runForReal {
        givenAskedAgo(1)
        assertEquals(HandoverAnswer.NoProfile, firebase.phoneOf("omar").handovers().accept("swim"))
    }

    // What the phones notice by themselves

    @Test
    fun theNextOneHearsWhenTimeRunsOut() = runForReal {
        givenAskedAgo(25)
        val omar = firebase.personCalled("Omar")
        val ana = firebase.personCalled("Ana")
        omar.check().run()
        ana.check().run()
        ana.check().run()
        assertEquals(0, omar.myAlerts().size)
        assertEquals("only once", listOf(AlertKind.HANDOVER), ana.alertKinds())
    }

    @Test
    fun theOwnersPhoneNoticesThatNobodyAnswered() = runForReal {
        givenAskedAgo(49)
        val olga = firebase.personCalled("Olga")
        firebase.personCalled("Ana").check().run()
        assertFalse("others leave the event alone", olga.savedEvent().removed)
        olga.check().run()
        assertEquals(listOf(AlertKind.HANDOVER_REFUSED), olga.alertKinds())
        assertFalse(olga.hasHandover())
    }

    @Test
    fun aPhoneWithTheWrongTimeChangesNothing() = runForReal {
        givenAskedAgo(1, event = withoutOwner)
        val omar = firebase.personCalled("Omar")
        val inThreeDays = Clock.offset(Clock.systemUTC(), Duration.ofDays(3))
        HandoverCheck(omar.database, omar.account, clock = inThreeDays).run()
        assertFalse(omar.savedEvent().removed)
    }

    @Test
    fun whenTheEventStartsItGoesAhead() = runForReal {
        val started = withoutOwner.copy(
            registrationClosesAt = (now - Duration.ofHours(2)).saved(),
            startsAt = (now - Duration.ofHours(1)).saved(),
        )
        givenAskedAgo(49, event = started)
        val ana = firebase.personCalled("Ana")
        assertEquals(HandoverAnswer.TooLate, ana.handovers().accept("swim"))
        ana.check().run()
        assertFalse(ana.savedEvent().removed)
        // It's tidied up, so moving the date can't bring the asking back. Only owners can see that there's none.
        firebase.given("events/swim", event.copy(ownerId = "ana", organizerIds = listOf("ana")))
        assertFalse(ana.hasHandover())
    }

    @Test
    fun anEventWithoutAnOwnerComesDownWhenNobodyAnswered() = runForReal {
        givenAskedAgo(49, event = withoutOwner)
        firebase.givenEntry("Ben")
        firebase.givenEntry("Dan", EntryStatus.CANCELLED)
        val ana = firebase.personCalled("Ana")
        val omar = firebase.personCalled("Omar")

        ana.check().run()
        omar.check().run()

        assertTrue(ana.savedEvent().removed)
        val alerts = firebase.phoneOf("ben").myAlerts() + firebase.phoneOf("dan").myAlerts()
        assertEquals(List(2) { AlertKind.EVENT_REMOVED to "Nobody could." }, alerts.map { it.kind to it.text })
    }

    @Test
    fun anEventWithoutAnOwnerComesDownWithTheLastNo() = runForReal {
        givenAskedAgo(25, event = withoutOwner)
        firebase.givenEntry("Ben")
        val ana = firebase.personCalled("Ana")
        assertEquals(HandoverAnswer.SaidNo, ana.handovers().sayNo("swim"))
        assertTrue(ana.savedEvent().removed)
        assertEquals(1, firebase.phoneOf("ben").myAlerts().size)
    }

    @Test
    fun anEventWithoutAnOwnerCanBeTakenOver() = runForReal {
        givenAskedAgo(1, event = withoutOwner)
        val omar = firebase.personCalled("Omar")
        assertEquals(HandoverAnswer.NowOwner, omar.handovers().accept("swim"))
        assertEquals(listOf("omar", "ana"), omar.savedEvent().organizerIds)
    }

    // Names

    @Test
    fun theOwnerSeesWhoCanBeAsked() = runForReal {
        firebase.given("events/swim", swim)
        val olga = firebase.personCalled("Olga")
        val omar = firebase.personCalled("Omar")
        val invited = InviteRepository(olga.database, olga.account).inviteCoOrganizer("swim", Person("omar", "Omar"), "Can you help?")
        assertEquals(InviteResult.Invited, invited)
        MyInviteRepository(omar.database, omar.account).helpOrganize("swim")
        assertEquals(listOf(Person("omar", "Omar")), olga.handovers().coOrganizers(olga.savedEvent()))
    }
}

@RunWith(RobolectricTestRunner::class)
class HandoverWithoutConnectionTest {
    @get:Rule
    val phone = OfflinePhone()

    private val handovers get() = HandoverRepository(phone.database, phone.account)

    @Test
    fun startingSaysThereIsNoConnection() = runForReal {
        val plan = HandoverPlan(listOf("omar"), hoursEach = 1, askText = "Can you?", refusedText = "Nobody.")
        assertEquals(HandoverStart.NoConnection, handovers.start("swim", plan))
    }

    @Test
    fun answeringSaysThereIsNoConnection() = runForReal {
        assertEquals(HandoverAnswer.NoConnection, handovers.accept("swim"))
        assertEquals(HandoverAnswer.NoConnection, handovers.sayNo("swim"))
    }

    @Test
    fun takingDownSaysThereIsNoConnection() = runForReal {
        val result = TakeDownRepository(phone.database, phone.account).takeDown("swim", "Closed.")
        assertEquals(Sending.Failed(Problem.NoConnection), result)
    }
}
