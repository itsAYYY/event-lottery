package io.github.itsayyy.eventlottery.profile

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import io.github.itsayyy.eventlottery.navigation.MyProfile
import io.github.itsayyy.eventlottery.navigation.Placeholder

/** Someone's own profile. */
@Suppress("UNUSED_PARAMETER") // The screens will use it to open each other.
fun NavGraphBuilder.profileScreens(navController: NavController) {
    composable<MyProfile> { Placeholder("Profile") }
}
