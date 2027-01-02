package io.github.itsayyy.eventlottery.organizing

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.google.firebase.firestore.FirebaseFirestoreException
import io.github.itsayyy.eventlottery.EventLotteryApp
import io.github.itsayyy.eventlottery.alerts.Person
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.data.Handover
import io.github.itsayyy.eventlottery.data.Turn
import io.github.itsayyy.eventlottery.data.mostAnswerHours
import io.github.itsayyy.eventlottery.data.nextStart
import io.github.itsayyy.eventlottery.data.turnAt
import io.github.itsayyy.eventlottery.finding.EventRepository as FindingEvents
import io.github.itsayyy.eventlottery.finding.KEEP_READY_MILLISECONDS
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.Problem
import io.github.itsayyy.eventlottery.finding.minutes
import io.github.itsayyy.eventlottery.finding.problem
import java.time.Clock
import java.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What the page is about right now. All of it follows from the event, the handover and the time. */
sealed interface HandOverStage {
    /** It's still on its way, or it can't get here. */
    data class NotHere(val why: Live<Nothing>) : HandOverStage

    /** It was removed, or this person doesn't own it. */
    data object NotYours : HandOverStage

    /** Only co-organizers can take over, and there are none. */
    data object Nobody : HandOverStage

    /** There's less than an hour left for someone to answer, or the event [hasStarted]. */
    data class TooLate(val hasStarted: Boolean) : HandOverStage

    data class Choosing(
        val people: List<Person>,
        /** Who gets asked, in order. */
        val chosen: List<Person>,
        val hoursEach: Int,
        /** Every time that still fits before the event, for as many people as are chosen. */
        val hoursThatFit: List<Int>,
        val startsAt: Instant,
        /** Whether one more person would still get at least an hour. */
        val hasTimeForMore: Boolean,
        /** Someone else is still being asked while they're choosing again. */
        val stillAsked: Person? = null,
    ) : HandOverStage

    /** [now] has until [until] to answer, and then it's up to the ones in [next]. */
    data class Asking(val now: Person, val until: Instant, val next: List<Person>) : HandOverStage

    data object EveryoneSaidNo : HandOverStage

    /** Someone said yes, so this person is a co-organizer now. */
    data class TakenOver(val owner: String) : HandOverStage
}

data class HandOverState(
    val stage: HandOverStage = HandOverStage.NotHere(Live.Loading),
    /** Null until it's here. */
    val event: Event? = null,
    val isBusy: Boolean = false,
    /** Why nobody was asked. */
    val whyNot: HandoverStart? = null,
    val note: HandOverNote? = null,
    val asksToStop: Boolean = false,
)

/** What just happened, for the message at the bottom. */
enum class HandOverNote { ThreeIsTheMost, NoTimeForMore, NobodyIsAsked, StillAsked, NotHelpingAnymore, StillHelping }

