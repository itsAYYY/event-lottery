package io.github.itsayyy.eventlottery.organizing

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import io.github.itsayyy.eventlottery.data.eventLink
import io.github.itsayyy.eventlottery.navigation.CreateEvent
import io.github.itsayyy.eventlottery.navigation.EventPage
import io.github.itsayyy.eventlottery.navigation.MyProfile
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.launch

/** Connects the create page to what's behind it and to the other screens. */
@Composable
fun CreateEventScreen(navController: NavController) {
    val model: CreateEventViewModel = viewModel(factory = CreateEventViewModel.Factory)
    val state by model.state.collectAsStateWithLifecycle()

    if (state.progress == Progress.Done) {
        Ready(state, navController)
        return
    }

    var showsPoster by rememberSaveable { mutableStateOf(false) }
    if (showsPoster) {
        DraftPosterScreen(model, state.filled.form.cardFace(state.eventId), onLeave = { showsPoster = false })
        return
    }

    // On the first step, going back leaves. What was filled in is already kept on the phone.
    val goBack = { if (!model.back()) navController.popBackStack() }
    BackHandler(enabled = state.filled.step != FormStep.entries.first()) { goBack() }
    CreateEventPage(
        state = state,
        today = LocalDate.now(),
        taps = CreateEventTaps(
            form = FormTaps(
                onChange = model::change,
                onSwitch = model::change,
                onLeaveField = model::leaveField,
                onNext = model::next,
                onBack = { goBack() },
                onJumped = model::jumped,
            ),
            onCreate = model::create,
            onPoster = { showsPoster = true },
            onStartOver = model::startOver,
            onOpenProfile = { navController.navigate(MyProfile) },
        ),
    )
}

@Composable
private fun Ready(state: CreateEventState, navController: NavController) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val form = state.filled.form
    val opensOn = form.opensOn?.takeIf { it > LocalDate.now() }
    EventReadyPage(
        face = form.cardFace(state.eventId, state.poster),
        code = if (form.inviteOnly) inviteCodeFor(state.eventId) else ShownCode.Works(eventLink(state.eventId)),
        isPrivate = form.inviteOnly,
        opensAt = opensOn?.atStartOfDay(ZoneId.systemDefault())?.toInstant(),
        taps = EventReadyTaps(
            onBack = { navController.popBackStack() },
            onShare = { scope.launch { context.shareCode(form.name.trim(), codeSquares(eventLink(state.eventId))) } },
            onSeeEvent = {
                navController.navigate(EventPage(state.eventId)) { popUpTo<CreateEvent> { inclusive = true } }
            },
        ),
    )
}

@Composable
private fun inviteCodeFor(eventId: String): ShownCode {
    val model: InviteCodeViewModel = viewModel(key = eventId, factory = InviteCodeViewModel.factory(eventId))
    val code by model.code.collectAsStateWithLifecycle()
    return code
}
