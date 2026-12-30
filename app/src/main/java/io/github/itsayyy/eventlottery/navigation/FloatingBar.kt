package io.github.itsayyy.eventlottery.navigation

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import io.github.itsayyy.eventlottery.R
import io.github.itsayyy.eventlottery.theme.Lottery

/** The app's four sections. [share] is how much of the bar's width each one gets. */
enum class Tab(internal val route: Any, @StringRes internal val label: Int, internal val share: Float = 1f) {
    WhatsOn(io.github.itsayyy.eventlottery.navigation.WhatsOn, R.string.tab_whats_on, share = 1.25f),
    Mine(io.github.itsayyy.eventlottery.navigation.Mine, R.string.tab_mine),
    Alerts(io.github.itsayyy.eventlottery.navigation.Alerts, R.string.tab_alerts),
    Profile(MyProfile, R.string.tab_profile),
}

private object BarLook {
    val padding = 6.dp
    val tabHeight = 52.dp
    val sideMargin = 20.dp
    val bottomMargin = 22.dp
    val widest = 480.dp

    /** At least this much on both sides of a word. */
    val besideWords = 5.dp
    val beforeCount = 6.dp
    val insideCount = 7.dp

    /** All of the space that isn't text. */
    val fixed = besideWords * 2 * Tab.entries.size + beforeCount + insideCount * 2
}

/** Leave this much room at the end of a scrolling screen, so the bar never covers the last row. */
val FloatingBarSpace = 110.dp

/** [waiting] is how many alerts need an answer. The bar shows it next to Alerts. */
@Composable
fun FloatingBar(selected: Tab, onSelect: (Tab) -> Unit, modifier: Modifier = Modifier, waiting: Int = 0) {
    val colors = Lottery.colors
    BoxWithConstraints(
        modifier
            // Stays above the phone's own bar when that is taller than the usual gap.
            .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets(bottom = BarLook.bottomMargin)))
            .padding(horizontal = BarLook.sideMargin)
            .widthIn(max = BarLook.widest)
            .fillMaxWidth()
            .dropShadow(Lottery.shapes.bar, Shadow(2.dp, Color(0x333C280A), offset = DpOffset(0.dp, 1.dp)))
            .dropShadow(Lottery.shapes.bar, Shadow(30.dp, Color(0x4D3C280A), offset = DpOffset(0.dp, 12.dp)))
            .background(colors.raised, Lottery.shapes.bar)
            .padding(BarLook.padding),
    ) {
        val fit = fitTabs(maxWidth, waiting)
        Row(Modifier.selectableGroup()) {
            Tab.entries.forEachIndexed { place, tab ->
                BarTab(tab, isOpen = tab == selected, fit.textStyle, waiting.takeIf { tab == Tab.Alerts && it > 0 }, onSelect, Modifier.width(fit.widths[place]))
            }
        }
    }
}

@Composable
private fun BarTab(tab: Tab, isOpen: Boolean, style: TextStyle, waiting: Int?, onSelect: (Tab) -> Unit, modifier: Modifier) {
    val colors = Lottery.colors
    val description = waiting?.let { pluralStringResource(R.plurals.tab_alerts_waiting, it, it) }
    Row(
        modifier
            .clip(Lottery.shapes.openTab)
            .background(if (isOpen) colors.blueButton else Color.Transparent)
            .selectable(selected = isOpen, role = Role.Tab, onClick = { onSelect(tab) })
            .heightIn(min = BarLook.tabHeight),
        horizontalArrangement = Arrangement.spacedBy(BarLook.beforeCount, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(tab.label),
            color = if (isOpen) colors.onBlueButton else colors.text,
            style = style,
            fontWeight = if (isOpen) FontWeight.Bold else FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false,
        )
        if (waiting != null && description != null) {
            Text(
                countText(waiting),
                Modifier
                    .background(colors.burgundyButton, CircleShape)
                    .padding(horizontal = BarLook.insideCount)
                    .semantics { contentDescription = description },
                color = colors.onBurgundyButton,
                style = style.countStyle(),
                maxLines = 1,
            )
        }
    }
}

private fun countText(waiting: Int) = if (waiting > MOST_COUNTED) "$MOST_COUNTED+" else waiting.toString()

private const val MOST_COUNTED = 9

private fun TextStyle.countStyle() = copy(fontSize = fontSize * 0.87f, lineHeight = lineHeight, fontWeight = FontWeight.Bold)

private class TabFit(val widths: List<Dp>, val textStyle: TextStyle)

/**
 * Gives every tab its usual share of [width]. When a word doesn't fit in its share, like on a small phone, each
 * tab gets what it needs instead. Only when there still isn't enough room do all the words get smaller together.
 */
@Composable
private fun fitTabs(width: Dp, waiting: Int): TabFit {
    val style = MaterialTheme.typography.bodyMedium
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val words = Tab.entries.map { stringResource(it.label) }
    return remember(width, waiting, style, density, words) {
        fun widthOf(text: String, style: TextStyle) =
            with(density) { measurer.measure(text, style.copy(fontWeight = FontWeight.Bold), softWrap = false).size.width.toDp() }
        fun needs(style: TextStyle) = Tab.entries.mapIndexed { place, tab ->
            val count = if (tab == Tab.Alerts && waiting > 0) {
                BarLook.beforeCount + BarLook.insideCount * 2 + widthOf(countText(waiting), style.countStyle())
            } else {
                0.dp
            }
            widthOf(words[place], style) + count + BarLook.besideWords * 2
        }

        val fair = Tab.entries.map { width * (it.share / Tab.entries.sumOf { tab -> tab.share.toDouble() }.toFloat()) }
        val needed = needs(style)
        val total = needed.fold(0.dp, Dp::plus)
        when {
            fair.zip(needed).all { (share, need) -> need <= share } -> TabFit(fair, style)
            total <= width -> TabFit(needed.map { it + (width - total) / needed.size }, style)
            else -> {
                // The space around the words doesn't shrink, so aim a little lower.
                val scale = (width - BarLook.fixed) / (total - BarLook.fixed) * 0.97f
                val smaller = style.copy(fontSize = style.fontSize * scale, lineHeight = style.lineHeight * scale)
                val fits = needs(smaller)
                TabFit(fits.map { it * (width / fits.fold(0.dp, Dp::plus)) }, smaller)
            }
        }
    }
}
