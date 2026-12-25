package io.github.itsayyy.eventlottery.finding

import io.github.itsayyy.eventlottery.data.Entry
import io.github.itsayyy.eventlottery.data.Event

/** An event in a list, and whether the person looking is in its draw. */
data class ListedEvent(val event: Event, val isInDraw: Boolean)

/**
 * Puts events and someone's entries together. It waits for both, so a card never shows up plain and then
 * turns into a joined one.
 */
fun listed(events: Live<List<Event>>, entries: Live<List<Entry>>): Live<List<ListedEvent>> {
    if (entries == Live.Loading) return Live.Loading
    val joined = (entries as? Live.Here)?.value.orEmpty().map { it.eventId }.toSet()
    return events.map { all -> all.map { ListedEvent(it, isInDraw = it.id in joined) } }
}
