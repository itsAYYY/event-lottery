package io.github.itsayyy.eventlottery.finding

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import io.github.itsayyy.eventlottery.navigation.EventPage
import io.github.itsayyy.eventlottery.navigation.HowTheLotteryWorks
import io.github.itsayyy.eventlottery.navigation.Mine
import io.github.itsayyy.eventlottery.navigation.Placeholder
import io.github.itsayyy.eventlottery.navigation.ScanCode
import io.github.itsayyy.eventlottery.navigation.Search
import io.github.itsayyy.eventlottery.navigation.WhatsOn

/** Finding events and joining their draws. */
fun NavGraphBuilder.findingScreens(navController: NavController) {
    composable<WhatsOn> { WhatsOnScreen(navController) }
    composable<Search> { Placeholder("Search") }
    composable<ScanCode> { Placeholder("Scan a code") }
    composable<EventPage> { EventPageScreen(it.toRoute<EventPage>().eventId, navController) }
    composable<Mine> { MineScreen(navController) }
    composable<HowTheLotteryWorks> { Placeholder("How the lottery works") }
}
