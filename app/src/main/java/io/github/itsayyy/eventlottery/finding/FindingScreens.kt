package io.github.itsayyy.eventlottery.finding

import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
    composable<Search> { SearchScreen(navController) }
    composable<ScanCode> { Placeholder("Scan a code") }
    composable<EventPage> { entry ->
        val asksForCode by entry.savedStateHandle.getStateFlow(ASKS_FOR_CODE, false).collectAsStateWithLifecycle()
        EventPageScreen(entry.toRoute<EventPage>().eventId, navController, asksForCode, onCodeShown = { entry.savedStateHandle[ASKS_FOR_CODE] = false })
    }
    composable<Mine> { MineScreen(navController) }
    composable<HowTheLotteryWorks> { Placeholder("How the lottery works") }
}

private const val ASKS_FOR_CODE = "asks for code"

/** Call this before going back to an event's page, and its card turns over to the QR code there. */
fun NavController.showCodeOnReturn() {
    previousBackStackEntry?.savedStateHandle?.set(ASKS_FOR_CODE, true)
}
