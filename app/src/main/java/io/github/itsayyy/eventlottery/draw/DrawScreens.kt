package io.github.itsayyy.eventlottery.draw

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import io.github.itsayyy.eventlottery.navigation.Draw
import io.github.itsayyy.eventlottery.navigation.JoinMap
import io.github.itsayyy.eventlottery.navigation.People
import io.github.itsayyy.eventlottery.navigation.Placeholder
import io.github.itsayyy.eventlottery.navigation.Result

/** The draw, its result, and the lists of people. */
@Suppress("UNUSED_PARAMETER") // The screens will use it to open each other.
fun NavGraphBuilder.drawScreens(navController: NavController) {
    composable<People> { Placeholder("People") }
    composable<Draw> { Placeholder("The draw") }
    composable<Result> { Placeholder("The result") }
    composable<JoinMap> { Placeholder("Map") }
}
