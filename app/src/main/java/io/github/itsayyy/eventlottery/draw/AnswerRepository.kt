package io.github.itsayyy.eventlottery.draw

import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Transaction
import com.google.firebase.firestore.toObject
import io.github.itsayyy.eventlottery.data.CancelledBy
import io.github.itsayyy.eventlottery.data.Database
import io.github.itsayyy.eventlottery.data.Entry
import io.github.itsayyy.eventlottery.data.EntryStatus
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.data.freeSpots
import io.github.itsayyy.eventlottery.finding.Problem
import io.github.itsayyy.eventlottery.finding.problem
import io.github.itsayyy.eventlottery.profile.PhoneAccount
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.tasks.await

/** How answering went. Everything except [Saved] left things as they were. */
enum class AnswerResult {
    /** It's saved, now or already before. */
    Saved,

    /** The time to answer is over. */
    TooLate,

    /** They weren't picked, or the organizer has given their spot away. */
    NoSpot,

    /** They declined, and someone else has their spot now. */
    SpotTaken,

    /** There won't be an event to go to. */
    EventRemoved,
    NoConnection,
    SomethingElse,
}

/**
 * What the person using this phone does with a spot they got. Every answer needs a connection. One that
 * waited on the phone could arrive after the time is over, when they already think they're going.
 */
class AnswerRepository(private val database: Database, private val account: PhoneAccount) {
    suspend fun accept(eventId: String): AnswerResult = answer(eventId, ifRefused = AnswerResult.TooLate) { event, entry, place ->
        when {
            entry.status == EntryStatus.ENROLLED -> AnswerResult.Saved
            entry.status != EntryStatus.SELECTED -> AnswerResult.NoSpot
            event.removed -> AnswerResult.EventRemoved
            else -> {
                update(place, mapOf("status" to EntryStatus.ENROLLED, "answeredAt" to FieldValue.serverTimestamp()))
                AnswerResult.Saved
            }
        }
    }

    /** Gives up a spot, before or after accepting it. It's free for someone else right away. */
    suspend fun decline(eventId: String): AnswerResult = answer(eventId, ifRefused = AnswerResult.SomethingElse) { event, entry, place ->
        when {
            entry.cancelledBy == CancelledBy.ENTRANT -> AnswerResult.Saved
            entry.status != EntryStatus.SELECTED && entry.status != EntryStatus.ENROLLED -> AnswerResult.NoSpot
            else -> {
                update(
                    place,
                    mapOf(
                        "status" to EntryStatus.CANCELLED,
                        "answeredAt" to FieldValue.serverTimestamp(),
                        "cancelledBy" to CancelledBy.ENTRANT,
                    ),
                )
                changeTakenSpots(event, by = -1)
                AnswerResult.Saved
            }
        }
    }

    /** Goes back to the moment before they answered. They have as much time left as they would have had. */
    suspend fun undo(eventId: String): AnswerResult = answer(eventId, ifRefused = AnswerResult.TooLate) { event, entry, place ->
        when {
            entry.status == EntryStatus.SELECTED -> AnswerResult.Saved
            entry.status == EntryStatus.ENROLLED -> {
                update(place, mapOf("status" to EntryStatus.SELECTED, "answeredAt" to null))
                AnswerResult.Saved
            }
            entry.cancelledBy != CancelledBy.ENTRANT -> AnswerResult.NoSpot
            event.freeSpots <= 0 -> AnswerResult.SpotTaken
            else -> {
                update(place, mapOf("status" to EntryStatus.SELECTED, "answeredAt" to null, "cancelledBy" to null))
                changeTakenSpots(event, by = 1)
                AnswerResult.Saved
            }
        }
    }

    // Counted by the database, because other people can answer at the same moment.
    private fun Transaction.changeTakenSpots(event: Event, by: Long) =
        update(database.events.document(event.id), "takenSpots", FieldValue.increment(by))

    /**
     * Looks up the event and the person's entry, and saves [change] together with them.
     *
     * The phone's own clock is never asked if there's still time, because it can be wrong. The database
     * decides, and [ifRefused] is what it means when everything else was fine and it still says no.
     */
    private suspend fun answer(
        eventId: String,
        ifRefused: AnswerResult,
        change: Transaction.(Event, Entry, DocumentReference) -> AnswerResult,
    ): AnswerResult {
        val place = database.entry(eventId, account.userId.first())
        return try {
            tryAgainWhenRefused {
                database.firestore.runTransaction { transaction ->
                    val entry = transaction.get(place).toObject<Entry>()
                    val event = transaction.get(database.events.document(eventId)).toObject<Event>()
                    if (entry == null || event == null) AnswerResult.NoSpot else transaction.change(event, entry, place)
                }.await()
            }
        } catch (failure: FirebaseFirestoreException) {
            when (failure.problem) {
                Problem.NoConnection -> AnswerResult.NoConnection
                Problem.NotAllowed -> ifRefused
                Problem.SomethingElse -> AnswerResult.SomethingElse
            }
        }
    }
}
