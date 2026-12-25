package io.github.itsayyy.eventlottery.admin

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import io.github.itsayyy.eventlottery.navigation.Admin
import io.github.itsayyy.eventlottery.navigation.Placeholder

/** What admins can look through and take down. */
@Suppress("UNUSED_PARAMETER") // The screens will use it to open each other.
fun NavGraphBuilder.adminScreens(navController: NavController) {
    composable<Admin> { Placeholder("Admin") }
}
