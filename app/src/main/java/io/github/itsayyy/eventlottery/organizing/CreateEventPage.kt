package io.github.itsayyy.eventlottery.organizing

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.itsayyy.eventlottery.R
import io.github.itsayyy.eventlottery.finding.ButtonLook
import io.github.itsayyy.eventlottery.finding.PageButton
import io.github.itsayyy.eventlottery.theme.Lottery
import java.time.LocalDate

/** Everything the create page can ask for. */
class CreateEventTaps(
    val form: FormTaps,
    val onCreate: () -> Unit,
    val onPoster: () -> Unit,
    val onStartOver: () -> Unit,
    val onOpenProfile: () -> Unit,
)

/** The organizer makes a card. It lies on the table and fills in while they answer four short questions. */
@Composable
fun CreateEventPage(state: CreateEventState, today: LocalDate, taps: CreateEventTaps) {
    EventFormPage(
        title = stringResource(R.string.create_title),
        eventId = state.eventId,
        filled = state.filled,
        poster = state.poster,
        today = today,
        taps = taps.form,
        underStep = { step ->
            if (step == FormStep.About) {
                PosterButton(state.poster != null, taps.onPoster)
                if (state.wasKept) StartOver(taps.onStartOver)
            }
        },
        foot = { Foot(state, taps) },
    )
}

@Composable
internal fun PosterButton(hasPoster: Boolean, onClick: () -> Unit) {
    val text = if (hasPoster) R.string.button_change_poster else R.string.button_add_poster
    PageButton(stringResource(text), ButtonLook.BlueOutline, onClick, Modifier.fillMaxWidth().padding(top = 16.dp))
}

@Composable
private fun StartOver(onStartOver: () -> Unit) {
    TextButton(onStartOver, Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Text(stringResource(R.string.create_start_over), color = Lottery.colors.text, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun Foot(state: CreateEventState, taps: CreateEventTaps) {
    val failure = (state.progress as? Progress.Failed)?.why
    FootArea {
        val status = when (failure) {
            null -> null
            Saving.Reason.NoConnection -> R.string.create_offline
            Saving.Reason.NoProfile -> R.string.create_needs_name
            Saving.Reason.EventChanged, Saving.Reason.SomethingElse -> R.string.problem_else
        }
        if (status != null) {
            Text(
                stringResource(status),
                Modifier.padding(bottom = 14.dp).semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.labelLarge,
            )
        }
        val (text, onClick) = when {
            state.progress == Progress.Busy -> R.string.button_creating to {}
            failure == Saving.Reason.NoProfile -> R.string.profile_yes to taps.onOpenProfile
            failure != null -> R.string.button_try_again to taps.onCreate
            state.filled.step == FormStep.entries.last() -> R.string.button_create to taps.onCreate
            else -> R.string.button_next to taps.form.onNext
        }
        PageButton(stringResource(text), ButtonLook.Blue, onClick, Modifier.fillMaxWidth(), enabled = state.progress != Progress.Busy)
    }
}
