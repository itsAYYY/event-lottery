package io.github.itsayyy.eventlottery.finding

import io.github.itsayyy.eventlottery.card.FoilWord
import io.github.itsayyy.eventlottery.data.Entry
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.data.Registration
import io.github.itsayyy.eventlottery.data.registrationAt
import java.time.Instant

/** An event in a list, whether the person looking is in its draw, and what they do when they help run it. */
data class ListedEvent(
    val event: Event,
    val isInDraw: Boolean,
    val role: OrganizerRole? = null,
    /** How the draw went for them. Null before names are drawn. An organizer can open joining again after that. */
    val outcome: Standing? = null,
)

enum class OrganizerRole { Owner, CoOrganizer }

/**
 * Puts events and someone's entries together. It waits for both, so a card never shows up plain and then
 * turns into a joined one. [me] is whoever is looking.
 */
fun listed(events: Live<List<Event>>, entries: Live<List<Entry>>, now: Instant, me: String? = null): Live<List<ListedEvent>> {
    if (entries == Live.Loading) return Live.Loading
    val joined = (entries as? Live.Here)?.value.orEmpty().associateBy { it.eventId }
    return events.map { all ->
        all.map { event ->
            val entry = joined[event.id]
            ListedEvent(event, isInDraw = entry != null, role = event.roleOf(me), outcome = entry?.let { event.outcomeOf(it, now) })
        }
    }
}

private fun Event.outcomeOf(entry: Entry, now: Instant): Standing? =
    standingOf(entry.userId, entry, now).takeUnless { it is Standing.InDraw || it is Standing.Organizer }

/** What the card's foil says, or null for a card without any. */
val ListedEvent.foil: FoilWord? get() = if (outcome != null) outcome.foil else if (isInDraw) FoilWord.InDraw else null

private fun Event.roleOf(person: String?): OrganizerRole? = when (person) {
    ownerId -> OrganizerRole.Owner
    in organizerIds -> OrganizerRole.CoOrganizer
    else -> null
}

/** What the event's page can show of it, before it has looked anything up itself. */
fun ListedEvent.details(now: Instant) = EventDetails(
    event,
    when {
        role != null -> event.organizerStanding(role)
        outcome != null -> outcome
        isInDraw -> Standing.InDraw(canComeBack = event.registrationAt(now) == Registration.Open)
        else -> Standing.NotIn(event.registrationAt(now))
    },
)
