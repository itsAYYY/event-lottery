package io.github.itsayyy.eventlottery.navigation

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import io.github.itsayyy.eventlottery.admin.adminScreens
import io.github.itsayyy.eventlottery.alerts.alertScreens
import io.github.itsayyy.eventlottery.draw.drawScreens
import io.github.itsayyy.eventlottery.finding.findingScreens
import io.github.itsayyy.eventlottery.organizing.organizingScreens
import io.github.itsayyy.eventlottery.parts.BottomMessageTimer
import io.github.itsayyy.eventlottery.parts.BottomMessages
import io.github.itsayyy.eventlottery.parts.LocalBottomMessages
import io.github.itsayyy.eventlottery.profile.FirstOpenSheet
import io.github.itsayyy.eventlottery.profile.profileScreens

/**
 * Every screen, with the floating bar on top of the four main ones.
 *
 * Each folder adds its own screens, so building one never means changing this file. [eventToOpen] opens on
 * top of wherever the person is, so Back returns there. [isFirstOpenAsked] is whether someone who opens the app
 * for the first time gets the question about an account.
 */
@Composable
fun AppNavigation(
    navController: NavHostController = rememberNavController(),
    eventToOpen: String? = null,
    onEventOpened: () -> Unit = {},
    isFirstOpenAsked: Boolean = false,
) {
    val screen by navController.currentBackStackEntryAsState()
    val openTab = Tab.entries.find { screen?.destination?.hasRoute(it.route::class) == true }

    val messages = remember { BottomMessages() }
    BottomMessageTimer(messages)
    CompositionLocalProvider(LocalBottomMessages provides messages) {
        Box(Modifier.fillMaxSize()) {
            NavHost(
                navController,
                startDestination = WhatsOn,
                modifier = Modifier.fillMaxSize(),
                enterTransition = { fadeIn(tween(SCREEN_CHANGE_MILLISECONDS)) },
                exitTransition = { fadeOut(tween(SCREEN_CHANGE_MILLISECONDS)) },
            ) {
                findingScreens(navController)
                organizingScreens(navController)
                drawScreens(navController)
                alertScreens(navController)
                profileScreens(navController)
                adminScreens(navController)
            }
            LaunchedEffect(eventToOpen) {
                if (eventToOpen != null) {
                    navController.navigate(EventPage(eventToOpen))
                    onEventOpened()
                }
            }
            if (openTab != null) {
                FloatingBar(openTab, onSelect = navController::openTab, Modifier.align(Alignment.BottomCenter))
            }
            if (isFirstOpenAsked && openTab == Tab.WhatsOn && eventToOpen == null) FirstOpenSheet(navController)
        }
    }
}

// Not decided yet. Compose's own 700 is far too slow.
private const val SCREEN_CHANGE_MILLISECONDS = 200

/** Opens a section where the person left it. Back always returns to What's on first, then leaves the app. */
private fun NavHostController.openTab(tab: Tab) = navigate(tab.route) {
    popUpTo(graph.findStartDestination().id) { saveState = true }
    launchSingleTop = true
    restoreState = true
}
