package io.github.itsayyy.eventlottery.finding

import com.google.firebase.firestore.GeoPoint
import io.github.itsayyy.eventlottery.alerts.MyInviteRepository

/**
 * What Join does on an event's page. For someone with an invite they haven't answered, from an organizer or a
 * QR code, joining is also how they say yes to it.
 */
suspend fun joinFromPage(
    eventId: String,
    location: GeoPoint?,
    entries: EntryRepository,
    invites: MyInviteRepository,
): JoinResult {
    val result = entries.join(eventId, location)
    return if (result == JoinResult.NeedsInvite) invites.join(eventId, location) else result
}
