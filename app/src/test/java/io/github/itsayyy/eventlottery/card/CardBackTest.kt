package io.github.itsayyy.eventlottery.card

import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import io.github.itsayyy.eventlottery.picture
import io.github.itsayyy.eventlottery.theme.EventLotteryTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w400dp-h800dp-mdpi")
class CardBackTest {
    @get:Rule
    val compose = createComposeRule()

    private val cream = Color(0xFFFFFBF4)
    private val darkBlue = Color(0xFF17267F)

    /** One card unit is 10 pixels here. */
    private fun draw(color: BackColor): PixelMap {
        compose.setContent {
            EventLotteryTheme(dark = false) { CardBack(254.dp, Modifier.testTag("back"), color) }
        }
        return compose.onNodeWithTag("back").picture().asImageBitmap().toPixelMap()
    }

    @Test
    fun hasACreamSpadeOnClearDarkBlue() {
        val pixels = draw(BackColor.Blue)
        assertEquals(cream, pixels[127, 185])
        assertEquals(darkBlue, pixels[127, 130])
    }

    @Test
    fun aDiamondsPointEndsOnTheBorder() {
        val pixels = draw(BackColor.Blue)
        // The last pixels before the border: a line arrives here, but not halfway to the next point.
        assertNotEquals(darkBlue, pixels[241, 219])
        assertEquals(darkBlue, pixels[241, 260])
        assertEquals(cream, pixels[248, 260])
    }

    @Test
    fun theOneBehindTheAceIsBurgundy() {
        assertEquals(Color(0xFF571327), draw(BackColor.Burgundy)[127, 130])
    }
}
