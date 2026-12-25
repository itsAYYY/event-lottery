package io.github.itsayyy.eventlottery.theme

import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import io.github.itsayyy.eventlottery.R

/** Anton with its corners rounded, because the sharp ones feel harsh. */
private val TallSoft = FontFamily(Font(R.font.tall_soft))

private val HankenGrotesk = FontFamily(
    Font(R.font.hanken_grotesk_regular, FontWeight.Normal),
    Font(R.font.hanken_grotesk_semibold, FontWeight.SemiBold),
    Font(R.font.hanken_grotesk_bold, FontWeight.Bold),
)

// To try another font, change one of these two lines. Nothing else in the app names a font.
val TitleFont = TallSoft
val ReadingFont = HankenGrotesk
