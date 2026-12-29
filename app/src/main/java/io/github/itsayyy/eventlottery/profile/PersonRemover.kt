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
    /**
     * With [takesEventsDown], the events they own come down as well. That's for admins. Someone who deletes their
     * own profile has already chosen what happens to each of them.
     */
    suspend fun remove(userId: String, takesEventsDown: Boolean = true) {
        database.entriesOf(userId).found().forEach { leaveDraw(it.reference) }
        val (theirs, others) = database.eventsOrganizedBy(userId).found().toObjects<Event>().partition { it.belongsTo(userId) }
        others.forEach { change(it, "organizerIds", FieldValue.arrayRemove(userId)) }
        if (takesEventsDown) theirs.filterNot { it.removed }.forEach { change(it, "removed", true) }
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

    private suspend fun change(event: Event, field: String, value: Any) {
        database.firestore.runTransaction { it.update(database.events.document(event.id), field, value) }.await()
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

/** Whether nobody else could go on with this event: they own it, or the owner left and they're the last one. */
internal fun Event.belongsTo(userId: String): Boolean = ownerId == userId || organizerIds == listOf(userId)

/** The event's count that includes someone with this status. Someone who was cancelled isn't in either. */
internal val EntryStatus.countedIn: String?
    get() = when (this) {
        EntryStatus.WAITING -> "waitingCount"
        EntryStatus.SELECTED, EntryStatus.ENROLLED -> "takenSpots"
        EntryStatus.CANCELLED -> null
    }
