package io.github.itsayyy.eventlottery.alerts

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.FirebaseFirestoreException.Code
import com.google.firebase.firestore.GeoPoint
import com.google.firebase.firestore.Transaction
import com.google.firebase.firestore.toObject
import com.google.firebase.firestore.toObjects
import io.github.itsayyy.eventlottery.data.Database
import io.github.itsayyy.eventlottery.data.Entry
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.data.Invite
import io.github.itsayyy.eventlottery.data.InviteKind
import io.github.itsayyy.eventlottery.data.InviteStatus
import io.github.itsayyy.eventlottery.data.Profile
import io.github.itsayyy.eventlottery.data.Registration
import io.github.itsayyy.eventlottery.data.registrationAt
import io.github.itsayyy.eventlottery.finding.JoinResult
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.Problem
import io.github.itsayyy.eventlottery.finding.live
import io.github.itsayyy.eventlottery.finding.problem
import io.github.itsayyy.eventlottery.profile.PhoneAccount
import java.time.Clock
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.tasks.await

/** How saying no to an invite went. */
enum class DeclineResult {
    Declined,

    /** They answered earlier, or the organizer took the invite back. */
    NoInvite,
    NoConnection,
    SomethingElse,
}

/** The invites that the person using this phone got, and their answers. */
class MyInviteRepository(
    private val database: Database,
    private val account: PhoneAccount,
    private val clock: Clock = Clock.systemUTC(),
) {
    /** All of them, answered or not, with the newest first. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun myInvites(): Flow<Live<List<Invite>>> =
        account.userId.flatMapLatest { userId -> database.invitesOf(userId).live { it.toObjects<Invite>() } }

    /**
     * Says yes to an invite to a private event, which also puts them on the waiting list. Both happen at
     * once, so nobody has accepted without being in the draw. If joining isn't possible right now, the
     * invite stays open.
     *
     * [location] is only saved when the event asks for one.
     */
    suspend fun join(eventId: String, location: GeoPoint? = null): JoinResult {
        val me = account.userId.first()
        return try {
            save { it.join(eventId, me, location) }
        } catch (failure: FirebaseFirestoreException) {
            when (failure.problem) {
                Problem.NoConnection -> JoinResult.NoConnection
                Problem.NotAllowed -> JoinResult.NotAllowed
                Problem.SomethingElse -> JoinResult.SomethingElse
            }
        }
    }

    /** Says no to an invite of either kind. */
    suspend fun decline(eventId: String): DeclineResult {
        val invitePlace = database.invite(eventId, account.userId.first())
        return try {
            database.firestore.runTransaction { transaction ->
                val invite = transaction.get(invitePlace).toObject<Invite>()
                if (invite?.status != InviteStatus.PENDING) return@runTransaction DeclineResult.NoInvite
                transaction.update(invitePlace, answer(InviteStatus.DECLINED))
                DeclineResult.Declined
            }.await()
        } catch (failure: FirebaseFirestoreException) {
            if (failure.problem == Problem.NoConnection) DeclineResult.NoConnection else DeclineResult.SomethingElse
        }
    }

    private fun Transaction.join(eventId: String, me: String, location: GeoPoint?): JoinResult {
        val eventPlace = database.events.document(eventId)
        val entryPlace = database.entry(eventId, me)
        val invitePlace = database.invite(eventId, me)
        // The invite comes first. Without one, the rules don't even say whether a private event exists.
        val invite = get(invitePlace).toObject<Invite>()
        if (get(entryPlace).exists()) return JoinResult.AlreadyIn
        if (invite?.kind != InviteKind.WAITING_LIST || invite.status != InviteStatus.PENDING) return JoinResult.NeedsInvite
        val event = get(eventPlace).toObject<Event>() ?: return JoinResult.NoEvent
        whyNot(event)?.let { return it }
        val profile = get(database.users.document(me)).toObject<Profile>() ?: return JoinResult.NeedsProfile
        if (event.needsLocation && location == null) return JoinResult.NeedsLocation

        set(entryPlace, Entry(me, eventId, profile.name, profile.email, location = location.takeIf { event.needsLocation }))
        update(eventPlace, "waitingCount", FieldValue.increment(1))
        update(invitePlace, answer(InviteStatus.ACCEPTED))
        return JoinResult.Joined
    }

    private fun whyNot(event: Event): JoinResult? = when {
        event.removed -> JoinResult.NoEvent
        else -> when (event.registrationAt(clock.instant())) {
            Registration.NotOpenYet -> JoinResult.NotOpenYet
            Registration.Closed -> JoinResult.Closed
            Registration.Full -> JoinResult.Full
            Registration.Open -> null
        }
    }

    private fun answer(status: InviteStatus) = mapOf("status" to status, "answeredAt" to FieldValue.serverTimestamp())

    /**
     * Starts over when someone else changed the event at the same moment, because the rules can refuse the
     * slower phone when it did nothing wrong. The second time shows the real reason.
     */
    private suspend fun <R> save(change: (Transaction) -> R): R {
        repeat(TRIES - 1) {
            try {
                return database.firestore.runTransaction(change).await()
            } catch (failure: FirebaseFirestoreException) {
                if (failure.code != Code.PERMISSION_DENIED && failure.code != Code.ABORTED) throw failure
            }
        }
        return database.firestore.runTransaction(change).await()
    }

    private companion object {
        const val TRIES = 3
    }
}
