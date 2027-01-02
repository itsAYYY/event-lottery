package io.github.itsayyy.eventlottery.alerts

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.itsayyy.eventlottery.EventLotteryApp
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.data.Invite
import io.github.itsayyy.eventlottery.data.InviteKind
import io.github.itsayyy.eventlottery.finding.EventRepository
import io.github.itsayyy.eventlottery.finding.KEEP_READY_MILLISECONDS
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.Problem
import io.github.itsayyy.eventlottery.finding.whenSignedIn
import io.github.itsayyy.eventlottery.organizing.Saving
import io.github.itsayyy.eventlottery.profile.SignIn
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** An event with everyone who was invited to it, for the organizer [me]. */
data class EventInvites(val event: Event, val invites: List<Invite>, val me: String)

/** What came of looking for someone. */
sealed interface SearchOutcome {
    data object NothingTyped : SearchOutcome
    data object Nobody : SearchOutcome

    /** Nobody can tell them apart by what was typed, so they can't be invited with it. */
    data class SeveralPeople(val typed: TypedContact) : SearchOutcome

    /** [whyNot] is why inviting them didn't work, once the organizer tried. */
    data class OnePerson(val person: Person, val whyNot: InviteResult? = null) : SearchOutcome

    data class Failed(val why: Problem) : SearchOutcome
}

enum class TypedContact { Name, Email, Phone }

data class InviteState(
    /** Null inside when the event is gone, or this person doesn't run it. */
    val everything: Live<EventInvites?> = Live.Loading,
    val isLooking: Boolean = false,
    val search: SearchOutcome? = null,
    /** Who something is being saved for right now. */
    val busyWith: String? = null,
    val question: TakingOff? = null,
    val note: InviteNote? = null,
)

/** What just happened to [person], for the message at the bottom. */
sealed interface InviteNote {
    val person: Person

    data class Asked(override val person: Person, val result: InviteResult) : InviteNote

    /** They were a co-organizer, or [wasAsked] to be one. */
    data class TakenOff(override val person: Person, val wasAsked: Boolean, val result: Saving) : InviteNote
}

/** Someone to take off the co-organizers. It asks first. [wasAsked] is for someone who hasn't answered yet. */
data class TakingOff(val person: Person, val wasAsked: Boolean)

