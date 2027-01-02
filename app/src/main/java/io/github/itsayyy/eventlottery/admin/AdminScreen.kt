package io.github.itsayyy.eventlottery.admin

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import io.github.itsayyy.eventlottery.R
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.minutes
import io.github.itsayyy.eventlottery.organizing.Saving
import io.github.itsayyy.eventlottery.parts.AskSheet
import io.github.itsayyy.eventlottery.parts.LocalBottomMessages
import io.github.itsayyy.eventlottery.profile.dependencies
import java.time.Clock

/** Connects the admin page to the database. Only Profile opens it, and only for admins. */
@Composable
fun AdminScreen(navController: NavController) {
    val model: AdminViewModel = viewModel(factory = AdminViewModel.Factory)
    val state by model.state.collectAsStateWithLifecycle()
    val clock = remember { Clock.systemUTC() }
    val now by remember { clock.minutes() }.collectAsStateWithLifecycle(clock.instant())
    val app = LocalContext.current.dependencies
    val admin = remember { AdminRepository(app.database, app.account) }
    val lookups = AdminLookups(
        poster = { eventId -> remember(eventId) { admin.poster(eventId) }.collectAsStateWithLifecycle(Live.Loading).value },
        eventName = { eventId ->
            val event by remember(eventId) { admin.event(eventId) }.collectAsStateWithLifecycle(Live.Loading)
            (event as? Live.Here)?.value?.name.orEmpty()
        },
        eventsRunBy = { userId -> produceState(0, userId) { value = model.howManyEventsRunBy(userId) }.value },
    )

    ShowNote(state.note, model)
    AdminPage(state, now, lookups, AdminTaps({ navController.popBackStack() }, model::open, model::ask, model::loadMore, model::tryAgain))
    state.question?.let { AskSheet(it.asAsk(), onYes = model::remove, onClose = { model.keep() }) }
}

@Composable
private fun ShowNote(note: RemoveNote?, model: AdminViewModel) {
    val messages = LocalBottomMessages.current
    val text = note?.text()
    LaunchedEffect(note) {
        if (text == null) return@LaunchedEffect
        messages.show(text)
        model.noteIsShown()
    }
}

@Composable
internal fun RemoveNote.text(): String {
    val name = when (line) {
        is AdminLine.OfEvent -> line.event.name
        is AdminLine.OfPerson -> line.member.profile.name
        else -> ""
    }
    return when (why) {
        null -> when (line) {
            is AdminLine.OfPoster -> stringResource(R.string.admin_done_poster)
            is AdminLine.OfComment -> stringResource(R.string.admin_done_comment)
            else -> stringResource(R.string.admin_done, name)
        }
        // Someone is removed in steps, so some of it may be gone already.
        Saving.Reason.NoConnection ->
            if (line is AdminLine.OfPerson && hasStarted) stringResource(R.string.admin_offline_person, name) else stringResource(R.string.admin_offline)
        else -> stringResource(R.string.problem_else)
    }
}
