package io.github.itsayyy.eventlottery.organizing

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.itsayyy.eventlottery.R
import io.github.itsayyy.eventlottery.alerts.Person
import io.github.itsayyy.eventlottery.finding.ButtonLook
import io.github.itsayyy.eventlottery.finding.ButtonPair
import io.github.itsayyy.eventlottery.finding.Line
import io.github.itsayyy.eventlottery.finding.PageButton
import io.github.itsayyy.eventlottery.finding.dayAndTimeText
import io.github.itsayyy.eventlottery.finding.numberText
import io.github.itsayyy.eventlottery.finding.text
import io.github.itsayyy.eventlottery.finding.timeLeft
import io.github.itsayyy.eventlottery.parts.Ask
import io.github.itsayyy.eventlottery.parts.NotHereYet
import io.github.itsayyy.eventlottery.parts.NothingHere
import io.github.itsayyy.eventlottery.parts.Notice
import io.github.itsayyy.eventlottery.parts.Page
import io.github.itsayyy.eventlottery.parts.SectionTitle
import io.github.itsayyy.eventlottery.theme.LightColors
import io.github.itsayyy.eventlottery.theme.Lottery
import java.time.Instant

/** Everything the page for handing over an event can ask for. */
class HandOverTaps(
    val onBack: () -> Unit,
    val onChoose: (Person) -> Unit,
    val onHours: (Int) -> Unit,
    val onAsk: () -> Unit,
    val onStopAsking: () -> Unit,
    val onChooseAgain: () -> Unit,
    val onStopHelping: () -> Unit,
    val onAddCoOrganizer: () -> Unit,
    val onTryAgain: () -> Unit,
)

/** The owner picks up to three co-organizers. They're asked one after the other, until someone says yes. */
@Composable
fun HandOverPage(state: HandOverState, now: Instant, taps: HandOverTaps) {
    val stage = state.stage
    Page(
        title = stringResource(R.string.hand_over_title),
        onBack = taps.onBack,
        foot = when (stage) {
            is HandOverStage.Choosing -> ({ AskFoot(stage, state, taps) })
            is HandOverStage.Asking -> ({ AskingFoot(state.isBusy, taps) })
            else -> null
        },
    ) {
        val eventName = state.event?.name.orEmpty()
        when (stage) {
            is HandOverStage.NotHere -> NotHereYet(stage.why, stringResource(R.string.the_event), taps.onTryAgain)
            HandOverStage.NotYours -> NothingHere(stringResource(R.string.edit_not_yours), stringResource(R.string.edit_not_yours_details))
            HandOverStage.Nobody -> NothingHere(
                title = stringResource(R.string.hand_over_nobody),
                details = stringResource(R.string.hand_over_nobody_details),
                button = stringResource(R.string.button_add_co_organizer),
                onButton = taps.onAddCoOrganizer,
            )
            is HandOverStage.TooLate -> NothingHere(
                title = stringResource(R.string.hand_over_late),
                details = stringResource(if (stage.hasStarted) R.string.hand_over_started else R.string.hand_over_soon),
                button = stringResource(R.string.hand_over_back),
                onButton = taps.onBack,
            )
            HandOverStage.EveryoneSaidNo -> NothingHere(
                title = stringResource(R.string.hand_over_refused),
                details = stringResource(R.string.hand_over_refused_details, eventName),
                button = stringResource(R.string.button_choose_again),
                onButton = taps.onChooseAgain,
            )
            is HandOverStage.TakenOver -> {
                NothingHere(
                    title = stringResource(R.string.hand_over_done, firstName(stage.owner)),
                    details = stringResource(R.string.hand_over_done_details, eventName),
                    button = stringResource(R.string.done_here),
                    onButton = taps.onBack,
                )
                QuietLink(stringResource(R.string.button_stop_helping), taps.onStopHelping)
            }
            is HandOverStage.Asking -> Asking(stage, eventName)
            is HandOverStage.Choosing -> Choosing(stage, eventName, now, taps)
        }
    }
}

