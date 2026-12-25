package io.github.itsayyy.eventlottery.data

/**
 * What an event's QR code says. Organizers put these on paper, so a code that's already out there has to
 * keep working. Changing the format would break it.
 */
fun eventLink(eventId: String): String = LINK_START + eventId

/** The event a scanned code opens, or null when the code has nothing to do with this app. */
fun eventIdIn(scanned: String): String? =
    scanned.trim()
        .takeIf { it.startsWith(LINK_START) }
        ?.removePrefix(LINK_START)
        ?.takeIf(eventIdLetters::matches)

private const val LINK_START = "eventlottery://event/"

/** Anyone can make a QR code. A slash in one would point somewhere else in the database. */
private val eventIdLetters = Regex("[A-Za-z0-9]+")
