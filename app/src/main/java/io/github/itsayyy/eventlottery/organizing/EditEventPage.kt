package io.github.itsayyy.eventlottery.organizing

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.itsayyy.eventlottery.R
import io.github.itsayyy.eventlottery.finding.ButtonLook
import io.github.itsayyy.eventlottery.finding.ButtonPair
import io.github.itsayyy.eventlottery.finding.PageButton
import io.github.itsayyy.eventlottery.finding.dayText
import io.github.itsayyy.eventlottery.finding.numberText
import io.github.itsayyy.eventlottery.theme.Lottery
import java.time.LocalDate
import java.time.ZoneId

/** Everything the edit page can ask for. */
class EditEventTaps(
    val form: FormTaps,
    val onPoster: () -> Unit,
    val onSave: () -> Unit,
    val onTellAgain: () -> Unit,
    val onTryAgain: () -> Unit,
)

/** The same four steps as creating an event, filled in with what's already out. */
@Composable
fun EditEventPage(state: EditEventState, poster: PlacedPoster?, today: LocalDate, taps: EditEventTaps) {
    when (state) {
        is EditEventState.Open -> EventFormPage(
            title = stringResource(R.string.edit_title),
            eventId = state.event.id,
            filled = state.filled,
            poster = poster,
            today = today,
            taps = taps.form,
            underStep = { step -> if (step == FormStep.About) PosterButton(poster != null, taps.onPoster) },
            foot = { Foot(state, taps) },
        )
        EditEventState.Loading -> NothingToEdit(taps) { PileOfCards(stringResource(R.string.edit_loading), isWaiting = true) }
        EditEventState.Unreachable -> NothingToEdit(taps) {
            PileOfCards(
                title = stringResource(R.string.event_failed),
                details = stringResource(R.string.event_failed_details),
                button = stringResource(R.string.button_try_again),
                onTap = taps.onTryAgain,
            )
        }
        EditEventState.NotYours -> NothingToEdit(taps) {
            PileOfCards(stringResource(R.string.edit_not_yours), stringResource(R.string.edit_not_yours_details))
        }
    }
}

@Composable
private fun NothingToEdit(taps: EditEventTaps, pile: @Composable () -> Unit) =
    ScrollingPage(stringResource(R.string.edit_title), taps.form.onBack) { pile() }

/** Saving is possible on every step, because most changes are only one field. */
@Composable
private fun Foot(state: EditEventState.Open, taps: EditEventTaps) = FootArea {
    val progress = state.progress
    val status = when (progress) {
        is EditProgress.Failed -> when (progress.why) {
            Saving.Reason.NoConnection -> R.string.edit_offline
            Saving.Reason.EventChanged -> R.string.edit_changed
            Saving.Reason.NoProfile, Saving.Reason.SomethingElse -> R.string.problem_else
        }
        is EditProgress.NotTold -> R.string.edit_nobody_told
        else -> null
    }
    if (status != null) {
        Text(
            stringResource(status),
            Modifier.padding(bottom = 14.dp).semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.labelLarge,
        )
    }
    val isBusy = progress == EditProgress.Busy || progress is EditProgress.Done
    val save = @Composable {
        PageButton(
            text = stringResource(if (isBusy) R.string.button_saving else if (status != null) R.string.button_try_again else R.string.button_save),
            look = ButtonLook.Blue,
            onClick = if (progress is EditProgress.NotTold) taps.onTellAgain else taps.onSave,
            modifier = Modifier.fillMaxWidth(),
            enabled = !isBusy,
        )
    }
    if (status == null && state.filled.step != FormStep.entries.last()) {
        ButtonPair(
            other = { PageButton(stringResource(R.string.button_next), ButtonLook.BlueOutline, taps.form.onNext, enabled = !isBusy) },
            main = save,
        )
    } else {
        save()
    }
}

/** What the sheet over the page can do. */
class EditQuestionTaps(val onSave: () -> Unit, val onSaveAndTell: () -> Unit, val onLeave: () -> Unit, val onClose: () -> Unit)

@Composable
fun EditQuestionSheet(question: EditQuestion, state: EditEventState.Open, taps: EditQuestionTaps) =
    QuestionSheet(taps.onClose) { EditQuestionContent(question, state, taps) }

@Composable
internal fun EditQuestionContent(question: EditQuestion, state: EditEventState.Open, taps: EditQuestionTaps) = when (question) {
    EditQuestion.TellPeople -> {
        val people = state.event.peopleInIt
        val plans = state.event.toForm(ZoneId.systemDefault()).plansChangedIn(state.filled.form)
        QuestionWords(
            title = stringResource(R.string.tell_title),
            details = pluralStringResource(R.plurals.tell_details, people, numberText(people), plans.text()),
            no = stringResource(R.string.tell_no),
            onNo = taps.onClose,
            yes = stringResource(R.string.tell_yes),
            onYes = taps.onSaveAndTell,
        )
    }
    EditQuestion.SaveFirst -> QuestionWords(
        title = stringResource(R.string.save_first_title),
        details = stringResource(R.string.save_first_details),
        no = stringResource(R.string.save_first_no),
        onNo = taps.onLeave,
        yes = stringResource(R.string.button_save),
        onYes = taps.onSave,
    ) {
        TextButton(taps.onClose, Modifier.fillMaxWidth().padding(top = 6.dp)) {
            Text(stringResource(R.string.save_first_stay), color = Lottery.colors.text, style = MaterialTheme.typography.labelLarge)
        }
    }
}

/** Like "date", "date and place" or "date, time and place". */
@Composable
internal fun Set<Plan>.text(): String {
    val names = Plan.entries.filter { it in this }.map {
        stringResource(
            when (it) {
                Plan.Date -> R.string.plan_date
                Plan.Time -> R.string.plan_time
                Plan.Place -> R.string.plan_place
            },
        )
    }
    return when (names.size) {
        3 -> stringResource(R.string.and_three, names[0], names[1], names[2])
        2 -> stringResource(R.string.and_two, names[0], names[1])
        else -> names.joinToString()
    }
}

/** What the people who joined get to read: everything they need to plan again. */
@Composable
internal fun EventForm.changeMessage(): String {
    val day = date?.atStartOfDay(ZoneId.systemDefault())?.toInstant()?.dayText().orEmpty()
    return stringResource(R.string.tell_message, day, time?.text().orEmpty(), place.trim())
}
