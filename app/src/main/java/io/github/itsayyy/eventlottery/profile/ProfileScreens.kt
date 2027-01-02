package io.github.itsayyy.eventlottery.profile

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import io.github.itsayyy.eventlottery.navigation.AddName
import io.github.itsayyy.eventlottery.navigation.ChangeEmail
import io.github.itsayyy.eventlottery.navigation.CreateAccount
import io.github.itsayyy.eventlottery.navigation.DeleteProfile
import io.github.itsayyy.eventlottery.navigation.LogIn
import io.github.itsayyy.eventlottery.navigation.MyProfile
import io.github.itsayyy.eventlottery.navigation.Placeholder

/** Someone's own profile, and their account. */
fun NavGraphBuilder.profileScreens(navController: NavController) {
    composable<MyProfile> { ProfileScreen(navController) }
    composable<AddName> { AddNameScreen(navController) }
    composable<CreateAccount> { screen -> CreateAccountScreen(screen.toRoute<CreateAccount>().email, navController) }
    composable<LogIn> { screen -> LogInScreen(screen.toRoute<LogIn>().email, navController) }
    composable<ChangeEmail> { ChangeEmailScreen(navController) }
    composable<DeleteProfile> { Placeholder("Delete my profile") }
}
