package io.github.itsayyy.eventlottery.finding

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import io.github.itsayyy.eventlottery.navigation.EventPage
import java.time.Clock

/** Connects search to its data and to the event pages. */
@Composable
fun SearchScreen(navController: NavController) {
    val model: SearchViewModel = viewModel(factory = SearchViewModel.Factory)
    val results by model.results.collectAsStateWithLifecycle()
    val typed by model.typed.collectAsStateWithLifecycle()
    val filters by model.filters.collectAsStateWithLifecycle()
    val cards = LocalOpenableCards.current
    val clock = remember { Clock.systemUTC() }
    val now by remember { clock.minutes() }.collectAsStateWithLifecycle(clock.instant())
    SearchPage(
        state = SearchState(results, typed, filters),
        now = now,
        taps = SearchTaps(
            onBack = { navController.popBackStack() },
            onType = model::type,
            onFilter = model::filterBy,
            onClear = model::clear,
            onOpen = {
                cards.open(it)
                navController.navigate(EventPage(it))
            },
            onTryAgain = model::tryAgain,
        ),
        posterFor = { eventId, sharpness ->
            remember(eventId, sharpness) { model.posters.of(eventId, sharpness) }.collectAsStateWithLifecycle().value
        },
    )
}
