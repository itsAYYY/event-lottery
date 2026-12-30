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
import io.github.itsayyy.eventlottery.data.EntryStatus
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.data.Invite
import io.github.itsayyy.eventlottery.data.InviteKind
import io.github.itsayyy.eventlottery.data.InviteStatus
import io.github.itsayyy.eventlottery.data.Profile
import io.github.itsayyy.eventlottery.data.Registration
import io.github.itsayyy.eventlottery.data.registrationAt
import io.github.itsayyy.eventlottery.draw.faceDownResult
import io.github.itsayyy.eventlottery.draw.isTooLate
import io.github.itsayyy.eventlottery.finding.JoinResult
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.Problem
import io.github.itsayyy.eventlottery.finding.live
import io.github.itsayyy.eventlottery.finding.problem
import io.github.itsayyy.eventlottery.profile.PhoneAccount
import io.github.itsayyy.eventlottery.profile.isVerified
import java.time.Clock
import java.time.Instant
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

/** How taking back a no went. */
enum class TakeBackResult {
    /** The invite is open again, so they can still say yes. */
    OpenAgain,

    /** There's no no to take back. */
    NoInvite,
    NoConnection,
    SomethingElse,
}

/** How saying yes to helping organize an event went. Everything except [NowOrganizer] left things as they were. */
enum class HelpResult {
    NowOrganizer,

    /** Not yet. They're in the draw, and saying yes takes them out of it. Ask if they want that. */
    LeavesDraw,

    /** Not yet. They were picked, and saying yes gives up their spot. Ask if they want that. */
    GivesUpSpot,

    /**
     * Not yet. Names were drawn, and they haven't turned their card. Ask if they want to leave the draw, and to
     * give up their spot if they got one. It's the same for everyone, because the warning can't be the first
     * place that tells them they were picked.
     */
    LeavesUnseenResult,

    /** They answered earlier, or the owner took the invite back. */
    NoInvite,

    /** It was removed. */
    NoEvent,

    /** Others said yes first, and an event can't have more than ten. */
    TooManyOrganizers,
    NoConnection,
    SomethingElse,
}

/** What someone in the draw loses by becoming a co-organizer, or null when there's nothing left to lose. */
internal fun Event.lossFromHelping(entry: Entry, now: Instant): HelpResult? = when {
    faceDownResult(entry, now) != null -> HelpResult.LeavesUnseenResult
    else -> when (entry.status) {
        EntryStatus.WAITING -> HelpResult.LeavesDraw
        EntryStatus.SELECTED -> HelpResult.GivesUpSpot.takeUnless { isTooLate(entry, now) }
        EntryStatus.ENROLLED -> HelpResult.GivesUpSpot
        EntryStatus.CANCELLED -> null
    }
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
     * once, so nobody has accepted without being in the draw. If joining isn't possible right now, or they
     * need a verified account first, the invite stays open.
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

    /**
     * Says yes to helping organize an event. Organizers can't be in their own draw, so someone who is in it
     * leaves at the same moment, even if they already had a spot.
     *
     * That's why it first says what they'd lose, like [HelpResult.LeavesDraw], and changes nothing. Give that
     * back as [agreedTo] when they still want to. If names were drawn in the meantime, it asks again, because
     * now they could lose more.
     */
    suspend fun helpOrganize(eventId: String, agreedTo: HelpResult? = null): HelpResult {
        val me = account.userId.first()
        return try {
            save { it.helpOrganize(eventId, me, agreedTo) }
        } catch (failure: FirebaseFirestoreException) {
            if (failure.problem == Problem.NoConnection) HelpResult.NoConnection else HelpResult.SomethingElse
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

    /** Undoes [decline], for someone who tapped the wrong button. */
    suspend fun takeBackNo(eventId: String): TakeBackResult {
        val invitePlace = database.invite(eventId, account.userId.first())
        return try {
            database.firestore.runTransaction { transaction ->
                when (transaction.get(invitePlace).toObject<Invite>()?.status) {
                    InviteStatus.DECLINED -> {
                        transaction.update(invitePlace, mapOf("status" to InviteStatus.PENDING, "answeredAt" to null))
                        TakeBackResult.OpenAgain
                    }
                    // The organizer asked again in the meantime.
                    InviteStatus.PENDING -> TakeBackResult.OpenAgain
                    InviteStatus.ACCEPTED, null -> TakeBackResult.NoInvite
                }
            }.await()
        } catch (failure: FirebaseFirestoreException) {
            if (failure.problem == Problem.NoConnection) TakeBackResult.NoConnection else TakeBackResult.SomethingElse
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
        if (event.verifiedOnly && !account.state.value.isVerified) return JoinResult.NeedsVerifiedAccount
        val profile = get(database.users.document(me)).toObject<Profile>() ?: return JoinResult.NeedsProfile
        if (event.needsLocation && location == null) return JoinResult.NeedsLocation

        set(entryPlace, Entry(me, eventId, profile.name, profile.email, location = location.takeIf { event.needsLocation }))
        update(eventPlace, "waitingCount", FieldValue.increment(1))
        update(invitePlace, answer(InviteStatus.ACCEPTED))
        return JoinResult.Joined
    }

    private fun Transaction.helpOrganize(eventId: String, me: String, agreedTo: HelpResult?): HelpResult {
        val eventPlace = database.events.document(eventId)
        val entryPlace = database.entry(eventId, me)
        val invitePlace = database.invite(eventId, me)
        val invite = get(invitePlace).toObject<Invite>()
        if (invite?.kind != InviteKind.CO_ORGANIZER || invite.status != InviteStatus.PENDING) return HelpResult.NoInvite
        val event = get(eventPlace).toObject<Event>()
        if (event == null || event.removed) return HelpResult.NoEvent
        if (event.organizerIds.size >= MOST_ORGANIZERS) return HelpResult.TooManyOrganizers
        val entry = get(entryPlace).toObject<Entry>()
        val loss = entry?.let { event.lossFromHelping(it, clock.instant()) }
        // Whoever agreed to more than leaving the draw has agreed to everything.
        if (loss != null && loss != agreedTo && (agreedTo == null || agreedTo == HelpResult.LeavesDraw)) return loss

        val changes = mutableMapOf<String, Any>("organizerIds" to event.organizerIds + me)
        if (entry != null) {
            delete(entryPlace)
            when (entry.status) {
                EntryStatus.WAITING -> changes["waitingCount"] = FieldValue.increment(-1)
                EntryStatus.SELECTED, EntryStatus.ENROLLED -> changes["takenSpots"] = FieldValue.increment(-1)
                EntryStatus.CANCELLED -> Unit // Their spot was already given back.
            }
        }
        update(eventPlace, changes)
        update(invitePlace, answer(InviteStatus.ACCEPTED))
        return HelpResult.NowOrganizer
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
