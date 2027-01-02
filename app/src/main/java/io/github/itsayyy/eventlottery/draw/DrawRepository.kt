package io.github.itsayyy.eventlottery.draw

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.toObject
import com.google.firebase.firestore.toObjects
import io.github.itsayyy.eventlottery.data.CancelledBy
import io.github.itsayyy.eventlottery.data.Database
import io.github.itsayyy.eventlottery.data.Entry
import io.github.itsayyy.eventlottery.data.EntryStatus
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.data.answerDeadline
import io.github.itsayyy.eventlottery.data.freeSpots
import io.github.itsayyy.eventlottery.finding.Problem
import io.github.itsayyy.eventlottery.finding.problem
import java.security.SecureRandom
import java.time.Clock
import java.time.Instant
import kotlin.random.Random
import kotlin.random.asKotlinRandom
import kotlinx.coroutines.tasks.await

/** What came of drawing names. */
sealed interface DrawOutcome {
    /** The people who were picked, in the order their names came out. */
    data class Drawn(val picked: List<Entry>) : DrawOutcome

    data object NobodyWaiting : DrawOutcome

    data object NoFreeSpots : DrawOutcome

    /** Nobody was picked. A draw is saved completely or not at all. */
    data class Failed(val why: Problem) : DrawOutcome
}

/** Picks [howMany] at random, or everyone when there are fewer. Everyone has the same chance. */
internal fun <T> List<T>.pickAtRandom(howMany: Int, random: Random): List<T> = shuffled(random).take(howMany)

/** Whether the time to accept a spot is over. The last moment still counts, like in the database rules. */
internal fun Event.isTooLate(entry: Entry, now: Instant): Boolean = answerDeadline(entry)?.let { now > it } ?: false

/** Draws names for an event. The random numbers can't be predicted, so nobody can work out who is next. */
class DrawRepository(
    private val database: Database,
    private val random: Random = SecureRandom().asKotlinRandom(),
    private val clock: Clock = Clock.systemUTC(),
) {
    /**
     * Fills the event's free spots with people from its waiting list. The first time that's all of them.
     * After that it draws replacements for people who declined, were cancelled or didn't answer in time.
     *
     * Needs a connection, and only works for organizers once joining has closed. The database rules check both.
     */
    suspend fun drawNames(eventId: String): DrawOutcome = try {
        freeUnansweredSpots(eventId)
        // The rules refuse the whole draw if someone who was picked has just left. A new list won't have them.
        tryAgainWhenRefused { fillFreeSpots(eventId) }
    } catch (failure: FirebaseFirestoreException) {
        DrawOutcome.Failed(failure.problem)
    }

    /** Nothing happens by itself when someone's time runs out, so this is when they lose their spot. */
    private suspend fun freeUnansweredSpots(eventId: String) {
        try {
            tryAgainWhenRefused {
                val selected = peopleWho(EntryStatus.SELECTED, eventId)
                if (selected.isEmpty()) return@tryAgainWhenRefused
                cancelUnanswered(eventId, selected)
            }
        } catch (refusal: FirebaseFirestoreException) {
            // This phone's clock can be ahead. Then the database knows that someone still has time, and the
            // draw goes on with the spots that really are free.
            if (refusal.problem != Problem.NotAllowed) throw refusal
        }
    }

    private suspend fun cancelUnanswered(eventId: String, selected: List<Entry>) {
        val eventDocument = database.events.document(eventId)
        database.firestore.runTransaction { transaction ->
            val event = checkNotNull(transaction.get(eventDocument).toObject<Event>()) { "There is no event $eventId" }
            val tooLate = selected.filter { event.isTooLate(it, clock.instant()) }
            if (tooLate.isEmpty()) return@runTransaction
            tooLate.forEach { entry ->
                transaction.update(
                    database.entry(eventId, entry.userId),
                    mapOf("status" to EntryStatus.CANCELLED, "cancelledBy" to CancelledBy.NO_ANSWER),
                )
            }
            transaction.update(eventDocument, "takenSpots", event.takenSpots - tooLate.size)
        }.await()
    }

    /**
     * A transaction can't search, so lists like this come first. They have to be the server's, because the
     * ones saved on the phone can still have people who left.
     */
    private suspend fun peopleWho(status: EntryStatus, eventId: String): List<Entry> =
        database.entries(eventId).whereEqualTo("status", status).get(Source.SERVER).await().toObjects<Entry>()

    private suspend fun fillFreeSpots(eventId: String): DrawOutcome {
        val waiting = peopleWho(EntryStatus.WAITING, eventId)
        if (waiting.isEmpty()) return DrawOutcome.NobodyWaiting

        val eventDocument = database.events.document(eventId)
        // If another organizer draws at the same time, this starts over with the spots that are left.
        return database.firestore.runTransaction<DrawOutcome> { transaction ->
            val event = checkNotNull(transaction.get(eventDocument).toObject<Event>()) { "There is no event $eventId" }
            if (event.freeSpots <= 0) return@runTransaction DrawOutcome.NoFreeSpots

            val picked = waiting.pickAtRandom(event.freeSpots, random)
            picked.forEach { entry ->
                transaction.update(
                    database.entry(eventId, entry.userId),
                    mapOf("status" to EntryStatus.SELECTED, "selectedAt" to FieldValue.serverTimestamp()),
                )
            }
            transaction.update(
                eventDocument,
                mapOf(
                    "waitingCount" to event.waitingCount - picked.size,
                    "takenSpots" to event.takenSpots + picked.size,
                    // Always the latest draw. Everyone who was in it has a new result, picked or not.
                    "drawnAt" to FieldValue.serverTimestamp(),
                    "drawnFrom" to event.waitingCount,
                    "drawnNames" to picked.size,
                ),
            )
            DrawOutcome.Drawn(picked)
        }.await()
    }
}
