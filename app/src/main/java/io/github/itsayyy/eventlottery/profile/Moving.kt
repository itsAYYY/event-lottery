package io.github.itsayyy.eventlottery.profile

import io.github.itsayyy.eventlottery.data.Alert
import io.github.itsayyy.eventlottery.data.Entry
import io.github.itsayyy.eventlottery.data.EntryStatus
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.data.Invite
import io.github.itsayyy.eventlottery.data.InviteKind
import io.github.itsayyy.eventlottery.data.InviteStatus
import io.github.itsayyy.eventlottery.data.Profile
import io.github.itsayyy.eventlottery.draw.isTooLate
import java.time.Instant

/**
 * What this phone did without an account, and what logging in does with it. Show it before anything moves,
 * so someone can stop when it isn't their phone.
 */
data class Moving(
    /** The name in the phone's profile. It helps people see whose phone this is. */
    val name: String? = null,
    /** Draws they're waiting in. */
    val draws: Int = 0,
    /** Spots they were picked for, accepted or not. */
    val spots: Int = 0,
    /** Events they organize. */
    val events: Int = 0,
    /** Invites they haven't answered. */
    val invites: Int = 0,
    val alerts: Int = 0,
    val comments: Int = 0,
    /** Whether they started an event and didn't finish it. */
    val hasDraft: Boolean = false,
    /** Draws where the phone's place goes, because the account is in them too or organizes the event. */
    val alreadyIn: Int = 0,
    /** What's over, like draws of removed events and invites they answered. */
    val earlier: Int = 0,
    val lostSpots: List<LostSpot> = emptyList(),
)

/** A spot that's given up by logging in. Someone else can be drawn for it. */
data class LostSpot(val eventId: String, val eventName: String, val why: Why) {
    /** For drawing its card. Two of them are the same without it, because how many people wait changes all the time. */
    var event: Event = Event(id = eventId, name = eventName)
        private set

    internal constructor(event: Event, why: Why) : this(event.id, event.name, why) {
        this.event = event
    }

    enum class Why {
        /** The phone was picked and hasn't answered. If they accept it before logging in, they keep it. */
        NotAnswered,

        /** The account already has an accepted spot there, so they're going either way. */
        AlreadyGoing,

        /** Nobody can be in the draw of an event they organize. */
        OrganizesIt,
    }
}

/**
 * Whether someone who agreed to [agreed] knows about all of this. After a lost connection there's less left
 * to move than they saw, and that's fine. Anything new means asking again.
 */
internal fun Moving.isCoveredBy(agreed: Moving): Boolean =
    (name == null || name == agreed.name) &&
        draws <= agreed.draws && spots <= agreed.spots && events <= agreed.events && invites <= agreed.invites &&
        alerts <= agreed.alerts && comments <= agreed.comments && (!hasDraft || agreed.hasDraft) &&
        alreadyIn <= agreed.alreadyIn && earlier <= agreed.earlier && agreed.lostSpots.containsAll(lostSpots)

/** Everything the phone has, and what the account has in the same events. Entries and invites are by event. */
internal class FoundThings(
    val phoneId: String,
    val accountId: String,
    val profile: Profile?,
    val accountProfile: Profile?,
    val entries: Map<String, Entry>,
    val accountEntries: Map<String, Entry>,
    /** Every event that the phone is part of in any way. */
    val events: Map<String, Event>,
    val invites: Map<String, Invite>,
    val accountInvites: Map<String, Invite>,
    val alerts: List<Alert>,
    val comments: Int,
    val hasDraft: Boolean,
)

/** Whose entry is left after logging in. */
internal enum class Stays { Phones, Accounts, Neither }

/** What happens to one event that the phone is in the draw of or organizes. */
internal class EventMove(val event: Event, val phones: Entry?, val accounts: Entry?, phoneId: String, accountId: String) {
    val phoneOrganizes = phoneId in event.organizerIds
    val stays = when {
        phoneOrganizes || accountId in event.organizerIds -> Stays.Neither
        phones == null -> Stays.Accounts
        accounts == null -> Stays.Phones
        // An accepted spot always wins. In every other case the account keeps its own entry.
        phones.status == EntryStatus.ENROLLED && accounts.status != EntryStatus.ENROLLED -> Stays.Phones
        else -> Stays.Accounts
    }

    /** The entry that goes, if there is one. Two entries in an event with only one organizer can't both go. */
    val dropped: Entry? = when (stays) {
        Stays.Phones -> accounts
        Stays.Accounts -> phones
        Stays.Neither -> phones ?: accounts
    }
}

internal fun FoundThings.eventMoves(): List<EventMove> = events.values
    .filter { it.id in entries || phoneId in it.organizerIds }
    .map { EventMove(it, entries[it.id], accountEntries[it.id], phoneId, accountId) }

/** The phone's invites that are worth keeping. An unanswered one stays, so it can still be answered. */
internal fun FoundThings.movingInvites(): List<Invite> {
    val moves = eventMoves().associateBy { it.event.id }
    return invites.values.filter { invite ->
        val event = events[invite.eventId] ?: return@filter false
        val organizes = phoneId in event.organizerIds || accountId in event.organizerIds
        val isInDraw = invite.eventId in accountEntries || moves[invite.eventId]?.stays == Stays.Phones
        val isPending = invite.status == InviteStatus.PENDING
        val hasNoUse = isPending && (organizes || (isInDraw && invite.kind == InviteKind.WAITING_LIST))
        val accounts = accountInvites[invite.eventId]
        !hasNoUse && (accounts == null || (isPending && accounts.status != InviteStatus.PENDING))
    }
}

/** What to show before moving anything. */
internal fun FoundThings.moving(now: Instant): Moving {
    val eventMoves = eventMoves()
    val movingEntries = eventMoves.filter { it.stays == Stays.Phones && !it.event.removed }.mapNotNull { it.phones }
    val draws = movingEntries.count { it.status == EntryStatus.WAITING }
    val spots = movingEntries.count { it.hasSpot }
    val alreadyIn = eventMoves.count { it.phones != null && it.stays != Stays.Phones && !it.event.removed }
    val myEvents = eventMoves.count { it.phoneOrganizes && !it.event.removed }
    val pendingInvites = movingInvites().count { it.status == InviteStatus.PENDING }
    return Moving(
        name = profile?.name,
        draws = draws,
        spots = spots,
        events = myEvents,
        invites = pendingInvites,
        alerts = alerts.size,
        comments = comments,
        hasDraft = hasDraft,
        alreadyIn = alreadyIn,
        earlier = eventMoves.size - draws - spots - alreadyIn - myEvents + invites.size - pendingInvites,
        lostSpots = eventMoves.mapNotNull { it.lostSpot(now) },
    )
}

private val Entry.hasSpot get() = status == EntryStatus.SELECTED || status == EntryStatus.ENROLLED

private fun EventMove.lostSpot(now: Instant): LostSpot? {
    val lost = dropped?.takeIf { it.hasSpot } ?: return null
    // Nothing is lost when it was too late to accept anyway, or when their other entry has a better spot.
    val ranOut = lost.status == EntryStatus.SELECTED && event.isTooLate(lost, now)
    if (event.removed || ranOut || stays == Stays.Phones) return null
    val why = when {
        stays == Stays.Neither -> LostSpot.Why.OrganizesIt
        accounts?.status == EntryStatus.ENROLLED -> LostSpot.Why.AlreadyGoing
        else -> LostSpot.Why.NotAnswered
    }
    return LostSpot(event, why)
}
