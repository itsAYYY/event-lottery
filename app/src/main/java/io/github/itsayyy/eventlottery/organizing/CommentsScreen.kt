package io.github.itsayyy.eventlottery.organizing

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import io.github.itsayyy.eventlottery.finding.minutes
import io.github.itsayyy.eventlottery.navigation.MyProfile
import java.time.Clock

/** Connects the comments page to its event and to the profile. */
@Composable
fun CommentsScreen(eventId: String, navController: NavController) {
    val model: CommentsViewModel = viewModel(factory = CommentsViewModel.factory(eventId))
    val state by model.state.collectAsStateWithLifecycle()
    val typed by model.typed.collectAsStateWithLifecycle()
    val clock = remember { Clock.systemUTC() }
    val now by remember { clock.minutes() }.collectAsStateWithLifecycle(clock.instant())

    LifecycleStartEffect(model) { onStopOrDispose { model.leave() } }

    CommentsPage(
        state = state,
        typed = typed,
        now = now,
        taps = CommentsTaps(
            onBack = { navController.popBackStack() },
            onType = model::type,
            onPost = model::post,
            onDelete = model::delete,
            onUndoDelete = model::undoDelete,
            onTryAgain = model::tryAgain,
        ),
    )

    val question = state.doing.question ?: return
    QuestionSheet(model::closeQuestion) {
        CommentQuestionWords(
            question = question,
            onYes = {
                when (question) {
                    is CommentQuestion.Delete -> model.deleteForEveryone()
                    CommentQuestion.AddName -> {
                        model.closeQuestion()
                        navController.navigate(MyProfile)
                    }
                }
            },
            onNo = model::closeQuestion,
        )
    }
}
