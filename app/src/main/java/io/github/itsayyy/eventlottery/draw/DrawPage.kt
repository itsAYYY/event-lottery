package io.github.itsayyy.eventlottery.draw

import android.animation.ValueAnimator
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import io.github.itsayyy.eventlottery.R
import io.github.itsayyy.eventlottery.data.Entry
import io.github.itsayyy.eventlottery.finding.BackArrow
import io.github.itsayyy.eventlottery.finding.Line
import io.github.itsayyy.eventlottery.finding.LineIcon
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.Problem
import io.github.itsayyy.eventlottery.parts.NotHereYet
import io.github.itsayyy.eventlottery.parts.NumberTab
import io.github.itsayyy.eventlottery.parts.NumberTabs
import io.github.itsayyy.eventlottery.parts.Page
import io.github.itsayyy.eventlottery.parts.PageSides
import io.github.itsayyy.eventlottery.parts.PersonRow
import io.github.itsayyy.eventlottery.parts.breakableEmail
import io.github.itsayyy.eventlottery.theme.Lottery
import kotlinx.coroutines.flow.first

/** What the draw can ask for. The screen around it does the rest. */
class DrawTaps(
    val onBack: () -> Unit,
    val onMessage: () -> Unit,
    val onMap: () -> Unit,
    val onDraw: () -> Unit,
    val onTellAgain: () -> Unit,
    val onSeePeople: () -> Unit,
    val onEdit: () -> Unit,
    val onTryAgain: () -> Unit,
)

/** Drawing the names: everyone who's waiting is a card on the table, and the ones that are picked get dealt. */
@Composable
internal fun DrawPage(state: DrawState, taps: DrawTaps, moves: Boolean = remember { ValueAnimator.areAnimatorsEnabled() }) {
    val before = state.before
    val everything = (before as? Live.Here)?.value
    if (everything == null) {
        // An event that doesn't exist can't load any better later, but there's nothing else to say about it.
        val live = if (before is Live.Here) Live.Failed(Problem.SomethingElse) else before
        Page(stringResource(R.string.draw_title), onBack = taps.onBack) { NotHereYet(live, stringResource(R.string.people_list), taps.onTryAgain) }
    } else {
        DrawOf(everything, isOld = (before as Live.Here).isOld, state.drawing, taps, moves)
    }
}

@Composable
private fun DrawOf(before: EventWithPeople, isOld: Boolean, drawing: Drawing, taps: DrawTaps, moves: Boolean) {
    val people = before.people
    val waiting = people.waiting.map { it.userId }
    // Someone who leaves takes their card with them, and then the table starts over.
    val table = remember(waiting, before.namesToDraw) { CardTable(waiting, before.namesToDraw, before.isForEveryone, moves) }
    var isSettled by remember(table) { mutableStateOf(false) }
    val now by rememberUpdatedState(drawing)
    LaunchedEffect(table) { table.keepMoving() }
    LaunchedEffect(table) {
        (now as? Drawing.Done)?.let {
            table.showTheEnd(it.picked)
            isSettled = true
        }
        while (!isSettled) {
            snapshotFlow { now }.first { it is Drawing.Shuffling || it is Drawing.Done }
            isSettled = table.draw(
                picked = { (snapshotFlow { now }.first { it !is Drawing.Shuffling } as? Drawing.Done)?.picked },
                isPickedKnown = { now !is Drawing.Shuffling },
            )
        }
    }
    val isDrawing = !isSettled && (drawing is Drawing.Shuffling || drawing is Drawing.Done)
    val picked = (drawing as? Drawing.Done)?.picked.orEmpty().take(table.drawn)

    BoxWithConstraints(Modifier.fillMaxSize().background(Lottery.colors.page)) {
        val density = LocalDensity.current
        // Everything on the table is laid out for a phone that's 412 wide.
        val scale = (maxWidth / TABLE_WIDTH.dp).coerceAtMost(1.2f)
        val isTight = maxHeight < 700.dp || density.fontScale >= LARGE_TEXT
        var headingHeight by remember { mutableIntStateOf(0) }
        val headingEnd = with(density) { headingHeight.toDp() }
        val tableHeight = max((if (isTight) 400 else TABLE_HEIGHT.toInt()).dp * scale, headingEnd + (if (isTight) 250 else 330).dp * scale)
            // The list needs some room too, also with large text.
            .coerceAtMost(maxHeight * 0.62f)
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxWidth().height(tableHeight)) {
                TableOfCards(table, people.waiting, scale, wordsEnd = headingEnd, height = tableHeight)
                if (!isDrawing && !isSettled) NobodyOnTheTable(before.moment, Modifier.align(Alignment.Center).padding(top = headingEnd))
                if (isSettled && before.isForEveryone) Cheer(scale * shrinkingFor(tableHeight, headingEnd, scale), moves, Modifier.align(Alignment.TopCenter).padding(top = headingEnd))
                Heading(before, sumText(before, drawing, table.drawn, isDrawing, isSettled), taps, Modifier.onSizeChanged { headingHeight = it.height })
            }
            Lists(before, picked, hasStarted = isDrawing || isSettled, Modifier.weight(1f))
            Foot(before, isOld, drawing, isDrawing, isSettled, taps, onSkip = table::skip)
        }
    }
}

