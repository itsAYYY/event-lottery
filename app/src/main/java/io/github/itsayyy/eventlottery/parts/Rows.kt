package io.github.itsayyy.eventlottery.parts

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.itsayyy.eventlottery.card.CardFace
import io.github.itsayyy.eventlottery.card.EventCard
import io.github.itsayyy.eventlottery.finding.ButtonLook
import io.github.itsayyy.eventlottery.finding.PageButton
import io.github.itsayyy.eventlottery.finding.grey
import io.github.itsayyy.eventlottery.theme.Lottery
import kotlin.math.max

/** The name of a part of a page. The first thing on a page doesn't need the space above it. */
@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, isFirst: Boolean = false) {
    Text(
        text,
        modifier.padding(top = if (isFirst) 0.dp else 30.dp, bottom = 6.dp).semantics { heading() },
        style = MaterialTheme.typography.titleLarge,
    )
}

/** A line that opens something else. */
@Composable
fun LinkRow(title: String, details: String? = null, onClick: () -> Unit) {
    val quiet = Lottery.colors.quietText
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).heightIn(min = 60.dp).padding(vertical = 10.dp),
        Arrangement.spacedBy(14.dp),
        Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (details != null) Text(details, color = quiet, style = MaterialTheme.typography.bodySmall)
        }
        Spacer(
            Modifier.size(22.dp).drawBehind {
                val unit = size.width / 24
                val tip = Offset(16 * unit, 12 * unit)
                drawLine(quiet, Offset(9 * unit, 5 * unit), tip, 2.2f * unit, StrokeCap.Round)
                drawLine(quiet, Offset(9 * unit, 19 * unit), tip, 2.2f * unit, StrokeCap.Round)
            },
        )
    }
}

/** One of a few things to choose between. Put them in a Column with `Modifier.selectableGroup()`. */
@Composable
fun ChoiceRow(title: String, details: String? = null, isChosen: Boolean, onChoose: () -> Unit) {
    val colors = Lottery.colors
    Row(
        Modifier
            .fillMaxWidth()
            .selectable(isChosen, role = Role.RadioButton, onClick = onChoose)
            .heightIn(min = 52.dp)
            .padding(vertical = 12.dp),
        Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier.size(24.dp).border(2.dp, if (isChosen) colors.blueButton else colors.quietText, CircleShape),
            Alignment.Center,
        ) {
            if (isChosen) Spacer(Modifier.size(14.dp).background(colors.blueButton, CircleShape))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (details != null) Text(details, color = colors.quietText, style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** Something people have to know before they go on, like "You're offline". Maybe with a [button]. */
@Composable
fun Notice(text: String, modifier: Modifier = Modifier, button: String? = null, onButton: () -> Unit = {}) {
    val end: (@Composable () -> Unit)? = button?.let { { PageButton(it, ButtonLook.Blue, onButton) } }
    WithEnd(
        end,
        underneathFrom = 0.dp,
        modifier
            .fillMaxWidth()
            .background(Lottery.colors.raised, Lottery.shapes.button)
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        Text(text, style = MaterialTheme.typography.titleMedium)
    }
}

/**
 * An event in a list: its small card, and whatever goes next to it. A removed event's card [isGone] and grey. Screen
 * readers skip the card, so say what's on it next to it.
 */
@Composable
fun EventRow(
    face: CardFace,
    modifier: Modifier = Modifier,
    cardModifier: Modifier = Modifier,
    isGone: Boolean = false,
    end: (@Composable () -> Unit)? = null,
    words: @Composable () -> Unit,
) {
    WithEnd(end, underneathFrom = CARD_WIDTH + CARD_GAP, modifier.fillMaxWidth().padding(vertical = 16.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(CARD_GAP)) {
            Box(cardModifier.clearAndSetSemantics {}) { EventCard(face, CARD_WIDTH, if (isGone) Modifier.grey() else Modifier) }
            Column(Modifier.weight(1f, fill = false)) { words() }
        }
    }
}

private val CARD_WIDTH = 66.dp
private val CARD_GAP = 14.dp

/**
 * [content] with something small next to it, like a button. When that leaves too little room, as on a small
 * phone with large text, it goes under the content instead, starting at [underneathFrom].
 */
@Composable
internal fun WithEnd(end: (@Composable () -> Unit)?, underneathFrom: Dp, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Layout({
        Box { content() }
        if (end != null) Box { end() }
    }, modifier) { parts, constraints ->
        val width = constraints.maxWidth
        val gap = 14.dp.roundToPx()
        val button = parts.getOrNull(1)
        val room = width - gap - (button?.maxIntrinsicWidth(Constraints.Infinity) ?: -gap)
        val fits = room >= max(parts[0].minIntrinsicWidth(Constraints.Infinity), width / 2)
        if (button == null || fits) {
            val words = parts[0].measure(Constraints(maxWidth = room))
            val beside = button?.measure(Constraints(maxWidth = width - gap - room))
            val height = max(words.height, beside?.height ?: 0)
            layout(width, height) {
                words.placeRelative(0, (height - words.height) / 2)
                beside?.placeRelative(width - beside.width, (height - beside.height) / 2)
            }
        } else {
            val words = parts[0].measure(Constraints(maxWidth = width))
            val left = underneathFrom.roundToPx()
            val under = button.measure(Constraints(maxWidth = width - left))
            val top = words.height + 10.dp.roundToPx()
            layout(width, top + under.height) {
                words.placeRelative(0, 0)
                under.placeRelative(left, top)
            }
        }
    }
}