@Composable
private fun Choosing(stage: HandOverStage.Choosing, eventName: String, now: Instant, taps: HandOverTaps) {
    val type = MaterialTheme.typography
    stage.stillAsked?.let { Notice(stringResource(R.string.hand_over_still_asked, nameOf(it)), Modifier.padding(bottom = 14.dp)) }
    Text(stringResource(R.string.hand_over_how, eventName), style = type.bodyLarge)
    Spacer(Modifier.height(8.dp))
    stage.people.forEachIndexed { index, person ->
        if (index > 0) Line()
        val place = stage.chosen.indexOf(person)
        val words = listOf(R.string.asked_first, R.string.asked_second, R.string.asked_third).getOrNull(place)?.let { stringResource(it) }
        val notAsked = stringResource(R.string.not_asked)
        AskedRow(
            number = (place + 1).takeIf { place >= 0 },
            name = nameOf(person),
            details = words,
            Modifier
                .toggleable(place >= 0, role = Role.Checkbox) { taps.onChoose(person) }
                .semantics { stateDescription = words ?: notAsked },
        )
    }

    SectionTitle(stringResource(R.string.hand_over_time))
    FlowRow(
        Modifier.selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        stage.hoursThatFit.forEach { hours -> TimeChip(hoursText(hours), hours == stage.hoursEach) { taps.onHours(hours) } }
    }
    val total = if (stage.chosen.isEmpty()) {
        ""
    } else {
        val longest = hoursText(stage.hoursEach * stage.chosen.size)
        " " + stringResource(R.string.hand_over_total, longest, timeLeft(now, stage.startsAt).text())
    }
    Text(
        stringResource(R.string.hand_over_no_answer) + total,
        Modifier.padding(top = 12.dp),
        color = Lottery.colors.quietText,
        style = type.bodyLarge,
    )
}

@Composable
private fun Asking(stage: HandOverStage.Asking, eventName: String) {
    Text(stringResource(R.string.hand_over_until_yes, eventName), Modifier.padding(bottom = 8.dp), style = MaterialTheme.typography.bodyLarge)
    AskedRow(1, nameOf(stage.now), stringResource(R.string.asked_until, stage.until.dayAndTimeText()))
    stage.next.forEachIndexed { index, person ->
        Line()
        AskedRow(index + 2, nameOf(person), stringResource(if (index == 0) R.string.asked_next else R.string.asked_after_that), isOn = false)
    }
}

