package io.github.itsayyy.eventlottery.alerts

import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import io.github.itsayyy.eventlottery.R
import io.github.itsayyy.eventlottery.draw.EventPeople
import io.github.itsayyy.eventlottery.finding.ButtonLook
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.PageButton
import io.github.itsayyy.eventlottery.finding.Problem
import io.github.itsayyy.eventlottery.finding.numberText
import io.github.itsayyy.eventlottery.organizing.ALERT_LENGTH
import io.github.itsayyy.eventlottery.organizing.TextInput
import io.github.itsayyy.eventlottery.parts.Ask
import io.github.itsayyy.eventlottery.parts.ChoiceChip
import io.github.itsayyy.eventlottery.parts.ChoiceRow
import io.github.itsayyy.eventlottery.parts.NotHereYet
import io.github.itsayyy.eventlottery.parts.NothingHere
import io.github.itsayyy.eventlottery.parts.Notice
import io.github.itsayyy.eventlottery.parts.Page
import io.github.itsayyy.eventlottery.parts.SectionTitle
import io.github.itsayyy.eventlottery.theme.Lottery

/** What the page for sending a message can ask for. */
class MessageTaps(
    val onBack: () -> Unit,
    val onChoose: (MessageTo) -> Unit,
    val onType: (String) -> Unit,
    val onSend: () -> Unit,
    val onDone: () -> Unit,
    val onTryAgain: () -> Unit,
)

/** An organizer writes something to some of the people in their event. The button says how many get it. */
@Composable
fun SendMessagePage(state: MessageState, typed: String, taps: MessageTaps) {
    val live = state.people
    val people = (live as? Live.Here)?.value
    val textPlace = remember { BringIntoViewRequester() }
    var triesWithoutWords by remember { mutableIntStateOf(0) }
    LaunchedEffect(triesWithoutWords) {
        if (triesWithoutWords == 0) return@LaunchedEffect
        // The mistake under the box has to be there first. On a small phone both can be out of view.
        withFrameNanos { }
        textPlace.bringIntoView()
    }
    val onSend = {
        if (typed.isBlank()) triesWithoutWords++
        taps.onSend()
    }
    Page(
        title = stringResource(R.string.run_message),
        onBack = if (state.isDone) taps.onDone else taps.onBack,
        foot = if (people != null && !state.isDone) ({ Foot(state, people.count(state.to), onSend) }) else null,
    ) {
        when {
            state.isDone -> Sent(state.sending, taps.onDone)
            live !is Live.Here -> NotHereYet(live, stringResource(R.string.the_event), taps.onTryAgain)
            people == null -> NothingHere(stringResource(R.string.edit_not_yours), stringResource(R.string.edit_not_yours_details))
            else -> {
                if (live.isOld) Notice(stringResource(R.string.people_old), Modifier.padding(bottom = 18.dp))
                SectionTitle(stringResource(R.string.message_who), isFirst = true)
                WhoGetsIt(people, state.to, taps.onChoose)
                Column(Modifier.padding(top = 18.dp).bringIntoViewRequester(textPlace)) { YourMessage(typed, state.saysNothing, taps.onType) }
            }
        }
    }
}

@Composable
private fun WhoGetsIt(people: EventPeople, to: MessageTo, onChoose: (MessageTo) -> Unit) {
    Column(Modifier.selectableGroup()) {
        ChoiceRow(
            stringResource(R.string.message_waiting),
            peopleText(people.count(MessageTo.Waiting), R.plurals.message_waiting_details, R.string.message_waiting_none),
            isChosen = to == MessageTo.Waiting,
        ) { onChoose(MessageTo.Waiting) }
        ChoiceRow(
            stringResource(R.string.message_selected),
            peopleText(people.count(MessageTo.Everyone), R.plurals.message_selected_details, R.string.message_selected_none),
            isChosen = to.isSelected,
        ) { if (!to.isSelected) onChoose(MessageTo.Everyone) }
        if (to.isSelected && people.count(MessageTo.Everyone) > 0) WhichOfThem(people, to, onChoose)
        ChoiceRow(
            stringResource(R.string.message_cancelled),
            peopleText(people.count(MessageTo.Cancelled), R.plurals.message_cancelled_details, R.string.message_cancelled_none),
            isChosen = to == MessageTo.Cancelled,
        ) { onChoose(MessageTo.Cancelled) }
    }
}

