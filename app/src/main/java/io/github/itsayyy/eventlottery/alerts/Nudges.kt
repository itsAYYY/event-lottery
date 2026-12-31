package io.github.itsayyy.eventlottery.alerts

import android.content.Context
import androidx.core.content.edit
import com.google.firebase.firestore.toObjects
import io.github.itsayyy.eventlottery.data.Database
import io.github.itsayyy.eventlottery.data.Entry
import io.github.itsayyy.eventlottery.data.EntryStatus
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.data.answerDeadline
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.live
import io.github.itsayyy.eventlottery.finding.minutes
import io.github.itsayyy.eventlottery.profile.PhoneAccount
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/** Suggests that an organizer sends people a message. Nobody has to do anything with it. */
sealed interface Nudge {
    val event: Event

    /** Stays the same for as long as it's about the same thing, so a removed one doesn't come back. */
    val id: String

    /** The event is tomorrow, and [going] people accepted their spot. */
    data class Tomorrow(override val event: Event, val going: Int, val date: LocalDate) : Nudge {
        override val id get() = "tomorrow ${event.id} $date"
    }

    /** This many [people] lose their spot within a day if they don't answer. The first one does at [deadline]. */
    data class NotAnswered(override val event: Event, val people: Int, val deadline: Instant) : Nudge {
        override val id get() = "answers ${event.id} ${deadline.epochSecond}"
    }
}

/** What to suggest for this event, given everyone who was picked for it and still has their spot. */
internal fun Event.nudges(picked: List<Entry>, now: Instant, zone: ZoneId): List<Nudge> = buildList {
    val going = picked.count { it.status == EntryStatus.ENROLLED }
    val tomorrow = now.atZone(zone).toLocalDate().plusDays(1)
    if (going > 0 && isOn(tomorrow, zone)) add(Nudge.Tomorrow(this@nudges, going, tomorrow))

    val endingSoon = picked.filter { it.status == EntryStatus.SELECTED }
        .mapNotNull(::answerDeadline)
        .filter { now >= it - ONE_DAY && now < it }
    // With one day to answer, it would show up right after the draw.
    if (answerDays > 1 && endingSoon.isNotEmpty()) add(Nudge.NotAnswered(this@nudges, endingSoon.size, endingSoon.min()))
}

private fun Event.isOn(date: LocalDate, zone: ZoneId): Boolean {
    val first = startsAt.toInstant().atZone(zone).toLocalDate()
    return date == first || (repeatsWeekly && date > first && date.dayOfWeek == first.dayOfWeek)
}

private val ONE_DAY = Duration.ofDays(1)

/** Which nudges someone removed on this phone. */
class RemovedNudges(context: Context) {
    private val notes = context.getSharedPreferences("nudges", Context.MODE_PRIVATE)
    private val removed = MutableStateFlow(notes.getStringSet(KEY, null).orEmpty())

    val ids: StateFlow<Set<String>> get() = removed

    fun add(nudges: List<Nudge>) = save(removed.value + nudges.map(Nudge::id))

    /** For Undo. */
    fun takeOut(nudges: List<Nudge>) = save(removed.value - nudges.map(Nudge::id).toSet())

    private fun save(ids: Set<String>) {
        removed.value = ids
        notes.edit { putStringSet(KEY, ids) }
    }

    private companion object {
        const val KEY = "removed"
    }
}

/** The nudges for whoever is using this phone, about the events they own or help run. */
class NudgeRepository(
    private val database: Database,
    private val account: PhoneAccount,
    private val removed: RemovedNudges,
    private val clock: Clock = Clock.systemUTC(),
    private val zone: ZoneId = ZoneId.systemDefault(),
) {
    /**
     * The most urgent one first. They're only suggestions, so while they load, or when they can't, there just
     * aren't any.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun nudges(): Flow<List<Nudge>> {
        val events = account.userId.flatMapLatest { me ->
            database.eventsOrganizedBy(me).live { it.toObjects<Event>() }.map { it.orNothing() }
        }
        val picked = events
            .map { all -> all.filter { it.mayNeedNudge() } }
            .distinctUntilChanged()
            .flatMapLatest { some -> if (some.isEmpty()) flowOf(emptyList()) else combine(some.map(::withPicked)) { it.toList() } }
        return combine(picked, clock.minutes(), removed.ids) { all, now, gone ->
            all.flatMap { (event, people) -> event.nudges(people, now, zone) }
                .filter { it.id !in gone }
                .sortedBy { if (it is Nudge.NotAnswered) it.deadline else it.event.startsAt.toInstant() }
        }.distinctUntilChanged()
    }

    /** Leaves out the events that can't have any, so their lists of people are never loaded. */
    private fun Event.mayNeedNudge(): Boolean {
        val now = clock.instant()
        val lastDeadline = drawnAt?.toInstant()?.plus(Duration.ofDays(answerDays.toLong()))
        val isWaitingForAnswers = lastDeadline != null && now < lastDeadline
        return !removed && takenSpots > 0 && (isWaitingForAnswers || isOn(now.atZone(zone).toLocalDate().plusDays(1), zone))
    }

    private fun withPicked(event: Event): Flow<Pair<Event, List<Entry>>> =
        database.entries(event.id)
            .whereIn("status", listOf(EntryStatus.SELECTED, EntryStatus.ENROLLED))
            .live { it.toObjects<Entry>() }
            .map { event to it.orNothing() }

    private fun <T> Live<List<T>>.orNothing(): List<T> = (this as? Live.Here)?.value.orEmpty()
}
