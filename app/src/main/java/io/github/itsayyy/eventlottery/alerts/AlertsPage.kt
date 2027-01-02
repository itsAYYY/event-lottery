package io.github.itsayyy.eventlottery.alerts

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.itsayyy.eventlottery.R
import io.github.itsayyy.eventlottery.data.Poster
import io.github.itsayyy.eventlottery.finding.Action
import io.github.itsayyy.eventlottery.finding.ButtonPair
import io.github.itsayyy.eventlottery.finding.Line
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.PageButton
import io.github.itsayyy.eventlottery.finding.agoText
import io.github.itsayyy.eventlottery.finding.isBusy
import io.github.itsayyy.eventlottery.parts.ListPage
import io.github.itsayyy.eventlottery.parts.NotHereYet
import io.github.itsayyy.eventlottery.parts.NothingHere
import io.github.itsayyy.eventlottery.parts.Notice
import io.github.itsayyy.eventlottery.parts.SectionTitle
import io.github.itsayyy.eventlottery.theme.Lottery
import java.time.Instant
import kotlinx.coroutines.flow.Flow

/** What the list can ask for. The screen around it does the rest. */
class AlertsTaps(
    val onSettings: () -> Unit,
    val onTurnOn: () -> Unit,
    val onTryAgain: () -> Unit,
    val onWhatsOn: () -> Unit,
    /** Opens the event, or the result when that's what the row is about. */
    val onOpen: (AlertRow) -> Unit,
    val onButton: (AlertRow, RowTap) -> Unit,
    val onRemove: (List<AlertRow>) -> Unit,
    val onUndoRemove: () -> Unit,
)

/** Everything that happened to someone's events, with what still needs an answer first. */
@Composable
fun AlertsPage(
    state: AlertsState,
    now: Instant,
    isOnHere: Boolean,
    posterOf: (eventId: String) -> Flow<Live<Poster?>>,
    taps: AlertsTaps,
) {
    // The row whose Remove button is out. A tap anywhere else puts it back first.
    var slidOut by remember { mutableStateOf<String?>(null) }
    val list = (state.list as? Live.Here)?.value
    val isOld = (state.list as? Live.Here)?.isOld == true
    ListPage(stringResource(R.string.alerts_title), action = { SettingsButton(taps.onSettings) }) {
        when {
            list == null -> item(key = "nothing") { NotHereYet(state.list, stringResource(R.string.alerts_your), taps.onTryAgain) }
            isOld -> item(key = "notice") { Notice(stringResource(R.string.alerts_offline), Modifier.animateItem()) }
            !isOnHere && !list.isEmpty -> item(key = "notice") {
                Notice(stringResource(R.string.alerts_off), Modifier.animateItem(), stringResource(R.string.alerts_turn_on), taps.onTurnOn)
            }
        }
        if (list?.isEmpty == true) {
            item(key = "nothing") {
                NothingHere(
                    stringResource(R.string.alerts_none),
                    stringResource(R.string.alerts_none_details),
                    stringResource(R.string.button_whats_on),
                    taps.onWhatsOn,
                )
            }
        }
        if (list != null) rows(list, hasNotice = isOld || !isOnHere, state.doing, slidOut, { slidOut = it }, now, posterOf, taps)
    }
}

@Composable
private fun SettingsButton(onClick: () -> Unit) {
    Box(Modifier.clickable(role = Role.Button, onClick = onClick).heightIn(min = 48.dp).padding(start = 8.dp), Alignment.Center) {
        Text(
            stringResource(R.string.alerts_settings),
            color = Lottery.colors.onArea,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
        )
    }
}

private fun LazyListScope.rows(
    list: AlertsList,
    hasNotice: Boolean,
    doing: Doing,
    slidOut: String?,
    onSlideOut: (String?) -> Unit,
    now: Instant,
    posterOf: (eventId: String) -> Flow<Live<Poster?>>,
    taps: AlertsTaps,
) {
    val row: @Composable LazyItemScope.(AlertRow, Boolean, Boolean) -> Unit = { row, isLast, canRemove ->
        val content = @Composable {
            // With a button out, the first tap only puts it back.
            val whenShut: (() -> Unit) -> Unit = { tap -> if (slidOut != null) onSlideOut(null) else tap() }
            AlertRowView(
                row = row,
                now = now,
                doing = doing,
                posterOf = posterOf,
                onOpen = { whenShut { taps.onOpen(row) } },
                onButton = { tap -> whenShut { taps.onButton(row, tap) } },
                onRemove = if (canRemove) ({ taps.onRemove(listOf(row)) }) else null,
            )
        }
        Column(Modifier.animateItem()) {
            Box {
                if (canRemove) {
                    SlideToRemove(
                        isOpen = slidOut == row.key,
                        onOpenChange = { isOpen -> if (isOpen) onSlideOut(row.key) else if (slidOut == row.key) onSlideOut(null) },
                        onRemove = {
                            onSlideOut(null)
                            taps.onRemove(listOf(row))
                        },
                        content = content,
                    )
                } else {
                    content()
                }
            }
            if (!isLast) Line()
        }
    }
    if (list.waiting.isNotEmpty()) {
        item(key = "waiting") { Heading(R.string.alerts_waiting, isFirst = !hasNotice) }
        itemsIndexed(list.waiting, { _, row -> row.key }) { place, it -> row(it, place == list.waiting.lastIndex, false) }
    }
    if (list.suggestions.isNotEmpty()) {
        item(key = "yours") { Heading(R.string.alerts_yours, isFirst = !hasNotice && list.waiting.isEmpty()) }
        itemsIndexed(list.suggestions, { _, row -> row.key }) { place, it -> row(it, place == list.suggestions.lastIndex, true) }
    }
    if (list.earlier.isNotEmpty()) {
        val isFirst = !hasNotice && list.waiting.isEmpty() && list.suggestions.isEmpty()
        item(key = "earlier") { Heading(R.string.alerts_earlier, isFirst, onRemoveAll = { taps.onRemove(list.earlier) }) }
        itemsIndexed(list.earlier, { _, row -> row.key }) { place, it -> row(it, place == list.earlier.lastIndex, true) }
    }
}

