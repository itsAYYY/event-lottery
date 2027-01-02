package io.github.itsayyy.eventlottery.organizing

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.itsayyy.eventlottery.R
import io.github.itsayyy.eventlottery.card.EventCard
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.finding.ButtonLook
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.PageButton
import io.github.itsayyy.eventlottery.finding.Problem
import io.github.itsayyy.eventlottery.finding.grey
import io.github.itsayyy.eventlottery.finding.numberText
import io.github.itsayyy.eventlottery.parts.NotHereYet
import io.github.itsayyy.eventlottery.parts.NothingHere
import io.github.itsayyy.eventlottery.parts.Page
import io.github.itsayyy.eventlottery.parts.faceOf

/** Everything the page for taking down an event can ask for. */
class TakeDownTaps(
    val onBack: () -> Unit,
    val onType: (String) -> Unit,
    val onTakeDown: () -> Unit,
    val onHandOver: () -> Unit,
    /** It's down, so there's nothing left to see here. */
    val onDone: () -> Unit,
    val onTryAgain: () -> Unit,
)

/** Taking down an event can't be undone, so this says what happens before it does. [text] is what the alert says. */
@Composable
fun TakeDownPage(state: TakeDownState, text: String, taps: TakeDownTaps) {
    val event = (state.event as? Live.Here)?.value?.takeIf { state.canTakeDown || state.isDown }
    val back = if (state.isDown) taps.onDone else taps.onBack
    val alertPlace = remember { BringIntoViewRequester() }
    var triesWithoutWords by remember { mutableIntStateOf(0) }
    LaunchedEffect(triesWithoutWords) {
        if (triesWithoutWords == 0) return@LaunchedEffect
        // The mistake under the box has to be there first. On a small phone both can be below the button.
        withFrameNanos { }
        alertPlace.bringIntoView()
    }
    val onTakeDown = {
        if (text.isBlank()) triesWithoutWords++
        taps.onTakeDown()
    }
    Page(
        title = stringResource(R.string.take_down_title),
        onBack = back,
        hero = event?.let { { Hero(it, state) } },
        foot = if (event != null && !state.isDown) ({ Foot(state, onTakeDown) }) else null,
    ) {
        when {
            state.event !is Live.Here -> NotHereYet(state.event, stringResource(R.string.the_event), taps.onTryAgain)
            event == null -> NothingHere(stringResource(R.string.edit_not_yours), stringResource(R.string.edit_not_yours_details))
            state.isDown -> ItIsDown(event, state.told, taps.onDone)
            else -> BeforeItIsDown(event, state, text, alertPlace, taps)
        }
    }
}

/** The event's card. Once it's down it goes grey, the way everyone who joined sees it. */
@Composable
private fun Hero(event: Event, state: TakeDownState) {
    val height = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
    val width = if (height < 700.dp) 115.dp else 160.dp
    val face = faceOf(event, state.poster, width = width)
    val greyness by animateFloatAsState(if (state.isDown) 1f else 0f, tween(420, easing = Settling), label = "grey")
    Box(
        Modifier.padding(top = 8.dp, bottom = 8.dp).graphicsLayer {
            rotationZ = -3f * greyness
            translationY = 8.dp.toPx() * greyness
        },
    ) {
        EventCard(face, width)
        if (greyness > 0f) EventCard(face, width, Modifier.graphicsLayer { alpha = greyness }.grey().clearAndSetSemantics {})
    }
}

@Composable
private fun ColumnScope.BeforeItIsDown(event: Event, state: TakeDownState, text: String, alertPlace: BringIntoViewRequester, taps: TakeDownTaps) {
    Title(stringResource(R.string.take_down_warning))
    val people = state.people
    val whoHears = when (people) {
        null -> stringResource(R.string.take_down_everyone)
        0 -> stringResource(R.string.take_down_nobody)
        else -> pluralStringResource(R.plurals.take_down_people, people, numberText(people))
    }
    Text(
        stringResource(R.string.take_down_details, event.name) + " " + whoHears,
        Modifier.fillMaxWidth(),
        style = MaterialTheme.typography.bodyLarge,
        textAlign = TextAlign.Center,
    )
    if (people != 0) {
        Spacer(Modifier.height(22.dp))
        Column(Modifier.bringIntoViewRequester(alertPlace)) {
            TextInput(
                label = stringResource(R.string.take_down_text),
                value = text,
                onChange = taps.onType,
                onLeave = {},
                example = "",
                mistake = if (state.saysNothing) stringResource(R.string.take_down_empty) else null,
                lines = 3,
                mostLines = 8,
                keyboard = KeyboardOptions(KeyboardCapitalization.Sentences),
            )
        }
    }
    if (state.canHandOver) QuietLink(stringResource(R.string.button_hand_over_instead), taps.onHandOver)
}

@Composable
private fun ColumnScope.ItIsDown(event: Event, told: Int?, onDone: () -> Unit) {
    Title(stringResource(R.string.take_down_done, event.name))
    if (told != 0) {
        Text(
            if (told == null) {
                stringResource(R.string.take_down_done_details)
            } else {
                pluralStringResource(R.plurals.take_down_told, told, numberText(told))
            },
            Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
        )
    }
    PageButton(stringResource(R.string.done_here), ButtonLook.Blue, onDone, Modifier.padding(top = 22.dp).widthIn(min = 200.dp).align(Alignment.CenterHorizontally))
}

@Composable
private fun Title(text: String) = Text(
    text,
    Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 8.dp).semantics { heading() },
    style = MaterialTheme.typography.headlineLarge,
    textAlign = TextAlign.Center,
)

@Composable
private fun Foot(state: TakeDownState, onTakeDown: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (state.whyNot != null) {
            val isOffline = state.whyNot == Problem.NoConnection
            Text(
                stringResource(if (isOffline) R.string.take_down_offline else R.string.take_down_failed),
                Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.labelLarge,
            )
        }
        PageButton(
            text = stringResource(if (state.isBusy) R.string.button_taking_down else R.string.button_take_down),
            look = ButtonLook.Dark,
            onClick = onTakeDown,
            modifier = Modifier.fillMaxWidth(),
            enabled = !state.isBusy,
        )
    }
}
