package io.github.itsayyy.eventlottery.card

import androidx.compose.ui.graphics.Color

/** Colours printed on the cards. They're the same in light and dark mode, like a real deck. */
internal object CardColors {
    val ink = Color(0xFF2743C4)
    val rim = Color(0x473C280F)

    /** An event with no poster: a royal blue spade on dark blue, which turns rose once you've joined. */
    val table = Color(0xFF17267F)
    val spade = Color(0xFF2743C4)
    val joinedSpade = Color(0xFFC92C60)
    val name = Color(0xFFFFFBF4)
    val time = Color(0xFFC3CDF8)

    /** The card behind the ace. */
    val burgundyBack = Color(0xFF571327)

    /** Almost flat, so nothing on the foil looks like light until the real light arrives. */
    val foilTop = Color(0xFFA9204D)
    val foilBottom = Color(0xFF961A43)
    val onFoil = Color(0xFFFFFBF4)
    val foilEdge = Color(0x80FFECEE)
    val foilTextShadow = Color(0xA646051C)
    val cornerOutline = Color(0x6BFFFBF4)
}
