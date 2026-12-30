package io.github.itsayyy.eventlottery.organizing

import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.itsayyy.eventlottery.EventLotteryApp
import io.github.itsayyy.eventlottery.R
import io.github.itsayyy.eventlottery.data.Comment
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.finding.EventRepository as FindingEvents
import io.github.itsayyy.eventlottery.finding.KEEP_READY_MILLISECONDS
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.map
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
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

data class CommentsState(
    /** Null until it's here. */
    val event: Event? = null,
    /** This person's ID, to know which comments are theirs. */
    val me: String = "",
    /** Newest first, without the ones that were just deleted here. */
    val comments: Live<List<Comment>> = Live.Loading,
    val doing: CommentsDoing = CommentsDoing(),
) {
    val isOrganizer: Boolean get() = event != null && me in event.organizerIds
}

/** What's going on besides reading. */
data class CommentsDoing(
    val isPosting: Boolean = false,
    /** Why the last comment wasn't posted. What was typed is still there. */
    val whyNotPosted: Saving.Reason? = null,
    val question: CommentQuestion? = null,
    val deleted: Set<String> = emptySet(),
    val note: CommentNote? = null,
)

sealed interface CommentQuestion {
    /** Someone else's comment, which can't be brought back. */
    data class Delete(val comment: Comment) : CommentQuestion

    /** Their profile is still empty, and other people need to see who a comment is from. */
    data object AddName : CommentQuestion
}

/** A few words at the bottom that go away by themselves. */
data class CommentNote(@param:StringRes val text: Int, val canUndo: Boolean = false)

/** Reading, posting and deleting comments on one event. */
@OptIn(ExperimentalCoroutinesApi::class)
class CommentsViewModel(
    private val eventId: String,
    event: Flow<Live<Event?>>,
    me: Flow<String>,
    private val comments: CommentRepository,
    private val saved: SavedStateHandle,
) : ViewModel() {
    private val tries = MutableStateFlow(1)
    private val doing = MutableStateFlow(CommentsDoing())

    /** Kept while someone adds their name to their profile, and also when the phone closes the app. */
    val typed: StateFlow<String> = saved.getStateFlow(TYPED, "")

    val state: StateFlow<CommentsState> =
        combine(event, me, tries.flatMapLatest { comments.commentsOn(eventId) }, doing) { event, me, all, doing ->
            CommentsState(
                event = (event as? Live.Here)?.value,
                me = me,
                comments = all.map { list -> list.filterNot { it.id in doing.deleted } },
                doing = doing,
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(KEEP_READY_MILLISECONDS), CommentsState())

    /** The same one until it's posted, so trying again never posts it twice. */
    private var newId: String? = null

    /** Their own comment, gone from the page but not from the event yet. */
    private var canBringBack: Comment? = null
    private var noteTime: Job? = null

    fun type(text: String) {
        saved[TYPED] = text
        doing.update { it.copy(whyNotPosted = null) }
    }

    fun post() {
        if (doing.value.isPosting || commentProblem(typed.value) != null) return
        doing.update { it.copy(isPosting = true, whyNotPosted = null) }
        viewModelScope.launch {
            val id = newId ?: comments.newCommentId(eventId).also { newId = it }
            val result = comments.post(eventId, id, typed.value)
            if (result == Saving.Done) {
                newId = null
                saved[TYPED] = ""
            }
            val whyNot = (result as? Saving.Failed)?.why
            doing.update {
                if (whyNot == Saving.Reason.NoProfile) {
                    it.copy(isPosting = false, question = CommentQuestion.AddName)
                } else {
                    it.copy(isPosting = false, whyNotPosted = whyNot)
                }
            }
        }
    }

    /** Their own is gone right away and can come back. For someone else's, they're asked first. */
    fun delete(comment: Comment) {
        val now = state.value
        when {
            comment.authorId != now.me -> doing.update { it.copy(question = CommentQuestion.Delete(comment)) }
            (now.comments as? Live.Here)?.isOld == true -> show(CommentNote(R.string.comment_delete_offline))
            else -> {
                deleteForReal()
                canBringBack = comment
                hide(comment)
                show(CommentNote(R.string.comment_deleted, canUndo = true))
            }
        }
    }

    fun undoDelete() {
        val comment = canBringBack ?: return
        canBringBack = null
        bringBack(comment)
        show(null)
    }

    /** An organizer is sure about someone else's comment. */
    fun deleteForEveryone() {
        val asked = doing.value.question as? CommentQuestion.Delete ?: return
        closeQuestion()
        viewModelScope.launch { deleteNow(asked.comment, whenDone = CommentNote(R.string.comment_deleted)) }
    }

    fun closeQuestion() = doing.update { it.copy(question = null) }

    /** Someone who leaves the page can't undo any more, so what they deleted goes now. */
    fun leave() {
        if (canBringBack != null) show(null)
    }

    fun tryAgain() {
        tries.value++
    }

    private fun show(note: CommentNote?) {
        noteTime?.cancel()
        if (note?.canUndo != true) deleteForReal()
        doing.update { it.copy(note = note) }
        if (note == null) return
        noteTime = viewModelScope.launch {
            delay(NOTE_TIME)
            show(null)
        }
    }

    /** After this there's no way back. It carries on when the page closes in the middle. */
    private fun deleteForReal() {
        val comment = canBringBack ?: return
        canBringBack = null
        viewModelScope.launch { withContext(NonCancellable) { deleteNow(comment, whenDone = null) } }
    }

    private suspend fun deleteNow(comment: Comment, whenDone: CommentNote?) {
        hide(comment)
        when (val result = comments.delete(eventId, comment.id)) {
            Saving.Done -> if (whenDone != null) show(whenDone)
            is Saving.Failed -> {
                bringBack(comment)
                val isOffline = result.why == Saving.Reason.NoConnection
                show(CommentNote(if (isOffline) R.string.comment_delete_offline else R.string.comment_delete_failed))
            }
        }
    }

    private fun hide(comment: Comment) = doing.update { it.copy(deleted = it.deleted + comment.id) }

    private fun bringBack(comment: Comment) = doing.update { it.copy(deleted = it.deleted - comment.id) }

    companion object {
        /** How long someone can undo. The same as on Alerts. */
        val NOTE_TIME = 6.seconds
        private const val TYPED = "typed"

        fun factory(eventId: String): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as EventLotteryApp
                val database = app.dependencies.database
                val account = app.dependencies.account
                CommentsViewModel(
                    eventId = eventId,
                    event = FindingEvents(database).event(eventId),
                    me = account.userId,
                    comments = CommentRepository(database, account),
                    saved = createSavedStateHandle(),
                )
            }
        }
    }
}
