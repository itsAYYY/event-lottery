package io.github.itsayyy.eventlottery.finding

import com.google.firebase.Timestamp
import io.github.itsayyy.eventlottery.data.Event
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.currentTime

val noon: Instant = Instant.parse("2027-01-04T19:00:00Z")

fun Instant.saved() = Timestamp(epochSecond, nano)

/** An event that opened a day before [now] and closes a day after it. */
fun openEvent(id: String = "swim", now: Instant = noon) = Event(
    id = id,
    name = "Learn to swim",
    description = "Six lessons for adults.",
    place = "Riverside Rec Centre",
    startsAt = (now + Duration.ofDays(10)).saved(),
    ownerId = "olga",
    ownerName = "Olga",
    organizerIds = listOf("olga"),
    registrationOpensAt = (now - Duration.ofDays(1)).saved(),
    registrationClosesAt = (now + Duration.ofDays(1)).saved(),
    spots = 20,
    createdAt = (now - Duration.ofDays(2)).saved(),
)

/** A clock that starts at [start] and follows the test's own time, so a day passes in no time. */
@OptIn(ExperimentalCoroutinesApi::class)
fun TestScope.clockFrom(start: Instant): Clock = object : Clock() {
    override fun instant(): Instant = start.plusMillis(currentTime)

    override fun getZone(): ZoneId = ZoneOffset.UTC

    override fun withZone(zone: ZoneId): Clock = this
}