@Composable
private fun Heading(before: EventWithPeople, sum: String, taps: DrawTaps, modifier: Modifier) {
    val type = MaterialTheme.typography
    val ink = Lottery.colors.onArea
    Column(modifier.fillMaxWidth().statusBarsPadding().padding(start = PageSides, end = PageSides, top = 4.dp, bottom = 8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            LineIcon(stringResource(R.string.back), taps.onBack, Modifier.padding(end = 6.dp), BackArrow)
            Spacer(Modifier.weight(1f))
            TopLink(stringResource(R.string.draw_message), taps.onMessage)
            if (before.event.needsLocation) TopLink(stringResource(R.string.draw_map), taps.onMap)
        }
        val biggest = type.headlineLarge
        val growth = LocalDensity.current.fontScale.let { minOf(it, 1.25f) / it }
        BasicText(
            before.event.name,
            Modifier.semantics { heading() },
            // The space between two lines shrinks along with the words.
            style = biggest.copy(color = ink, lineHeight = 1.15.em),
            // With large text a long name would have to get too small to fit on one line.
            maxLines = if (growth < 1) 2 else 1,
            autoSize = TextAutoSize.StepBased(minFontSize = 12.sp, maxFontSize = biggest.fontSize * growth, stepSize = 0.5.sp),
        )
        Text(sum, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = ink, style = type.titleMedium)
    }
}

/** White words on the blue that open something else. */
@Composable
internal fun TopLink(text: String, onClick: () -> Unit) {
    Box(Modifier.clickable(role = Role.Button, onClick = onClick).heightIn(min = 48.dp).padding(start = 18.dp), Alignment.Center) {
        Text(text, color = Lottery.colors.onArea, style = MaterialTheme.typography.labelLarge, maxLines = 1, softWrap = false)
    }
}

