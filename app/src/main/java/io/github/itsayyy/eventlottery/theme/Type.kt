package io.github.itsayyy.eventlottery.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

private fun style(font: FontFamily, size: Int, line: Int, weight: FontWeight = FontWeight.Normal) =
    TextStyle(fontFamily = font, fontSize = size.sp, lineHeight = line.sp, fontWeight = weight)

private val body = style(ReadingFont, size = 16, line = 23)
private val strongBody = style(ReadingFont, size = 16, line = 23, weight = FontWeight.Bold)
private val details = style(ReadingFont, size = 15, line = 20, weight = FontWeight.SemiBold)
private val small = style(ReadingFont, size = 14, line = 20)

/** One size for each kind of text. The names in the middle are the ones Material uses. */
val LotteryTypography = Typography(
    displayLarge = style(TitleFont, size = 60, line = 68),
    displayMedium = style(TitleFont, size = 46, line = 54),
    displaySmall = style(TitleFont, size = 36, line = 48),
    headlineLarge = style(TitleFont, size = 30, line = 38),
    headlineMedium = style(TitleFont, size = 25, line = 31),
    headlineSmall = style(TitleFont, size = 20, line = 26),
    titleLarge = style(TitleFont, size = 20, line = 26),
    titleMedium = strongBody,
    titleSmall = details,
    bodyLarge = body,
    bodyMedium = details,
    bodySmall = small,
    labelLarge = strongBody,
    labelMedium = details,
    labelSmall = small,
)
