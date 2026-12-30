package io.github.itsayyy.eventlottery.organizing

import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import io.github.itsayyy.eventlottery.R
import io.github.itsayyy.eventlottery.alerts.BottomMessage
import io.github.itsayyy.eventlottery.data.Comment
import io.github.itsayyy.eventlottery.finding.ButtonLook
import io.github.itsayyy.eventlottery.finding.Line
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.PageButton
import io.github.itsayyy.eventlottery.finding.Problem
import io.github.itsayyy.eventlottery.finding.Table
import io.github.itsayyy.eventlottery.finding.agoText
import io.github.itsayyy.eventlottery.finding.numberText
import io.github.itsayyy.eventlottery.theme.Lottery
import io.github.itsayyy.eventlottery.theme.SquircleShape
import java.time.Instant

/** Everything the comments page can ask for. */
class CommentsTaps(
    val onBack: () -> Unit,
    val onType: (String) -> Unit,
    val onPost: () -> Unit,
    val onDelete: (Comment) -> Unit,
    val onUndoDelete: () -> Unit,
    val onTryAgain: () -> Unit,
)

/** Everything people said about an event, newest first, with the box to write in below it. */
@Composable
fun CommentsPage(state: CommentsState, typed: String, now: Instant, taps: CommentsTaps) {
    val list = rememberLazyListState()
    val isScrolled by remember { derivedStateOf { list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset > 0 } }
    val comments = state.comments
    val newest = (comments as? Live.Here)?.value?.firstOrNull()
    // What they just posted goes on top, where they may have scrolled away from.
    LaunchedEffect(newest?.id) { if (newest != null && newest.authorId == state.me) list.animateScrollToItem(0) }

    PageFrame(
        title = stringResource(R.string.comments),
        onBack = taps.onBack,
        isScrolled = isScrolled,
        // Nobody can post on an event that was removed.
        foot = if (comments is Live.Here && state.event?.removed != true) ({ Foot(state, typed, taps) }) else null,
        message = {
            state.doing.note?.let { note ->
                val undo = if (note.canUndo) stringResource(R.string.button_undo) else null
                BottomMessage(stringResource(note.text), action = undo, onAction = taps.onUndoDelete)
            }
        },
    ) {
        LazyColumn(Modifier.fillMaxSize(), list, PaddingValues(bottom = 24.dp)) {
            item(key = "table") { Table(statusBarHeight() + LOW_TABLE) }
            when (comments) {
                Live.Loading -> pile { PileOfCards(stringResource(R.string.comments_loading), isWaiting = true) }
                is Live.Failed -> pile {
                    val isOffline = comments.why == Problem.NoConnection
                    PileOfCards(
                        title = stringResource(if (isOffline) R.string.offline_title else R.string.comments_failed_title),
                        details = stringResource(if (isOffline) R.string.comments_offline else R.string.problem_later),
                        button = stringResource(R.string.button_try_again),
                        onTap = taps.onTryAgain,
                    )
                }
                is Live.Here -> {
                    item(key = "event") {
                        val name = state.event?.name.orEmpty()
                        Text(name, Modifier.padding(start = SIDES, end = SIDES, top = 12.dp, bottom = 4.dp), Lottery.colors.quietText, style = MaterialTheme.typography.bodyLarge)
                    }
                    if (comments.isOld) {
                        item(key = "old") { Notice(stringResource(R.string.comments_old), Modifier.padding(horizontal = SIDES, vertical = 8.dp)) }
                    }
                    if (comments.value.isEmpty()) {
                        pile {
                            val details = if (state.isOrganizer) R.string.comments_empty_organizer else R.string.comments_empty
                            PileOfCards(stringResource(R.string.comments_empty_title), stringResource(details))
                        }
                    }
                    itemsIndexed(comments.value, { _, comment -> comment.id }) { place, comment ->
                        Column(Modifier.animateItem(fadeInSpec = tween(APPEARING_MILLISECONDS)).padding(horizontal = SIDES)) {
                            if (place > 0) Line()
                            CommentRow(
                                comment = comment,
                                isMine = comment.authorId == state.me,
                                now = now,
                                onDelete = { taps.onDelete(comment) }.takeIf { state.event?.let { comment.canBeDeletedBy(state.me, it) } == true },
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun LazyListScope.pile(content: @Composable () -> Unit) =
    item(key = "pile") { Box(Modifier.padding(horizontal = SIDES)) { content() } }

@Composable
private fun CommentRow(comment: Comment, isMine: Boolean, now: Instant, onDelete: (() -> Unit)?) {
    val type = MaterialTheme.typography
    val quiet = Lottery.colors.quietText
    Column(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = if (onDelete == null) 14.dp else 2.dp)) {
        Column(Modifier.semantics(mergeDescendants = true) {}) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                Text(if (isMine) stringResource(R.string.comment_you) else comment.authorName, style = type.titleMedium)
                if (comment.byOrganizer) OrganizerTag()
                Text((comment.createdAt?.toDate()?.toInstant() ?: now).agoText(now), color = quiet, style = type.bodySmall)
            }
            Text(comment.text, Modifier.padding(top = 2.dp), style = type.bodyLarge)
        }
        if (onDelete != null) {
            val whose = if (isMine) stringResource(R.string.comment_delete_yours) else stringResource(R.string.comment_delete_theirs, comment.authorName)
            Box(
                Modifier.heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onDelete).semantics { contentDescription = whose },
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(stringResource(R.string.button_delete), Modifier.clearAndSetSemantics {}, color = quiet, style = type.titleSmall)
            }
        }
    }
}

/** So people know an answer comes from someone who runs the event. */
@Composable
private fun OrganizerTag() {
    Text(
        stringResource(R.string.comment_organizer),
        Modifier.background(Lottery.colors.blueButton, SquircleShape(9.dp)).padding(horizontal = 8.dp, vertical = 2.dp),
        color = Lottery.colors.onBlueButton,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
    )
}

@Composable
private fun Foot(state: CommentsState, typed: String, taps: CommentsTaps) {
    val focus = remember { FocusRequester() }
    val doing = state.doing
    val hint = stringResource(if (state.isOrganizer) R.string.comment_hint_organizer else R.string.comment_hint)
    val whyNot = when (doing.whyNotPosted) {
        Saving.Reason.NoConnection -> R.string.comment_post_offline
        Saving.Reason.EventChanged -> R.string.comment_post_removed
        Saving.Reason.SomethingElse, Saving.Reason.NoProfile -> R.string.problem_else
        null -> null
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (whyNot != null) {
            Text(
                stringResource(whyNot),
                Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.labelLarge,
            )
        }
        LettersLeft(typed)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Bottom) {
            OutlinedTextField(
                value = typed,
                onValueChange = taps.onType,
                modifier = Modifier.weight(1f).focusRequester(focus).semantics { contentDescription = hint },
                readOnly = doing.isPosting,
                textStyle = MaterialTheme.typography.bodyLarge,
                placeholder = { Text(hint, Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.bodyLarge) },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                maxLines = 5,
                shape = Lottery.shapes.field,
                colors = fieldColors(),
            )
            PageButton(
                text = stringResource(if (doing.isPosting) R.string.button_posting else R.string.button_post),
                look = ButtonLook.Blue,
                // With nothing typed yet, this shows where to start.
                onClick = { if (typed.isBlank()) focus.requestFocus() else taps.onPost() },
                modifier = Modifier.heightIn(min = 56.dp),
                enabled = !doing.isPosting,
            )
        }
    }
}

/** Only shows up when it starts to matter. */
@Composable
private fun LettersLeft(typed: String) {
    val letters = typed.trim().length
    if (letters < COUNT_FROM) return
    val isTooLong = letters > COMMENT_LENGTH
    val text = if (isTooLong) {
        val extra = letters - COMMENT_LENGTH
        pluralStringResource(R.plurals.comment_too_long, extra, numberText(extra))
    } else {
        stringResource(R.string.comment_length, numberText(letters), numberText(COMMENT_LENGTH))
    }
    Text(
        text,
        color = if (isTooLong) Lottery.colors.burgundyText else Lottery.colors.quietText,
        style = MaterialTheme.typography.labelMedium,
    )
}

@Composable
internal fun CommentQuestionWords(question: CommentQuestion, onYes: () -> Unit, onNo: () -> Unit) = when (question) {
    is CommentQuestion.Delete -> QuestionWords(
        title = stringResource(R.string.comment_delete_title, question.comment.authorName),
        details = stringResource(R.string.comment_delete_details),
        no = stringResource(R.string.button_keep_it),
        onNo = onNo,
        yes = stringResource(R.string.button_delete_it),
        onYes = onYes,
    )
    CommentQuestion.AddName -> QuestionWords(
        title = stringResource(R.string.comment_name_title),
        details = stringResource(R.string.comment_name_details),
        no = stringResource(R.string.button_not_now),
        onNo = onNo,
        yes = stringResource(R.string.button_add_name),
        onYes = onYes,
    )
}

private const val COUNT_FROM = 400
private const val APPEARING_MILLISECONDS = 220