/** Words in the place of the cards, when there aren't any. */
@Composable
private fun NobodyOnTheTable(moment: DrawMoment, modifier: Modifier) {
    val (title, details) = when (moment) {
        DrawMoment.NobodyJoined -> R.string.draw_nobody_joined to R.string.draw_nobody_joined_details
        DrawMoment.NobodyLeft -> R.string.draw_nobody_left to R.string.draw_nobody_left_details
        DrawMoment.Ready, DrawMoment.TooEarly, DrawMoment.NoFreeSpots -> return
    }
    val ink = Lottery.colors.onArea
    Column(modifier.padding(horizontal = PageSides), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(stringResource(title), color = ink, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
        Text(stringResource(details), Modifier.padding(top = 8.dp), color = ink, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
    }
}

/** The same four lists as on the page with everyone. The numbers and names follow the cards, not the database. */
@Composable
private fun Lists(before: EventWithPeople, picked: List<String>, hasStarted: Boolean, modifier: Modifier) {
    val people = before.people
    var chosenTab by remember { mutableStateOf<PeopleTab?>(null) }
    val tab = chosenTab ?: if (picked.isEmpty()) PeopleTab.Waiting else PeopleTab.Selected
    val isPicked = remember(picked) { picked.toSet() }
    val newest = remember(picked, people) {
        val byId = people.waiting.associateBy { it.userId }
        picked.asReversed().mapNotNull(byId::get)
    }
    // A draw first takes back the spots of everyone who didn't answer in time.
    val (gone, selected) = people.selected.partition { hasStarted && before.event.isTooLate(it, before.now) }
    val shown = EventPeople(
        waiting = people.waiting.filterNot { it.userId in isPicked },
        selected = newest + selected,
        enrolled = people.enrolled,
        cancelled = gone + people.cancelled,
    )
    Column(modifier.padding(top = 8.dp)) {
        PeopleTabs(shown, tab, onSelect = { chosenTab = it }, Modifier.padding(horizontal = 14.dp))
        val list = rememberLazyListState()
        // The newest name comes in at the top, so that has to be in view.
        LaunchedEffect(picked.size, tab) { if (tab == PeopleTab.Selected) list.scrollToItem(0) }
        LazyColumn(Modifier.fillMaxSize(), list, PaddingValues(horizontal = PageSides)) {
            items(shown.on(tab), key = { it.userId }) { entry ->
                Column(Modifier.animateItem()) {
                    PersonRow(nameOf(entry), listOf(breakableEmail(entry.email)).filter(String::isNotBlank))
                    Line()
                }
            }
        }
    }
}

/** The four lists of an event, in the order people go through them. */
internal enum class PeopleTab { Waiting, Selected, Enrolled, Cancelled }

internal fun EventPeople.on(tab: PeopleTab): List<Entry> = when (tab) {
    PeopleTab.Waiting -> waiting
    PeopleTab.Selected -> selected
    PeopleTab.Enrolled -> enrolled
    PeopleTab.Cancelled -> cancelled
}

/** [people] is null while nobody knows how many there are. */
@Composable
internal fun PeopleTabs(people: EventPeople?, selected: PeopleTab, onSelect: (PeopleTab) -> Unit, modifier: Modifier = Modifier) {
    val names = listOf(R.string.people_waiting, R.string.people_selected, R.string.people_enrolled, R.string.people_cancelled)
    NumberTabs(
        PeopleTab.entries.map { NumberTab(stringResource(names[it.ordinal]), people?.on(it)?.size) },
        selected.ordinal,
        onSelect = { onSelect(PeopleTab.entries[it]) },
        modifier,
    )
}

/** Someone who scanned a private event's code may not have filled in their name yet. */
@Composable
internal fun nameOf(entry: Entry): String = entry.name.ifBlank { stringResource(R.string.people_no_name) }

@Composable
private fun Foot(before: EventWithPeople, isOld: Boolean, drawing: Drawing, isDrawing: Boolean, isSettled: Boolean, taps: DrawTaps, onSkip: () -> Unit) {
    val words = footWords(before, isOld, drawing, isDrawing, isSettled)
    Column(Modifier.background(Lottery.colors.page)) {
        Line()
        Column(Modifier.navigationBarsPadding().padding(start = PageSides, end = PageSides, top = 12.dp, bottom = 20.dp)) {
            if (words.why != null) {
                Text(
                    words.why,
                    Modifier.padding(bottom = 10.dp).semantics { liveRegion = LiveRegionMode.Polite },
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            DrawButton(words) {
                when (words.tap) {
                    DrawTap.Draw -> taps.onDraw()
                    DrawTap.Skip -> onSkip()
                    DrawTap.TellAgain -> taps.onTellAgain()
                    DrawTap.SeePeople -> taps.onSeePeople()
                    DrawTap.Edit -> taps.onEdit()
                }
            }
        }
    }
}

/** Bigger than other buttons, because this is the moment the event is about. Everything that isn't the draw is only an outline. */
@Composable
private fun DrawButton(words: FootWords, onClick: () -> Unit) {
    val colors = Lottery.colors
    val isQuiet = words.tap == DrawTap.SeePeople || words.tap == DrawTap.Edit
    val fill = if (isQuiet) Color.Transparent else colors.burgundyButton
    val ink = if (isQuiet) colors.blueText else colors.onBurgundyButton
    Button(
        onClick,
        Modifier.fillMaxWidth().heightIn(min = 60.dp),
        enabled = words.isEnabled,
        shape = Lottery.shapes.button,
        colors = ButtonDefaults.buttonColors(fill, ink, colors.line, colors.quietText),
        border = if (isQuiet) BorderStroke(2.dp, ink) else null,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
    ) {
        Text(words.button, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
    }
}
