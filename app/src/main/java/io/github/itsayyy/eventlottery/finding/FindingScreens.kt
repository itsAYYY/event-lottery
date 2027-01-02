package io.github.itsayyy.eventlottery.finding

import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import io.github.itsayyy.eventlottery.navigation.EventPage
import io.github.itsayyy.eventlottery.navigation.HowTheLotteryWorks
import io.github.itsayyy.eventlottery.navigation.Mine
import io.github.itsayyy.eventlottery.navigation.ScanCode
import io.github.itsayyy.eventlottery.navigation.Search
import io.github.itsayyy.eventlottery.navigation.WhatsOn

/**
 * A screen with cards that events open from. It stays where it is while an event's page grows out of one of them, and
 * while it shrinks back. [rememberArrival] does the rest.
 */
internal inline fun <reified T : Any> NavGraphBuilder.screenWithCards(noinline content: @Composable AnimatedContentScope.(NavBackStackEntry) -> Unit) =
    composable<T>(
        exitTransition = { if (targetState.destination.hasRoute<EventPage>()) ExitTransition.KeepUntilTransitionsFinished else null },
        popEnterTransition = { if (initialState.destination.hasRoute<EventPage>()) EnterTransition.None else null },
        content = content,
    )

/** The event's page, which brings itself in and out with the [Arrival] it gets. */
internal fun NavGraphBuilder.eventPage(content: @Composable (NavBackStackEntry, Arrival) -> Unit) = composable<EventPage>(
    enterTransition = { EnterTransition.None },
    exitTransition = { ExitTransition.KeepUntilTransitionsFinished },
) { entry -> content(entry, rememberArrival(entry.toRoute<EventPage>().eventId, transition)) }

/** Finding events and joining their draws. */
fun NavGraphBuilder.findingScreens(navController: NavController) {
    screenWithCards<WhatsOn> {
        val flownOff = transition.animateFloat({ tween(300, easing = FlyingOff) }, label = "flown off") { if (it == EnterExitState.Visible) 0f else 1f }
        WhatsOnScreen(navController, flownOff = { flownOff.value })
    }
    screenWithCards<Search> { SearchScreen(navController) }
    screenWithCards<ScanCode> { ScanScreen(navController) }
    eventPage { entry, arrival ->
        val asksForCode by entry.savedStateHandle.getStateFlow(ASKS_FOR_CODE, false).collectAsStateWithLifecycle()
        EventPageScreen(
            entry.toRoute<EventPage>().eventId,
            navController,
            asksForCode,
            onCodeShown = { entry.savedStateHandle[ASKS_FOR_CODE] = false },
            arrival,
        )
    }
    screenWithCards<Mine> { MineScreen(navController) }
    composable<HowTheLotteryWorks> { HowItWorksScreen(it.toRoute<HowTheLotteryWorks>().eventId, navController) }
}

private const val ASKS_FOR_CODE = "asks for code"

private val FlyingOff = CubicBezierEasing(0.3f, 0f, 0.3f, 1f)

/** Call this before going back to an event's page, and its card turns over to the QR code there. */
fun NavController.showCodeOnReturn() {
    previousBackStackEntry?.savedStateHandle?.set(ASKS_FOR_CODE, true)
}
