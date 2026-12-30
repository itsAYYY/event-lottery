package io.github.itsayyy.eventlottery.alerts

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import io.github.itsayyy.eventlottery.navigation.Alerts
import io.github.itsayyy.eventlottery.navigation.InvitePeople
import io.github.itsayyy.eventlottery.navigation.Placeholder
import io.github.itsayyy.eventlottery.navigation.SendMessage

/** Alerts, invites and messages. */
fun NavGraphBuilder.alertScreens(navController: NavController) {
    composable<Alerts> { AlertsScreen(navController) }
    composable<InvitePeople> { Placeholder("Invite people") }
    composable<SendMessage> { Placeholder("Send a message") }
}
