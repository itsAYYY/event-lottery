package io.github.itsayyy.eventlottery.draw

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import io.github.itsayyy.eventlottery.navigation.Draw
import io.github.itsayyy.eventlottery.navigation.EditEvent
import io.github.itsayyy.eventlottery.navigation.JoinMap
import io.github.itsayyy.eventlottery.navigation.People
import io.github.itsayyy.eventlottery.navigation.SendMessage

/** Connects the draw to its data and to the other screens. */
@Composable
fun DrawScreen(eventId: String, navController: NavController) {
    val model: DrawViewModel = viewModel(factory = DrawViewModel.factory(eventId))
    val state by model.state.collectAsStateWithLifecycle()
    DrawPage(
        state,
        DrawTaps(
            onBack = { navController.popBackStack() },
            onMessage = { navController.navigate(SendMessage(eventId)) },
            onMap = { navController.navigate(JoinMap(eventId)) },
            onDraw = model::drawNames,
            onTellAgain = model::tellAgain,
            // A draw that's over is nothing to go back to, so the lists take its place.
            onSeePeople = { navController.navigate(People(eventId)) { popUpTo<Draw> { inclusive = true } } },
            onEdit = { navController.navigate(EditEvent(eventId)) },
            onTryAgain = model::tryAgain,
        ),
    )
}
