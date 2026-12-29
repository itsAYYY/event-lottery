package io.github.itsayyy.eventlottery.profile

import com.google.firebase.firestore.Source
import com.google.firebase.firestore.toObject
import io.github.itsayyy.eventlottery.PretendFirebase
import io.github.itsayyy.eventlottery.alerts.Person
import io.github.itsayyy.eventlottery.alerts.givenEntry
import io.github.itsayyy.eventlottery.alerts.myAlerts
import io.github.itsayyy.eventlottery.alerts.now
import io.github.itsayyy.eventlottery.alerts.personCalled
import io.github.itsayyy.eventlottery.alerts.swim
import io.github.itsayyy.eventlottery.data.AlertKind
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.data.Invite
import io.github.itsayyy.eventlottery.data.InviteKind
import io.github.itsayyy.eventlottery.data.InviteStatus
import io.github.itsayyy.eventlottery.finding.saved
import io.github.itsayyy.eventlottery.organizing.DraftStore
import io.github.itsayyy.eventlottery.organizing.HandoverAnswer
import io.github.itsayyy.eventlottery.organizing.HandoverPlan
import io.github.itsayyy.eventlottery.organizing.HandoverRepository
import io.github.itsayyy.eventlottery.runForReal
import java.time.Duration
import kotlinx.coroutines.tasks.await
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Olga deletes her profile. She owns the swimming lessons, and Omar helps. */
@RunWith(RobolectricTestRunner::class)
class DeletingWithEventsTest {
    @get:Rule
    val firebase = PretendFirebase()

    @get:Rule
    val folder = TemporaryFolder()

    private val withOmar = swim.copy(organizerIds = listOf("olga", "omar"))
    private val askOmar = HandoverPlan(listOf("omar"), hoursEach = 24, askText = "Can you take over?", refusedText = "It was taken down.")

    private fun PretendFirebase.Phone.profile() = ProfileRepository(database, account, DraftStore(folder.root))

    private suspend fun PretendFirebase.Phone.event(id: String = "swim"): Event =
        database.events.document(id).get(Source.SERVER).await().toObject<Event>()!!

    private suspend fun PretendFirebase.Phone.hasProfile(): Boolean {
        firebase.given("admins/$userId", emptyMap<String, Any>())
        return database.users.document("olga").get(Source.SERVER).await().exists()
    }

    @Test
    fun everyEventNeedsAPlanFirst() = runForReal {
        firebase.given("events/swim", withOmar)
        firebase.given("events/chess", swim.copy(id = "chess"))
        val olga = firebase.personCalled("Olga")
        val result = olga.profile().delete(plans = mapOf("chess" to EventPlan.TakeDown("Sorry.")))
        assertEquals(AccountResult.EventsNeedPlans(setOf("swim")), result)
        assertFalse(olga.event("chess").removed)
        assertTrue(firebase.phoneOf("amir").hasProfile())
    }

    @Test
    fun theyCanSeeWhichEventsAndWhoHelps() = runForReal {
        firebase.given("events/swim", withOmar)
        val accepted = Invite("omar", "swim", "Learn to swim", "Omar", InviteKind.CO_ORGANIZER, InviteStatus.ACCEPTED, "olga", now.saved(), now.saved())
        firebase.given("events/swim/invites/omar", accepted)
        firebase.given("events/gone", swim.copy(id = "gone", removed = true))
        val found = firebase.personCalled("Olga").profile().eventsToDecide() as OwnEvents.Found
        assertEquals(listOf("swim" to listOf(Person("omar", "Omar"))), found.events.map { it.event.id to it.coOrganizers })
    }

    @Test
    fun takingItDownTellsEveryoneBeforeTheProfileIsGone() = runForReal {
        firebase.given("events/swim", withOmar)
        firebase.givenEntry("Ana")
        val olga = firebase.personCalled("Olga")
        assertEquals(AccountResult.Done, olga.profile().delete(plans = mapOf("swim" to EventPlan.TakeDown("Sorry."))))

        val alert = firebase.phoneOf("ana").myAlerts().single()
        assertEquals(AlertKind.EVENT_REMOVED to "Sorry.", alert.kind to alert.text)
        assertTrue(firebase.phoneOf("omar").event().removed)
        assertFalse(firebase.phoneOf("amir").hasProfile())
        assertNotEquals("olga", (olga.account.state.value as SignIn.Done).userId)
    }

    @Test
    fun theAskingGoesOnWithoutThem() = runForReal {
        firebase.given("events/swim", withOmar)
        val olga = firebase.personCalled("Olga")
        assertEquals(AccountResult.Done, olga.profile().delete(plans = mapOf("swim" to EventPlan.HandOver(askOmar))))
        assertFalse("the profile is gone right away", firebase.phoneOf("amir").hasProfile())

        val omar = firebase.personCalled("Omar")
        assertEquals(listOf("omar"), omar.event().organizerIds)
        assertEquals(listOf(AlertKind.HANDOVER), omar.myAlerts().map { it.kind })
        assertEquals(HandoverAnswer.NowOwner, HandoverRepository(omar.database, omar.account).accept("swim"))
        assertEquals("omar" to "Omar", omar.event().let { it.ownerId to it.ownerName })
        assertEquals(listOf("omar"), omar.event().organizerIds)
    }

    @Test
    fun aPlanThatNoLongerFitsIsAskedAgain() = runForReal {
        firebase.given("events/swim", withOmar.copy(startsAt = (now + Duration.ofHours(20)).saved(), registrationClosesAt = now.saved()))
        val olga = firebase.personCalled("Olga")
        val plans = mapOf("swim" to EventPlan.HandOver(askOmar))
        assertEquals(AccountResult.EventsNeedPlans(setOf("swim")), olga.profile().delete(plans = plans))
        firebase.given("events/swim", swim)
        assertEquals("Omar stopped helping", AccountResult.EventsNeedPlans(setOf("swim")), olga.profile().delete(plans = plans))
        assertTrue(firebase.phoneOf("amir").hasProfile())
    }

    @Test
    fun eventsThatAreOverStayInPeoplesHistory() = runForReal {
        val lastWeek = (now - Duration.ofDays(7)).saved()
        firebase.given("events/swim", withOmar.copy(startsAt = lastWeek, registrationClosesAt = lastWeek))
        firebase.given("events/chess", swim.copy(id = "chess", ownerId = "omar", organizerIds = listOf("omar", "olga")))
        val olga = firebase.personCalled("Olga")
        assertEquals(AccountResult.Done, olga.profile().delete())
        val omar = firebase.phoneOf("omar")
        assertFalse(omar.event().removed)
        assertEquals("she stops helping", listOf("omar"), omar.event("chess").organizerIds)
    }

    @Test
    fun theLastOrganizerOfAnEventWithoutAnOwnerHasToChooseToo() = runForReal {
        firebase.given("events/swim", swim.copy(ownerId = "gone", organizerIds = listOf("olga")))
        val olga = firebase.personCalled("Olga")
        assertEquals(AccountResult.EventsNeedPlans(setOf("swim")), olga.profile().delete())
        assertEquals(AccountResult.Done, olga.profile().delete(plans = mapOf("swim" to EventPlan.TakeDown("Sorry."))))
    }
}
