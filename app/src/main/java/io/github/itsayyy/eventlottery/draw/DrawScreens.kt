package io.github.itsayyy.eventlottery.draw

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import io.github.itsayyy.eventlottery.navigation.Draw
import io.github.itsayyy.eventlottery.navigation.JoinMap
import io.github.itsayyy.eventlottery.navigation.People
import io.github.itsayyy.eventlottery.navigation.Placeholder
import io.github.itsayyy.eventlottery.navigation.Result

/** The draw, its result, and the lists of people. */
fun NavGraphBuilder.drawScreens(navController: NavController) {
    composable<People> { PeopleScreen(it.toRoute<People>().eventId, navController) }
    composable<Draw> { DrawScreen(it.toRoute<Draw>().eventId, navController) }
    composable<Result> { ResultScreen(it.toRoute<Result>().eventId, navController) }
    composable<JoinMap> { Placeholder("Map") }
}
