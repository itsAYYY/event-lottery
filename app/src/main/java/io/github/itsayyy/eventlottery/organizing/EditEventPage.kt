package io.github.itsayyy.eventlottery.organizing

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.itsayyy.eventlottery.R
import io.github.itsayyy.eventlottery.finding.BackArrow
import io.github.itsayyy.eventlottery.finding.ButtonLook
import io.github.itsayyy.eventlottery.finding.LineIcon
import io.github.itsayyy.eventlottery.finding.PageButton
import io.github.itsayyy.eventlottery.finding.Table
import io.github.itsayyy.eventlottery.finding.dayText
import io.github.itsayyy.eventlottery.finding.numberText
import io.github.itsayyy.eventlottery.theme.Lottery
import java.time.LocalDate
import java.time.ZoneId

/** Everything the edit page can ask for. */
class EditEventTaps(val form: FormTaps, val onSave: () -> Unit, val onTellAgain: () -> Unit, val onTryAgain: () -> Unit)

/** The same four steps as creating an event, filled in with what's already out. */
@Composable
fun EditEventPage(state: EditEventState, today: LocalDate, taps: EditEventTaps) {
    when (state) {
        is EditEventState.Open -> EventFormPage(
            title = stringResource(R.string.edit_title),
            eventId = state.event.id,
            filled = state.filled,
            today = today,
            taps = taps.form,
            foot = { Foot(state, taps) },
        )
        EditEventState.Loading -> NothingToEdit(R.string.edit_loading, taps)
        EditEventState.Unreachable -> NothingToEdit(R.string.edit_unreachable, taps, canRetry = true)
        EditEventState.NotYours -> NothingToEdit(R.string.edit_not_yours, taps)
    }
}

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

@Composable
private fun NothingToEdit(text: Int, taps: EditEventTaps, canRetry: Boolean = false) {
    Column(Modifier.fillMaxSize().background(Lottery.colors.page)) {
        Box(Modifier.weight(1f)) {
            Table(height = SMALL_TABLE)
            LineIcon(stringResource(R.string.back), taps.form.onBack, Modifier.statusBarsPadding().padding(start = 10.dp), BackArrow)
            Text(
                stringResource(text),
                Modifier.statusBarsPadding().padding(start = SIDES, end = SIDES, top = SMALL_TABLE + 24.dp).semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.headlineMedium,
            )
        }
        if (canRetry) {
            FootArea { PageButton(stringResource(R.string.button_try_again), ButtonLook.Blue, taps.onTryAgain, Modifier.fillMaxWidth()) }
        }
    }
}

/** What the sheet over the page can do. */
class EditQuestionTaps(val onSave: () -> Unit, val onSaveAndTell: () -> Unit, val onLeave: () -> Unit, val onClose: () -> Unit)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditQuestionSheet(question: EditQuestion, state: EditEventState.Open, taps: EditQuestionTaps) {
    ModalBottomSheet(
        onDismissRequest = taps.onClose,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = Lottery.shapes.sheet,
        containerColor = Lottery.colors.raised,
        contentColor = Lottery.colors.text,
        scrimColor = Color(0x8C140C08),
        dragHandle = null,
    ) {
        EditQuestionContent(question, state, taps)
    }
}

@Composable
internal fun EditQuestionContent(question: EditQuestion, state: EditEventState.Open, taps: EditQuestionTaps) {
    Column(
        Modifier
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(start = SIDES, end = SIDES, top = 28.dp, bottom = 20.dp),
    ) {
        when (question) {
            EditQuestion.TellPeople -> {
                val people = state.event.peopleInIt
                val plans = state.event.toForm(ZoneId.systemDefault()).plansChangedIn(state.filled.form)
                Question(
                    title = stringResource(R.string.tell_title),
                    details = pluralStringResource(R.plurals.tell_details, people, numberText(people), plans.text()),
                )
                Choices(R.string.tell_no, taps.onClose, R.string.tell_yes, taps.onSaveAndTell)
            }
            EditQuestion.SaveFirst -> {
                Question(stringResource(R.string.save_first_title), stringResource(R.string.save_first_details))
                Choices(R.string.save_first_no, taps.onLeave, R.string.button_save, taps.onSave)
                TextButton(taps.onClose, Modifier.fillMaxWidth().padding(top = 6.dp)) {
                    Text(stringResource(R.string.save_first_stay), color = Lottery.colors.text, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun Question(title: String, details: String) {
    Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
    Text(details, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyLarge)
}

@Composable
private fun Choices(no: Int, onNo: () -> Unit, yes: Int, onYes: () -> Unit) {
    ButtonPair(
        other = { PageButton(stringResource(no), ButtonLook.BlueOutline, onNo) },
        main = { PageButton(stringResource(yes), ButtonLook.Blue, onYes) },
        Modifier.padding(top = 20.dp),
    )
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
