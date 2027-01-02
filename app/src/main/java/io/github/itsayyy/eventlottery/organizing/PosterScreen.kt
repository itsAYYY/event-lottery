package io.github.itsayyy.eventlottery.organizing

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import io.github.itsayyy.eventlottery.card.CardFace
import io.github.itsayyy.eventlottery.parts.AskSheet
import java.time.ZoneId

/** The poster of an event that isn't out yet. Once it's on the card, this goes back to the form by itself. */
@Composable
internal fun DraftPosterScreen(draft: CreateEventViewModel, card: CardFace, onLeave: () -> Unit) {
    val model: PosterViewModel = viewModel(key = "poster", factory = PosterViewModel.forDraft(draft))
    PosterScreen(model, card, onLeave, onUsed = onLeave)
}

/** The poster of an event that's already out. */
@Composable
fun EventPosterScreen(eventId: String, navController: NavController) {
    val model: PosterViewModel = viewModel(factory = PosterViewModel.forEvent(eventId))
    val state by model.state.collectAsStateWithLifecycle()
    val form = remember(state.event) { state.event?.toForm(ZoneId.systemDefault()) ?: EventForm() }
    PosterScreen(model, form.cardFace(eventId), onLeave = { navController.popBackStack() })
}

@Composable
private fun PosterScreen(model: PosterViewModel, card: CardFace, onLeave: () -> Unit, onUsed: () -> Unit = {}) {
    val state by model.state.collectAsStateWithLifecycle()
    // The phone's own page for pictures. It only gives the app the one that was picked, so it needs no permission.
    val pictures = rememberLauncherForActivityResult(PickVisualMedia(), model::pick)
    val goBack = { if (!model.back()) onLeave() }
    BackHandler(onBack = goBack)

    PosterPage(
        state = state,
        card = card,
        onUsed = onUsed,
        taps = PosterTaps(
            onBack = goBack,
            onChoose = { pictures.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) },
            onMove = model::move,
            onZoom = model::zoomTo,
            onCorners = model::setCorners,
            onUse = model::use,
            onChange = model::change,
            onRemove = model::askToRemove,
            onTryAgain = model::tryAgain,
        ),
    )

    val question = state.question ?: return
    AskSheet(
        ask = question.words(),
        onYes = if (question == PosterQuestion.Remove) model::remove else model::use,
        onClose = model::closeQuestion,
        onNo = { if (question == PosterQuestion.Remove) model.closeQuestion() else if (!model.discard()) onLeave() },
    )
}
