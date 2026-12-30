package io.github.itsayyy.eventlottery.finding

import androidx.compose.runtime.Composable
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.max
import kotlin.math.roundToInt

private val GAP = 10.dp

/**
 * Two buttons next to each other, with the [main] one on the right and [mainShare] times as wide. On a small
 * phone or with large text they first give each other room, and then go under each other with the main one on
 * top. So the words always fit on one line.
 */
@Composable
internal fun ButtonPair(mainShare: Float = 1f, other: @Composable () -> Unit, main: @Composable () -> Unit) {
    Layout({
        other()
        main()
    }) { (otherButton, mainButton), constraints ->
        val width = constraints.maxWidth
        val gap = GAP.roundToPx()
        val mainNeeds = mainButton.maxIntrinsicWidth(Constraints.Infinity)
        val otherNeeds = otherButton.maxIntrinsicWidth(Constraints.Infinity)
        val spare = width - gap - mainNeeds - otherNeeds
        if (spare >= 0) {
            val fairWidth = ((width - gap) * mainShare / (1 + mainShare)).roundToInt()
            val fits = mainNeeds <= fairWidth && otherNeeds <= width - gap - fairWidth
            val mainWidth = if (fits) fairWidth else mainNeeds + spare / 2
            val right = mainButton.measure(Constraints.fixedWidth(mainWidth))
            val left = otherButton.measure(Constraints.fixedWidth(width - gap - mainWidth))
            layout(width, max(left.height, right.height)) {
                left.placeRelative(0, 0)
                right.placeRelative(width - mainWidth, 0)
            }
        } else {
            val top = mainButton.measure(Constraints.fixedWidth(width))
            val bottom = otherButton.measure(Constraints.fixedWidth(width))
            layout(width, top.height + gap + bottom.height) {
                top.placeRelative(0, 0)
                bottom.placeRelative(0, top.height + gap)
            }
        }
    }
}

/** A few words with a button next to them, or under them when they don't fit on one line together. */
@Composable
internal fun WordsAndButton(buttonWidth: Dp, words: @Composable () -> Unit, button: @Composable () -> Unit) {
    Layout({
        words()
        button()
    }) { (text, action), constraints ->
        val width = constraints.maxWidth
        val gap = 14.dp.roundToPx()
        val besideWidth = max(buttonWidth.roundToPx(), action.maxIntrinsicWidth(Constraints.Infinity))
        val roomForWords = width - gap - besideWidth
        if (text.maxIntrinsicWidth(Constraints.Infinity) <= roomForWords) {
            val left = text.measure(Constraints(maxWidth = roomForWords))
            val right = action.measure(Constraints.fixedWidth(besideWidth))
            val height = max(left.height, right.height)
            layout(width, height) {
                left.placeRelative(0, (height - left.height) / 2)
                right.placeRelative(width - besideWidth, (height - right.height) / 2)
            }
        } else {
            val top = text.measure(Constraints(maxWidth = width))
            val bottom = action.measure(Constraints.fixedWidth(width))
            layout(width, top.height + gap + bottom.height) {
                top.placeRelative(0, 0)
                bottom.placeRelative(0, top.height + gap)
            }
        }
    }
}
