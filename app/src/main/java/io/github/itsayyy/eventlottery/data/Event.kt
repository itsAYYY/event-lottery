package io.github.itsayyy.eventlottery.data

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.ServerTimestamp
import java.time.Duration
import java.time.Instant

/** One event, as it's saved in `events`. doc/database.md explains each field. */
data class Event(
    @DocumentId val id: String = "",
    val name: String = "",
    val description: String = "",
    val place: String = "",
    val startsAt: Timestamp = Timestamp(0, 0),
    val endsAt: Timestamp? = null,
    val repeatsWeekly: Boolean = false,
    val priceCents: Int = 0,
    val ownerId: String = "",
    val ownerName: String = "",
    val organizerIds: List<String> = emptyList(),
    val inviteOnly: Boolean = false,
    val verifiedOnly: Boolean = false,
    val registrationOpensAt: Timestamp = Timestamp(0, 0),
    val registrationClosesAt: Timestamp = Timestamp(0, 0),
    val spots: Int = 0,
    val waitingListLimit: Int? = null,
    val needsLocation: Boolean = false,
    val answerDays: Int = 3,
    val waitingCount: Int = 0,
    val takenSpots: Int = 0,
    val drawnAt: Timestamp? = null,
    /** How many names were in the latest draw, and how many of them were picked. */
    val drawnFrom: Int = 0,
    val drawnNames: Int = 0,
    val hasPoster: Boolean = false,
    val removed: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
)

enum class Registration { NotOpenYet, Open, Full, Closed }

/**
 * Whether people can join at [now]. The database checks the same things again when someone joins,
 * so a phone with the wrong time can't get anyone in.
 */
fun Event.registrationAt(now: Instant): Registration = when {
    now < registrationOpensAt.toDate().toInstant() -> Registration.NotOpenYet
    now >= registrationClosesAt.toDate().toInstant() -> Registration.Closed
    waitingListLimit != null && waitingCount >= waitingListLimit -> Registration.Full
    else -> Registration.Open
}

/** One without an end time is over once it starts. A weekly one never is, because nobody says when it stops. */
fun Event.isOver(now: Instant): Boolean = !repeatsWeekly && now >= (endsAt ?: startsAt).toInstant()

/**
 * The first start after [moment] for a weekly event, and the only start for every other one. The database rules
 * count weeks in the same way. They don't know time zones, so it can be an hour off after the clocks change.
 */
fun Event.nextStart(moment: Instant): Instant {
    val firstStart = startsAt.toInstant()
    if (!repeatsWeekly || moment < firstStart) return firstStart
    val weeksSince = Duration.between(firstStart, moment).toDays() / 7
    return firstStart + Duration.ofDays(7 * (weeksSince + 1))
}

val Event.freeSpots: Int get() = spots - takenSpots

/** The last moment [entry] can accept its spot, or null if that person wasn't picked. */
fun Event.answerDeadline(entry: Entry): Instant? =
    entry.selectedAt?.toDate()?.toInstant()?.plus(Duration.ofDays(answerDays.toLong()))
