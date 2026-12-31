package io.github.itsayyy.eventlottery.finding

import io.github.itsayyy.eventlottery.data.Entry
import io.github.itsayyy.eventlottery.data.Event

/** An event in a list, whether the person looking is in its draw, and what they do when they help run it. */
data class ListedEvent(val event: Event, val isInDraw: Boolean, val role: OrganizerRole? = null)

enum class OrganizerRole { Owner, CoOrganizer }

/**
 * Puts events and someone's entries together. It waits for both, so a card never shows up plain and then
 * turns into a joined one. [me] is whoever is looking.
 */
fun listed(events: Live<List<Event>>, entries: Live<List<Entry>>, me: String? = null): Live<List<ListedEvent>> {
    if (entries == Live.Loading) return Live.Loading
    val joined = (entries as? Live.Here)?.value.orEmpty().map { it.eventId }.toSet()
    return events.map { all -> all.map { ListedEvent(it, isInDraw = it.id in joined, role = it.roleOf(me)) } }
}

private fun Event.roleOf(person: String?): OrganizerRole? = when (person) {
    ownerId -> OrganizerRole.Owner
    in organizerIds -> OrganizerRole.CoOrganizer
    else -> null
}
