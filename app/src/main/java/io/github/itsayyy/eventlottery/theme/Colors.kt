package io.github.itsayyy.eventlottery.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * Every colour in the app, named after its job.
 *
 * Blue is for browsing. Burgundy is for the lottery itself: drawing names, winning, accepting.
 */
@Immutable
data class LotteryColors(
    val page: Color,
    val raised: Color,
    val line: Color,
    val text: Color,
    val quietText: Color,
    val blueButton: Color,
    val onBlueButton: Color,
    val blueText: Color,
    val burgundyButton: Color,
    val onBurgundyButton: Color,
    val burgundyText: Color,
    /** Fills the top of a screen, like the table the cards lie on. */
    val blueArea: Color,
    val burgundyArea: Color,
    val onArea: Color,
    /** The front of every playing card. Softer in dark mode, where full cream glares. */
    val cardFace: Color,
)

val LightColors = LotteryColors(
    page = Color(0xFFF3EADB),
    raised = Color(0xFFFFFBF4),
    line = Color(0xFFD6C8B0),
    text = Color(0xFF1E1B18),
    quietText = Color(0xFF655C50),
    blueButton = Color(0xFF2743C4),
    onBlueButton = Color(0xFFFFFBF4),
    blueText = Color(0xFF2743C4),
    burgundyButton = Color(0xFF7B1E3A),
    onBurgundyButton = Color(0xFFFFFBF4),
    burgundyText = Color(0xFF7B1E3A),
    blueArea = Color(0xFF2743C4),
    burgundyArea = Color(0xFF7B1E3A),
    onArea = Color(0xFFFFFBF4),
    cardFace = Color(0xFFFFFBF4),
)

val DarkColors = LotteryColors(
    page = Color(0xFF191613),
    raised = Color(0xFF2B2621),
    line = Color(0xFF3F3830),
    text = Color(0xFFF5EEE2),
    quietText = Color(0xFFB8AC9B),
    blueButton = Color(0xFF4A63E0),
    onBlueButton = Color(0xFFFFFFFF),
    blueText = Color(0xFFA3B2F7),
    // True burgundy nearly disappears on the dark page, so buttons use a lighter one.
    burgundyButton = Color(0xFFB8375A),
    onBurgundyButton = Color(0xFFFFFFFF),
    burgundyText = Color(0xFFF0A0B4),
    blueArea = Color(0xFF2743C4),
    burgundyArea = Color(0xFF7B1E3A),
    onArea = Color(0xFFFFFBF4),
    cardFace = Color(0xFFF1E9DC),
)

val LocalLotteryColors = staticCompositionLocalOf { LightColors }
