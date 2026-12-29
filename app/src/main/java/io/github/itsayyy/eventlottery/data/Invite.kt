package io.github.itsayyy.eventlottery.data

import com.google.firebase.Timestamp
import com.google.firebase.firestore.ServerTimestamp

/**
 * An invite to one person, saved in `events/{event}/invites/{person}`. It comes from an organizer, or from
 * scanning a private event's QR code. Then [name] is empty for someone who hasn't filled in their profile.
 */
data class Invite(
    val userId: String = "",
    val eventId: String = "",
    val eventName: String = "",
    val name: String = "",
    val kind: InviteKind = InviteKind.WAITING_LIST,
    val status: InviteStatus = InviteStatus.PENDING,
    val invitedBy: String = "",
    @ServerTimestamp val invitedAt: Timestamp? = null,
    val answeredAt: Timestamp? = null,
    /** The secret of the QR code they scanned, or null when an organizer invited them by name. */
    val code: String? = null,
)

enum class InviteKind { WAITING_LIST, CO_ORGANIZER }

enum class InviteStatus { PENDING, ACCEPTED, DECLINED }
