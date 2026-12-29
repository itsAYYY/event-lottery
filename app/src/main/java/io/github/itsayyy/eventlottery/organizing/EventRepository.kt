package io.github.itsayyy.eventlottery.organizing

import com.google.firebase.firestore.toObject
import io.github.itsayyy.eventlottery.data.Database
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.data.Profile
import io.github.itsayyy.eventlottery.profile.PhoneAccount
import kotlinx.coroutines.flow.first

/** Saves the events that the person using this phone organizes. */
class EventRepository(private val database: Database, private val account: PhoneAccount) {
    /** Get one when the organizer starts a new event, and keep it until [create] works. */
    fun newEventId(): String = database.events.document().id

    /**
     * Saves a new event. If the answer gets lost on the way back, creating it again with the same
     * [eventId] finds the first one instead of making a second.
     *
     * Its [poster] is saved in the same moment, so nobody sees the event without it.
     */
    suspend fun create(eventId: String, draft: EventDraft, poster: PlacedPoster? = null): Saving {
        val me = account.userId.first()
        val newEvent = database.events.document(eventId)
        return database.saveOnline { transaction ->
            val profile = transaction.get(database.users.document(me)).toObject<Profile>()
            when {
                profile == null -> Saving.Failed(Saving.Reason.NoProfile)
                transaction.get(newEvent).exists() -> Saving.Done
                else -> {
                    transaction.set(newEvent, draft.toEvent(me, profile.name).copy(hasPoster = poster != null))
                    if (poster != null) transaction.set(database.posters.document(eventId), poster.savedFor(eventId))
                    Saving.Done
                }
            }
        }
    }

    /** Saves what an organizer changed, from [before] to [after]. Everything else in the event stays as it is. */
    suspend fun edit(eventId: String, before: EventDraft, after: EventDraft): Saving {
        val changes = changedFields(before, after)
        if (changes.isEmpty()) return Saving.Done
        val event = database.events.document(eventId)
        return database.saveOnline { transaction ->
            val current = transaction.get(event).toObject<Event>()
            if (current == null || current.removed || !changes.fit(current)) {
                Saving.Failed(Saving.Reason.EventChanged)
            } else {
                transaction.update(event, changes)
                Saving.Done
            }
        }
    }

    /** Names can be drawn while someone is still editing, which settles both of these. */
    private fun Map<String, Any?>.fit(event: Event): Boolean {
        val spots = this[Event::spots.name] as Int? ?: event.spots
        return spots >= event.takenSpots && (event.drawnAt == null || Event::answerDays.name !in this)
    }
}
