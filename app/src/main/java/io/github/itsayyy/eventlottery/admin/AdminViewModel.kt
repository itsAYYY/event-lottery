package io.github.itsayyy.eventlottery.admin

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.itsayyy.eventlottery.EventLotteryApp
import io.github.itsayyy.eventlottery.data.AlertLogLine
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.map
import io.github.itsayyy.eventlottery.organizing.Saving
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.scan
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** One thing in a list. [key] is different for each of them, also between lists. */
sealed interface AdminLine {
    val key: String

    data class OfEvent(val event: Event) : AdminLine {
        override val key = "event ${event.id}"
    }

    data class OfPerson(val member: Member) : AdminLine {
        override val key = "person ${member.userId}"
    }

    data class OfPoster(val event: Event) : AdminLine {
        override val key = "poster ${event.id}"
    }

    data class OfComment(val posted: PostedComment) : AdminLine {
        override val key = "comment ${posted.eventId} ${posted.comment.id}"
    }

    data class OfMessage(val message: AlertLogLine) : AdminLine {
        override val key = "message ${message.id}"
    }
}

/** Whether to really remove [line]. For a person, [events] come down with them. */
data class RemoveQuestion(val line: AdminLine, val events: List<String> = emptyList())

/**
 * How removing [line] went, for the message at the bottom. [why] is null when it's gone. [hasStarted] is false when
 * it already went wrong before the question.
 */
data class RemoveNote(val line: AdminLine, val why: Saving.Reason?, val hasStarted: Boolean = true)

data class AdminState(
    val open: AdminList = AdminList.Events,
    /** Only the ones the server has counted. */
    val numbers: Map<AdminList, Int> = emptyMap(),
    val lines: Live<List<AdminLine>> = Live.Loading,
    /** There may be more to load further down. */
    val hasMore: Boolean = false,
    /** The keys of the lines that are being removed. */
    val busy: Set<String> = emptySet(),
    val question: RemoveQuestion? = null,
    val note: RemoveNote? = null,
    /** This person's own ID. */
    val me: String? = null,
)

