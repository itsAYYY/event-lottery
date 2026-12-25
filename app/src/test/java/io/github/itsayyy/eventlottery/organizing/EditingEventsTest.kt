package io.github.itsayyy.eventlottery.organizing

import com.google.firebase.Timestamp
import com.google.firebase.firestore.toObject
import io.github.itsayyy.eventlottery.PretendFirebase
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.runForReal
import kotlinx.coroutines.tasks.await
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class EditingEventsTest {
    @get:Rule
    val firebase = PretendFirebase()

    private val swim = swimDraft.toEvent("olga", "Olga")

    private fun PretendFirebase.Phone.events() = EventRepository(database, account)

    private suspend fun PretendFirebase.Phone.savedSwim(): Event =
        database.events.document("swim").get().await().toObject<Event>()!!

    @Test
    fun everythingAnOrganizerChangesIsSaved() = runForReal {
        firebase.given("events/swim", swim)
        val phone = firebase.phoneOf("olga")

        assertEquals(Saving.Done, phone.events().edit("swim", swimDraft, chessDraft))

        assertEquals(chessDraft, phone.savedSwim().toDraft())
    }

    @Test
    fun twoOrganizersDoNotUndoEachOthersChanges() = runForReal {
        firebase.given("events/swim", swim.copy(organizerIds = listOf("olga", "omar")))
        val olgasPhone = firebase.phoneOf("olga")
        val omarsPhone = firebase.phoneOf("omar")

        olgasPhone.events().edit("swim", swimDraft, swimDraft.copy(place = "Pool"))
        omarsPhone.events().edit("swim", swimDraft, swimDraft.copy(spots = 25))

        assertEquals(swimDraft.copy(place = "Pool", spots = 25), olgasPhone.savedSwim().toDraft())
    }

    @Test
    fun peopleWhoJoinedMeanwhileStayCounted() = runForReal {
        firebase.given("events/swim", swim.copy(waitingCount = 7))
        val phone = firebase.phoneOf("olga")

        phone.events().edit("swim", swimDraft, swimDraft.copy(place = "Pool"))

        assertEquals(7, phone.savedSwim().waitingCount)
    }

    @Test
    fun spotsThatWereTakenMeanwhileAreKept() = runForReal {
        firebase.given("events/swim", swim.copy(takenSpots = 12, drawnAt = Timestamp(now)))
        val phone = firebase.phoneOf("olga")

        val saving = phone.events().edit("swim", swimDraft, swimDraft.copy(spots = 11))

        assertEquals(Saving.Failed(Saving.Reason.EventChanged), saving)
        assertEquals(20, phone.savedSwim().spots)
    }

    @Test
    fun theTimeToAnswerStaysOnceNamesWereDrawnMeanwhile() = runForReal {
        firebase.given("events/swim", swim.copy(drawnAt = Timestamp(now)))

        val saving = firebase.phoneOf("olga").events().edit("swim", swimDraft, swimDraft.copy(answerDays = 5))

        assertEquals(Saving.Failed(Saving.Reason.EventChanged), saving)
    }

    @Test
    fun anEventThatWasRemovedCannotBeChanged() = runForReal {
        firebase.given("events/swim", swim.copy(removed = true))

        val saving = firebase.phoneOf("olga").events().edit("swim", swimDraft, swimDraft.copy(place = "Pool"))

        assertEquals(Saving.Failed(Saving.Reason.EventChanged), saving)
    }

    @Test
    fun someoneWhoDoesNotOrganizeAnEventCannotChangeIt() = runForReal {
        firebase.given("events/swim", swim)
        val phone = firebase.phoneOf("ana")

        val saving = phone.events().edit("swim", swimDraft, swimDraft.copy(place = "My house"))

        assertEquals(Saving.Failed(Saving.Reason.SomethingElse), saving)
        assertEquals("Rec centre", phone.savedSwim().place)
    }
}
