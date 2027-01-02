package io.github.itsayyy.eventlottery.alerts

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import io.github.itsayyy.eventlottery.navigation.Alerts
import io.github.itsayyy.eventlottery.navigation.CoOrganizers
import io.github.itsayyy.eventlottery.navigation.InvitePeople
import io.github.itsayyy.eventlottery.navigation.SendMessage

/** Alerts, invites and messages. */
fun NavGraphBuilder.alertScreens(navController: NavController) {
    composable<Alerts> { AlertsScreen(navController) }
    composable<InvitePeople> { InvitePeopleScreen(it.toRoute<InvitePeople>().eventId, navController) }
    composable<CoOrganizers> { CoOrganizersScreen(it.toRoute<CoOrganizers>().eventId, navController) }
    composable<SendMessage> { entry -> entry.toRoute<SendMessage>().let { SendMessageScreen(it.eventId, it.to, navController) } }
}
