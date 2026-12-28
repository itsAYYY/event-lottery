package io.github.itsayyy.eventlottery.profile

import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.toObject
import com.google.firebase.firestore.toObjects
import io.github.itsayyy.eventlottery.data.Database
import io.github.itsayyy.eventlottery.data.Entry
import io.github.itsayyy.eventlottery.data.EntryStatus
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.data.Profile
import io.github.itsayyy.eventlottery.data.contacts
import io.github.itsayyy.eventlottery.draw.tryAgainWhenRefused
import kotlinx.coroutines.tasks.await

/**
 * Takes one person out of the whole database. They can do this themselves, and admins can do it to them. The
 * rules decide who is allowed.
 *
 * It's too much for one save, because every draw they're in has its own count. If it stops halfway, doing it
 * again finds what's left. The profile goes last, so nobody looks gone while their name can still be drawn.
 */
class PersonRemover(private val database: Database) {
    suspend fun remove(userId: String) {
        database.entriesOf(userId).found().forEach { leaveDraw(it.reference) }
        database.eventsOrganizedBy(userId).found().toObjects<Event>().forEach { stopOrganizing(it, userId) }
        val mentions = database.invitesOf(userId).found() + database.commentsBy(userId).found() + database.alerts(userId).found()
        mentions.map { it.reference }.chunked(MOST_AT_ONCE).forEach { deleteAll(it) }
        deleteProfile(userId)
    }

    /** From the server, because the lists on this phone can miss some. */
    private suspend fun Query.found() = get(Source.SERVER).await()

    /** If they had a spot, it's free for someone else now. */
    private suspend fun leaveDraw(place: DocumentReference) = tryAgainWhenRefused {
        database.firestore.runTransaction { transaction ->
            val entry = transaction.get(place).toObject<Entry>() ?: return@runTransaction
            transaction.delete(place)
            entry.status.countedIn?.let {
                transaction.update(database.events.document(entry.eventId), it, FieldValue.increment(-1))
            }
        }.await()
    }

    /** Nobody is left to run the events they own, so those are removed. The ones they help with go on. */
    private suspend fun stopOrganizing(event: Event, userId: String) {
        val change = if (event.ownerId == userId) "removed" to true else "organizerIds" to FieldValue.arrayRemove(userId)
        database.firestore.runTransaction { transaction ->
            transaction.update(database.events.document(event.id), change.first, change.second)
        }.await()
    }

    private suspend fun deleteAll(places: List<DocumentReference>) {
        // A transaction fails without a connection. A batch would wait for it, and never say so.
        database.firestore.runTransaction { transaction -> places.forEach(transaction::delete) }.await()
    }

    private suspend fun deleteProfile(userId: String) {
        val place = database.users.document(userId)
        database.firestore.runTransaction { transaction ->
            val profile = transaction.get(place).toObject<Profile>() ?: return@runTransaction
            profile.contacts().forEach { transaction.delete(database.peopleWith(it).document(userId)) }
            transaction.delete(place)
        }.await()
    }

    private companion object {
        const val MOST_AT_ONCE = 400
    }
}

/** The event's count that includes someone with this status. Someone who was cancelled isn't in either. */
internal val EntryStatus.countedIn: String?
    get() = when (this) {
        EntryStatus.WAITING -> "waitingCount"
        EntryStatus.SELECTED, EntryStatus.ENROLLED -> "takenSpots"
        EntryStatus.CANCELLED -> null
    }
