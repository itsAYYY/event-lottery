package io.github.itsayyy.eventlottery.alerts

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import io.github.itsayyy.eventlottery.parts.AskSheet

/** Connects sending a message to its event. [to] is the name of a [MessageTo], or anything else for no choice yet. */
@Composable
fun SendMessageScreen(eventId: String, to: String, navController: NavController) {
    val firstTo = MessageTo.entries.find { it.name == to }
    val model: SendMessageViewModel = viewModel(factory = SendMessageViewModel.factory(eventId, firstTo))
    val state by model.state.collectAsStateWithLifecycle()
    val typed by model.typed.collectAsStateWithLifecycle()
    var isLeaving by rememberSaveable { mutableStateOf(false) }

    // A message that's being sent goes out either way, so there's nothing to lose then.
    val losesWords = typed.isNotBlank() && !state.isDone && !state.isSending
    val leave = { navController.popBackStack() }
    BackHandler(enabled = losesWords) { isLeaving = true }

    SendMessagePage(
        state = state,
        typed = typed,
        taps = MessageTaps(
            onBack = { if (losesWords) isLeaving = true else leave() },
            onChoose = model::choose,
            onType = model::type,
            onSend = model::send,
            onDone = { leave() },
            onTryAgain = model::tryAgain,
        ),
    )
    if (isLeaving) AskSheet(leaveMessageQuestion(), onYes = { leave() }, onClose = { isLeaving = false })
}
