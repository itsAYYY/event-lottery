package io.github.itsayyy.eventlottery.organizing

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import io.github.itsayyy.eventlottery.R
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.navigation.EventPage
import io.github.itsayyy.eventlottery.navigation.HandOver

/** Connects taking down to its event and to the other screens. */
@Composable
fun TakeDownScreen(eventId: String, navController: NavController) {
    val model: TakeDownViewModel = viewModel(factory = TakeDownViewModel.factory(eventId))
    val state by model.state.collectAsStateWithLifecycle()
    val typed by model.typed.collectAsStateWithLifecycle()
    val name = (state.event as? Live.Here)?.value?.name.orEmpty()
    val text = typed ?: stringResource(R.string.take_down_alert, name)

    // Back to where they were before they opened the event, because its page has nothing left to offer.
    val leaveEvent: () -> Unit = {
        if (!navController.popBackStack(EventPage(eventId), inclusive = true)) navController.popBackStack()
    }
    BackHandler(enabled = state.isDown, onBack = leaveEvent)

    TakeDownPage(
        state = state,
        text = text,
        taps = TakeDownTaps(
            onBack = { navController.popBackStack() },
            onType = model::type,
            onTakeDown = { model.takeDown(text) },
            onHandOver = { navController.navigate(HandOver(eventId)) },
            onDone = leaveEvent,
            onTryAgain = model::tryAgain,
        ),
    )
}
