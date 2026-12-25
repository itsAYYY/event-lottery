package io.github.itsayyy.eventlottery.organizing

import com.google.firebase.firestore.toObject
import io.github.itsayyy.eventlottery.data.Database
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
     */
    suspend fun create(eventId: String, draft: EventDraft): Saving {
        val me = account.userId.first()
        val newEvent = database.events.document(eventId)
        return database.saveOnline { transaction ->
            val profile = transaction.get(database.users.document(me)).toObject<Profile>()
            when {
                profile == null -> Saving.Failed(Saving.Reason.NoProfile)
                transaction.get(newEvent).exists() -> Saving.Done
                else -> {
                    transaction.set(newEvent, draft.toEvent(me, profile.name))
                    Saving.Done
                }
            }
        }
    }
}
