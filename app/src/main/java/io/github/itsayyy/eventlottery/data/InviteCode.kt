package io.github.itsayyy.eventlottery.data

import com.google.firebase.Timestamp
import com.google.firebase.firestore.ServerTimestamp

/**
 * The QR code of a private event, saved in `events/{event}/codes/{secret}`. Whoever scans it within ten
 * minutes gets an invite. The rules count those minutes with the server's clock.
 */
data class InviteCode(
    val createdBy: String = "",
    /** Someone who scans it can't see the event yet, but their invite says which one it's for. */
    val eventName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
)
