package io.github.itsayyy.eventlottery.profile

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.itsayyy.eventlottery.EventLotteryApp
import io.github.itsayyy.eventlottery.alerts.Person
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.data.mostAnswerHours
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.organizing.DraftStore
import io.github.itsayyy.eventlottery.organizing.HandOverStage
import io.github.itsayyy.eventlottery.organizing.HandoverPlan
import io.github.itsayyy.eventlottery.organizing.HandoverRepository
import io.github.itsayyy.eventlottery.organizing.choosingStage
import java.time.Clock
import java.time.Instant
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** What someone picked for one of their events. */
sealed interface EventChoice {
    data object TakeDown : EventChoice

    /** Asks [people] in this order. */
    data class HandOver(val people: List<Person>, val hoursEach: Int) : EventChoice
}

/** Why an event can only be taken down. */
enum class OnlyDown { NobodyHelps, NoTimeLeft, LastOrganizer }

enum class DeletingProblem { PasswordMissing, PasswordWrong, OtherGoogleAccount, ManyTries, NoConnection, SomethingElse }

/** Picking who gets asked to take over [own], before it's a choice. */
data class PickingPeople(val own: OwnEvent, val chosen: List<String> = emptyList(), val hoursEach: Int = 24)

data class DeletingState(
    /** The events that need a choice. */
    val events: Live<List<OwnEvent>> = Live.Loading,
    val choices: Map<String, EventChoice> = emptyMap(),
    val picking: PickingPeople? = null,
    val password: String = "",
    val problem: DeletingProblem? = null,
    /** The names of events that changed while they were choosing, so they have to choose again. */
    val changed: List<String> = emptyList(),
    val isAsking: Boolean = false,
    val isBusy: Boolean = false,
    val isGone: Boolean = false,
) {
    val isDecided: Boolean get() = events is Live.Here && events.value.all { it.event.id in choices }
}

/** What the alerts say, in the words of the screen. */
interface HandoverWords {
    fun takeDown(event: Event): String

    fun ask(event: Event, hoursEach: Int): String

    fun refused(event: Event): String
}

/** Null when it can also be handed over. */
fun OwnEvent.onlyDown(me: String, now: Instant): OnlyDown? = when {
    event.ownerId != me -> OnlyDown.LastOrganizer
    coOrganizers.isEmpty() -> OnlyDown.NobodyHelps
    event.mostAnswerHours(people = 1, now) < 1 -> OnlyDown.NoTimeLeft
    else -> null
}