/** Someone on the list, with a small card that says when it's their turn. */
@Composable
private fun AskedRow(number: Int?, name: String, details: String?, modifier: Modifier = Modifier, isOn: Boolean = number != null) {
    Row(
        modifier.fillMaxWidth().padding(vertical = 12.dp).semantics(mergeDescendants = true) {},
        Arrangement.spacedBy(14.dp),
        Alignment.CenterVertically,
    ) {
        TurnCard(number, isOn)
        Column {
            Text(name, style = MaterialTheme.typography.titleMedium)
            if (details != null) Text(details, color = Lottery.colors.quietText, style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** As big as the cards with people's initials. It's a picture, so the number doesn't grow with the phone's text size. */
@Composable
private fun TurnCard(number: Int?, isOn: Boolean) {
    val paper by animateColorAsState(if (isOn) Lottery.colors.blueArea else Lottery.colors.cardFace, tween(150), label = "paper")
    val shape = RoundedCornerShape(5.dp)
    Box(
        Modifier.size(38.dp, 53.dp).background(paper, shape).border(1.dp, Color(0x593C280F), shape).clearAndSetSemantics {},
        Alignment.Center,
    ) {
        if (number != null) {
            Text(
                number.toString(),
                color = if (isOn) Lottery.colors.onArea else LightColors.blueText,
                style = MaterialTheme.typography.headlineMedium.copy(fontSize = with(LocalDensity.current) { 26.dp.toSp() }),
            )
        }
    }
}

@Composable
private fun TimeChip(text: String, isChosen: Boolean, onChoose: () -> Unit) {
    val colors = Lottery.colors
    val shape = Lottery.shapes.field
    Box(
        Modifier
            .clip(shape)
            .background(if (isChosen) colors.blueButton else colors.raised)
            .then(if (isChosen) Modifier else Modifier.border(1.dp, colors.quietText, shape))
            .selectable(isChosen, role = Role.RadioButton, onClick = onChoose)
            .heightIn(min = 48.dp)
            .padding(horizontal = 18.dp),
        Alignment.Center,
    ) {
        Text(text, color = if (isChosen) colors.onBlueButton else colors.text, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun AskFoot(stage: HandOverStage.Choosing, state: HandOverState, taps: HandOverTaps) {
    val first = stage.chosen.firstOrNull()?.let { firstName(nameOf(it)) }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        val problem = when (state.whyNot) {
            null, HandoverStart.Asking -> null
            HandoverStart.DoesNotFit -> R.string.hand_over_no_longer_fits
            HandoverStart.NotCoOrganizers -> R.string.hand_over_stopped_helping
            HandoverStart.NoConnection -> R.string.hand_over_offline
            HandoverStart.NoEvent, HandoverStart.SomethingElse -> R.string.problem_else
        }
        if (problem != null) {
            Text(stringResource(problem), Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.labelLarge)
        }
        PageButton(
            text = when {
                state.isBusy -> stringResource(R.string.button_asking)
                first == null -> stringResource(R.string.button_choose_someone)
                stage.chosen.size > 1 -> stringResource(R.string.button_ask_first, first)
                else -> stringResource(R.string.button_ask, first)
            },
            look = ButtonLook.Blue,
            onClick = taps.onAsk,
            modifier = Modifier.fillMaxWidth().alpha(if (first == null) 0.5f else 1f),
            enabled = first != null && !state.isBusy,
        )
    }
}

@Composable
private fun AskingFoot(isBusy: Boolean, taps: HandOverTaps) = ButtonPair(
    other = { PageButton(stringResource(R.string.button_choose_again), ButtonLook.BlueOutline, taps.onChooseAgain, enabled = !isBusy) },
    main = { PageButton(stringResource(if (isBusy) R.string.button_working else R.string.button_stop_asking), ButtonLook.Dark, taps.onStopAsking, enabled = !isBusy) },
)

/** Words in the middle of the page that do something less important than the button above them. */
@Composable
internal fun QuietLink(text: String, onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth().padding(top = 6.dp), Alignment.Center) {
        Box(Modifier.clickable(role = Role.Button, onClick = onClick).heightIn(min = 48.dp).padding(horizontal = 12.dp), Alignment.Center) {
            Text(text, color = Lottery.colors.blueText, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun nameOf(person: Person): String = person.name.ifBlank { stringResource(R.string.no_name_yet) }

/** Like "Maya" for "Maya Papadopoulos". Only for a sentence that's better short. */
internal fun firstName(name: String): String = name.trim().substringBefore(' ')

/** Whole days when it's a whole number of them, like "2 days". Otherwise like "36 hours". */
@Composable
private fun hoursText(hours: Int): String =
    if (hours % 24 == 0) {
        pluralStringResource(R.plurals.days, hours / 24, numberText(hours / 24))
    } else {
        pluralStringResource(R.plurals.hours, hours, numberText(hours))
    }

@Composable
internal fun stopHelpingQuestion() = Ask(
    title = stringResource(R.string.stop_helping_title),
    details = stringResource(R.string.stop_helping_details),
    yes = stringResource(R.string.button_stop),
    no = stringResource(R.string.button_keep_helping),
    look = ButtonLook.Dark,
)

/** What the alert says to whoever is asked. When their time runs out is different for each of them, so it says how long. */
@Composable
internal fun askText(me: String, eventName: String, hoursEach: Int): String = stringResource(R.string.hand_over_ask, me, eventName, hoursText(hoursEach))
