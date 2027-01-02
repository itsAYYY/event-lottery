package io.github.itsayyy.eventlottery.organizing

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.itsayyy.eventlottery.EventLotteryApp
import io.github.itsayyy.eventlottery.alerts.MessageRepository
import io.github.itsayyy.eventlottery.alerts.Sending
import io.github.itsayyy.eventlottery.data.Audience
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.finding.EventRepository as FindingEvents
import io.github.itsayyy.eventlottery.finding.KEEP_READY_MILLISECONDS
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.Problem
import java.time.Clock
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface EditEventState {
    data object Loading : EditEventState

    data class Unreachable(val why: Problem) : EditEventState

    /** It's gone, or someone else organizes it. */
    data object NotYours : EditEventState

    data class Open(
        val event: Event,
        val filled: FormState,
        val progress: EditProgress = EditProgress.Editing,
        val question: EditQuestion? = null,
    ) : EditEventState
}

sealed interface EditProgress {
    data object Editing : EditProgress
    data object Busy : EditProgress
    data class Failed(val why: Saving.Reason) : EditProgress

    /** The event is changed, but [stillToTell] haven't heard yet. */
    data class NotTold(val stillToTell: Set<Audience>) : EditProgress
    data class Done(val wereTold: Boolean) : EditProgress
}

/** What to ask before going on. */
enum class EditQuestion { TellPeople, SaveFirst }

/** What people planned around, so a change to one of these is worth an alert. */
enum class Plan { Date, Time, Place }

/** Everyone who's waiting and everyone who was picked. */
val Event.peopleInIt: Int get() = waitingCount + takenSpots

