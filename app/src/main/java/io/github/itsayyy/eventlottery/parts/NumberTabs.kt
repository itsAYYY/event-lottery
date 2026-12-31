package io.github.itsayyy.eventlottery.parts

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.github.itsayyy.eventlottery.finding.Line
import io.github.itsayyy.eventlottery.finding.numberText
import io.github.itsayyy.eventlottery.theme.Lottery

/** One list to look at, with how many are in it. The [number] is null as long as nobody knows. */
data class NumberTab(val name: String, val number: Int?)

/**
 * A few lists next to each other, with a number over each name. The words grow with the phone's text size for as
 * long as all the tabs fit next to each other, so none of them is ever out of sight.
 */
@Composable
fun NumberTabs(tabs: List<NumberTab>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val colors = Lottery.colors
    val type = MaterialTheme.typography
    val name = type.bodySmall.copy(fontWeight = FontWeight.Bold)
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    Box(modifier.fillMaxWidth()) {
        Box(Modifier.align(Alignment.BottomCenter)) { Line() }
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val normal = Density(density.density, fontScale = 1f)
            val widths = tabs.map { tab ->
                val number = tab.number?.let(::numberText).orEmpty()
                listOf(tab.name to name, number to type.titleLarge)
                    .maxOf { (words, style) -> measurer.measure(words, style, softWrap = false, maxLines = 1, density = normal).size.width.toFloat() }
            }
            val room = constraints.maxWidth - with(density) { (GAP * tabs.size).toPx() }
            val growth = minOf(density.fontScale, room / widths.sum())
            val spare = (constraints.maxWidth - widths.sum() * growth) / tabs.size
            CompositionLocalProvider(LocalDensity provides Density(density.density, growth)) {
                Row(Modifier.fillMaxWidth().selectableGroup()) {
                    tabs.forEachIndexed { index, tab ->
                        val isOpen = index == selected
                        val color = if (isOpen) colors.blueText else colors.quietText
                        Column(
                            Modifier
                                .weight(widths[index] * growth + spare)
                                .selectable(isOpen, role = Role.Tab) { onSelect(index) }
                                .heightIn(min = 52.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(tab.number?.let(::numberText).orEmpty(), Modifier.padding(top = 4.dp), color, style = type.titleLarge, maxLines = 1)
                            Text(tab.name, color = color, style = name, maxLines = 1, softWrap = false)
                            Box(Modifier.padding(top = 6.dp).fillMaxWidth().height(4.dp).background(if (isOpen) colors.blueText else Color.Transparent))
                        }
                    }
                }
            }
        }
    }
}

private val GAP = 8.dp
