package io.github.itsayyy.eventlottery.draw

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.itsayyy.eventlottery.R
import io.github.itsayyy.eventlottery.card.spadePath
import io.github.itsayyy.eventlottery.data.Entry
import io.github.itsayyy.eventlottery.finding.BackArrow
import io.github.itsayyy.eventlottery.finding.Line
import io.github.itsayyy.eventlottery.finding.LineIcon
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.Problem
import io.github.itsayyy.eventlottery.finding.Table
import io.github.itsayyy.eventlottery.finding.numberText
import io.github.itsayyy.eventlottery.parts.NotHereYet
import io.github.itsayyy.eventlottery.parts.NothingHere
import io.github.itsayyy.eventlottery.parts.Page
import io.github.itsayyy.eventlottery.parts.PageSides
import io.github.itsayyy.eventlottery.parts.PersonRow
import io.github.itsayyy.eventlottery.parts.breakableEmail
import io.github.itsayyy.eventlottery.theme.Lottery
import io.github.itsayyy.eventlottery.theme.ReadingFont

/** What the map's page can ask for. The screen around it does the rest. */
class JoinMapTaps(val onBack: () -> Unit, val onEdit: () -> Unit, val onTryAgain: () -> Unit)

/** Draws the map itself. [chosen] are the people whose spade was tapped. */
internal typealias JoinMapDrawer = @Composable (people: List<Entry>, chosen: List<Entry>, onChoose: (List<Entry>) -> Unit) -> Unit

/**
 * Where people joined, for events that ask for it. [map] is null when this build of the app has no key for Google Maps,
 * and then there's nothing to draw it with.
 */
@Composable
internal fun JoinMapPage(state: Live<JoinPlaces>, taps: JoinMapTaps, map: JoinMapDrawer?) {
    val places = (state as? Live.Here)?.value
    when {
        places == null -> InAPage(taps) {
            if (state is Live.Failed && state.why == Problem.NoConnection) {
                NothingHere(stringResource(R.string.offline_title), stringResource(R.string.map_offline), stringResource(R.string.button_try_again), taps.onTryAgain)
            } else {
                NotHereYet(state, stringResource(R.string.map_the_map), taps.onTryAgain)
            }
        }
        places.people.isNotEmpty() && map == null -> InAPage(taps) {
            NotHereYet(Live.Failed(Problem.SomethingElse), stringResource(R.string.map_the_map), taps.onTryAgain)
        }
        places.people.isNotEmpty() && map != null -> TheMap(places, taps.onBack, map)
        places.event.needsLocation -> InAPage(taps) {
            NothingHere(stringResource(R.string.map_nobody), stringResource(R.string.map_nobody_details))
        }
        else -> InAPage(taps) {
            NothingHere(stringResource(R.string.map_not_asked), stringResource(R.string.map_not_asked_details), stringResource(R.string.draw_edit), taps.onEdit)
        }
    }
}

@Composable
private fun InAPage(taps: JoinMapTaps, content: @Composable () -> Unit) =
    Page(stringResource(R.string.run_map), taps.onBack) { content() }

/** The page itself doesn't scroll, because a finger on the map has to move the map. */
@Composable
private fun TheMap(places: JoinPlaces, onBack: () -> Unit, map: JoinMapDrawer) {
    var chosenIds by rememberSaveable { mutableStateOf(emptyList<String>()) }
    // Someone who leaves the draw also goes from the list under the map.
    val chosen = remember(places.people, chosenIds) { places.people.filter { it.userId in chosenIds } }
    BoxWithConstraints(Modifier.fillMaxSize().background(Lottery.colors.page)) {
        val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        Table(height = statusBar + 86.dp)
        Column(Modifier.fillMaxSize().padding(top = statusBar + 4.dp).navigationBarsPadding()) {
            Row(Modifier.heightIn(min = 48.dp).padding(start = PageSides - 10.dp, end = PageSides), verticalAlignment = Alignment.CenterVertically) {
                LineIcon(stringResource(R.string.back), onBack, Modifier.padding(end = 6.dp), BackArrow)
                val biggest = MaterialTheme.typography.headlineMedium
                val growth = LocalDensity.current.fontScale.let { minOf(it, 1.25f) / it }
                BasicText(
                    stringResource(R.string.run_map),
                    Modifier.semantics { heading() },
                    style = biggest.copy(color = Lottery.colors.onArea),
                    maxLines = 1,
                    autoSize = TextAutoSize.StepBased(minFontSize = 12.sp, maxFontSize = biggest.fontSize * growth, stepSize = 0.5.sp),
                )
            }
            Spacer(Modifier.height(46.dp))
            // On a phone that's on its side, the map needs all the room there is.
            if (this@BoxWithConstraints.maxHeight >= 480.dp) {
                Text(
                    pluralStringResource(R.plurals.map_joined, places.people.size, numberText(places.people.size), places.event.name),
                    Modifier.padding(start = PageSides, end = PageSides, top = 4.dp, bottom = 12.dp),
                    color = Lottery.colors.quietText,
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
            Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = PageSides).clip(Lottery.shapes.bar)) {
                map(places.people, chosen) { people -> chosenIds = people.map { it.userId } }
            }
            WhoJoinedThere(chosen, Modifier.heightIn(max = this@BoxWithConstraints.maxHeight * 0.32f))
        }
    }
}

@Composable
private fun WhoJoinedThere(chosen: List<Entry>, modifier: Modifier) {
    val quiet = Lottery.colors.quietText
    LazyColumn(modifier.semantics { liveRegion = LiveRegionMode.Polite }, contentPadding = PaddingValues(horizontal = PageSides, vertical = 10.dp)) {
        if (chosen.size != 1) {
            item(key = "how many") {
                Text(
                    if (chosen.isEmpty()) stringResource(R.string.map_tap) else stringResource(R.string.map_together, numberText(chosen.size)),
                    Modifier.padding(vertical = 4.dp),
                    color = quiet,
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        }
        items(chosen, key = { it.userId }) { entry ->
            PersonRow(nameOf(entry), listOf(breakableEmail(entry.email)).filter(String::isNotBlank))
            if (entry != chosen.last()) Line()
        }
    }
}

/**
 * A blue spade, with a number when it's for several people. It gets a little bigger with more of them, and when it
 * [isChosen]. The thin edge keeps it apart from whatever is on the map.
 */
@Composable
internal fun JoinPin(people: Int, isChosen: Boolean) {
    val colors = Lottery.colors
    val spade = remember { spadePath() }
    Box(Modifier.size(JOIN_PIN), Alignment.Center) {
        Box(
            Modifier.size(spadeSize(people, isChosen)).drawBehind {
                scale(this.size.width / 100, Offset.Zero) {
                    drawPath(spade, colors.raised, style = Stroke(12f, join = StrokeJoin.Round))
                    drawPath(spade, colors.blueButton)
                }
            },
            Alignment.Center,
        ) {
            if (people > 1) {
                // It's part of the picture, so it doesn't grow with the phone's text.
                val textSize = with(LocalDensity.current) { (if (people > 99) 11.dp else 14.dp).toSp() }
                Text(numberText(people), Modifier.padding(top = 4.dp), style = TextStyle(colors.onBlueButton, textSize, FontWeight.Bold, fontFamily = ReadingFont))
            }
        }
    }
}

internal fun spadeSize(people: Int, isChosen: Boolean): Dp {
    val size = if (people > 1) 34 + minOf(20f, people * 1.6f) else 34f
    return (if (isChosen) size * 1.25f else size).dp
}

/** Big enough for a finger, and for the biggest spade when it's chosen. */
internal val JOIN_PIN = 74.dp
