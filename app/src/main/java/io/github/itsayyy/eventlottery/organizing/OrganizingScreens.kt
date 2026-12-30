package io.github.itsayyy.eventlottery.organizing

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import io.github.itsayyy.eventlottery.navigation.AddPoster
import io.github.itsayyy.eventlottery.navigation.Comments
import io.github.itsayyy.eventlottery.navigation.CreateEvent
import io.github.itsayyy.eventlottery.navigation.EditEvent
import io.github.itsayyy.eventlottery.navigation.HandOver
import io.github.itsayyy.eventlottery.navigation.Placeholder
import io.github.itsayyy.eventlottery.navigation.TakeDown

/** Creating events, their posters and their comments. */
fun NavGraphBuilder.organizingScreens(navController: NavController) {
    composable<CreateEvent> { CreateEventScreen(navController) }
    composable<EditEvent> { screen -> EditEventScreen(screen.toRoute<EditEvent>().eventId, navController) }
    composable<AddPoster> { Placeholder("Add a poster") }
    composable<Comments> { screen -> CommentsScreen(screen.toRoute<Comments>().eventId, navController) }
    composable<HandOver> { screen -> HandOverScreen(screen.toRoute<HandOver>().eventId, navController) }
    composable<TakeDown> { screen -> TakeDownScreen(screen.toRoute<TakeDown>().eventId, navController) }
}
