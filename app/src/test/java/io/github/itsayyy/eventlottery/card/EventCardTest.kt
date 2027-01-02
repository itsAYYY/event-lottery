package io.github.itsayyy.eventlottery.card

import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import io.github.itsayyy.eventlottery.picture
import io.github.itsayyy.eventlottery.theme.EventLotteryTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** At this size, on this screen, one card unit is exactly 10 pixels. */
private val TEN_PIXELS_PER_UNIT = 254.dp

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w400dp-h800dp-mdpi")
class EventCardTest {
    @get:Rule
    val compose = createComposeRule()

    private val spade = CardPicture.Spade("Friday, Jan 22", "8:00 PM", SpadePosition.RightLeaningRight)
    private val green = Color(0xFF00FF00)
    private val poster = ImageBitmap(234, 334).also {
        Canvas(it).drawRect(0f, 0f, 234f, 334f, Paint().apply { color = green })
    }

    private fun draw(face: CardFace, cornerStrength: Float = 1f): PixelMap {
        compose.setContent { EventLotteryTheme(dark = false) { EventCard(face, TEN_PIXELS_PER_UNIT, cornerStrength = { cornerStrength }) } }
        val description = if (face.foil == FoilWord.InDraw) "Open mic, you're in the draw" else "Open mic"
        return compose.onNodeWithContentDescription(description).assertIsDisplayed().picture().asImageBitmap().toPixelMap()
    }

    @Test
    fun beforeJoiningTheBigSpadeIsBlue() {
        val pixels = draw(CardFace("Open mic", 25, spade))
        assertEquals(CardColors.spade, pixels[176, 120])
    }

    @Test
    fun joiningTurnsTheBigSpadeRose() {
        val pixels = draw(CardFace("Open mic", 25, spade, foil = FoilWord.InDraw))
        assertEquals(CardColors.joinedSpade, pixels[176, 120])
    }

    @Test
    fun cornersCoverThePosterWhenTheyAreOn() {
        val pixels = draw(CardFace("Open mic", 25, CardPicture.Poster(poster, corners = true)))
        assertEquals(Color(0xFFFFFBF4), pixels[14, 14])
        assertEquals(green, pixels[127, 177])
    }

    @Test
    fun cornersCanFadeSoThePosterShowsUnderThem() {
        val pixels = draw(CardFace("Open mic", 25, CardPicture.Poster(poster, corners = true)), cornerStrength = 0.5f)
        // Halfway between the green poster and the card's own colour.
        assertEquals(0.5f, pixels[14, 14].red, 0.02f)
        assertEquals(0.49f, pixels[14, 14].blue, 0.02f)
        assertEquals(green, pixels[127, 177])
    }

    @Test
    fun posterReachesTheCornersWhenTheyAreOff() {
        val pixels = draw(CardFace("Open mic", 25, CardPicture.Poster(poster, corners = false)))
        assertEquals(green, pixels[14, 14])
    }

    @Test
    fun joinedCardWithoutCornersSaysInDrawOnItsEdges() {
        val pixels = draw(CardFace("Open mic", 25, CardPicture.Poster(poster), foil = FoilWord.InDraw))
        // The first spade of the pattern, on the top edge and the bottom one.
        assertEquals(CardColors.onFoil, pixels[54, 6])
        assertEquals(CardColors.onFoil, pixels[54, 349])
        assertEquals(green, pixels[14, 14])
    }

    @Test
    fun aPosterThatIsWiderThanACardFillsTheWidth() {
        // 372 wide leaves 354 for the poster between the borders, and 354 by 199 is 16 by 9.
        val size = wholePosterSize(1600, 900, unit = 9.dp, room = DpSize(372.dp, 322.dp))
        assertEquals(372f, size.width.value, 0.1f)
        assertEquals(217.1f, size.height.value, 0.1f)
    }

    @Test
    fun aTallPosterFillsTheHeight() {
        val size = wholePosterSize(500, 1000, unit = 9.dp, room = DpSize(372.dp, 322.dp))
        assertEquals(170f, size.width.value, 0.1f)
        assertEquals(322f, size.height.value, 0.1f)
    }

    @Test
    fun aWholePosterShowsItsFoilOnTheEdgeAndNoCorners() {
        val face = CardFace("Open mic", 25, CardPicture.Poster(poster, corners = true), FoilWord.Going)
        compose.setContent {
            EventLotteryTheme(dark = false) { WholePosterCard(face, unit = 10.dp, size = DpSize(400.dp, 300.dp)) }
        }
        val pixels = compose.onNodeWithContentDescription("Open mic, you're going").picture().asImageBitmap().toPixelMap()
        assertEquals(green, pixels[14, 14])
        // The spade in the middle of the top edge.
        assertEquals(CardColors.onFoil, pixels[200, 6])
    }
}