/** Changes an event that's already out, and tells the people who joined when their plans change. */
class EditEventViewModel(
    private val eventId: String,
    private val source: Flow<Live<Event?>>,
    private val userId: Flow<String>,
    private val events: EventRepository,
    private val messages: MessageRepository,
    keeper: PosterKeeper,
    private val clock: Clock = Clock.systemDefaultZone(),
) : ViewModel() {
    private val _state = MutableStateFlow<EditEventState>(EditEventState.Loading)
    val state: StateFlow<EditEventState> = _state.asStateFlow()

    /** Has a page of its own, where every change is saved right away. */
    val poster: StateFlow<PlacedPoster?> = keeper.current
        .mapNotNull { it as? Live.Here }
        .map { it.value }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(KEEP_READY_MILLISECONDS), null)

    init {
        load()
    }

    fun load() {
        _state.value = EditEventState.Loading
        viewModelScope.launch {
            val me = userId.first()
            // Only once. The form shouldn't change under the organizer's hands when someone joins.
            _state.value = when (val loaded = source.first { it != Live.Loading }) {
                is Live.Here -> openedFor(me, loaded.value)
                is Live.Failed -> EditEventState.Unreachable(loaded.why)
                Live.Loading -> EditEventState.Loading
            }
        }
    }

    fun change(field: Field, change: EventForm.() -> EventForm) = edit { it.change(field, change) }

    fun change(change: EventForm.() -> EventForm) = edit { it.change(change) }

    fun leaveField(field: Field) = fill { it.leave(field) }

    fun next() = fill { it.next(::findProblems) }

    fun jumped() = fill { it.jumped() }

    /** Goes one step back, or false when that means leaving. */
    fun back(): Boolean {
        val before = open?.filled?.back() ?: return false
        fill { before }
        return true
    }

    /** Whether the organizer can leave right away. Otherwise the screen asks about the changes first. */
    fun leave(): Boolean {
        val open = open ?: return true
        // The changes are on their way, so there's nothing left to ask.
        if (open.progress == EditProgress.Busy) return false
        if (open.progress is EditProgress.Done || open.progress is EditProgress.NotTold || !open.hasChanges) return true
        update { it.copy(question = EditQuestion.SaveFirst) }
        return false
    }

    fun closeQuestion() = update { it.copy(question = null) }

    /** Saves, unless something is wrong or people have to be told, which the organizer has to agree to. */
    fun save() {
        val open = open ?: return
        if (open.progress == EditProgress.Busy) return
        val filled = open.filled.check(::findProblems)
        val stopped = filled.stoppedAtMistake()
        when {
            stopped != null -> update { it.copy(filled = stopped, question = null) }
            open.changedPlans.isNotEmpty() && open.event.peopleInIt > 0 -> update { it.copy(question = EditQuestion.TellPeople) }
            else -> save(open, message = null)
        }
    }

    /** Saves and sends [message] to everyone who joined. */
    fun saveAndTell(message: String) {
        val open = open ?: return
        if (open.progress != EditProgress.Busy) save(open, message)
    }

    /** For when saving worked but telling people didn't. Whoever already heard doesn't get it twice. */
    fun tellAgain(message: String) {
        val missing = (open?.progress as? EditProgress.NotTold)?.stillToTell ?: return
        update { it.copy(progress = EditProgress.Busy) }
        viewModelScope.launch { tell(missing, message) }
    }

    private fun save(open: EditEventState.Open, message: String?) {
        update { it.copy(progress = EditProgress.Busy, question = null) }
        viewModelScope.launch {
            val before = open.event.toForm(clock.zone).toDraft(clock.zone)
            when (val saving = events.edit(eventId, before, open.filled.form.toDraft(clock.zone))) {
                is Saving.Failed -> update { it.copy(progress = EditProgress.Failed(saving.why)) }
                Saving.Done -> if (message == null) update { it.copy(progress = EditProgress.Done(wereTold = false)) } else tell(EVERYONE, message)
            }
        }
    }

    private suspend fun tell(audiences: Set<Audience>, message: String) {
        val stillToTell = audiences.filterTo(mutableSetOf()) { audience ->
            val sending = when (audience) {
                Audience.WAITING -> messages.messageWaitingList(eventId, message)
                else -> messages.messageSelected(eventId, message)
            }
            sending is Sending.Failed
        }
        val progress = if (stillToTell.isEmpty()) EditProgress.Done(wereTold = true) else EditProgress.NotTold(stillToTell)
        update { it.copy(progress = progress) }
    }

    private val open: EditEventState.Open? get() = _state.value as? EditEventState.Open

    private fun update(change: (EditEventState.Open) -> EditEventState.Open) =
        _state.update { if (it is EditEventState.Open) change(it) else it }

    private fun fill(change: (FormState) -> FormState) = update { it.copy(filled = change(it.filled)) }

    private fun edit(change: (FormState) -> FormState) = update { open ->
        val isSettled = open.progress != EditProgress.Editing && open.progress !is EditProgress.Failed
        if (isSettled) open else open.copy(filled = change(open.filled).check(::findProblems), progress = EditProgress.Editing)
    }

    private fun findProblems(form: EventForm) = form.problems(clock.instant(), clock.zone, open?.event)

    private fun openedFor(me: String, event: Event?): EditEventState =
        if (event == null || event.removed || me !in event.organizerIds) {
            EditEventState.NotYours
        } else {
            EditEventState.Open(event, FormState(event.toForm(clock.zone)))
        }

    private val EditEventState.Open.hasChanges: Boolean get() = filled.form != event.toForm(clock.zone)

    private val EditEventState.Open.changedPlans: Set<Plan> get() = event.toForm(clock.zone).plansChangedIn(filled.form)

    companion object {
        private val EVERYONE = setOf(Audience.WAITING, Audience.SELECTED)

        fun factory(eventId: String) = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as EventLotteryApp
                val database = app.dependencies.database
                val account = app.dependencies.account
                val found = FindingEvents(database)
                EditEventViewModel(
                    eventId = eventId,
                    source = found.event(eventId),
                    userId = account.userId,
                    events = EventRepository(database, account),
                    messages = MessageRepository(database, account),
                    keeper = EventPoster(eventId, found.event(eventId), found.poster(eventId), PosterRepository(database)),
                )
            }
        }
    }
}

/** What someone who already planned to come should hear about. */
internal fun EventForm.plansChangedIn(after: EventForm): Set<Plan> = buildSet {
    if (date != after.date) add(Plan.Date)
    if (time != after.time) add(Plan.Time)
    if (place.trim() != after.place.trim()) add(Plan.Place)
}
