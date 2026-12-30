package io.github.itsayyy.eventlottery.organizing

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import io.github.itsayyy.eventlottery.navigation.AddPoster
import io.github.itsayyy.eventlottery.navigation.Comments
import io.github.itsayyy.eventlottery.navigation.CreateEvent
import io.github.itsayyy.eventlottery.navigation.EditEvent
import io.github.itsayyy.eventlottery.navigation.EventCode
import io.github.itsayyy.eventlottery.navigation.Placeholder

/** Creating events, their posters and their comments. */
fun NavGraphBuilder.organizingScreens(navController: NavController) {
    composable<CreateEvent> { CreateEventScreen(navController) }
    composable<EditEvent> { screen -> EditEventScreen(screen.toRoute<EditEvent>().eventId, navController) }
    composable<EventCode> { Placeholder("QR code") }
    composable<AddPoster> { screen -> EventPosterScreen(screen.toRoute<AddPoster>().eventId, navController) }
    composable<Comments> { screen -> CommentsScreen(screen.toRoute<Comments>().eventId, navController) }
}
