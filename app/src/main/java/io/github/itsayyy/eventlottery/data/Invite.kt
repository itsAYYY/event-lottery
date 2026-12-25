package io.github.itsayyy.eventlottery.data

import com.google.firebase.Timestamp
import com.google.firebase.firestore.ServerTimestamp

/** An organizer's invite to one person, saved in `events/{event}/invites/{person}`. */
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
)

enum class InviteKind { WAITING_LIST, CO_ORGANIZER }

enum class InviteStatus { PENDING, ACCEPTED, DECLINED }
