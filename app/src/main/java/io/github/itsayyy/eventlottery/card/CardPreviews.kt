package io.github.itsayyy.eventlottery.card

import android.content.res.Configuration.UI_MODE_NIGHT_YES
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import io.github.itsayyy.eventlottery.theme.EventLotteryTheme

/** Every kind of card side by side: before joining on top, joined below. */
@Preview(widthDp = 860, heightDp = 620)
@Preview(widthDp = 860, heightDp = 620, uiMode = UI_MODE_NIGHT_YES)
@Composable
private fun CardsPreview() = EventLotteryTheme { CardGallery() }

@Composable
internal fun CardGallery() {
    val poster = remember { samplePoster(width = 850, height = 1100) }
    val cards = listOf(
        CardFace("Learn to swim", 20, CardPicture.Spade("Mondays from Jan 11", "6:00 PM", SpadePosition.RightLeaningRight)),
        CardFace("Beginner watercolour workshop", 1200, CardPicture.Spade("Saturday, Jan 16", "1:00 PM", SpadePosition.LeftLeaningLeft)),
        CardFace("Chili cook-off", 40, CardPicture.Poster(poster)),
        CardFace("Chili cook-off", 40, CardPicture.Poster(poster, PosterPlacement(zoom = 0f), SampleOrange, corners = true)),
    )
    Column(Modifier.padding(24.dp), Arrangement.spacedBy(28.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            cards.forEach { EventCard(it, width = 184.dp) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            cards.forEachIndexed { index, card ->
                // The first and third show the light. The other two show the foil by itself.
                val light = remember { if (index % 2 == 0) lightAt(Offset(0.6f, 0.4f)) else CardLight() }
                EventCard(card.copy(foil = FoilWord.InDraw), width = 184.dp, light = light)
            }
        }
    }
}

@Preview(widthDp = 760, heightDp = 420)
@Preview(widthDp = 760, heightDp = 420, uiMode = UI_MODE_NIGHT_YES)
@Composable
private fun BacksPreview() = EventLotteryTheme { BackGallery() }

/** The back at the size of the result screen, a list, and the draw. */
@Composable
internal fun BackGallery() {
    Row(Modifier.padding(24.dp), Arrangement.spacedBy(24.dp)) {
        CardBack(width = 252.dp)
        CardBack(width = 252.dp, color = BackColor.Burgundy)
        CardBack(width = 115.dp)
        CardBack(width = 70.dp)
    }
}

/** What the foil says later on, and a poster in its own shape. */
@Composable
internal fun FoilGallery() {
    val wide = remember { samplePoster(width = 1600, height = 900) }
    val tall = remember { samplePoster(width = 600, height = 1100) }
    val swim = CardFace("Learn to swim", 20, CardPicture.Spade("Mondays from Jan 11", "6:00 PM", SpadePosition.RightLeaningRight))
    val room = DpSize(372.dp, 322.dp)
    Column(Modifier.padding(24.dp), Arrangement.spacedBy(28.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            EventCard(swim.copy(foil = FoilWord.Picked), width = 233.7.dp)
            EventCard(swim.copy(foil = FoilWord.Going), width = 233.7.dp)
            EventCard(CardFace("Kite day", 30, CardPicture.Poster(tall), FoilWord.Picked), width = 233.7.dp)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            WholePosterCard(CardFace("Kite day", 30, CardPicture.Poster(wide)), 9.2.dp, wholePosterSize(1600, 900, 9.2.dp, room))
            WholePosterCard(
                CardFace("Kite day", 30, CardPicture.Poster(tall), FoilWord.Going),
                9.2.dp,
                wholePosterSize(600, 1100, 9.2.dp, room),
            )
        }
    }
}

private fun lightAt(position: Offset) = CardLight().apply {
    moveTo(position)
    repeat(30) { step(16f) }
}

private val SampleOrange = Color(0xFFE8502A)

/** A made-up poster with a mark in each corner, so it's easy to see what gets cropped. */
private fun samplePoster(width: Int, height: Int): ImageBitmap {
    val image = ImageBitmap(width, height)
    val canvas = Canvas(image)
    val size = Size(width.toFloat(), height.toFloat())
    canvas.drawRect(Rect(Offset.Zero, size), Paint().apply { color = SampleOrange })
    canvas.drawCircle(Offset(size.width / 2, size.height * 0.92f), size.width * 0.5f, Paint().apply { color = Color(0xFFFFC24A) })
    val mark = Paint().apply { color = Color(0xFF3B1420) }
    canvas.drawCircle(Offset(60f, 60f), 40f, mark)
    canvas.drawCircle(Offset(size.width - 60, 60f), 40f, mark)
    canvas.drawCircle(Offset(60f, size.height - 60), 40f, mark)
    canvas.drawCircle(Offset(size.width - 60, size.height - 60), 40f, mark)
    return image
}
