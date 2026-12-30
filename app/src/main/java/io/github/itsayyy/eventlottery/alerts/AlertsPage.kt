package io.github.itsayyy.eventlottery.alerts

import android.animation.ValueAnimator
import androidx.annotation.StringRes
import androidx.compose.animation.core.EaseInOut
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.compose.ui.unit.sp
import io.github.itsayyy.eventlottery.R
import io.github.itsayyy.eventlottery.card.CardBack
import io.github.itsayyy.eventlottery.data.Poster
import io.github.itsayyy.eventlottery.finding.Action
import io.github.itsayyy.eventlottery.finding.ButtonLook
import io.github.itsayyy.eventlottery.finding.ButtonPair
import io.github.itsayyy.eventlottery.finding.Line
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.PageButton
import io.github.itsayyy.eventlottery.finding.Table
import io.github.itsayyy.eventlottery.finding.WordsAndButton
import io.github.itsayyy.eventlottery.finding.agoText
import io.github.itsayyy.eventlottery.finding.isBusy
import io.github.itsayyy.eventlottery.navigation.FloatingBarSpace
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

private val SIDES = 20.dp

/** What the bar leaves free above itself, down to its own bottom margin. */
private val ABOVE_BAR = 84.dp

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
    Box(Modifier.fillMaxSize().background(Lottery.colors.page)) {
        LazyColumn(Modifier.fillMaxSize(), rememberLazyListState(), PaddingValues(bottom = FloatingBarSpace)) {
            item(key = "top") { Top(taps.onSettings) }
            when (val list = state.list) {
                Live.Loading -> item(key = "pile") { PileOfCards(R.string.alerts_loading, isWaiting = true) }
                is Live.Failed -> item(key = "pile") {
                    PileOfCards(R.string.alerts_failed, R.string.event_failed_details, R.string.button_try_again, taps.onTryAgain)
                }
                is Live.Here -> {
                    when {
                        list.isOld -> item(key = "strip") { Strip(R.string.alerts_offline) }
                        !isOnHere && !list.value.isEmpty -> item(key = "strip") { Strip(R.string.alerts_off, R.string.alerts_turn_on, taps.onTurnOn) }
                    }
                    if (list.value.isEmpty) {
                        item(key = "pile") {
                            PileOfCards(R.string.alerts_none, R.string.alerts_none_details, R.string.button_whats_on, taps.onWhatsOn)
                        }
                    }
                    rows(list.value, state.doing, slidOut, { slidOut = it }, now, posterOf, taps)
                }
            }
        }
        state.doing.note?.let { NoteAtBottom(it, taps.onUndoRemove, Modifier.align(Alignment.BottomCenter)) }
    }
}

private fun LazyListScope.rows(
    list: AlertsList,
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
            Box(Modifier.padding(horizontal = SIDES)) {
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
            if (!isLast) Box(Modifier.padding(horizontal = SIDES)) { Line() }
        }
    }
    if (list.waiting.isNotEmpty()) {
        item(key = "waiting") { Heading(R.string.alerts_waiting) }
        itemsIndexed(list.waiting, { _, row -> row.key }) { place, it -> row(it, place == list.waiting.lastIndex, false) }
    }
    if (list.suggestions.isNotEmpty()) {
        item(key = "yours") { Heading(R.string.alerts_yours) }
        itemsIndexed(list.suggestions, { _, row -> row.key }) { place, it -> row(it, place == list.suggestions.lastIndex, true) }
    }
    if (list.earlier.isNotEmpty()) {
        item(key = "earlier") { Heading(R.string.alerts_earlier, onRemoveAll = { taps.onRemove(list.earlier) }) }
        itemsIndexed(list.earlier, { _, row -> row.key }) { place, it -> row(it, place == list.earlier.lastIndex, true) }
    }
}

/** The title on the blue table. It scrolls away with the list. */
@Composable
private fun Top(onSettings: () -> Unit) {
    val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val style = MaterialTheme.typography.displaySmall
    val titleHeight = with(LocalDensity.current) { max(48.dp, style.lineHeight.toDp()) }
    Box {
        Table(height = statusBar + titleHeight + 38.dp)
        Row(
            Modifier.fillMaxWidth().padding(start = SIDES, end = 8.dp, top = statusBar).height(titleHeight),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.alerts_title), Modifier.semantics { heading() }, color = Lottery.colors.onArea, style = style, maxLines = 1)
            TextButton(onSettings) {
                Text(stringResource(R.string.alerts_settings), color = Lottery.colors.onArea, style = MaterialTheme.typography.labelLarge, maxLines = 1)
            }
        }
    }
}