/** Picks co-organizers to take over an event, asks them one after the other, and shows how that's going. */
@OptIn(ExperimentalCoroutinesApi::class)
class HandOverViewModel(
    private val eventId: String,
    event: Flow<Live<Event?>>,
    me: Flow<String>,
    minutes: Flow<Instant>,
    private val handovers: HandoverRepository,
) : ViewModel() {
    /** What this person picked on the page. */
    private data class Picks(
        val chosen: List<String> = emptyList(),
        val hoursEach: Int = 24,
        /** They want to choose again, also while someone is being asked. */
        val startsOver: Boolean = false,
        val isBusy: Boolean = false,
        val whyNot: HandoverStart? = null,
        val note: HandOverNote? = null,
        val asksToStop: Boolean = false,
    )

    private val tries = MutableStateFlow(1)
    private val picks = MutableStateFlow(Picks())

    private val handover: StateFlow<Live<Handover?>> = tries.flatMapLatest { handovers.handover(eventId) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(KEEP_READY_MILLISECONDS), Live.Loading)

    /**
     * When someone says yes, the old owner can't see the handover anymore. The phone doesn't always hear about the
     * new owner in that same moment, so it asks for the event again.
     */
    private val event = combine(tries, handover.map { it == Live.Failed(Problem.NotAllowed) }.distinctUntilChanged(), ::Pair)
        .flatMapLatest { event }

    private val helpers: Flow<Live<List<Person>>> = this.event
        .mapNotNull { (it as? Live.Here)?.value }
        .distinctUntilChangedBy { it.organizerIds to it.ownerId }
        .flatMapLatest { found ->
            flow<Live<List<Person>>> {
                emit(Live.Loading)
                emit(
                    try {
                        Live.Here(handovers.coOrganizers(found))
                    } catch (failure: FirebaseFirestoreException) {
                        Live.Failed(failure.problem)
                    },
                )
            }
        }
        .onStart { emit(Live.Loading) }

    val state: StateFlow<HandOverState> =
        combine(combine(this.event, helpers, handover) { event, helpers, handover -> Triple(event, helpers, handover) }, me, minutes, picks) { (event, helpers, handover), me, now, picks ->
            HandOverState(
                stage = stageOf(event, helpers, handover, me, now, picks),
                event = (event as? Live.Here)?.value,
                isBusy = picks.isBusy,
                whyNot = picks.whyNot,
                note = picks.note,
                asksToStop = picks.asksToStop,
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(KEEP_READY_MILLISECONDS), HandOverState())

    private fun stageOf(
        event: Live<Event?>,
        helpers: Live<List<Person>>,
        handover: Live<Handover?>,
        me: String,
        now: Instant,
        picks: Picks,
    ): HandOverStage {
        val found = when (event) {
            is Live.Here -> event.value
            is Live.Failed -> return HandOverStage.NotHere(event)
            Live.Loading -> return HandOverStage.NotHere(Live.Loading)
        }
        if (found == null || found.removed || me !in found.organizerIds) return HandOverStage.NotYours
        if (found.ownerId != me) return HandOverStage.TakenOver(found.ownerName)
        val people = when (helpers) {
            is Live.Here -> helpers.value
            is Live.Failed -> return HandOverStage.NotHere(helpers)
            Live.Loading -> return HandOverStage.NotHere(Live.Loading)
        }
        val asked = when (handover) {
            is Live.Here -> handover.value
            is Live.Failed -> return HandOverStage.NotHere(handover)
            Live.Loading -> return HandOverStage.NotHere(Live.Loading)
        }
        fun called(userId: String) = people.find { it.userId == userId } ?: Person(userId, "")
        val turn = asked?.turnAt(now, found)
        if (asked != null && !picks.startsOver) {
            if (turn is Turn.Of) {
                val next = asked.people.drop(asked.people.indexOf(turn.userId) + 1).filter { it in found.organizerIds }
                return HandOverStage.Asking(called(turn.userId), turn.until, next.map(::called))
            }
            if (turn == Turn.EveryoneSaidNo) return HandOverStage.EveryoneSaidNo
        }
        return choosingStage(found, people, picks.chosen, picks.hoursEach, now, stillAsked = (turn as? Turn.Of)?.let { called(it.userId) })
    }

    /** Puts someone at the end of the list, or takes them off it. */
    fun choose(person: Person) {
        val now = state.value.stage as? HandOverStage.Choosing ?: return
        val chosen = now.chosen.map { it.userId }
        when {
            person.userId in chosen -> change { copy(chosen = chosen - person.userId) }
            chosen.size == HandoverRepository.MOST_PEOPLE -> note(HandOverNote.ThreeIsTheMost)
            !now.hasTimeForMore -> note(HandOverNote.NoTimeForMore)
            else -> change { copy(chosen = chosen + person.userId) }
        }
    }

    fun setHours(hoursEach: Int) = change { copy(hoursEach = hoursEach) }

    /** Asks the first one. [askText] is for whoever is asked, and [refusedText] for the owner when everyone said no. */
    fun ask(askText: String, refusedText: String) {
        val now = state.value.stage as? HandOverStage.Choosing ?: return
        if (now.chosen.isEmpty()) return
        val plan = HandoverPlan(now.chosen.map { it.userId }, now.hoursEach, askText, refusedText)
        whileBusy {
            val result = handovers.start(eventId, plan)
            picks.update {
                if (result == HandoverStart.Asking) it.copy(isBusy = false, startsOver = false) else it.copy(isBusy = false, whyNot = result)
            }
        }
    }

    /** Whoever is being asked stays asked until they pick someone else. */
    fun chooseAgain() = change { copy(startsOver = true) }

    fun stopAsking() = whileBusy {
        val isStopped = handovers.cancel(eventId) == Saving.Done
        picks.update { it.copy(isBusy = false, startsOver = false, note = if (isStopped) HandOverNote.NobodyIsAsked else HandOverNote.StillAsked) }
    }

    fun askToStopHelping(asks: Boolean) = picks.update { it.copy(asksToStop = asks) }

    fun stopHelping() = whileBusy {
        val isDone = handovers.stopHelping(eventId) == Saving.Done
        picks.update { it.copy(isBusy = false, note = if (isDone) HandOverNote.NotHelpingAnymore else HandOverNote.StillHelping) }
    }

    /** Goes back to who's being asked. False when that means leaving the page. */
    fun back(): Boolean {
        val now = state.value.stage as? HandOverStage.Choosing
        if (now?.stillAsked == null) return false
        change { copy(startsOver = false) }
        return true
    }

    fun noteIsShown() = picks.update { it.copy(note = null) }

    fun tryAgain() {
        tries.value++
    }

    private fun note(note: HandOverNote) = picks.update { it.copy(note = note) }

    private fun change(change: Picks.() -> Picks) = picks.update { if (it.isBusy) it else it.change().copy(whyNot = null) }

    private fun whileBusy(work: suspend () -> Unit) {
        if (picks.value.isBusy) return
        picks.update { it.copy(isBusy = true, whyNot = null, asksToStop = false) }
        viewModelScope.launch { work() }
    }

    companion object {
        /** From an hour to three days. A day is where it starts. */
        val ANSWER_HOURS = listOf(1, 6, 12, 24, 48, 72)

        fun factory(eventId: String) = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as EventLotteryApp
                val database = app.dependencies.database
                val account = app.dependencies.account
                HandOverViewModel(
                    eventId = eventId,
                    event = FindingEvents(database).event(eventId),
                    me = account.userId,
                    minutes = Clock.systemUTC().minutes(),
                    handovers = HandoverRepository(database, account),
                )
            }
        }
    }
}