/** Finds people for an event, invites them, and follows what they say. [kind] is what they're invited to. */
@OptIn(ExperimentalCoroutinesApi::class)
class InviteViewModel(
    private val eventId: String,
    private val kind: InviteKind,
    event: Flow<Live<Event?>>,
    signIn: Flow<SignIn>,
    private val invites: InviteRepository,
    private val saved: SavedStateHandle,
    /** Asks for the phone's ID again, after the first time failed. */
    private val signInAgain: () -> Unit,
) : ViewModel() {
    private val tries = MutableStateFlow(1)
    private val doing = MutableStateFlow(InviteState())
    private var looking: Job? = null

    /** What the organizer typed to find someone. */
    val typed: StateFlow<String> = saved.getStateFlow(TYPED, "")

    private val everything: Flow<Live<EventInvites?>> = tries.flatMapLatest {
        signIn.whenSignedIn { me -> combine(event, invites.invitesTo(eventId)) { event, invites -> together(event, invites, me) } }
    }

    val state: StateFlow<InviteState> = combine(everything, doing) { everything, doing -> doing.copy(everything = everything) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(KEEP_READY_MILLISECONDS), InviteState())

    private fun together(event: Live<Event?>, invites: Live<List<Invite>>, me: String): Live<EventInvites?> {
        val found = when (event) {
            is Live.Here -> event.value
            is Live.Failed -> return event
            Live.Loading -> return Live.Loading
        }
        // Checked first, because the invites can't be read by anyone else.
        if (found == null || found.removed || me !in found.organizerIds) return Live.Here(null)
        return when (invites) {
            is Live.Here -> Live.Here(EventInvites(found, invites.value, me), isOld = event.isOld || invites.isOld)
            is Live.Failed -> invites
            Live.Loading -> Live.Loading
        }
    }

    /** What was found before isn't about these words any more. */
    fun type(text: String) {
        looking?.cancel()
        saved[TYPED] = text
        doing.update { it.copy(isLooking = false, search = null) }
    }

    fun find() {
        val text = typed.value.trim()
        if (doing.value.isLooking) return
        if (text.isEmpty()) return doing.update { it.copy(search = SearchOutcome.NothingTyped) }
        doing.update { it.copy(isLooking = true, search = null) }
        looking = viewModelScope.launch {
            val search = when (val answer = invites.findPeople(text)) {
                is PeopleSearch.Failed -> SearchOutcome.Failed(answer.why)
                is PeopleSearch.Found -> when (answer.people.size) {
                    0 -> SearchOutcome.Nobody
                    1 -> SearchOutcome.OnePerson(answer.people.single())
                    else -> SearchOutcome.SeveralPeople(contactIn(text))
                }
            }
            doing.update { it.copy(isLooking = false, search = search) }
        }
    }

    private fun contactIn(text: String) = when {
        '@' in text -> TypedContact.Email
        text.none(Char::isLetter) -> TypedContact.Phone
        else -> TypedContact.Name
    }

    /** Invites someone who was found, or asks someone again who said no. [text] is what their alert says. */
    fun invite(person: Person, text: String) = whileBusyWith(person.userId) {
        val result = when (kind) {
            InviteKind.WAITING_LIST -> invites.inviteToWaitingList(eventId, person, text)
            InviteKind.CO_ORGANIZER -> invites.inviteCoOrganizer(eventId, person, text)
        }
        val isOnTop = (doing.value.search as? SearchOutcome.OnePerson)?.person == person
        if (isOnTop && result == InviteResult.Invited) saved[TYPED] = ""
        doing.update {
            when {
                !isOnTop -> it.copy(note = InviteNote.Asked(person, result))
                // They're in the list below now.
                result == InviteResult.Invited -> it.copy(search = null, note = InviteNote.Asked(person, result))
                // It says why right under their name.
                else -> it.copy(search = SearchOutcome.OnePerson(person, result))
            }
        }
    }

    fun askToTakeOff(person: TakingOff?) = doing.update { it.copy(question = person) }

    /** Does what [InviteState.question] asked. [text] is what someone who was a co-organizer gets to read. */
    fun takeOff(text: String) {
        val (person, wasAsked) = doing.value.question ?: return
        doing.update { it.copy(question = null) }
        whileBusyWith(person.userId) {
            val result = if (wasAsked) invites.takeBack(eventId, person) else invites.removeCoOrganizer(eventId, person, text)
            doing.update { it.copy(note = InviteNote.TakenOff(person, wasAsked, result)) }
        }
    }

    /** One at a time, so it's always clear who a message is about. */
    private fun whileBusyWith(userId: String, work: suspend () -> Unit) {
        if (doing.value.busyWith != null) return
        doing.update { it.copy(busyWith = userId) }
        viewModelScope.launch {
            work()
            doing.update { it.copy(busyWith = null) }
        }
    }

    fun noteIsShown() = doing.update { it.copy(note = null) }

    fun tryAgain() {
        signInAgain()
        tries.value++
    }

    companion object {
        private const val TYPED = "typed"

        fun factory(eventId: String, kind: InviteKind): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val (database, account) = (this[APPLICATION_KEY] as EventLotteryApp).dependencies.run { database to account }
                InviteViewModel(
                    eventId = eventId,
                    kind = kind,
                    event = EventRepository(database).event(eventId),
                    signIn = account.state,
                    invites = InviteRepository(database, account),
                    saved = createSavedStateHandle(),
                    signInAgain = account::signIn,
                )
            }
        }
    }
}
