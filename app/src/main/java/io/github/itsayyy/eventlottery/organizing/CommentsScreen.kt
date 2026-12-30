package io.github.itsayyy.eventlottery.organizing

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import io.github.itsayyy.eventlottery.R
import io.github.itsayyy.eventlottery.finding.minutes
import io.github.itsayyy.eventlottery.navigation.MyProfile
import io.github.itsayyy.eventlottery.parts.AskSheet
import io.github.itsayyy.eventlottery.parts.LocalBottomMessages
import java.time.Clock
import kotlinx.coroutines.flow.first

/** Connects the comments page to its event and to the profile. */
@Composable
fun CommentsScreen(eventId: String, navController: NavController) {
    val model: CommentsViewModel = viewModel(factory = CommentsViewModel.factory(eventId))
    val state by model.state.collectAsStateWithLifecycle()
    val typed by model.typed.collectAsStateWithLifecycle()
    val clock = remember { Clock.systemUTC() }
    val now by remember { clock.minutes() }.collectAsStateWithLifecycle(clock.instant())

    ShowNote(state.doing.note, model)

    CommentsPage(
        state = state,
        typed = typed,
        now = now,
        taps = CommentsTaps(
            onBack = { navController.popBackStack() },
            onType = model::type,
            onPost = model::post,
            onDelete = model::delete,
            onTryAgain = model::tryAgain,
        ),
    )

    val question = state.doing.question ?: return
    AskSheet(
        ask = question.words(),
        onYes = {
            when (question) {
                is CommentQuestion.Delete -> model.deleteForEveryone()
                CommentQuestion.AddName -> {
                    model.closeQuestion()
                    navController.navigate(MyProfile)
                }
            }
        },
        onClose = model::closeQuestion,
    )
}

/** Shows [note] at the bottom, and tells the model once Undo is out of reach. */
@Composable
private fun ShowNote(note: CommentNote?, model: CommentsViewModel) {
    val messages = LocalBottomMessages.current
    val text = note?.let { stringResource(it.text) }
    val undo = stringResource(R.string.button_undo)
    LaunchedEffect(note) {
        if (note == null || text == null) return@LaunchedEffect
        messages.show(text, action = if (note.canUndo) undo else null, onAction = model::undoDelete)
        val shown = messages.current
        snapshotFlow { messages.current }.first { it !== shown }
        model.noteIsGone()
    }
    LifecycleStartEffect(model) {
        onStopOrDispose {
            if (model.state.value.doing.note?.canUndo == true) messages.hide()
            model.noteIsGone()
        }
    }
}
