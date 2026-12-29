package io.github.itsayyy.eventlottery.data

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.ServerTimestamp

/** Something an organizer told one person, saved in `users/{person}/alerts`. */
data class Alert(
    @DocumentId val id: String = "",
    val kind: AlertKind = AlertKind.MESSAGE,
    val eventId: String = "",
    val eventName: String = "",
    val text: String = "",
    val logId: String = "",
    @ServerTimestamp val sentAt: Timestamp? = null,
    val readAt: Timestamp? = null,
)

/** One line per message sent, however many people got it. Admins read these, and nobody can change them. */
data class AlertLogLine(
    @DocumentId val id: String = "",
    val eventId: String = "",
    val eventName: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val kind: AlertKind = AlertKind.MESSAGE,
    val audience: Audience = Audience.WAITING,
    val text: String = "",
    val recipients: Int = 0,
    @ServerTimestamp val sentAt: Timestamp? = null,
)

enum class AlertKind {
    CHOSEN,
    NOT_CHOSEN,
    WAITING_LIST_INVITE,
    CO_ORGANIZER_INVITE,
    MESSAGE,

    /** This person is asked to take over an event, and it's their turn to answer. */
    HANDOVER,

    /** To the owner: nobody took over the event. */
    HANDOVER_REFUSED,

    /** To everyone who joined: the event was taken down. */
    EVENT_REMOVED,
}

enum class Audience { WAITING, SELECTED, CANCELLED, INVITED, CO_ORGANIZERS, EVERYONE }