/** Behind the page for deleting a profile. Nothing happens to any event before they say yes at the very end. */
class DeleteProfileViewModel(
    val account: StateFlow<SignIn>,
    private val findEvents: suspend () -> OwnEvents,
    private val delete: suspend (Proof?, Map<String, EventPlan>) -> AccountResult,
    private val clock: Clock = Clock.systemUTC(),
) : ViewModel() {
    /** Changes with every letter of the password, so it isn't a flow. See [ProfileViewModel.form]. */
    var state by mutableStateOf(DeletingState())
        private set

    init {
        load()
    }

    fun load() {
        state = state.copy(events = Live.Loading)
        viewModelScope.launch { state = state.found(findEvents()) }
    }

    private fun DeletingState.found(events: OwnEvents): DeletingState = when (events) {
        is OwnEvents.Failed -> copy(events = Live.Failed(events.why))
        is OwnEvents.Found -> copy(events = Live.Here(events.events), choices = choices.filterKeys { id -> events.events.any { it.event.id == id } })
    }

    fun takeDown(eventId: String) = choose(eventId, EventChoice.TakeDown)

    private fun choose(eventId: String, choice: EventChoice) {
        if (state.isBusy) return
        state = state.copy(choices = state.choices + (eventId to choice), picking = null, changed = emptyList(), problem = null)
    }

    /** Opens the page for picking co-organizers, with the ones they picked before. */
    fun handOver(own: OwnEvent) {
        if (state.isBusy) return
        val before = state.choices[own.event.id] as? EventChoice.HandOver
        val chosen = before?.people.orEmpty().map { it.userId }
        state = state.copy(picking = PickingPeople(own, chosen, before?.hoursEach ?: 24))
    }

    fun stopPicking() {
        state = state.copy(picking = null)
    }

    /** The same page as when an owner hands over an event without leaving. */
    fun stage(now: Instant = clock.instant()): HandOverStage? =
        state.picking?.let { choosingStage(it.own.event, it.own.coOrganizers, it.chosen, it.hoursEach, now) }

    /** Puts someone at the end of the list, or takes them off it. False when there's no room for one more. */
    fun pick(person: Person): Boolean {
        val stage = stage() as? HandOverStage.Choosing ?: return true
        val picking = state.picking ?: return true
        val chosen = stage.chosen.map { it.userId }
        val isIn = person.userId in chosen
        if (!isIn && (chosen.size == HandoverRepository.MOST_PEOPLE || !stage.hasTimeForMore)) return false
        state = state.copy(picking = picking.copy(chosen = if (isIn) chosen - person.userId else chosen + person.userId))
        return true
    }

    fun setHours(hoursEach: Int) {
        state = state.copy(picking = state.picking?.copy(hoursEach = hoursEach))
    }

    /** They're done picking. Nobody is asked yet. */
    fun keepPicks() {
        val stage = stage() as? HandOverStage.Choosing ?: return
        val eventId = state.picking?.own?.event?.id ?: return
        if (stage.chosen.isNotEmpty()) choose(eventId, EventChoice.HandOver(stage.chosen, stage.hoursEach))
    }

    fun typePassword(password: String) {
        state = state.copy(password = password, problem = null)
    }

    /** Asks if they're sure. False when an event still needs a choice. */
    fun askToDelete(): Boolean {
        if (state.isBusy) return true
        if (!state.isDecided) return false
        val needsPassword = (account.value as? SignIn.Done)?.account?.hasPassword == true
        state = if (needsPassword && state.password.isEmpty()) {
            state.copy(problem = DeletingProblem.PasswordMissing)
        } else {
            state.copy(isAsking = true, problem = null)
        }
        return true
    }

    fun keepProfile() {
        state = state.copy(isAsking = false)
    }

    /** [idToken] is from the Google account they picked, for someone without a password. */
    fun deleteIt(words: HandoverWords, idToken: String? = null) {
        if (state.isBusy) return
        val events = (state.events as? Live.Here)?.value ?: return
        val account = (account.value as? SignIn.Done)?.account
        val proof = when {
            account == null -> null
            idToken != null -> Proof.Google(idToken)
            else -> Proof.Password(state.password)
        }
        val plans = events.associate { it.event.id to state.choices.getValue(it.event.id).asPlan(it.event, words) }
        state = state.copy(isAsking = false, isBusy = true, problem = null, changed = emptyList())
        viewModelScope.launch {
            val result = delete(proof, plans)
            if (result is AccountResult.EventsNeedPlans) chooseAgain(result.eventIds, events)
            state = when (result) {
                AccountResult.Done -> state.copy(isGone = true)
                is AccountResult.EventsNeedPlans -> state.copy(isBusy = false)
                else -> state.copy(isBusy = false, problem = result.asDeletingProblem(usedGoogle = idToken != null))
            }
        }
    }

    private suspend fun chooseAgain(eventIds: Set<String>, before: List<OwnEvent>) {
        val found = findEvents()
        val now = (found as? OwnEvents.Found)?.events.orEmpty()
        val names = eventIds.mapNotNull { id -> (now + before).find { it.event.id == id }?.event?.name }
        state = state.copy(choices = state.choices - eventIds, changed = names).found(found)
    }

    private fun EventChoice.asPlan(event: Event, words: HandoverWords): EventPlan = when (this) {
        EventChoice.TakeDown -> EventPlan.TakeDown(words.takeDown(event))
        is EventChoice.HandOver ->
            EventPlan.HandOver(HandoverPlan(people.map { it.userId }, hoursEach, words.ask(event, hoursEach), words.refused(event)))
    }

    private fun AccountResult.asDeletingProblem(usedGoogle: Boolean) = when (this) {
        AccountResult.Problem.WrongEmailOrPassword -> if (usedGoogle) DeletingProblem.OtherGoogleAccount else DeletingProblem.PasswordWrong
        AccountResult.Problem.TooManyTries -> DeletingProblem.ManyTries
        AccountResult.Problem.NoConnection -> DeletingProblem.NoConnection
        else -> DeletingProblem.SomethingElse
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as EventLotteryApp
                val account = app.dependencies.account
                val profiles = ProfileRepository(app.dependencies.database, account, DraftStore(app.filesDir))
                DeleteProfileViewModel(account.state, profiles::eventsToDecide, profiles::delete)
            }
        }
    }
}
