package io.github.itsayyy.eventlottery.admin

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import io.github.itsayyy.eventlottery.navigation.Admin

/** What admins can look through and take down. */
fun NavGraphBuilder.adminScreens(navController: NavController) {
    composable<Admin> { AdminScreen(navController) }
}