@Composable
private fun LazyItemScope.Heading(@StringRes text: Int, onRemoveAll: (() -> Unit)? = null) {
    val words = @Composable {
        Text(stringResource(text), Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
    }
    Row(
        Modifier.animateItem().fillMaxWidth().padding(start = SIDES, end = 8.dp, top = 14.dp).heightIn(min = 48.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        words()
        if (onRemoveAll != null) {
            TextButton(onRemoveAll) {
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
            // Under the words, but as wide as the row when the words need all of that anyway.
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

/** Says something about the whole list, above it. */
@Composable
private fun LazyItemScope.Strip(@StringRes text: Int, @StringRes button: Int? = null, onTap: () -> Unit = {}) {
    val words = @Composable { Text(stringResource(text), style = MaterialTheme.typography.bodyLarge) }
    Box(
        Modifier
            .animateItem()
            .padding(start = SIDES, end = SIDES, top = 16.dp)
            .fillMaxWidth()
            .background(Lottery.colors.raised, Lottery.shapes.button)
            .padding(16.dp),
    ) {
        if (button == null) {
            words()
        } else {
            WordsAndButton(buttonWidth = 100.dp, words = words, button = { PageButton(stringResource(button), ButtonLook.Blue, onTap) })
        }
    }
}

/** For when there's no list to show. The cards lie face down, like an event that's still loading. */
@Composable
private fun PileOfCards(
    @StringRes title: Int,
    @StringRes details: Int? = null,
    @StringRes button: Int? = null,
    onTap: () -> Unit = {},
    isWaiting: Boolean = false,
) {
    // On a short phone the button would end up behind the bar.
    val isShort = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() } < 660.dp
    val cardWidth = if (isShort) 84.dp else 128.dp
    val moves = isWaiting && remember { ValueAnimator.areAnimatorsEnabled() }
    Column(
        Modifier.fillMaxWidth().padding(start = SIDES, end = SIDES, top = if (isShort) 24.dp else 56.dp).semantics { liveRegion = LiveRegionMode.Polite },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(if (moves) Modifier.lifting() else Modifier) {
            CardBack(cardWidth, Modifier.graphicsLayer { rotationZ = -7f })
            CardBack(cardWidth, Modifier.graphicsLayer { rotationZ = 5f })
        }
        Spacer(Modifier.height(28.dp))
        Text(stringResource(title), Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineLarge, textAlign = TextAlign.Center)
        details?.let {
            Text(
                stringResource(it),
                Modifier.padding(top = 8.dp).widthIn(max = 280.dp),
                color = Lottery.colors.quietText,
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
            )
        }
        button?.let {
            Spacer(Modifier.height(22.dp))
            PageButton(stringResource(it), ButtonLook.Blue, onTap, Modifier.widthIn(min = 200.dp))
        }
    }
}

/** Lifts the cards a little and puts them down again, for as long as it takes. */
@Composable
private fun Modifier.lifting(): Modifier {
    val lift by rememberInfiniteTransition(label = "waiting").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(750, easing = EaseInOut), RepeatMode.Reverse),
        label = "lift",
    )
    return graphicsLayer {
        translationY = -7.dp.toPx() * lift
        rotationZ = -1.2f * lift
    }
}

@Composable
private fun NoteAtBottom(note: Note, onUndo: () -> Unit, modifier: Modifier) {
    val place = modifier
        .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets(bottom = 22.dp)))
        .padding(start = SIDES, end = SIDES, bottom = ABOVE_BAR)
    when (note) {
        is Note.Words -> BottomMessage(stringResource(note.text), place)
        is Note.Removed -> BottomMessage(
            stringResource(if (note.several) R.string.alerts_removed else R.string.alert_removed),
            place,
            action = stringResource(R.string.button_undo),
            onAction = onUndo,
        )
    }
}