/**
 * Behind the admin page. Each list starts with one [page] of lines and grows when someone scrolls down. Lists stay
 * loaded, so going back and forth between them doesn't start over.
 *
 * Removing someone takes several steps. It happens in [work], so it also finishes when the admin leaves the page.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class AdminViewModel(
    private val admin: AdminRepository,
    me: Flow<String>,
    private val work: CoroutineScope,
    private val page: Int = 20,
) : ViewModel() {
    private data class Taps(
        val open: AdminList = AdminList.Events,
        val busy: Set<String> = emptySet(),
        val question: RemoveQuestion? = null,
        val note: RemoveNote? = null,
    )

    /** What came back when asking for [atMost] lines. */
    private data class Loaded(val lines: Live<List<AdminLine>> = Live.Loading, val atMost: Int = 0) {
        val hasMore: Boolean get() = lines is Live.Here && lines.value.size >= atMost
    }

    private val taps = MutableStateFlow(Taps())
    private val numbers = MutableStateFlow(emptyMap<AdminList, Int>())
    private val tries = MutableStateFlow(1)
    private val wanted = AdminList.entries.associateWith { MutableStateFlow(page) }
    private val lists = AdminList.entries.associateWith { list ->
        combine(wanted.getValue(list), tries) { atMost, _ -> atMost }
            .flatMapLatest { atMost -> load(list, atMost).map { Loaded(it, atMost) } }
            // The lines that are already there stay until the longer list is here.
            .scan(Loaded()) { before, now -> if (now.lines == Live.Loading && before.lines is Live.Here) before else now }
            .stateIn(viewModelScope, SharingStarted.Lazily, Loaded())
    }

    private val openList = taps.map { it.open }.distinctUntilChanged()
        .flatMapLatest { open -> lists.getValue(open).map { open to it } }

    val state: StateFlow<AdminState> = combine(taps, openList, numbers, me) { taps, (list, loaded), numbers, me ->
        // Right after opening another list, the lines are still the old ones for a moment.
        val shown = if (list == taps.open) loaded else Loaded()
        AdminState(taps.open, numbers, shown.lines, shown.hasMore, taps.busy, taps.question, taps.note, me)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AdminState())

    init {
        count()
    }

    private fun load(list: AdminList, atMost: Int): Flow<Live<List<AdminLine>>> = when (list) {
        AdminList.Events -> admin.events(atMost).lines(AdminLine::OfEvent)
        AdminList.People -> admin.people(atMost).lines(AdminLine::OfPerson)
        AdminList.Posters -> admin.eventsWithPosters(atMost).lines(AdminLine::OfPoster)
        AdminList.Comments -> admin.comments(atMost).lines(AdminLine::OfComment)
        AdminList.Messages -> admin.messageLog(atMost).lines(AdminLine::OfMessage)
    }

    private fun <T> Flow<Live<List<T>>>.lines(line: (T) -> AdminLine): Flow<Live<List<AdminLine>>> = map { found -> found.map { it.map(line) } }

    private fun count() = AdminList.entries.forEach { list ->
        viewModelScope.launch {
            val number = admin.howMany(list) ?: return@launch
            numbers.update { it + (list to number) }
        }
    }

    fun open(list: AdminList) = taps.update { it.copy(open = list) }

    /** They scrolled to the end of the open list. */
    fun loadMore() {
        val list = taps.value.open
        val loaded = lists.getValue(list).value
        // Only once for each time it arrives.
        if (loaded.hasMore) wanted.getValue(list).compareAndSet(loaded.atMost, loaded.atMost + page)
    }

    fun tryAgain() {
        tries.value++
        count()
    }

    /** How many events come down with this person. Zero when that isn't known. */
    suspend fun howManyEventsRunBy(userId: String): Int = admin.eventsRunBy(userId)?.size ?: 0

    fun ask(line: AdminLine) {
        if (line.key in taps.value.busy) return
        if (line !is AdminLine.OfPerson) {
            taps.update { it.copy(question = RemoveQuestion(line)) }
            return
        }
        taps.update { it.copy(busy = it.busy + line.key) }
        viewModelScope.launch {
            // Looked up again, because the question has to be right.
            val events = admin.eventsRunBy(line.member.userId)
            taps.update {
                val rested = it.copy(busy = it.busy - line.key)
                when {
                    events == null -> rested.copy(note = RemoveNote(line, Saving.Reason.NoConnection, hasStarted = false))
                    // They went on to something else in the meantime.
                    it.open != AdminList.People || it.question != null -> rested
                    else -> rested.copy(question = RemoveQuestion(line, events.map(Event::name)))
                }
            }
        }
    }

    fun keep() = taps.update { it.copy(question = null) }

    fun remove() {
        val line = taps.value.question?.line ?: return
        taps.update { it.copy(question = null, busy = it.busy + line.key) }
        work.launch {
            val result = when (line) {
                is AdminLine.OfEvent -> admin.removeEvent(line.event.id)
                is AdminLine.OfPerson -> admin.removePerson(line.member.userId)
                is AdminLine.OfPoster -> admin.removePoster(line.event.id)
                is AdminLine.OfComment -> admin.removeComment(line.posted)
                is AdminLine.OfMessage -> error("Messages can only be read")
            }
            taps.update { it.copy(busy = it.busy - line.key, note = RemoveNote(line, (result as? Saving.Failed)?.why)) }
            count()
        }
    }

    fun noteIsShown() = taps.update { it.copy(note = null) }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app = (this[APPLICATION_KEY] as EventLotteryApp).dependencies
                AdminViewModel(
                    admin = AdminRepository(app.database, app.account),
                    me = app.account.userId,
                    work = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
                )
            }
        }
    }
}
