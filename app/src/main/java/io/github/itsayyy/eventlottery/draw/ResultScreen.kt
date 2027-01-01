package io.github.itsayyy.eventlottery.draw

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import androidx.navigation.NavDestination.Companion.hasRoute
import io.github.itsayyy.eventlottery.R
import io.github.itsayyy.eventlottery.card.CardBack
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.waiting
import io.github.itsayyy.eventlottery.navigation.EventPage
import io.github.itsayyy.eventlottery.navigation.Result
import io.github.itsayyy.eventlottery.navigation.WhatsOn
import io.github.itsayyy.eventlottery.parts.NotHereYet
import io.github.itsayyy.eventlottery.parts.Page
import io.github.itsayyy.eventlottery.theme.Lottery

/** Connects the result to its data and to the other screens. */
@Composable
fun ResultScreen(eventId: String, navController: NavController) {
    val model: ResultViewModel = viewModel(factory = ResultViewModel.factory(eventId))
    val state by model.state.collectAsStateWithLifecycle()
    val seeEvent = { navController.leaveResultFor(eventId) }

    when (val result = state.result) {
        Live.Loading -> OnItsWay()
        is Live.Failed -> Page(stringResource(R.string.result_title), onBack = { navController.popBackStack() }) {
            NotHereYet(result, stringResource(R.string.result_this), model::tryAgain)
        }
        is Live.Here -> when (val details = result.value) {
            // They turned it over already, or their time ran out. The event's page knows what to say about that.
            null -> LaunchedEffect(Unit) { seeEvent() }
            else -> ResultPage(
                details,
                state.action,
                ResultTaps(
                    onTurnOver = model::turnOver,
                    onTap = { tap ->
                        when (tap) {
                            ResultTap.Accept -> model.accept()
                            ResultTap.Decline -> model.decline()
                            ResultTap.Undo -> model.undo()
                            ResultTap.Leave -> model.leave()
                            ResultTap.TakeNextCard -> model.takeNextCard()
                            ResultTap.SeeEvent -> seeEvent()
                            ResultTap.SeeWhatsOn -> navController.popBackStack(WhatsOn, inclusive = false)
                            ResultTap.AskToDecline, ResultTap.AskToLeave, ResultTap.GoBack -> Unit // The page does these by itself.
                        }
                    },
                ),
            )
        }
    }
}

/** Goes back to the event's page when they came from there. From an alert or from Mine, it takes the result's place. */
private fun NavController.leaveResultFor(eventId: String) {
    if (previousBackStackEntry?.destination?.hasRoute<EventPage>() == true) {
        popBackStack()
    } else {
        navigate(EventPage(eventId)) { popUpTo<Result> { inclusive = true } }
    }
}

/** Already on burgundy, so the trick doesn't start with a jump. */
@Composable
private fun OnItsWay() = Column(
    Modifier.fillMaxSize().background(Lottery.colors.burgundyArea).padding(24.dp),
    Arrangement.Center,
    Alignment.CenterHorizontally,
) {
    CardBack(127.dp, Modifier.waiting())
    Text(
        stringResource(R.string.getting, stringResource(R.string.result_this)),
        Modifier.padding(top = 26.dp),
        color = Lottery.colors.onArea,
        style = MaterialTheme.typography.headlineMedium,
        textAlign = TextAlign.Center,
    )
}
