package io.github.itsayyy.eventlottery.alerts

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalResources
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import io.github.itsayyy.eventlottery.R
import io.github.itsayyy.eventlottery.data.InviteKind
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.minutes
import io.github.itsayyy.eventlottery.finding.showCodeOnReturn
import io.github.itsayyy.eventlottery.organizing.firstName
import io.github.itsayyy.eventlottery.parts.LocalBottomMessages
import java.time.Clock

/** Connects inviting people to its event and to the event's page, which has the QR code. */
@Composable
fun InvitePeopleScreen(eventId: String, navController: NavController) {
    val model: InviteViewModel = viewModel(factory = InviteViewModel.factory(eventId, InviteKind.WAITING_LIST))
    val state by model.state.collectAsStateWithLifecycle()
    val typed by model.typed.collectAsStateWithLifecycle()
    val clock = remember { Clock.systemUTC() }
    val now by remember { clock.minutes() }.collectAsStateWithLifecycle(clock.instant())
    val resources = LocalResources.current
    val messages = LocalBottomMessages.current
    val eventName = (state.everything as? Live.Here)?.value?.event?.name.orEmpty()

    LaunchedEffect(state.note) {
        // Nobody is taken off on this page.
        val (person, result) = state.note as? InviteNote.Asked ?: return@LaunchedEffect
        val name = firstName(person.name)
        messages.show(
            if (result == InviteResult.Invited) {
                resources.getString(R.string.invite_done, name)
            } else {
                resources.getString(R.string.invite_not_done, name, resources.getString(result.whyNotInvited))
            },
        )
        model.noteIsShown()
    }

    InvitePeoplePage(
        state = state,
        typed = typed,
        now = now,
        taps = InviteTaps(
            onBack = { navController.popBackStack() },
            onType = model::type,
            onFind = model::find,
            onInvite = { model.invite(it, resources.getString(R.string.invite_text, eventName)) },
            onShowCode = {
                navController.showCodeOnReturn()
                navController.popBackStack()
            },
            onTryAgain = model::tryAgain,
        ),
    )
}
