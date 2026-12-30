package io.github.itsayyy.eventlottery.data

/**
 * What an event's QR code says. Organizers put these on paper, so a code that's already out there has to
 * keep working. Changing the format would break it.
 */
fun eventLink(eventId: String): String = LINK_START + eventId

/** Opens the list of alerts. The app only uses it for its own notifications, so no QR code says this. */
const val ALERTS_LINK = "eventlottery://alerts"

/** The event a scanned code opens, or null when the code has nothing to do with this app. */
fun eventIdIn(scanned: String): String? =
    scanned.trim()
        .takeIf { it.startsWith(LINK_START) }
        ?.removePrefix(LINK_START)
        ?.takeIf(eventIdLetters::matches)

/**
 * What a private event's QR code says. Unlike [eventLink] it's only for a screen, because the [secret]
 * stops working after ten minutes.
 */
fun inviteLink(eventId: String, secret: String): String = "$INVITE_START$eventId/$secret"

/** Which code someone scanned. */
data class ScannedInvite(val eventId: String, val secret: String)

/** The invite in a scanned code, or null when it's another kind of code. */
fun inviteIn(scanned: String): ScannedInvite? =
    inviteLinkParts.matchEntire(scanned.trim())?.destructured?.let { (eventId, secret) -> ScannedInvite(eventId, secret) }

private const val LINK_START = "eventlottery://event/"
private const val INVITE_START = "eventlottery://invite/"

/** Anyone can make a QR code. A slash in one would point somewhere else in the database. */
private val eventIdLetters = Regex("[A-Za-z0-9]+")
private val inviteLinkParts = Regex("$INVITE_START([A-Za-z0-9]+)/([A-Za-z0-9]+)")
