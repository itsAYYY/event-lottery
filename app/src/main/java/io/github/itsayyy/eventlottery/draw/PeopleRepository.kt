package io.github.itsayyy.eventlottery.draw

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.toObject
import com.google.firebase.firestore.toObjects
import io.github.itsayyy.eventlottery.data.CancelledBy
import io.github.itsayyy.eventlottery.data.Database
import io.github.itsayyy.eventlottery.data.Entry
import io.github.itsayyy.eventlottery.data.EntryStatus
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.Problem
import io.github.itsayyy.eventlottery.finding.live
import io.github.itsayyy.eventlottery.finding.problem
import java.text.Collator
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.tasks.await

/** How cancelling someone went. */
sealed interface CancelResult {
    /** They have no spot any more, or had already lost it. */
    data object Cancelled : CancelResult

    /** They accepted, maybe a second ago. */
    data object AlreadyAccepted : CancelResult

    data class Failed(val why: Problem) : CancelResult
}

/** The people in an event. */
data class EventPeople(
    /** Still in the draw, with whoever joined first at the top. */
    val waiting: List<Entry> = emptyList(),
    /** Picked, but without an answer yet. Whoever has the least time left is at the top. */
    val selected: List<Entry> = emptyList(),
    /** Accepted their spot, by name. Once the spots are filled, this is who to expect. */
    val enrolled: List<Entry> = emptyList(),
    /** Picked, but not going, by name. [Entry.cancelledBy] says why. */
    val cancelled: List<Entry> = emptyList(),
)

/** The people in an event, for its organizers. Every list changes by itself when the database does. */
class PeopleRepository(private val database: Database) {
    /** Everyone who ever joined, in the four lists that organizers see. */
    fun everyone(eventId: String): Flow<Live<EventPeople>> = database.entries(eventId).live { found ->
        val people = found.toObjects<Entry>().groupBy { it.status }
        // Sorted on the phone, so that each list can have its own order without a search index for it.
        EventPeople(
            waiting = people[EntryStatus.WAITING].orEmpty().sortedBy(Entry::joinedAt),
            selected = people[EntryStatus.SELECTED].orEmpty().sortedBy(Entry::selectedAt),
            enrolled = people[EntryStatus.ENROLLED].orEmpty().sortedByName(),
            cancelled = people[EntryStatus.CANCELLED].orEmpty().sortedByName(),
        )
    }

    /**
     * Everyone whose location was saved when they joined, for the map. It doesn't matter if they were picked
     * since. People who joined while the event didn't ask for a location aren't in here.
     */
    fun withLocation(eventId: String): Flow<Live<List<Entry>>> =
        database.entries(eventId).whereNotEqualTo("location", null).live { it.toObjects<Entry>().sortedByName() }

    /**
     * Takes back the spot of someone who was picked but hasn't accepted, so another name can be drawn.
     * Someone who has already accepted keeps theirs.
     */
    suspend fun cancel(eventId: String, userId: String): CancelResult {
        val place = database.entry(eventId, userId)
        return try {
            tryAgainWhenRefused {
                database.firestore.runTransaction { transaction ->
                    when (transaction.get(place).toObject<Entry>()?.status) {
                        EntryStatus.ENROLLED -> CancelResult.AlreadyAccepted
                        EntryStatus.SELECTED -> {
                            transaction.update(
                                place,
                                mapOf("status" to EntryStatus.CANCELLED, "cancelledBy" to CancelledBy.ORGANIZER),
                            )
                            transaction.update(database.events.document(eventId), "takenSpots", FieldValue.increment(-1))
                            CancelResult.Cancelled
                        }
                        EntryStatus.WAITING, EntryStatus.CANCELLED, null -> CancelResult.Cancelled
                    }
                }.await()
            }
        } catch (failure: FirebaseFirestoreException) {
            CancelResult.Failed(failure.problem)
        }
    }
}

/** The way people read an alphabet: capitals make no difference, and É comes with E instead of after Z. */
internal fun List<Entry>.sortedByName(): List<Entry> = sortedWith(compareBy(Collator.getInstance(), Entry::name))
