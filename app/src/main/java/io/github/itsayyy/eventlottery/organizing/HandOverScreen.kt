package io.github.itsayyy.eventlottery.organizing

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import io.github.itsayyy.eventlottery.R
import io.github.itsayyy.eventlottery.finding.minutes
import io.github.itsayyy.eventlottery.finding.stopHelpingQuestion
import io.github.itsayyy.eventlottery.navigation.CoOrganizers
import io.github.itsayyy.eventlottery.parts.AskSheet
import io.github.itsayyy.eventlottery.parts.LocalBottomMessages
import java.time.Clock

/** Connects handing over to its event and to the other screens. */
@Composable
fun HandOverScreen(eventId: String, navController: NavController) {
    val model: HandOverViewModel = viewModel(factory = HandOverViewModel.factory(eventId))
    val state by model.state.collectAsStateWithLifecycle()
    val clock = remember { Clock.systemUTC() }
    val now by remember { clock.minutes() }.collectAsStateWithLifecycle(clock.instant())
    val event = state.event
    val hoursEach = (state.stage as? HandOverStage.Choosing)?.hoursEach ?: 1
    val askText = askText(event?.ownerName.orEmpty(), event?.name.orEmpty(), hoursEach)
    val refusedText = stringResource(R.string.hand_over_refused_alert, event?.name.orEmpty())

    val goBack = { if (!model.back()) navController.popBackStack() }
    BackHandler { goBack() }
    ShowNote(state.note, model, onLeave = { navController.popBackStack() })

    HandOverPage(
        state = state,
        now = now,
        taps = HandOverTaps(
            onBack = { goBack() },
            onChoose = model::choose,
            onHours = model::setHours,
            onAsk = { model.ask(askText, refusedText) },
            onStopAsking = model::stopAsking,
            onChooseAgain = model::chooseAgain,
            onStopHelping = { model.askToStopHelping(true) },
            onAddCoOrganizer = { navController.navigate(CoOrganizers(eventId)) },
            onTryAgain = model::tryAgain,
        ),
    )
    if (state.asksToStop) {
        AskSheet(stopHelpingQuestion(), onYes = model::stopHelping, onClose = { model.askToStopHelping(false) })
    }
}

@Composable
private fun ShowNote(note: HandOverNote?, model: HandOverViewModel, onLeave: () -> Unit) {
    val messages = LocalBottomMessages.current
    val text = when (note) {
        null -> null
        HandOverNote.ThreeIsTheMost -> R.string.hand_over_three
        HandOverNote.NoTimeForMore -> R.string.hand_over_no_time_for_more
        HandOverNote.NobodyIsAsked -> R.string.hand_over_stopped
        HandOverNote.StillAsked -> R.string.hand_over_not_stopped
        HandOverNote.NotHelpingAnymore -> R.string.run_stopped
        HandOverNote.StillHelping -> R.string.stop_helping_failed
    }?.let { stringResource(it) }
    LaunchedEffect(note) {
        if (text == null) return@LaunchedEffect
        messages.show(text)
        model.noteIsShown()
        if (note == HandOverNote.NotHelpingAnymore) onLeave()
    }
}
