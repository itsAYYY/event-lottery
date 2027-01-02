package io.github.itsayyy.eventlottery.alerts

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import io.github.itsayyy.eventlottery.navigation.Alerts
import io.github.itsayyy.eventlottery.navigation.CoOrganizers
import io.github.itsayyy.eventlottery.navigation.InvitePeople
import io.github.itsayyy.eventlottery.navigation.Placeholder
import io.github.itsayyy.eventlottery.navigation.SendMessage

/** Alerts, invites and messages. */
@Suppress("UNUSED_PARAMETER") // The screens will use it to open each other.
fun NavGraphBuilder.alertScreens(navController: NavController) {
    composable<Alerts> { Placeholder("Alerts") }
    composable<InvitePeople> { Placeholder("Invite people") }
    composable<CoOrganizers> { Placeholder("Co-organizers") }
    composable<SendMessage> { Placeholder("Send a message") }
}
