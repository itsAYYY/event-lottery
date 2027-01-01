package io.github.itsayyy.eventlottery.draw

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.itsayyy.eventlottery.EventLotteryApp
import io.github.itsayyy.eventlottery.R
import io.github.itsayyy.eventlottery.alerts.MessageRepository
import io.github.itsayyy.eventlottery.alerts.Sending
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.data.Registration
import io.github.itsayyy.eventlottery.data.freeSpots
import io.github.itsayyy.eventlottery.data.registrationAt
import io.github.itsayyy.eventlottery.finding.EventRepository
import io.github.itsayyy.eventlottery.finding.KEEP_READY_MILLISECONDS
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.Problem
import io.github.itsayyy.eventlottery.finding.minutes
import io.github.itsayyy.eventlottery.finding.whenSignedIn
import io.github.itsayyy.eventlottery.profile.SignIn
import java.time.Clock
import java.time.Instant
import kotlin.math.min
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** An event and everyone in it, for its organizers. Null inside [Live.Here] when there's no such event. */
data class EventWithPeople(val event: Event, val people: EventPeople, val now: Instant) {
    /** People who were picked and let their time run out. Their spots count as free, because a draw takes them back first. */
    val ranOutOfTime: Int = people.selected.count { event.isTooLate(it, now) }
    val freeSpots: Int get() = event.freeSpots + ranOutOfTime

    /** How many names a draw would pick right now. */
    val namesToDraw: Int get() = min(freeSpots, people.waiting.size)
    val isFirstDraw: Boolean get() = event.drawnAt == null
    val isForEveryone: Boolean get() = isFirstDraw && people.waiting.isNotEmpty() && people.waiting.size <= freeSpots
    val moment: DrawMoment
        get() = when {
            event.registrationAt(now) != Registration.Closed -> DrawMoment.TooEarly
            people.waiting.isEmpty() -> if (isFirstDraw) DrawMoment.NobodyJoined else DrawMoment.NobodyLeft
            freeSpots <= 0 -> DrawMoment.NoFreeSpots
            else -> DrawMoment.Ready
        }
}

/** Whether names can be drawn, and if not, why. */
enum class DrawMoment {
    Ready,

    /** People can still join. */
    TooEarly,
    NoFreeSpots,
    NobodyJoined,

    /** Everyone who joined was picked already, or left. */
    NobodyLeft,
}

/** How far a draw has come. */
sealed interface Drawing {
    data object NotYet : Drawing

    /** The cards are being shuffled, and nobody knows the names yet. */
    data object Shuffling : Drawing

    /** It's saved. [picked] are the IDs of the people who were picked, in the order their names came out. */
    data class Done(val picked: List<String>, val telling: Telling = Telling.Working) : Drawing

    data class Failed(val why: Problem) : Drawing
}

/** Whether everyone who was in the draw got their alert. */
enum class Telling { Working, Done, Failed }

data class DrawState(val before: Live<EventWithPeople?> = Live.Loading, val drawing: Drawing = Drawing.NotYet)

/** What the screen can do. All of it needs a connection. */
class DrawChanges(
    val drawNames: suspend () -> DrawOutcome,
    val tellChosen: suspend (picked: List<String>) -> Sending,
    val tellNotChosen: suspend () -> Sending,
    /** Asks for the phone's ID again, after the first time failed. */
    val signInAgain: () -> Unit,
)

@OptIn(ExperimentalCoroutinesApi::class)
class DrawViewModel(
    event: Flow<Live<Event?>>,
    people: Flow<Live<EventPeople>>,
    signIn: Flow<SignIn>,
    minutes: Flow<Instant>,
    private val changes: DrawChanges,
) : ViewModel() {
    private val tries = MutableStateFlow(1)
    private val drawing = MutableStateFlow<Drawing>(Drawing.NotYet)

    /** What it looked like when they tapped the button. The lists change at once, but the cards take their time. */
    private val frozen = MutableStateFlow<EventWithPeople?>(null)
    private var chosenKnow = false

    private val live = tries.flatMapLatest {
        signIn.whenSignedIn { _ -> combine(event, people, minutes, ::together) }
    }

    val state: StateFlow<DrawState> =
        combine(live, frozen, drawing) { live, frozen, drawing -> DrawState(if (frozen != null) Live.Here(frozen) else live, drawing) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(KEEP_READY_MILLISECONDS), DrawState())

    fun drawNames() {
        if (drawing.value !is Drawing.NotYet && drawing.value !is Drawing.Failed) return
        frozen.value = (state.value.before as? Live.Here)?.value ?: return
        drawing.value = Drawing.Shuffling
        finishAnyway {
            when (val outcome = changes.drawNames()) {
                is DrawOutcome.Drawn -> {
                    val picked = outcome.picked.map { it.userId }
                    drawing.value = Drawing.Done(picked)
                    tell(picked)
                }
                is DrawOutcome.Failed -> startOver(Drawing.Failed(outcome.why))
                // Someone else drew the names, or the last person left. The page says so by itself.
                DrawOutcome.NobodyWaiting, DrawOutcome.NoFreeSpots -> startOver(Drawing.NotYet)
            }
        }
    }

    private fun startOver(why: Drawing) {
        drawing.value = why
        frozen.value = null
    }

    /** Only tells the ones who haven't heard yet, so nobody gets two alerts. */
    fun tellAgain() {
        val done = drawing.value as? Drawing.Done ?: return
        if (done.telling != Telling.Failed) return
        drawing.value = done.copy(telling = Telling.Working)
        finishAnyway { tell(done.picked) }
    }

    private suspend fun tell(picked: List<String>) {
        if (!chosenKnow) chosenKnow = changes.tellChosen(picked) !is Sending.Failed
        val othersKnow = chosenKnow && changes.tellNotChosen() !is Sending.Failed
        drawing.value = Drawing.Done(picked, if (othersKnow) Telling.Done else Telling.Failed)
    }

    /** Also when they leave the screen. The names are saved by then, so the people have to hear about it. */
    private fun finishAnyway(work: suspend () -> Unit) {
        viewModelScope.launch { withContext(NonCancellable) { work() } }
    }

    fun tryAgain() {
        changes.signInAgain()
        tries.value++
    }

    companion object {
        fun factory(eventId: String): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as EventLotteryApp
                val database = app.dependencies.database
                val account = app.dependencies.account
                val draws = DrawRepository(database)
                val messages = MessageRepository(database, account)
                DrawViewModel(
                    event = EventRepository(database).event(eventId),
                    people = PeopleRepository(database).everyone(eventId),
                    signIn = account.state,
                    minutes = Clock.systemUTC().minutes(),
                    changes = DrawChanges(
                        drawNames = { draws.drawNames(eventId) },
                        // Only the log for admins shows these words. Phones never do, so they can't spoil a result.
                        tellChosen = { messages.tellChosen(eventId, it, app.getString(R.string.draw_tell_chosen)) },
                        tellNotChosen = { messages.tellNotChosen(eventId, app.getString(R.string.draw_tell_not_chosen)) },
                        signInAgain = account::signIn,
                    ),
                )
            }
        }
    }
}

/** Waits for both, and says it's old when either of them is. */
internal fun together(event: Live<Event?>, people: Live<EventPeople>, now: Instant): Live<EventWithPeople?> = when {
    event is Live.Failed -> event
    people is Live.Failed -> people
    event is Live.Here && people is Live.Here ->
        Live.Here(event.value?.let { EventWithPeople(it, people.value, now) }, isOld = event.isOld || people.isOld)
    else -> Live.Loading
}
