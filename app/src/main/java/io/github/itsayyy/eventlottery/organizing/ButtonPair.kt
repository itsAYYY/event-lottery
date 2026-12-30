package io.github.itsayyy.eventlottery.organizing

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp

/**
 * Two buttons next to each other, both on one line. When their words don't fit, because the phone is small or the
 * text is large, [main] goes on top of [other] instead.
 */
@Composable
internal fun ButtonPair(other: @Composable () -> Unit, main: @Composable () -> Unit, modifier: Modifier = Modifier) {
    Layout(
        content = {
            other()
            main()
        },
        modifier,
    ) { (left, right), constraints ->
        val gap = 10.dp.roundToPx()
        val room = constraints.maxWidth - gap
        val leftNeeds = left.maxIntrinsicWidth(Constraints.Infinity)
        val rightNeeds = right.maxIntrinsicWidth(Constraints.Infinity)
        if (leftNeeds + rightNeeds <= room) {
            // Half each, unless one of them needs more.
            val leftWidth = (room / 2).coerceIn(leftNeeds, room - rightNeeds)
            val first = left.measure(Constraints.fixedWidth(leftWidth))
            val second = right.measure(Constraints.fixedWidth(room - leftWidth))
            layout(constraints.maxWidth, maxOf(first.height, second.height)) {
                first.placeRelative(0, 0)
                second.placeRelative(leftWidth + gap, 0)
            }
        } else {
            val whole = Constraints.fixedWidth(constraints.maxWidth)
            val top = right.measure(whole)
            val bottom = left.measure(whole)
            layout(constraints.maxWidth, top.height + gap + bottom.height) {
                top.placeRelative(0, 0)
                bottom.placeRelative(0, top.height + gap)
            }
        }
    }
}
