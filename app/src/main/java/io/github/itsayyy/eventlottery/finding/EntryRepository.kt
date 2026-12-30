package io.github.itsayyy.eventlottery.finding

import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.FirebaseFirestoreException.Code
import com.google.firebase.firestore.GeoPoint
import com.google.firebase.firestore.Transaction
import com.google.firebase.firestore.toObject
import com.google.firebase.firestore.toObjects
import io.github.itsayyy.eventlottery.data.Database
import io.github.itsayyy.eventlottery.data.Entry
import io.github.itsayyy.eventlottery.data.EntryStatus
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.data.Invite
import io.github.itsayyy.eventlottery.data.InviteKind
import io.github.itsayyy.eventlottery.data.InviteStatus
import io.github.itsayyy.eventlottery.data.Profile
import io.github.itsayyy.eventlottery.data.Registration
import io.github.itsayyy.eventlottery.data.registrationAt
import io.github.itsayyy.eventlottery.profile.PhoneAccount
import io.github.itsayyy.eventlottery.profile.isVerified
import java.time.Clock
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.tasks.await

/** The draws that the person using this phone is in. */
class EntryRepository(
    private val database: Database,
    private val account: PhoneAccount,
    private val clock: Clock = Clock.systemUTC(),
) {
    /** All of them, with the ones joined last first. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun myEntries(): Flow<Live<List<Entry>>> =
        account.userId.flatMapLatest { userId -> database.entriesOf(userId).live { it.toObjects<Entry>() } }

    /** Their place in one draw, or null when they aren't in it. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun myEntry(eventId: String): Flow<Live<Entry?>> =
        account.userId.flatMapLatest { userId -> database.entry(eventId, userId).live { it.toObject<Entry>() } }

    /**
     * Puts someone in the draw. Their entry and the event's count are saved in one transaction, so two
     * people can't both take the last place on the waiting list.
     *
     * [location] is only saved when the event asks for one.
     */
    suspend fun join(eventId: String, location: GeoPoint? = null): JoinResult {
        val userId = account.userId.first()
        return try {
            save { it.join(eventId, userId, location) }
        } catch (failure: FirebaseFirestoreException) {
            when (failure.problem) {
                Problem.NoConnection -> JoinResult.NoConnection
                Problem.NotAllowed -> JoinResult.NotAllowed
                Problem.SomethingElse -> JoinResult.SomethingElse
            }
        }
    }

    /** Takes someone out of the draw, before their name is picked. Leaving deletes the entry. */
    suspend fun leave(eventId: String): LeaveResult {
        val userId = account.userId.first()
        return try {
            save { it.leave(eventId, userId) }
        } catch (failure: FirebaseFirestoreException) {
            if (failure.problem == Problem.NoConnection) LeaveResult.NoConnection else LeaveResult.SomethingElse
        }
    }

    /**
     * Runs a transaction, and starts over when someone else changed the event in the meantime. Firestore
     * does that by itself a few times, but not when the rules get there first: they compare the change with
     * the newest version of the event, and refuse what doesn't fit it any more. Starting over finds out why.
     */
    private suspend fun <R> save(change: (Transaction) -> R): R {
        repeat(TRIES - 1) {
            try {
                return database.firestore.runTransaction(change).await()
            } catch (failure: FirebaseFirestoreException) {
                val someoneWasFaster = failure.code == Code.PERMISSION_DENIED || failure.code == Code.ABORTED
                if (!someoneWasFaster) throw failure
            }
        }
        return database.firestore.runTransaction(change).await()
    }

    // Firestore wants everything read before anything is written, and it may run this more than once.
    private fun Transaction.join(eventId: String, userId: String, location: GeoPoint?): JoinResult {
        val eventPlace = database.events.document(eventId)
        val entryPlace = database.entry(eventId, userId)
        val event = get(eventPlace).toObject<Event>() ?: return JoinResult.NoEvent
        if (get(entryPlace).exists()) return JoinResult.AlreadyIn
        whyNot(event, userId)?.let { return it }
        if (event.inviteOnly && !hasAccepted(database.invite(eventId, userId))) return JoinResult.NeedsInvite
        if (event.verifiedOnly && !account.state.value.isVerified) return JoinResult.NeedsVerifiedAccount
        val profile = get(database.users.document(userId)).toObject<Profile>() ?: return JoinResult.NeedsProfile
        if (event.needsLocation && location == null) return JoinResult.NeedsLocation

        val entry = Entry(userId, eventId, profile.name, profile.email, location = location.takeIf { event.needsLocation })
        set(entryPlace, entry)
        update(eventPlace, "waitingCount", FieldValue.increment(1))
        return JoinResult.Joined
    }

    private fun Transaction.leave(eventId: String, userId: String): LeaveResult {
        val eventPlace = database.events.document(eventId)
        val entryPlace = database.entry(eventId, userId)
        val entry = get(entryPlace).toObject<Entry>() ?: return LeaveResult.Left
        if (entry.status != EntryStatus.WAITING) return LeaveResult.AlreadyPicked

        delete(entryPlace)
        update(eventPlace, "waitingCount", FieldValue.increment(-1))
        return LeaveResult.Left
    }

    private fun whyNot(event: Event, userId: String): JoinResult? = when {
        event.removed -> JoinResult.NoEvent
        userId in event.organizerIds -> JoinResult.OwnEvent
        else -> when (event.registrationAt(clock.instant())) {
            Registration.NotOpenYet -> JoinResult.NotOpenYet
            Registration.Closed -> JoinResult.Closed
            Registration.Full -> JoinResult.Full
            Registration.Open -> null
        }
    }

    /** An invite to help organize doesn't count. It stays accepted when someone stops helping. */
    private fun Transaction.hasAccepted(place: DocumentReference): Boolean {
        val invite = get(place).toObject<Invite>()
        return invite?.kind == InviteKind.WAITING_LIST && invite.status == InviteStatus.ACCEPTED
    }

    private companion object {
        const val TRIES = 3
    }
}

/** How joining went. Everything except [Joined] left things as they were. */
enum class JoinResult {
    Joined,

    /** Nothing changed, because they already joined earlier. */
    AlreadyIn,
    NotOpenYet,
    Closed,
    Full,

    /** It never existed, or it was removed. */
    NoEvent,

    /** Organizers can't join their own draw. */
    OwnEvent,

    /** The event keeps a name and email with every entry, so those have to be filled in first. */
    NeedsProfile,

    /** The organizer turned on locations, and none was given. */
    NeedsLocation,

    /** It's a private event, and they don't have an invite to its draw, or they said no to it. */
    NeedsInvite,

    /** The organizer only lets in people with a confirmed email or a Google account. */
    NeedsVerifiedAccount,

    /** The database said no. Something changed a moment ago, like the event being removed or closing. */
    NotAllowed,
    NoConnection,
    SomethingElse,
}

enum class LeaveResult {
    /** They're out, or weren't in to begin with. */
    Left,

    /** Their name was drawn, maybe a second ago. Now they can accept or decline, which isn't the same as leaving. */
    AlreadyPicked,
    NoConnection,
    SomethingElse,
}
