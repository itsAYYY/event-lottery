package io.github.itsayyy.eventlottery.draw

import com.google.firebase.firestore.toObject
import io.github.itsayyy.eventlottery.PretendFirebase
import io.github.itsayyy.eventlottery.data.Database
import io.github.itsayyy.eventlottery.data.Entry
import io.github.itsayyy.eventlottery.data.EntryStatus
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.finding.openEvent
import io.github.itsayyy.eventlottery.finding.saved
import java.time.Duration
import java.time.Instant
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.tasks.await

// In whole seconds, because the database keeps fewer decimals than the clock on this computer. It's one moment
// for every test, so that daysAgo(1) is the same each time. The clock used to tick on halfway through a test.
private val now: Instant = Instant.now().truncatedTo(ChronoUnit.SECONDS)

/** This can be a few minutes off by the time a test runs. A test about the last minute needs its own clock. */
fun daysAgo(days: Long) = (now - Duration.ofDays(days)).saved()

/** Olga's swimming lessons, with 2 spots. Joining closed yesterday, so the names can be drawn. */
fun closedEvent(spots: Int = 2, waitingCount: Int = 0, takenSpots: Int = 0) = openEvent(now = now).copy(
    registrationOpensAt = daysAgo(8),
    registrationClosesAt = daysAgo(1),
    spots = spots,
    waitingCount = waitingCount,
    takenSpots = takenSpots,
)

/** Someone in the draw for [closedEvent]. Their ID is their name in lower case. */
fun entryOf(name: String, status: EntryStatus = EntryStatus.WAITING) = Entry(
    userId = name.lowercase(),
    eventId = "swim",
    name = name,
    email = "${name.lowercase()}@example.com",
    status = status,
    joinedAt = daysAgo(2),
)

fun PretendFirebase.given(event: Event) = given("events/swim", event)

fun PretendFirebase.given(entry: Entry) = given("events/swim/entries/${entry.userId}", entry)

fun PretendFirebase.givenWaiting(vararg names: String) = names.forEach { given(entryOf(it)) }

suspend fun Database.savedEvent(): Event = events.document("swim").get().await().toObject<Event>()!!

suspend fun Database.savedEntry(userId: String): Entry = entry("swim", userId).get().await().toObject<Entry>()!!
