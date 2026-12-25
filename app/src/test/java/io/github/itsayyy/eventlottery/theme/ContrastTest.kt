package io.github.itsayyy.eventlottery.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertTrue
import org.junit.Test

/** Small text needs a contrast of 4.5 with what's behind it. Buttons need 3 with the page. */
class ContrastTest {
    @Test
    fun textIsReadableInLightMode() = assertTextIsReadable(LightColors)

    @Test
    fun textIsReadableInDarkMode() = assertTextIsReadable(DarkColors)

    @Test
    fun buttonsStandOutInLightMode() = assertButtonsStandOut(LightColors)

    @Test
    fun buttonsStandOutInDarkMode() = assertButtonsStandOut(DarkColors)

    private fun assertTextIsReadable(colors: LotteryColors) {
        assertContrast("text on the page", colors.text, colors.page, atLeast = 4.5f)
        assertContrast("text on raised surfaces", colors.text, colors.raised, atLeast = 4.5f)
        assertContrast("quiet text on the page", colors.quietText, colors.page, atLeast = 4.5f)
        assertContrast("quiet text on raised surfaces", colors.quietText, colors.raised, atLeast = 4.5f)
        assertContrast("blue text on the page", colors.blueText, colors.page, atLeast = 4.5f)
        assertContrast("burgundy text on the page", colors.burgundyText, colors.page, atLeast = 4.5f)
        assertContrast("text on blue buttons", colors.onBlueButton, colors.blueButton, atLeast = 4.5f)
        assertContrast("text on burgundy buttons", colors.onBurgundyButton, colors.burgundyButton, atLeast = 4.5f)
        assertContrast("text on blue areas", colors.onArea, colors.blueArea, atLeast = 4.5f)
        assertContrast("text on burgundy areas", colors.onArea, colors.burgundyArea, atLeast = 4.5f)
    }

    private fun assertButtonsStandOut(colors: LotteryColors) {
        assertContrast("blue button", colors.blueButton, colors.page, atLeast = 3f)
        assertContrast("burgundy button", colors.burgundyButton, colors.page, atLeast = 3f)
    }

    private fun assertContrast(what: String, front: Color, behind: Color, atLeast: Float) {
        val lighter = maxOf(front.luminance(), behind.luminance())
        val darker = minOf(front.luminance(), behind.luminance())
        val contrast = (lighter + 0.05f) / (darker + 0.05f)
        assertTrue("$what is $contrast, and needs $atLeast", contrast >= atLeast)
    }
}
