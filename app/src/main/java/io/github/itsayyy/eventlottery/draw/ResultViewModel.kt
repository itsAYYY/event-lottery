package io.github.itsayyy.eventlottery.draw

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.itsayyy.eventlottery.EventLotteryApp
import io.github.itsayyy.eventlottery.data.Entry
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.data.Poster
import io.github.itsayyy.eventlottery.finding.Action
import io.github.itsayyy.eventlottery.finding.DrawActions
import io.github.itsayyy.eventlottery.finding.EntryRepository
import io.github.itsayyy.eventlottery.finding.EventRepository
import io.github.itsayyy.eventlottery.finding.KEEP_READY_MILLISECONDS
import io.github.itsayyy.eventlottery.finding.LeaveResult
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.Standing
import io.github.itsayyy.eventlottery.finding.map
import io.github.itsayyy.eventlottery.finding.minutes
import io.github.itsayyy.eventlottery.finding.standingOf
import io.github.itsayyy.eventlottery.finding.whenSignedIn
import io.github.itsayyy.eventlottery.profile.SignIn
import java.time.Clock
import java.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

data class ResultState(
    /** Null inside [Live.Here] when there's no result to turn over, or not any more. */
    val result: Live<ResultDetails?> = Live.Loading,
    val action: Action = Action.None,
)

data class ResultDetails(
    val event: Event,
    val card: DrawnCard,
    /** Whether they turned [card] over on this screen. */
    val isTurned: Boolean,
    /** Where they stand right now. It changes once they answer, and it can change by itself. */
    val standing: Standing,
    val poster: Poster? = null,
)

/** What the screen can change. Only turning the card works without a connection. */
class ResultChanges(
    val turnedOver: (Entry, DrawnCard) -> Unit,
    val accept: suspend () -> AnswerResult,
    val decline: suspend () -> AnswerResult,
    val undo: suspend () -> AnswerResult,
    val leave: suspend () -> LeaveResult,
    /** Asks for the phone's ID again, after the first time failed. */
    val signInAgain: () -> Unit,
)

/** One result, and what someone does with it. */
@OptIn(ExperimentalCoroutinesApi::class)
class ResultViewModel(
    private val event: Flow<Live<Event?>>,
    private val myEntry: Flow<Live<Entry?>>,
    private val poster: Flow<Live<Poster?>>,
    signIn: Flow<SignIn>,
    private val minutes: Flow<Instant>,
    private val changes: ResultChanges,
) : ViewModel() {
    private val tries = MutableStateFlow(1)
    private val actions = DrawActions(viewModelScope, findPhone = { null })

    /** The card stays the one they turned, whatever happens to the event or their entry after that. */
    private val turned = MutableStateFlow<DrawnCard?>(null)

    private class Now(val event: Event, val entry: Entry?, val standing: Standing, val faceDown: DrawnCard?)

    private val now: Flow<Live<Now?>> = tries.flatMapLatest {
        signIn.whenSignedIn { me -> combine(event, myEntry, minutes) { event, entry, now -> nowOf(event, entry, me, now) } }
    }
    private val latest: StateFlow<Live<Now?>> = now.stateIn(viewModelScope, whileLooking, Live.Loading)

    private val posterIfAny: Flow<Poster?> = latest
        .map { (it as? Live.Here)?.value?.event?.hasPoster == true }
        .distinctUntilChanged()
        // The result doesn't wait for it, and does without one that won't load.
        .flatMapLatest { hasPoster -> if (hasPoster) poster.map { (it as? Live.Here)?.value } else flowOf(null) }

    val state: StateFlow<ResultState> = combine(latest, turned, posterIfAny, actions.action) { now, turned, poster, action ->
        ResultState(
            now.map { it?.detailsWith(turned, poster) },
            action,
        )
    }.stateIn(viewModelScope, whileLooking, ResultState())

    private fun nowOf(event: Live<Event?>, entry: Live<Entry?>, me: String, now: Instant): Live<Now?> {
        if (entry == Live.Loading) return Live.Loading
        if (entry is Live.Failed) return entry
        val mine = (entry as Live.Here).value
        return event.map { it?.let { found -> Now(found, mine, found.standingOf(me, mine, now), mine?.let { found.cardFor(mine, now) }) } }
    }

    private fun Now.detailsWith(turned: DrawnCard?, poster: Poster?): ResultDetails? {
        val card = turned ?: faceDown ?: return null
        return ResultDetails(event, card, isTurned = turned != null, standing, poster)
    }

    /** Call this the moment the card starts to turn, so what's saved is the result they really see. */
    fun turnOver() {
        val now = (latest.value as? Live.Here)?.value ?: return
        val entry = now.entry ?: return
        val card = now.faceDown ?: return
        turned.value = card
        changes.turnedOver(entry, card)
    }

    /** Names were drawn again while they were looking at this result, so there's another card. */
    fun takeNextCard() {
        turned.value = null
    }

    fun accept() = answer(changes.accept)

    fun decline() = answer(changes.decline)

    fun undo() = answer(changes.undo)

    private fun answer(change: suspend () -> AnswerResult) = actions.act {
        when (val result = change()) {
            AnswerResult.Saved -> Action.None
            else -> Action.CouldNotAnswer(result)
        }
    }

    fun leave() = actions.leave(changes.leave)

    fun tryAgain() {
        changes.signInAgain()
        tries.value++
    }

    companion object {
        private val whileLooking = SharingStarted.WhileSubscribed(KEEP_READY_MILLISECONDS)

        fun factory(eventId: String): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val dependencies = (this[APPLICATION_KEY] as EventLotteryApp).dependencies
                val account = dependencies.account
                val events = EventRepository(dependencies.database)
                val entries = EntryRepository(dependencies.database, account)
                val answers = AnswerRepository(dependencies.database, account)
                val results = ResultRepository(dependencies.database)
                ResultViewModel(
                    event = events.event(eventId),
                    myEntry = entries.myEntry(eventId),
                    poster = events.poster(eventId),
                    signIn = account.state,
                    minutes = Clock.systemUTC().minutes(),
                    changes = ResultChanges(
                        turnedOver = { entry, card -> results.turnedOver(entry, card.draw) },
                        accept = { answers.accept(eventId) },
                        decline = { answers.decline(eventId) },
                        undo = { answers.undo(eventId) },
                        leave = { entries.leave(eventId) },
                        signInAgain = account::signIn,
                    ),
                )
            }
        }
    }
}
