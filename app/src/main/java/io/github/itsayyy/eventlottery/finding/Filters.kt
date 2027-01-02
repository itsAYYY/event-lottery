package io.github.itsayyy.eventlottery.finding

import io.github.itsayyy.eventlottery.data.Event
import java.io.Serializable
import java.time.DayOfWeek
import java.time.ZoneId

/** What someone narrows the events down to. Choosing no [daysFree] means any day is fine. */
data class Filters(val daysFree: Set<DayOfWeek> = emptySet(), val stillHasRoom: Boolean = false) : Serializable {
    val areOn: Boolean get() = this != Filters()
}

/** The events that fit all of [filters], in the same order. [zone] is the phone's, so a day here is the day on the card. */
fun List<ListedEvent>.fitting(filters: Filters, zone: ZoneId): List<ListedEvent> = filter { (event) ->
    (filters.daysFree.isEmpty() || event.dayOfWeek(zone) in filters.daysFree) && (!filters.stillHasRoom || event.hasRoomToWait)
}

/** An event that repeats every week is always on the day it starts. */
private fun Event.dayOfWeek(zone: ZoneId): DayOfWeek = startsAt.toDate().toInstant().atZone(zone).dayOfWeek

// Not `registrationAt`, because an event that isn't open yet can have room too.
private val Event.hasRoomToWait: Boolean get() = waitingListLimit == null || waitingCount < waitingListLimit
