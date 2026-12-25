package io.github.itsayyy.eventlottery.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable

/** The app's look: `Lottery.colors.page` for the current mode, and `Lottery.shapes.button`. */
object Lottery {
    val shapes = LotteryShapes

    val colors: LotteryColors
        @Composable @ReadOnlyComposable get() = LocalLotteryColors.current
}

/** Wraps every screen. Follows the phone's light or dark setting. */
@Composable
fun EventLotteryTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val colors = if (dark) DarkColors else LightColors
    CompositionLocalProvider(LocalLotteryColors provides colors) {
        MaterialTheme(colorScheme = materialColors(colors, dark), typography = LotteryTypography) {
            Surface(color = colors.page, contentColor = colors.text, content = content)
        }
    }
}

/** Gives Material's own parts, like text fields and dialogs, the app's colours too. */
private fun materialColors(colors: LotteryColors, dark: Boolean) =
    (if (dark) darkColorScheme() else lightColorScheme()).copy(
        primary = colors.blueButton,
        onPrimary = colors.onBlueButton,
        primaryContainer = colors.blueArea,
        onPrimaryContainer = colors.onArea,
        secondary = colors.burgundyButton,
        onSecondary = colors.onBurgundyButton,
        secondaryContainer = colors.burgundyArea,
        onSecondaryContainer = colors.onArea,
        tertiary = colors.burgundyButton,
        onTertiary = colors.onBurgundyButton,
        background = colors.page,
        onBackground = colors.text,
        surface = colors.page,
        onSurface = colors.text,
        surfaceVariant = colors.raised,
        onSurfaceVariant = colors.quietText,
        surfaceTint = colors.raised,
        surfaceContainerLowest = colors.page,
        surfaceContainerLow = colors.raised,
        surfaceContainer = colors.raised,
        surfaceContainerHigh = colors.raised,
        surfaceContainerHighest = colors.raised,
        outline = colors.quietText,
        outlineVariant = colors.line,
    )
