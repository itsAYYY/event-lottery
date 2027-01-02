package io.github.itsayyy.eventlottery.finding

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.itsayyy.eventlottery.R
import io.github.itsayyy.eventlottery.organizing.fieldColors
import io.github.itsayyy.eventlottery.parts.Chip
import io.github.itsayyy.eventlottery.parts.EventRow
import io.github.itsayyy.eventlottery.parts.ListPage
import io.github.itsayyy.eventlottery.parts.NotHereYet
import io.github.itsayyy.eventlottery.parts.NothingHere
import io.github.itsayyy.eventlottery.parts.Notice
import io.github.itsayyy.eventlottery.theme.Lottery
import java.time.DayOfWeek
import java.time.Instant
import java.time.format.TextStyle
import java.util.Locale

data class SearchState(val results: Live<List<ListedEvent>> = Live.Loading, val typed: String = "", val filters: Filters = Filters())

/** What search can ask for. The screen around it does the rest. */
class SearchTaps(
    val onBack: () -> Unit,
    val onType: (String) -> Unit,
    val onFilter: (Filters) -> Unit,
    /** Empties the box and turns the filters off. */
    val onClear: () -> Unit,
    val onOpen: (eventId: String) -> Unit,
    val onTryAgain: () -> Unit,
)

/** Every event that hasn't closed, narrowed down by what someone types and when they're free. */
@Composable
fun SearchPage(state: SearchState, now: Instant, taps: SearchTaps, posterFor: PosterFor) =
    ListPage(stringResource(R.string.search_title), taps.onBack, onBlue = { SearchBox(state.typed, taps.onType) }) {
        val results = state.results
        if (results !is Live.Here) {
            item(key = "nothing") { NotHereYet(results, stringResource(R.string.search_what), taps.onTryAgain) }
            return@ListPage
        }
        if (results.isOld) item(key = "old") { Notice(stringResource(R.string.whats_on_old), Modifier.padding(bottom = 16.dp)) }
        item(key = "filters") { FilterChips(state.filters, taps.onFilter) }
        if (results.value.isEmpty()) {
            item(key = "nothing") { NothingFound(state, taps.onClear) }
        } else {
            found(results.value, now, posterFor, taps.onOpen)
        }
    }

private fun LazyListScope.found(events: List<ListedEvent>, now: Instant, posterFor: PosterFor, onOpen: (String) -> Unit) {
    item(key = "count") {
        Text(
            pluralStringResource(R.plurals.search_count, events.size, numberText(events.size)),
            Modifier.padding(top = 20.dp).semantics { liveRegion = LiveRegionMode.Polite },
            color = Lottery.colors.quietText,
            style = MaterialTheme.typography.bodySmall,
        )
    }
    items(events, key = { "event ${it.event.id}" }) { Found(it, now, posterFor, onOpen) }
}

@Composable
private fun Found(listed: ListedEvent, now: Instant, posterFor: PosterFor, onOpen: (String) -> Unit) {
    val event = listed.event
    // The list changes with every letter, so nothing turns over here. The spade waits for the poster instead.
    val face = faceOf(event, listed.foil, PosterSharpness.SmallCard, posterFor) ?: faceWithoutPoster(event, listed.foil)
    Column(Modifier.clickable(onClickLabel = stringResource(R.string.whats_on_open), role = Role.Button) { onOpen(event.id) }) {
        EventRow(face, cardModifier = Modifier.openable(listed.details(now), face)) {
            Text(event.name, style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(R.string.day_and_time, event.dayText(), event.timeText().onOneLine()),
                color = Lottery.colors.quietText,
                style = MaterialTheme.typography.bodyLarge,
            )
            StatusLine(listed.status(now, R.string.search_spots_left), MaterialTheme.typography.bodyLarge)
        }
        Line()
    }
}

@Composable
private fun SearchBox(typed: String, onType: (String) -> Unit) {
    val keyboard = LocalSoftwareKeyboardController.current
    val name = stringResource(R.string.search_label)
    val style = MaterialTheme.typography.bodyLarge
    Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = typed,
            onValueChange = onType,
            modifier = Modifier.weight(1f).semantics { contentDescription = name },
            textStyle = style,
            placeholder = {
                Text(
                    stringResource(R.string.search_hint),
                    Modifier.clearAndSetSemantics {},
                    style = style,
                    maxLines = 1,
                    autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = style.fontSize, stepSize = 0.5.sp),
                )
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            // The list already changed with every letter, so this only makes room to see it.
            keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
            singleLine = true,
            shape = Lottery.shapes.field,
            // The blue around it is enough of an edge.
            colors = fieldColors().copy(focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent),
        )
        if (typed.isNotEmpty()) {
            Box(
                Modifier.clickable(role = Role.Button) { onType("") }.heightIn(min = 48.dp).padding(start = 14.dp, end = 4.dp),
                Alignment.Center,
            ) {
                Text(stringResource(R.string.search_clear), color = Lottery.colors.onArea, style = MaterialTheme.typography.labelLarge, maxLines = 1)
            }
        }
    }
}

@Composable
private fun FilterChips(filters: Filters, onFilter: (Filters) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.search_days), style = MaterialTheme.typography.labelLarge)
        // All seven stay next to each other, because a week in two rows is hard to read.
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp)) {
            DayOfWeek.entries.forEach { day ->
                Chip(
                    text = day.getDisplayName(TextStyle.NARROW, Locale.US),
                    isOn = day in filters.daysFree,
                    onChange = { isOn -> onFilter(filters.copy(daysFree = if (isOn) filters.daysFree + day else filters.daysFree - day)) },
                    modifier = Modifier.weight(1f),
                    spokenAs = day.getDisplayName(TextStyle.FULL, Locale.US),
                    sides = 0.dp,
                )
            }
        }
        Chip(
            stringResource(R.string.search_has_room),
            filters.stillHasRoom,
            onChange = { onFilter(filters.copy(stillHasRoom = it)) },
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NothingFound(state: SearchState, onClear: () -> Unit) {
    val typed = state.typed.trim()
    when {
        typed.isEmpty() && !state.filters.areOn ->
            // An empty copy from earlier says nothing about what's on now.
            if ((state.results as? Live.Here)?.isOld == true) {
                NothingHere(stringResource(R.string.whats_on_offline), stringResource(R.string.whats_on_offline_details))
            } else {
                NothingHere(stringResource(R.string.search_empty), stringResource(R.string.search_empty_details))
            }
        else -> NothingHere(
            stringResource(R.string.search_none),
            when {
                typed.isEmpty() -> stringResource(R.string.search_none_filters)
                state.filters.areOn -> stringResource(R.string.search_none_both, typed)
                else -> stringResource(R.string.search_none_typed, typed)
            },
            stringResource(R.string.search_clear_all),
            onClear,
            // The keyboard is usually open here, and takes half of a small phone.
            cardWidth = if (WindowInsets.isImeVisible) null else 76.dp,
        )
    }
}
