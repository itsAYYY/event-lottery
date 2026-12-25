package io.github.itsayyy.eventlottery.finding

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import io.github.itsayyy.eventlottery.navigation.EventPage
import io.github.itsayyy.eventlottery.navigation.HowTheLotteryWorks
import io.github.itsayyy.eventlottery.navigation.Mine
import io.github.itsayyy.eventlottery.navigation.Placeholder
import io.github.itsayyy.eventlottery.navigation.ScanCode
import io.github.itsayyy.eventlottery.navigation.Search
import io.github.itsayyy.eventlottery.navigation.WhatsOn

/** Finding events and joining their draws. */
@Suppress("UNUSED_PARAMETER") // The screens will use it to open each other.
fun NavGraphBuilder.findingScreens(navController: NavController) {
    composable<WhatsOn> { Placeholder("What's on") }
    composable<Search> { Placeholder("Search") }
    composable<ScanCode> { Placeholder("Scan a code") }
    composable<EventPage> { Placeholder("Event page") }
    composable<Mine> { Placeholder("Mine") }
    composable<HowTheLotteryWorks> { Placeholder("How the lottery works") }
}
