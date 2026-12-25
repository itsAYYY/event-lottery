package io.github.itsayyy.eventlottery.draw

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.FirebaseFirestoreException.Code
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.toObject
import com.google.firebase.firestore.toObjects
import io.github.itsayyy.eventlottery.data.Database
import io.github.itsayyy.eventlottery.data.Entry
import io.github.itsayyy.eventlottery.data.EntryStatus
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.data.freeSpots
import io.github.itsayyy.eventlottery.finding.Problem
import io.github.itsayyy.eventlottery.finding.problem
import java.security.SecureRandom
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

/** Draws names for an event. The random numbers can't be predicted, so nobody can work out who is next. */
class DrawRepository(
    private val database: Database,
    private val random: Random = SecureRandom().asKotlinRandom(),
) {
    /**
     * Fills the event's free spots with people from its waiting list. Needs a connection, and only works
     * for organizers once joining has closed. The database rules check both.
     */
    suspend fun drawNames(eventId: String): DrawOutcome = drawNames(eventId, triesLeft = 3)

    private suspend fun drawNames(eventId: String, triesLeft: Int): DrawOutcome = try {
        drawOnce(eventId)
    } catch (failure: FirebaseFirestoreException) {
        // The rules refuse the whole draw if someone who was picked has just left. A new list won't have them.
        if (failure.code in SOMEONE_LEFT && triesLeft > 1) {
            drawNames(eventId, triesLeft - 1)
        } else {
            DrawOutcome.Failed(failure.problem)
        }
    }

    private suspend fun drawOnce(eventId: String): DrawOutcome {
        // A transaction can't search, so the list comes first. It has to be the server's, because the one
        // saved on the phone can still have people who left.
        val waiting = database.entries(eventId)
            .whereEqualTo("status", EntryStatus.WAITING)
            .get(Source.SERVER)
            .await()
            .toObjects<Entry>()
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
                    // Only the first draw is recorded. Later ones fill spots that people gave up.
                    "drawnAt" to (event.drawnAt ?: FieldValue.serverTimestamp()),
                ),
            )
            DrawOutcome.Drawn(picked)
        }.await()
    }

    private companion object {
        val SOMEONE_LEFT = setOf(Code.NOT_FOUND, Code.PERMISSION_DENIED)
    }
}
