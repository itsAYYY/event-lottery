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
import io.github.itsayyy.eventlottery.alerts.OfferAlerts
import io.github.itsayyy.eventlottery.alerts.alertScreens
import io.github.itsayyy.eventlottery.alerts.rememberWaitingAlerts
import io.github.itsayyy.eventlottery.draw.drawScreens
import io.github.itsayyy.eventlottery.finding.LocalOpenableCards
import io.github.itsayyy.eventlottery.finding.OpenableCards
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
 * Each folder adds its own screens, so building one never means changing this file. [screenToOpen] opens on
 * top of wherever the person is, so Back returns there. The alerts open as their own tab. [isFirstOpenAsked] is
 * whether someone who opens the app for the first time gets the question about an account.
 */
@Composable
fun AppNavigation(
    navController: NavHostController = rememberNavController(),
    screenToOpen: Any? = null,
    onOpened: () -> Unit = {},
    isFirstOpenAsked: Boolean = false,
) {
    val screen by navController.currentBackStackEntryAsState()
    val openTab = Tab.entries.find { screen?.destination?.hasRoute(it.route::class) == true }

    val waitingAlerts by rememberWaitingAlerts()
    val messages = remember { BottomMessages() }
    BottomMessageTimer(messages)
    OfferAlerts(messages)
    val cards = remember { OpenableCards() }
    CompositionLocalProvider(LocalBottomMessages provides messages, LocalOpenableCards provides cards) {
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
            LaunchedEffect(screenToOpen) {
                if (screenToOpen == null) return@LaunchedEffect
                if (screenToOpen == Alerts) {
                    // Not where they left it, because that could be an event they opened from an earlier alert.
                    navController.openTab(Tab.Alerts, whereTheyLeftIt = false)
                } else {
                    navController.navigate(screenToOpen)
                }
                onOpened()
            }
            if (openTab != null) {
                FloatingBar(openTab, onSelect = { navController.openTab(it) }, Modifier.align(Alignment.BottomCenter), waitingAlerts)
            }
            if (isFirstOpenAsked && openTab == Tab.WhatsOn && screenToOpen == null) FirstOpenSheet(navController)
        }
    }
}

// Not decided yet. Compose's own 700 is far too slow.
private const val SCREEN_CHANGE_MILLISECONDS = 200

/** Opens a section where the person left it. Back always returns to What's on first, then leaves the app. */
private fun NavHostController.openTab(tab: Tab, whereTheyLeftIt: Boolean = true) = navigate(tab.route) {
    popUpTo(graph.findStartDestination().id) { saveState = true }
    launchSingleTop = true
    restoreState = whereTheyLeftIt
}
