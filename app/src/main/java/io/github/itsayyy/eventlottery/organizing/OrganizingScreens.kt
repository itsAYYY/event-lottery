package io.github.itsayyy.eventlottery.organizing

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import io.github.itsayyy.eventlottery.navigation.AddPoster
import io.github.itsayyy.eventlottery.navigation.Comments
import io.github.itsayyy.eventlottery.navigation.CreateEvent
import io.github.itsayyy.eventlottery.navigation.EditEvent
import io.github.itsayyy.eventlottery.navigation.EventCode
import io.github.itsayyy.eventlottery.navigation.Placeholder

/** Creating events, their posters and their comments. */
@Suppress("UNUSED_PARAMETER") // The screens will use it to open each other.
fun NavGraphBuilder.organizingScreens(navController: NavController) {
    composable<CreateEvent> { Placeholder("Create an event") }
    composable<EditEvent> { Placeholder("Edit an event") }
    composable<EventCode> { Placeholder("QR code") }
    composable<AddPoster> { Placeholder("Add a poster") }
    composable<Comments> { Placeholder("Comments") }
}
