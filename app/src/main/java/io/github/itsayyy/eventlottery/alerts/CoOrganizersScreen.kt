package io.github.itsayyy.eventlottery.alerts

import android.content.res.Resources
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalResources
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import io.github.itsayyy.eventlottery.R
import io.github.itsayyy.eventlottery.data.InviteKind
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.organizing.Saving
import io.github.itsayyy.eventlottery.organizing.firstName
import io.github.itsayyy.eventlottery.parts.AskSheet
import io.github.itsayyy.eventlottery.parts.LocalBottomMessages

/** Connects the page for co-organizers to its event. */
@Composable
fun CoOrganizersScreen(eventId: String, navController: NavController) {
    val model: InviteViewModel = viewModel(factory = InviteViewModel.factory(eventId, InviteKind.CO_ORGANIZER))
    val state by model.state.collectAsStateWithLifecycle()
    val typed by model.typed.collectAsStateWithLifecycle()
    val resources = LocalResources.current
    val messages = LocalBottomMessages.current
    val event = (state.everything as? Live.Here)?.value?.event

    LaunchedEffect(state.note) {
        val note = state.note ?: return@LaunchedEffect
        messages.show(note.words(resources))
        model.noteIsShown()
    }

    CoOrganizersPage(
        state = state,
        typed = typed,
        taps = CoOrganizerTaps(
            onBack = { navController.popBackStack() },
            onType = model::type,
            onFind = model::find,
            onAsk = { model.invite(it, resources.getString(R.string.co_organizer_text, event?.ownerName.orEmpty(), event?.name.orEmpty())) },
            onTakeOff = model::askToTakeOff,
            onTryAgain = model::tryAgain,
        ),
    )
    state.question?.let { question ->
        AskSheet(
            question.words(),
            onYes = { model.takeOff(resources.getString(R.string.co_organizer_removed_text)) },
            onClose = { model.askToTakeOff(null) },
        )
    }
}

private fun InviteNote.words(resources: Resources): String {
    val name = firstName(person.name).ifEmpty { resources.getString(R.string.people_someone).replaceFirstChar(Char::uppercase) }
    return when (this) {
        is InviteNote.Asked ->
            if (result == InviteResult.Invited) {
                resources.getString(R.string.co_organizer_asked, name)
            } else {
                resources.getString(R.string.co_organizer_not_asked, name, resources.getString(result.whyNotAsked))
            }
        is InviteNote.TakenOff -> when (result) {
            Saving.Done -> resources.getString(if (wasAsked) R.string.co_organizer_taken_back else R.string.co_organizer_removed, name)
            Saving.Failed(Saving.Reason.NoConnection) -> resources.getString(R.string.invite_offline)
            Saving.Failed(Saving.Reason.EventChanged) ->
                if (wasAsked) resources.getString(R.string.co_organizer_just_yes, name) else resources.getString(R.string.invite_event_gone)
            is Saving.Failed -> resources.getString(R.string.problem_else)
        }
    }
}
