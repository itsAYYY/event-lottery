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
    val form: EventForm,
    val step: FormStep = FormStep.About,
    /** Whether there's anything worth keeping when the organizer leaves. */
    val isTouched: Boolean = false,
    /** This was started earlier, so it can also be cleared. */
    val wasKept: Boolean = false,
    /** Every mistake in the form, also the ones that would be rude to show already. */
    val problems: Map<Field, DraftProblem> = emptyMap(),
    /** The fields where a mistake shows. */
    val checked: Set<Field> = emptySet(),
    /** A mistake the screen still has to scroll to. */
    val jumpTo: Field? = null,
    val progress: Progress = Progress.Editing,
) {
    val shownProblems: Map<Field, DraftProblem> get() = problems.filterKeys { it in checked }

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
    fun change(field: Field, change: EventForm.() -> EventForm) = _state.update { state ->
        if (state.isSettled) return@update state
        // A mistake that shows goes away by itself once it's fixed. A new one waits until they leave the field.
        val checked = if (field in state.shownProblems) state.checked else state.checked - field
        state.copy(form = state.form.change(), checked = checked).edited()
    }

    /** For the switches, which can't be wrong by themselves. */
    fun change(change: EventForm.() -> EventForm) =
        _state.update { if (it.isSettled) it else it.copy(form = it.form.change()).edited() }

    fun leaveField(field: Field) = _state.update { state ->
        if (state.form.isEmpty(field)) return@update state
        // Moving one day can make another one wrong.
        val alsoAffected = when (field) {
            Field.Date -> listOf(Field.Closes)
            Field.Closes -> listOf(Field.Opens)
            Field.Spots -> listOf(Field.Limit)
            else -> emptyList()
        }
        state.copy(checked = state.checked + field + alsoAffected.filterNot(state.form::isEmpty))
    }

    /** Goes on to the next step, unless something in this one is still wrong. */
    fun next() = _state.update { state ->
        val upToHere = FormStep.entries.take(state.step.ordinal + 1)
        state.withProblems().stopAtMistake(upToHere)
            ?: state.copy(step = FormStep.entries[state.step.ordinal + 1], jumpTo = null)
    }

    /** Goes one step back. False on the first step, where going back means leaving. */
    fun back(): Boolean {
        val step = _state.value.step
        if (step == FormStep.entries.first()) return false
        _state.update { it.copy(step = FormStep.entries[step.ordinal - 1], jumpTo = null) }
        return true
    }

    fun jumped() = _state.update { it.copy(jumpTo = null) }

    fun create() {
        if (_state.value.progress == Progress.Busy) return
        val stopped = _state.value.withProblems().stopAtMistake(FormStep.entries)
        if (stopped != null) {
            _state.value = stopped
            return
        }
        _state.update { it.copy(progress = Progress.Busy) }
        viewModelScope.launch {
            val state = _state.value
            when (val saving = events.create(state.eventId, state.form.toDraft(clock.zone))) {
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

    private fun emptyForm() = CreateEventState(events.newEventId(), EventForm(opensOn = LocalDate.now(clock))).withProblems()

    private fun CreateEventState.continuing(kept: KeptDraft) =
        copy(eventId = kept.eventId, form = kept.form, step = kept.step, isTouched = true, wasKept = true).withProblems()

    private fun CreateEventState.worthKeeping() =
        if (isTouched && progress != Progress.Done) KeptDraft(eventId, form, step) else null

    private fun CreateEventState.edited() = copy(isTouched = true, progress = Progress.Editing).withProblems()

    private fun CreateEventState.withProblems() = copy(problems = form.problems(clock.instant(), clock.zone))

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

/** Opens the first of [steps] with a mistake and shows all of its mistakes, or null when there are none. */
private fun CreateEventState.stopAtMistake(steps: List<FormStep>): CreateEventState? {
    val first = problems.keys.filter { it.step in steps }.minOrNull() ?: return null
    return copy(step = first.step, checked = checked + Field.entries.filter { it.step == first.step }, jumpTo = first)
}
