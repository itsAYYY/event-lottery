package io.github.itsayyy.eventlottery.finding

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import io.github.itsayyy.eventlottery.navigation.CreateEvent
import io.github.itsayyy.eventlottery.navigation.EventPage
import io.github.itsayyy.eventlottery.navigation.Result
import io.github.itsayyy.eventlottery.navigation.WhatsOn
import java.time.Clock

/** Connects Mine to its data and to the other screens. */
@Composable
fun MineScreen(navController: NavController) {
    val model: MineViewModel = viewModel(factory = MineViewModel.Factory)
    val state by model.state.collectAsStateWithLifecycle()
    val cards = LocalOpenableCards.current
    val clock = remember { Clock.systemUTC() }
    val now by remember { clock.minutes() }.collectAsStateWithLifecycle(clock.instant())
    MinePage(
        state = state,
        now = now,
        taps = MineTaps(
            onOpen = {
                cards.open(it)
                navController.navigate(EventPage(it))
            },
            onTurnCard = { navController.navigate(Result(it)) },
            onCreate = { navController.navigate(CreateEvent) },
            onSeeWhatsOn = { navController.popBackStack(WhatsOn, inclusive = false) },
            onOnlyWaiting = model::showOnlyWaiting,
            onTryAgain = model::tryAgain,
        ),
        posterFor = { eventId, sharpness ->
            remember(eventId, sharpness) { model.posters.of(eventId, sharpness) }.collectAsStateWithLifecycle().value
        },
    )
}