@Composable
private fun LazyItemScope.Heading(@StringRes text: Int, isFirst: Boolean, onRemoveAll: (() -> Unit)? = null) {
    Row(Modifier.animateItem().fillMaxWidth(), Arrangement.SpaceBetween, Alignment.Bottom) {
        SectionTitle(stringResource(text), Modifier.weight(1f), isFirst)
        if (onRemoveAll != null) {
            Box(Modifier.clickable(role = Role.Button, onClick = onRemoveAll).heightIn(min = 48.dp).padding(start = 8.dp), Alignment.Center) {
                Text(stringResource(R.string.alerts_remove_all), color = Lottery.colors.blueText, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun AlertRowView(
    row: AlertRow,
    now: Instant,
    doing: Doing,
    posterOf: (eventId: String) -> Flow<Live<Poster?>>,
    onOpen: () -> Unit,
    onButton: (RowTap) -> Unit,
    onRemove: (() -> Unit)?,
) {
    val words = wordsFor(row, now)
    val removeText = stringResource(R.string.alert_remove)
    val openText = stringResource(if (row.news is News.ResultReady) R.string.button_turn_card else R.string.alert_open_event)
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(onClickLabel = openText, onClick = onOpen)
                .semantics(mergeDescendants = true) {
                    if (onRemove != null) {
                        customActions = listOf(
                            CustomAccessibilityAction(removeText) {
                                onRemove()
                                true
                            },
                        )
                    }
                }
                .padding(top = 16.dp, bottom = if (words.buttons.isEmpty()) 16.dp else 12.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            AlertCard(row, posterOf)
            Words(words, row.isNew, row.at.agoText(now), Modifier.weight(1f))
        }
        if (words.buttons.isNotEmpty()) {
            Box(Modifier.padding(start = 80.dp, bottom = 16.dp)) { Buttons(words.buttons, row, doing, onButton) }
        }
    }
}

/** Keeps "7:00 PM" on one line. */
private fun String.withWholeTimes() = replace(spaceInTime, "\u00A0")

private val spaceInTime = Regex("(?<=\\d) (?=[AP]M\\b)")

@Composable
private fun Words(words: RowWords, isNew: Boolean, time: String, modifier: Modifier) {
    val type = MaterialTheme.typography
    val quiet = Lottery.colors.quietText
    Column(modifier) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (isNew) {
                val new = stringResource(R.string.alert_new)
                val lineHeight = with(LocalDensity.current) { type.titleMedium.lineHeight.toDp() }
                val size = with(LocalDensity.current) { 10.sp.toDp() }
                Box(Modifier.height(lineHeight).semantics { contentDescription = new }, Alignment.Center) {
                    Box(Modifier.size(size).background(Lottery.colors.blueButton, CircleShape))
                }
            }
            Text(words.title, style = type.titleMedium)
        }
        Text(words.details.withWholeTimes(), color = quiet, style = type.bodyLarge)
        Text(time, Modifier.padding(top = 2.dp), color = quiet, style = type.bodySmall)
    }
}

@Composable
private fun Buttons(buttons: List<RowButton>, row: AlertRow, doing: Doing, onButton: (RowTap) -> Unit) {
    var tapped by remember { mutableStateOf<RowTap?>(null) }
    val isBusy = doing.action.isBusy
    val button: @Composable (RowButton) -> Unit = { button ->
        val isWorking = isBusy && doing.row == row.key && tapped == button.tap
        val text = when {
            !isWorking -> button.text
            doing.action == Action.FindingPhone -> R.string.button_finding
            else -> R.string.button_working
        }
        PageButton(
            text = stringResource(text),
            look = button.look,
            onClick = {
                tapped = button.tap
                onButton(button.tap)
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = !isBusy,
        )
    }
    if (buttons.size == 2) ButtonPair(other = { button(buttons[0]) }, main = { button(buttons[1]) }) else button(buttons.single())
}
