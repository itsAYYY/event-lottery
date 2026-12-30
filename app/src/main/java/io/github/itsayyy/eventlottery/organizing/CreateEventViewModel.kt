package io.github.itsayyy.eventlottery.organizing

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.itsayyy.eventlottery.EventLotteryApp
import java.time.Clock
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Where saving stands. */
sealed interface Progress {
    data object Editing : Progress
    data object Busy : Progress
    data class Failed(val why: Saving.Reason) : Progress
    data object Done : Progress
}

data class CreateEventState(
    val eventId: String,
    val filled: FormState,
    val poster: PlacedPoster? = null,
    /** Whether there's anything worth keeping when the organizer leaves. */
    val isTouched: Boolean = false,
    /** This was started earlier, so it can also be cleared. */
    val wasKept: Boolean = false,
    val progress: Progress = Progress.Editing,
) {
    /** It's being saved or already out, so typing can't change it here any more. */
    val isSettled: Boolean get() = progress == Progress.Busy || progress == Progress.Done
}

/** Creates an event in four steps, and keeps it on the phone until it's out. */
class CreateEventViewModel(
    private val events: EventRepository,
    private val drafts: DraftStore,
    private val userId: Flow<String>,
    private val clock: Clock = Clock.systemDefaultZone(),
) : ViewModel() {
    private val _state = MutableStateFlow(emptyForm())
    val state: StateFlow<CreateEventState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val me = userId.first()
            drafts.read(me)?.let { kept ->
                _state.update { if (it.isTouched) it else it.continuing(kept) }
            }
            _state.map { it.worthKeeping() }.distinctUntilChanged().collectLatest { draft ->
                if (draft != null) drafts.keep(me, draft)
            }
        }
    }

    /** What the organizer typed or chose in [field]. */
    fun change(field: Field, change: EventForm.() -> EventForm) = edit { it.change(field, change) }

    fun change(change: EventForm.() -> EventForm) = edit { it.change(change) }

    /** Adds, moves or changes the poster, or takes it off when it's null. */
    fun setPoster(poster: PlacedPoster?) = _state.update { state ->
        if (state.isSettled) state else state.copy(poster = poster, isTouched = true, progress = Progress.Editing)
    }

    fun leaveField(field: Field) = _state.update { it.copy(filled = it.filled.leave(field)) }

    fun next() = _state.update { it.copy(filled = it.filled.next(::findProblems)) }

    /** Goes one step back. False on the first step, where going back means leaving. */
    fun back(): Boolean {
        val before = _state.value.filled.back() ?: return false
        _state.update { it.copy(filled = before) }
        return true
    }

    fun jumped() = _state.update { it.copy(filled = it.filled.jumped()) }

    fun create() {
        if (_state.value.isSettled) return
        val filled = _state.value.filled.check(::findProblems)
        val stopped = filled.stoppedAtMistake()
        _state.update { it.copy(filled = stopped ?: filled, progress = if (stopped == null) Progress.Busy else Progress.Editing) }
        if (stopped != null) return
        val poster = _state.value.poster
        viewModelScope.launch {
            when (val saving = events.create(_state.value.eventId, filled.form.toDraft(clock.zone), poster)) {
                Saving.Done -> {
                    _state.update { it.copy(progress = Progress.Done) }
                    drafts.forget(userId.first())
                }
                is Saving.Failed -> _state.update { it.copy(progress = Progress.Failed(saving.why)) }
            }
        }
    }

    fun startOver() {
        _state.value = emptyForm()
        viewModelScope.launch { drafts.forget(userId.first()) }
    }

    private fun edit(change: (FormState) -> FormState) = _state.update { state ->
        if (state.isSettled) return@update state
        state.copy(filled = change(state.filled).check(::findProblems), isTouched = true, progress = Progress.Editing)
    }

    private fun findProblems(form: EventForm) = form.problems(clock.instant(), clock.zone)

    private fun emptyForm() =
        CreateEventState(events.newEventId(), FormState(EventForm(opensOn = LocalDate.now(clock))).check(::findProblems))

    private fun CreateEventState.continuing(kept: KeptDraft) =
        copy(
            eventId = kept.eventId,
            filled = FormState(kept.form, kept.step).check(::findProblems),
            poster = kept.poster,
            isTouched = true,
            wasKept = true,
        )

    private fun CreateEventState.worthKeeping() =
        if (isTouched && progress != Progress.Done) KeptDraft(eventId, filled.form, filled.step, poster) else null

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as EventLotteryApp
                val account = app.dependencies.account
                CreateEventViewModel(
                    events = EventRepository(app.dependencies.database, account),
                    drafts = DraftStore(app.filesDir),
                    userId = account.userId,
                )
            }
        }
    }
}
