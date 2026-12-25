package io.github.itsayyy.eventlottery.organizing

import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.FirebaseFirestoreException.Code
import com.google.firebase.firestore.toObject
import io.github.itsayyy.eventlottery.PretendFirebase
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.data.Registration
import io.github.itsayyy.eventlottery.data.registrationAt
import io.github.itsayyy.eventlottery.runForReal
import java.time.Duration
import kotlinx.coroutines.tasks.await
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class EventRepositoryTest {
    @get:Rule
    val firebase = PretendFirebase()

    private fun PretendFirebase.Phone.events() = EventRepository(database, account)

    private suspend fun PretendFirebase.Phone.eventCalled(id: String): Event? =
        database.events.document(id).get().await().toObject<Event>()

    @Test
    fun aNewEventIsSavedAsItWasFilledIn() = runForReal {
        firebase.given("users/olga", olga)
        val phone = firebase.phoneOf("olga")

        assertEquals(Saving.Done, phone.events().create("swim", swimDraft))

        val saved = phone.eventCalled("swim")!!
        assertNotNull(saved.createdAt)
        assertEquals(swimDraft.toEvent("olga", "Olga").copy(id = "swim", createdAt = saved.createdAt), saved)
    }

    @Test
    fun everyoneElseSeesANewPublicEvent() = runForReal {
        firebase.given("users/olga", olga)
        firebase.phoneOf("olga").events().create("swim", swimDraft)

        val listed = firebase.phoneOf("ana").database.publicEvents().get().await().toObjects(Event::class.java)

        assertEquals(listOf("swim"), listed.map { it.id })
    }

    @Test
    fun aPrivateEventIsHiddenFromEveryoneElse() = runForReal {
        firebase.given("users/olga", olga)
        firebase.phoneOf("olga").events().create("swim", swimDraft.copy(inviteOnly = true))
        val anasPhone = firebase.phoneOf("ana")

        val listed = anasPhone.database.publicEvents().get().await()
        val refusal = runCatching { anasPhone.eventCalled("swim") }.exceptionOrNull()

        assertTrue(listed.isEmpty)
        assertEquals(Code.PERMISSION_DENIED, (refusal as FirebaseFirestoreException).code)
    }

    @Test
    fun organizersStillSeeTheirPrivateEvent() = runForReal {
        firebase.given("users/olga", olga)
        val phone = firebase.phoneOf("olga")
        phone.events().create("swim", swimDraft.copy(inviteOnly = true))

        val organized = phone.database.eventsOrganizedBy("olga").get().await().toObjects(Event::class.java)

        assertEquals(listOf(true), organized.map { it.inviteOnly })
    }

    @Test
    fun theLargestEventTheAppAllowsIsAccepted() = runForReal {
        firebase.given("users/olga", olga)
        val largest = swimDraft.copy(
            name = "é".repeat(EventLimits.NAME_LENGTH),
            description = "é".repeat(EventLimits.DESCRIPTION_LENGTH),
            place = "é".repeat(EventLimits.PLACE_LENGTH),
            endsAt = swimDraft.startsAt!! + Duration.ofHours(2),
            spots = EventLimits.spots.last,
            answerDays = EventLimits.answerDays.last,
        )
        assertEquals(emptySet<DraftProblem>(), largest.problems(now))

        assertEquals(Saving.Done, firebase.phoneOf("olga").events().create("swim", largest))
    }

    @Test
    fun registrationCanCloseTheMomentTheEventStarts() = runForReal {
        firebase.given("users/olga", olga)
        val draft = swimDraft.copy(registrationClosesAt = swimDraft.startsAt)

        assertEquals(Saving.Done, firebase.phoneOf("olga").events().create("swim", draft))
    }

    @Test
    fun aNewEventIsOpenForExactlyThePeriodThatWasChosen() = runForReal {
        firebase.given("users/olga", olga)
        val phone = firebase.phoneOf("olga")
        phone.events().create("swim", swimDraft)

        val saved = phone.eventCalled("swim")!!
        val opens = swimDraft.registrationOpensAt!!
        val closes = swimDraft.registrationClosesAt!!

        assertEquals(Registration.NotOpenYet, saved.registrationAt(opens.minusSeconds(1)))
        assertEquals(Registration.Open, saved.registrationAt(opens))
        assertEquals(Registration.Open, saved.registrationAt(closes.minusSeconds(1)))
        assertEquals(Registration.Closed, saved.registrationAt(closes))
    }

    @Test
    fun aNewEventHasNoWaitingListLimitUnlessOneWasChosen() = runForReal {
        firebase.given("users/olga", olga)
        val phone = firebase.phoneOf("olga")

        phone.events().create("swim", swimDraft)
        phone.events().create("chess", swimDraft.copy(waitingListLimit = 50))

        assertNull(phone.eventCalled("swim")!!.waitingListLimit)
        assertEquals(50, phone.eventCalled("chess")!!.waitingListLimit)
    }

    @Test
    fun aNewEventOnlyAsksForALocationWhenTheOrganizerWantsIt() = runForReal {
        firebase.given("users/olga", olga)
        val phone = firebase.phoneOf("olga")

        phone.events().create("swim", swimDraft)
        phone.events().create("chess", swimDraft.copy(needsLocation = true))

        assertFalse(phone.eventCalled("swim")!!.needsLocation)
        assertTrue(phone.eventCalled("chess")!!.needsLocation)
    }

    @Test
    fun aNewEventIsOpenToEveryAccountUnlessTheOrganizerSaysOtherwise() = runForReal {
        firebase.given("users/olga", olga)
        val phone = firebase.phoneOf("olga")

        phone.events().create("swim", swimDraft)
        phone.events().create("chess", swimDraft.copy(verifiedOnly = true))

        assertFalse(phone.eventCalled("swim")!!.verifiedOnly)
        assertTrue(phone.eventCalled("chess")!!.verifiedOnly)
    }

    @Test
    fun creatingTheSameEventAgainKeepsTheFirstOne() = runForReal {
        firebase.given("users/olga", olga)
        val phone = firebase.phoneOf("olga")
        phone.events().create("swim", swimDraft)
        val first = phone.eventCalled("swim")

        assertEquals(Saving.Done, phone.events().create("swim", swimDraft))

        assertEquals(first, phone.eventCalled("swim"))
    }

    @Test
    fun creatingAnEventNeedsAProfile() = runForReal {
        val phone = firebase.phoneOf("olga")

        assertEquals(Saving.Failed(Saving.Reason.NoProfile), phone.events().create("swim", swimDraft))

        assertFalse(phone.database.events.document("swim").get().await().exists())
    }

    @Test
    fun aRefusalFromTheRulesIsReported() = runForReal {
        firebase.given("users/olga", olga)
        val withoutSpots = swimDraft.copy(spots = 0)

        val saving = firebase.phoneOf("olga").events().create("swim", withoutSpots)

        assertEquals(Saving.Failed(Saving.Reason.SomethingElse), saving)
    }
}
