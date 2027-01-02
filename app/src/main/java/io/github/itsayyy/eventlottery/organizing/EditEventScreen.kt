package io.github.itsayyy.eventlottery.organizing

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import io.github.itsayyy.eventlottery.R
import io.github.itsayyy.eventlottery.navigation.AddPoster
import io.github.itsayyy.eventlottery.parts.AskSheet
import java.time.LocalDate

/** Connects the edit page to its event and to the page it came from. */
@Composable
fun EditEventScreen(eventId: String, navController: NavController) {
    val model: EditEventViewModel = viewModel(factory = EditEventViewModel.factory(eventId))
    val state by model.state.collectAsStateWithLifecycle()
    val poster by model.poster.collectAsStateWithLifecycle()
    val open = state as? EditEventState.Open
    val message = open?.filled?.form?.changeMessage().orEmpty()
    val context = LocalContext.current

    val done = open?.progress as? EditProgress.Done
    LaunchedEffect(done) {
        if (done == null) return@LaunchedEffect
        val text = if (done.wereTold) R.string.edit_saved_told else R.string.edit_saved
        Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
        navController.popBackStack()
    }

    val goBack: () -> Unit = { if (!model.back() && model.leave()) navController.popBackStack() }
    BackHandler(enabled = open != null, onBack = goBack)
    EditEventPage(
        state = state,
        poster = poster,
        today = LocalDate.now(),
        taps = EditEventTaps(
            form = FormTaps(
                onChange = model::change,
                onSwitch = model::change,
                onLeaveField = model::leaveField,
                onNext = model::next,
                onBack = goBack,
                onJumped = model::jumped,
            ),
            onPoster = { navController.navigate(AddPoster(eventId)) },
            onSave = model::save,
            onTellAgain = { model.tellAgain(message) },
            onTryAgain = model::load,
        ),
    )

    val asking = open ?: return
    val question = asking.question ?: return
    val leave = {
        model.closeQuestion()
        navController.popBackStack()
    }
    AskSheet(
        ask = question.words(asking),
        onYes = { if (question == EditQuestion.TellPeople) model.saveAndTell(message) else model.save() },
        onClose = model::closeQuestion,
        onNo = { if (question == EditQuestion.TellPeople) model.closeQuestion() else leave() },
    )
}
