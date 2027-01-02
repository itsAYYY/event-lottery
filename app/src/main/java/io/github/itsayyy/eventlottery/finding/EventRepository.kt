package io.github.itsayyy.eventlottery.finding

import com.google.firebase.Timestamp
import com.google.firebase.firestore.toObject
import com.google.firebase.firestore.toObjects
import io.github.itsayyy.eventlottery.data.Database
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.data.Poster
import java.time.Clock
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow

class EventRepository(private val database: Database, private val clock: Clock = Clock.systemUTC()) {
    /**
     * Public events that people can still join, now or once joining opens, with the ones closing soonest
     * first. An event that closes while someone is looking stays in here, so check the time as well.
     */
    fun publicEvents(): Flow<Live<List<Event>>> = flow {
        val now = clock.instant()
        val notClosedYet = database.publicEvents()
            .whereGreaterThan("registrationClosesAt", Timestamp(now.epochSecond, now.nano))
        emitAll(notClosedYet.live { it.toObjects<Event>() })
    }

    /** The events [userId] owns or helps with, also private, finished and removed ones. */
    fun eventsRunBy(userId: String): Flow<Live<List<Event>>> = database.eventsOrganizedBy(userId).live { it.toObjects<Event>() }

    /** One event, with the number of people waiting kept up to date. Null when no event has this ID. */
    fun event(eventId: String): Flow<Live<Event?>> = database.events.document(eventId).live { it.toObject<Event>() }

    /** An event's poster, or null when it has none. */
    fun poster(eventId: String): Flow<Live<Poster?>> = database.posters.document(eventId).live { it.toObject<Poster>() }
}
