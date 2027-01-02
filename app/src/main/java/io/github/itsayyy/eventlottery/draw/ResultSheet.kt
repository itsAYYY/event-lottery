package io.github.itsayyy.eventlottery.draw

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.itsayyy.eventlottery.R
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.finding.Action
import io.github.itsayyy.eventlottery.finding.ButtonPair
import io.github.itsayyy.eventlottery.finding.PageButton
import io.github.itsayyy.eventlottery.finding.dayText
import io.github.itsayyy.eventlottery.finding.isBusy
import io.github.itsayyy.eventlottery.finding.onOneLine
import io.github.itsayyy.eventlottery.finding.priceText
import io.github.itsayyy.eventlottery.finding.timeText
import io.github.itsayyy.eventlottery.theme.Lottery

/** What someone can do about their result. The words scroll when they don't fit, and the buttons are always there. */
@Composable
internal fun ResultSheet(result: ResultDetails, action: Action, onTap: (ResultTap) -> Unit, modifier: Modifier = Modifier) {
    // Asking stops by itself once the answer is in, because then they stand somewhere else.
    var isAsking by rememberSaveable(result.standing.toString()) { mutableStateOf(false) }
    var tapped by rememberSaveable { mutableStateOf<ResultTap?>(null) }
    val words = resultWords(result, action, isAsking, tapped)
    val tap = { button: ResultButton ->
        tapped = button.tap
        when (button.tap) {
            ResultTap.AskToDecline, ResultTap.AskToLeave -> isAsking = true
            ResultTap.GoBack -> isAsking = false
            else -> onTap(button.tap)
        }
    }
    val type = MaterialTheme.typography
    val colors = Lottery.colors
    Column(
        modifier
            .fillMaxWidth()
            .background(if (result.card.hasSpot) colors.page else colors.raised, Lottery.shapes.sheet)
            .navigationBarsPadding()
            .padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 16.dp),
    ) {
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            AboutTheEvent(result.event)
            Text(words.text, Modifier.padding(top = 12.dp).semantics { liveRegion = LiveRegionMode.Polite }, style = type.bodyLarge)
        }
        val button = @Composable { button: ResultButton ->
            val isWorking = action.isBusy && tapped == button.tap
            PageButton(
                stringResource(if (isWorking) R.string.button_working else button.text),
                button.look,
                onClick = { tap(button) },
                modifier = Modifier.fillMaxWidth(),
                enabled = !action.isBusy,
            )
        }
        if (words.main != null) {
            Box(Modifier.padding(top = 14.dp)) {
                if (words.other == null) button(words.main) else ButtonPair(mainShare = 2f, other = { button(words.other) }, main = { button(words.main) })
            }
        }
        if (words.link != null) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp)
                    .clickable(enabled = !action.isBusy, role = Role.Button) { tap(words.link) }
                    .heightIn(min = 48.dp),
                Alignment.Center,
            ) {
                Text(stringResource(words.link.text), style = type.labelLarge)
            }
        }
    }
}

/** With large text there's only room for the name, and the rest is one tap away on the event's page. */
@Composable
private fun AboutTheEvent(event: Event) {
    val type = MaterialTheme.typography
    val quiet = Lottery.colors.quietText
    if (LocalDensity.current.fontScale >= LARGE_TEXT) return Text(event.name, style = type.titleLarge)
    Row(verticalAlignment = Alignment.Top) {
        Text(event.name, Modifier.weight(1f), style = type.headlineMedium)
        val price = if (event.priceCents == 0) stringResource(R.string.event_free) else priceText(event.priceCents)
        Text(price, Modifier.padding(start = 12.dp), style = type.headlineMedium)
    }
    Text(stringResource(R.string.day_and_time, event.dayText(), event.timeText().onOneLine()), color = quiet, style = type.bodyLarge)
    Text(event.place, color = quiet, style = type.bodyLarge)
}

internal const val LARGE_TEXT = 1.3f
