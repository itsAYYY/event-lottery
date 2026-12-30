package io.github.itsayyy.eventlottery.finding

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.itsayyy.eventlottery.R
import io.github.itsayyy.eventlottery.draw.AnswerResult
import io.github.itsayyy.eventlottery.theme.Lottery

/** Stays at the bottom while the page scrolls: where someone stands, and what they can do about it. */
@Composable
internal fun EventFoot(words: PageWords, action: Action, onTap: (PageTap) -> Unit) {
    if (words.status == null && words.buttons.isEmpty()) return
    var tapped by remember { mutableStateOf<PageTap?>(null) }
    val problem = action.problemText()
    val status: @Composable (Modifier) -> Unit = { modifier ->
        val text = problem?.let { stringResource(it) } ?: words.status
        if (text != null) {
            Text(
                text,
                modifier.semantics { liveRegion = LiveRegionMode.Polite },
                color = if (words.isAboutTheDraw || problem != null) Lottery.colors.burgundyText else Lottery.colors.text,
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
    val button: @Composable (PageButton, Modifier) -> Unit = { button, modifier ->
        val isWorking = action.isBusy && tapped == button.tap
        val text = when {
            !isWorking -> button.text
            action == Action.FindingPhone -> R.string.button_finding
            else -> R.string.button_working
        }
        PageButton(
            text = stringResource(text),
            look = button.look,
            onClick = {
                tapped = button.tap
                onTap(button.tap)
            },
            modifier = modifier,
            enabled = !action.isBusy,
        )
    }

    FootArea {
        // Two buttons, or a whole sentence about what went wrong, need the full width.
        if (words.buttons.size > 1 || problem != null) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                status(Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    words.buttons.forEach { button(it, Modifier.weight(1f)) }
                }
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                status(Modifier.weight(1f).padding(vertical = 13.dp))
                words.buttons.forEach { button(it, if (words.status != null) Modifier.width(200.dp) else Modifier.fillMaxWidth()) }
            }
        }
    }
}

/** The way on when there's no event to show. */
@Composable
internal fun NoEventFoot(details: Live<EventDetails?>, onTap: (PageTap) -> Unit) {
    if (details == Live.Loading) return
    val canRetry = details is Live.Failed && details.why != Problem.NotAllowed
    FootArea {
        PageButton(
            text = stringResource(if (canRetry) R.string.button_try_again else R.string.button_whats_on),
            look = ButtonLook.Blue,
            onClick = { onTap(if (canRetry) PageTap.TryAgain else PageTap.SeeWhatsOn) },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun FootArea(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().background(Lottery.colors.page)) {
        Line()
        Column(Modifier.navigationBarsPadding().padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 20.dp)) { content() }
    }
}

/**
 * What to say under the page when something didn't work. Null when the page already shows why, like a list that
 * filled up, or when a sheet asks for what's missing.
 */
@StringRes
private fun Action.problemText(): Int? = when (this) {
    is Action.CouldNotJoin -> when (why) {
        JoinResult.NoConnection -> R.string.problem_no_connection
        JoinResult.NotAllowed, JoinResult.SomethingElse -> R.string.problem_else
        JoinResult.NeedsInvite -> R.string.problem_needs_invite
        else -> null
    }
    is Action.CouldNotLeave -> when (why) {
        LeaveResult.NoConnection -> R.string.problem_no_connection
        LeaveResult.SomethingElse -> R.string.problem_else
        LeaveResult.Left, LeaveResult.AlreadyPicked -> null
    }
    is Action.CouldNotAnswer -> when (why) {
        AnswerResult.NoConnection -> R.string.problem_no_connection
        AnswerResult.SpotTaken -> R.string.problem_spot_taken
        AnswerResult.TooLate -> R.string.problem_too_late
        AnswerResult.SomethingElse, AnswerResult.NoSpot -> R.string.problem_else
        AnswerResult.Saved, AnswerResult.EventRemoved -> null
    }
    else -> null
}