@Composable
private fun WhichOfThem(people: EventPeople, to: MessageTo, onChoose: (MessageTo) -> Unit) {
    val parts = listOf(
        MessageTo.Everyone to R.string.message_to_everyone,
        MessageTo.Accepted to R.string.message_to_accepted,
        MessageTo.NotAnswered to R.string.message_to_not_answered,
    )
    FlowRow(
        // In line with the words above it.
        Modifier.padding(start = 36.dp, top = 2.dp, bottom = 10.dp).selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        parts.forEach { (part, words) ->
            ChoiceChip(stringResource(words, numberText(people.count(part))), isChosen = to == part) { onChoose(part) }
        }
    }
}

@Composable
private fun peopleText(count: Int, @PluralsRes some: Int, @StringRes none: Int): String =
    if (count == 0) stringResource(none) else pluralStringResource(some, count, numberText(count))

@Composable
private fun YourMessage(typed: String, saysNothing: Boolean, onType: (String) -> Unit) {
    TextInput(
        label = stringResource(R.string.message_text),
        value = typed,
        onChange = onType,
        onLeave = {},
        example = stringResource(R.string.message_example),
        mistake = if (saysNothing) stringResource(R.string.message_empty) else null,
        lines = 4,
        mostLines = 8,
        keyboard = KeyboardOptions(KeyboardCapitalization.Sentences),
    )
    // Most messages are short, so it only counts once the end comes near. Comments do the same.
    if (typed.length >= COUNT_FROM) {
        Text(
            stringResource(R.string.comment_length, numberText(typed.length), numberText(ALERT_LENGTH)),
            Modifier.padding(top = 6.dp),
            color = Lottery.colors.quietText,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

private const val COUNT_FROM = 400

@Composable
private fun Foot(state: MessageState, count: Int, onSend: () -> Unit) {
    val problem = when (val sending = state.sending) {
        is Sending.Failed -> if (sending.why == Problem.NoConnection) R.string.message_offline else R.string.message_failed
        Sending.NobodyThere -> R.string.message_nobody
        else -> null
    }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (problem != null) {
            Text(stringResource(problem), Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.labelLarge)
        }
        PageButton(
            when {
                state.isSending -> stringResource(R.string.button_sending)
                count == 0 -> stringResource(R.string.button_send_to_nobody)
                else -> pluralStringResource(R.plurals.button_send_to, count, numberText(count))
            },
            ButtonLook.Blue,
            onSend,
            Modifier.fillMaxWidth().alpha(if (count == 0) 0.5f else 1f),
            enabled = count > 0 && !state.isSending,
        )
    }
}

@Composable
private fun Sent(sending: Sending?, onDone: () -> Unit) {
    val done = stringResource(R.string.done_here)
    if (sending is Sending.Sent) {
        NothingHere(
            pluralStringResource(R.plurals.message_sent, sending.people, numberText(sending.people)),
            stringResource(R.string.message_sent_details),
            done,
            onDone,
        )
    } else {
        NothingHere(stringResource(R.string.message_on_its_way), stringResource(R.string.message_on_its_way_details), done, onDone)
    }
}

/** Before throwing away what someone wrote. */
@Composable
internal fun leaveMessageQuestion() = Ask(
    title = stringResource(R.string.message_leave_title),
    details = stringResource(R.string.message_leave_details),
    yes = stringResource(R.string.message_leave_yes),
    no = stringResource(R.string.message_leave_no),
    look = ButtonLook.Dark,
)
