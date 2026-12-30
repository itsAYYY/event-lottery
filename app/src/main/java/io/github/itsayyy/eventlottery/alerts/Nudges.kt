package io.github.itsayyy.eventlottery.alerts

import android.content.Context
import android.content.res.Resources
import androidx.core.content.edit
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.toObjects
import io.github.itsayyy.eventlottery.R
import io.github.itsayyy.eventlottery.data.Database
import io.github.itsayyy.eventlottery.data.Entry
import io.github.itsayyy.eventlottery.data.EntryStatus
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.data.Registration
import io.github.itsayyy.eventlottery.data.answerDeadline
import io.github.itsayyy.eventlottery.data.isOver
import io.github.itsayyy.eventlottery.data.registrationAt
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.live
import io.github.itsayyy.eventlottery.finding.minutes
import io.github.itsayyy.eventlottery.finding.numberText
import io.github.itsayyy.eventlottery.finding.timeLeft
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

/** Reminds an organizer of something they can do for one of their events. It's only a suggestion. */
sealed interface Nudge {
    val event: Event

    /** Stays the same for as long as it's about the same thing, so a removed one doesn't come back. */
    val id: String

    /** Joining has closed, and the [people] on the waiting list are still waiting for the draw. */
    data class DrawNames(override val event: Event, val people: Int) : Nudge {
        override val id get() = "draw ${event.id} ${event.registrationClosesAt.seconds}"
    }

    /** The event is tomorrow, and [going] people accepted their spot. */
    data class Tomorrow(override val event: Event, val going: Int, val date: LocalDate) : Nudge {
        override val id get() = "tomorrow ${event.id} $date"
    }

    /** This many [people] lose their spot within a day if they don't answer. The first one does at [deadline]. */
    data class NotAnswered(override val event: Event, val people: Int, val deadline: Instant) : Nudge {
        override val id get() = "answers ${event.id} ${deadline.epochSecond}"
    }
}

/** What a nudge says, in the list of alerts and on the phone. */
internal fun Nudge.title(words: Resources): String = when (this) {
    is Nudge.DrawNames -> words.getString(R.string.nudge_draw)
    is Nudge.Tomorrow -> words.getString(R.string.nudge_tomorrow, event.name)
    is Nudge.NotAnswered -> words.getQuantityString(R.plurals.nudge_answers, people, numberText(people))
}

internal fun Nudge.details(words: Resources, now: Instant): String = when (this) {
    is Nudge.DrawNames -> words.getQuantityString(R.plurals.nudge_draw_details, people, event.name, numberText(people))
    is Nudge.Tomorrow -> words.getQuantityString(R.plurals.nudge_tomorrow_details, going, numberText(going))
    is Nudge.NotAnswered -> {
        val left = timeLeft(now, deadline)
        val leftText = words.getQuantityString(left.unit, left.amount, numberText(left.amount))
        words.getQuantityString(R.plurals.nudge_answers_details, people, event.name, leftText)
    }
}

/** What to suggest for this event, given everyone who was picked for it and still has their spot. */
internal fun Event.nudges(picked: List<Entry>, now: Instant, zone: ZoneId): List<Nudge> = buildList {
    val isWaitingForDraw = drawnAt == null && waitingCount > 0 && registrationAt(now) == Registration.Closed
    if (isWaitingForDraw && !isOver(now)) add(Nudge.DrawNames(this@nudges, waitingCount))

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

/** The earlier, the more urgent. A draw that people are waiting for has been possible since joining closed. */
private val Nudge.urgency: Instant
    get() = when (this) {
        is Nudge.DrawNames -> event.registrationClosesAt.toInstant()
        is Nudge.Tomorrow -> event.startsAt.toInstant()
        is Nudge.NotAnswered -> deadline
    }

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
        val withPicked = combine(events, clock.minutes()) { all, now -> all.map { it to it.picksMatter(now) } }
            .distinctUntilChanged()
            .flatMapLatest { all ->
                if (all.isEmpty()) return@flatMapLatest flowOf(emptyList())
                combine(all.map { (event, picksMatter) -> pickedFor(event, picksMatter) }) { it.toList() }
            }
        return combine(withPicked, clock.minutes(), removed.ids) { all, now, gone -> all.nudgesAt(now, gone) }
            .distinctUntilChanged()
    }

    /** The same as [nudges], once, and straight from the server. Fails when there's no connection. */
    suspend fun nudgesNow(): List<Nudge> {
        val now = clock.instant()
        val events = database.eventsOrganizedBy(account.userId.first()).get(Source.SERVER).await().toObjects<Event>()
        val withPicked = events.map { event ->
            event to if (event.picksMatter(now)) event.picked().get(Source.SERVER).await().toObjects<Entry>() else emptyList()
        }
        return withPicked.nudgesAt(now, removed.ids.value)
    }

    private fun List<Pair<Event, List<Entry>>>.nudgesAt(now: Instant, gone: Set<String>): List<Nudge> =
        filter { (event, _) -> !event.removed }
            .flatMap { (event, picked) -> event.nudges(picked, now, zone) }
            .filter { it.id !in gone }
            .sortedBy(Nudge::urgency)

    /** Whether who was picked can matter right now. If not, that list is never loaded. */
    private fun Event.picksMatter(now: Instant): Boolean {
        val lastDeadline = drawnAt?.toInstant()?.plus(Duration.ofDays(answerDays.toLong()))
        val isWaitingForAnswers = lastDeadline != null && now < lastDeadline
        return !removed && takenSpots > 0 && (isWaitingForAnswers || isOn(now.atZone(zone).toLocalDate().plusDays(1), zone))
    }

    private fun Event.picked(): Query =
        database.entries(id).whereIn("status", listOf(EntryStatus.SELECTED, EntryStatus.ENROLLED))

    private fun pickedFor(event: Event, picksMatter: Boolean): Flow<Pair<Event, List<Entry>>> =
        if (picksMatter) event.picked().live { it.toObjects<Entry>() }.map { event to it.orNothing() } else flowOf(event to emptyList())

    private fun <T> Live<List<T>>.orNothing(): List<T> = (this as? Live.Here)?.value.orEmpty()
}
