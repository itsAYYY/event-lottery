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
import io.github.itsayyy.eventlottery.draw.EventPeople
import io.github.itsayyy.eventlottery.draw.PeopleRepository
import io.github.itsayyy.eventlottery.finding.EventRepository
import io.github.itsayyy.eventlottery.finding.KEEP_READY_MILLISECONDS
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.whenSignedIn
import io.github.itsayyy.eventlottery.organizing.ALERT_LENGTH
import io.github.itsayyy.eventlottery.profile.SignIn
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Who gets a message. The three in the middle are all people who were picked and still have their spot. */
enum class MessageTo {
    Waiting,
    Everyone,
    Accepted,
    NotAnswered,
    Cancelled,
    ;

    val isSelected: Boolean get() = this != Waiting && this != Cancelled
}

/** How many people would get a message right now. */
internal fun EventPeople.count(to: MessageTo): Int = when (to) {
    MessageTo.Waiting -> waiting.size
    MessageTo.Everyone -> selected.size + enrolled.size
    MessageTo.Accepted -> enrolled.size
    MessageTo.NotAnswered -> selected.size
    MessageTo.Cancelled -> cancelled.size
}

data class MessageState(
    /** Null inside when the event is gone, or this person doesn't run it. */
    val people: Live<EventPeople?> = Live.Loading,
    val to: MessageTo = MessageTo.Waiting,
    val isSending: Boolean = false,
    /** They tapped Send without writing anything. */
    val saysNothing: Boolean = false,
    /** How it went. */
    val sending: Sending? = null,
) {
    val isDone: Boolean get() = sending is Sending.Sent || sending is Sending.OnItsWay
}

/** Writes a message to some of the people in an event. */
@OptIn(ExperimentalCoroutinesApi::class)
class SendMessageViewModel(
    private val eventId: String,
    event: Flow<Live<Event?>>,
    people: Flow<Live<EventPeople>>,
    signIn: Flow<SignIn>,
    private val messages: MessageRepository,
    private val saved: SavedStateHandle,
    /** Who it's for when the page opens. Null for a list that has people in it. */
    firstTo: MessageTo? = null,
    /** Asks for the phone's ID again, after the first time failed. */
    private val signInAgain: () -> Unit = {},
) : ViewModel() {
    private val tries = MutableStateFlow(1)
    private val doing = MutableStateFlow(MessageState())

    val typed: StateFlow<String> = saved.getStateFlow(TYPED, "")

    private val chosen: StateFlow<MessageTo?> = saved.getStateFlow(TO, firstTo)

    private val everyone: Flow<Live<EventPeople?>> = tries.flatMapLatest {
        signIn.whenSignedIn { me -> combine(event, people) { event, people -> together(event, people, me) } }
    }

    val state: StateFlow<MessageState> = combine(everyone, chosen, doing) { everyone, chosen, doing ->
        doing.copy(people = everyone, to = chosen ?: (everyone as? Live.Here)?.value.firstWithPeople())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(KEEP_READY_MILLISECONDS), MessageState())

    private fun together(event: Live<Event?>, people: Live<EventPeople>, me: String): Live<EventPeople?> {
        val found = when (event) {
            is Live.Here -> event.value
            is Live.Failed -> return event
            Live.Loading -> return Live.Loading
        }
        // Checked first, because the lists can't be read by anyone else.
        if (found == null || found.removed || me !in found.organizerIds) return Live.Here(null)
        return if (people is Live.Here) people.copy(isOld = event.isOld || people.isOld) else people
    }

    private fun EventPeople?.firstWithPeople(): MessageTo =
        listOf(MessageTo.Waiting, MessageTo.Everyone, MessageTo.Cancelled).find { this != null && count(it) > 0 } ?: MessageTo.Waiting

    fun choose(to: MessageTo) {
        if (doing.value.isSending) return
        saved[TO] = to
        doing.update { it.copy(sending = null) }
    }

    fun type(text: String) {
        saved[TYPED] = text.take(ALERT_LENGTH)
        doing.update { it.copy(saysNothing = false, sending = null) }
    }

    fun send() {
        val to = state.value.to
        val text = typed.value
        if (doing.value.isSending || state.value.isDone) return
        if (text.isBlank()) return doing.update { it.copy(saysNothing = true) }
        doing.update { it.copy(isSending = true, sending = null) }
        viewModelScope.launch {
            // Someone who leaves the page in the middle has already sent it, as far as they know.
            val result = withContext(NonCancellable) {
                when (to) {
                    MessageTo.Waiting -> messages.messageWaitingList(eventId, text)
                    MessageTo.Everyone -> messages.messageSelected(eventId, text, PickedPeople.Everyone)
                    MessageTo.Accepted -> messages.messageSelected(eventId, text, PickedPeople.Accepted)
                    MessageTo.NotAnswered -> messages.messageSelected(eventId, text, PickedPeople.NotAnswered)
                    MessageTo.Cancelled -> messages.messageCancelled(eventId, text)
                }
            }
            doing.update { it.copy(isSending = false, sending = result) }
        }
    }

    fun tryAgain() {
        signInAgain()
        tries.value++
    }

    companion object {
        private const val TYPED = "typed"
        private const val TO = "message to"

        fun factory(eventId: String, firstTo: MessageTo?): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val (database, account) = (this[APPLICATION_KEY] as EventLotteryApp).dependencies.run { database to account }
                SendMessageViewModel(
                    eventId = eventId,
                    event = EventRepository(database).event(eventId),
                    people = PeopleRepository(database).everyone(eventId),
                    signIn = account.state,
                    messages = MessageRepository(database, account),
                    saved = createSavedStateHandle(),
                    firstTo = firstTo,
                    signInAgain = account::signIn,
                )
            }
        }
    }
}
