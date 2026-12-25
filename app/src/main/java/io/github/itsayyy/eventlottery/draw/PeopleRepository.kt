package io.github.itsayyy.eventlottery.draw

import com.google.firebase.firestore.toObjects
import io.github.itsayyy.eventlottery.data.Database
import io.github.itsayyy.eventlottery.data.Entry
import io.github.itsayyy.eventlottery.data.EntryStatus
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.live
import java.text.Collator
import kotlinx.coroutines.flow.Flow

/** The people in an event, for its organizers. Every list changes by itself when the database does. */
class PeopleRepository(private val database: Database) {
    /** Everyone still in the draw, with whoever joined first at the top. */
    fun waiting(eventId: String): Flow<Live<List<Entry>>> =
        peopleWho(EntryStatus.WAITING, eventId) { sortedBy(Entry::joinedAt) }

    /** Everyone who was picked and hasn't answered yet, with whoever has the least time left at the top. */
    fun selected(eventId: String): Flow<Live<List<Entry>>> =
        peopleWho(EntryStatus.SELECTED, eventId) { sortedBy(Entry::selectedAt) }

    /** Everyone who was picked but isn't going, by name. [Entry.cancelledBy] says why. */
    fun cancelled(eventId: String): Flow<Live<List<Entry>>> =
        peopleWho(EntryStatus.CANCELLED, eventId) { sortedByName() }

    /** Everyone who accepted their spot, by name. Once the spots are filled, this is who to expect. */
    fun enrolled(eventId: String): Flow<Live<List<Entry>>> =
        peopleWho(EntryStatus.ENROLLED, eventId) { sortedByName() }

    // Sorted on the phone, so that each list can have its own order without a search index for it.
    private fun peopleWho(
        status: EntryStatus,
        eventId: String,
        inOrder: List<Entry>.() -> List<Entry>,
    ): Flow<Live<List<Entry>>> =
        database.entries(eventId).whereEqualTo("status", status).live { it.toObjects<Entry>().inOrder() }
}

/** The way people read an alphabet: capitals make no difference, and É comes with E instead of after Z. */
internal fun List<Entry>.sortedByName(): List<Entry> = sortedWith(compareBy(Collator.getInstance(), Entry::name))
