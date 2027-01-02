package io.github.itsayyy.eventlottery.organizing

import com.google.firebase.firestore.Blob
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.toObject
import io.github.itsayyy.eventlottery.card.PosterPlacement
import io.github.itsayyy.eventlottery.data.Database
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.data.Poster

/** A poster and how the organizer placed it on the card. It starts filling the card, with the corners off. */
data class PlacedPoster(
    val picture: PosterPicture,
    val placement: PosterPlacement = PosterPlacement(),
    val corners: Boolean = false,
)

internal fun PlacedPoster.savedFor(eventId: String) = Poster(
    eventId = eventId,
    image = Blob.fromBytes(picture.file),
    zoom = placement.zoom,
    x = placement.x,
    y = placement.y,
    background = picture.mainColor,
    corners = corners,
)

/** Saves the posters of events that are already out. Only their organizers can, which the rules check. */
class PosterRepository(private val database: Database) {
    /** Adds a poster, or puts it in the place of the one that was there. */
    suspend fun save(eventId: String, poster: PlacedPoster): Saving {
        val event = database.events.document(eventId)
        return database.saveOnline { transaction ->
            val current = transaction.get(event).toObject<Event>()
            if (current == null || current.removed) {
                Saving.Failed(Saving.Reason.EventChanged)
            } else {
                transaction.set(database.posters.document(eventId), poster.savedFor(eventId))
                if (!current.hasPoster) transaction.update(event, "hasPoster", true)
                Saving.Done
            }
        }
    }
    /** Moves a poster on its card, zooms it, or turns the corners on or off. The picture isn't sent again. */
    suspend fun place(eventId: String, placement: PosterPlacement, corners: Boolean): Saving {
        val poster = database.posters.document(eventId)
        return database.saveOnline { transaction ->
            // An admin can take it down while someone is moving it.
            if (transaction.get(poster).exists()) {
                val changes = mapOf(
                    "zoom" to placement.zoom,
                    "x" to placement.x,
                    "y" to placement.y,
                    "corners" to corners,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                transaction.update(poster, changes)
                Saving.Done
            } else {
                Saving.Failed(Saving.Reason.EventChanged)
            }
        }
    }

    /** Takes a poster off. The event goes back to a card with a spade. Trying again does no harm. */
    suspend fun remove(eventId: String): Saving {
        val event = database.events.document(eventId)
        return database.saveOnline { transaction ->
            if (transaction.get(event).toObject<Event>()?.hasPoster == true) {
                transaction.delete(database.posters.document(eventId))
                transaction.update(event, "hasPoster", false)
            }
            Saving.Done
        }
    }
}