/**
 * Who the owner of [event] can pick from [people], with the ones in [chosen] by ID. Also for an owner who deletes
 * their profile and hasn't asked anyone yet.
 */
internal fun choosingStage(
    event: Event,
    people: List<Person>,
    chosen: List<String>,
    hoursEach: Int,
    now: Instant,
    stillAsked: Person? = null,
): HandOverStage {
    if (people.isEmpty()) return HandOverStage.Nobody
    val startsAt = event.nextStart(now)
    if (event.mostAnswerHours(people = 1, now) < 1) return HandOverStage.TooLate(hasStarted = now >= startsAt)
    // Someone can stop helping while they're on the list.
    val stillThere = chosen.mapNotNull { userId -> people.find { it.userId == userId } }
    val most = event.mostAnswerHours(stillThere.size.coerceAtLeast(1), now)
    val fits = HandOverViewModel.ANSWER_HOURS.filter { it <= most }
    return HandOverStage.Choosing(
        people = people,
        chosen = stillThere,
        hoursEach = fits.lastOrNull { it <= hoursEach } ?: 1,
        hoursThatFit = fits,
        startsAt = startsAt,
        hasTimeForMore = event.mostAnswerHours(stillThere.size + 1, now) >= 1,
        stillAsked = stillAsked,
    )
}
