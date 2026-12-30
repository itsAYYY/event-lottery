package io.github.itsayyy.eventlottery.parts

import android.graphics.BitmapFactory
import android.graphics.Color.parseColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.itsayyy.eventlottery.card.CARD_HEIGHT
import io.github.itsayyy.eventlottery.card.CARD_WIDTH
import io.github.itsayyy.eventlottery.card.CardFace
import io.github.itsayyy.eventlottery.card.CardPicture
import io.github.itsayyy.eventlottery.card.FoilWord
import io.github.itsayyy.eventlottery.card.PosterPlacement
import io.github.itsayyy.eventlottery.card.SpadePosition
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.data.Poster
import io.github.itsayyy.eventlottery.finding.dayText
import io.github.itsayyy.eventlottery.finding.timeText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * What an event's card looks like in a list, [width] wide: its [poster], the way the organizer placed it, or the
 * big spade until that's here. The poster is only unpacked as big as the card needs, because a whole one can take
 * 30 MB of the phone's memory.
 */
@Composable
fun faceOf(event: Event, poster: Poster? = null, foil: FoilWord? = null, width: Dp = 66.dp): CardFace {
    val longestSide = with(LocalDensity.current) { (width * CARD_HEIGHT / CARD_WIDTH).roundToPx() }
    val unpacked by produceState<CardPicture.Poster?>(null, poster, longestSide) {
        value = poster?.let { withContext(Dispatchers.Default) { it.unpack(longestSide) } }
    }
    val picture = unpacked ?: CardPicture.Spade(event.dayText(), event.timeText(), SpadePosition.forEvent(event.id))
    return CardFace(event.name, event.spots, picture, foil)
}

/** Null when the picture can't be read. Then the event keeps its spade. */
private fun Poster.unpack(longestSide: Int): CardPicture.Poster? {
    val bytes = image.toBytes()
    val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, size)
    val options = BitmapFactory.Options().apply { inSampleSize = (minOf(size.outWidth, size.outHeight) / longestSide).coerceAtLeast(1) }
    val picture = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) ?: return null
    // The rules only allow colours written like #E8502A, but this must never stop a list from showing.
    val color = runCatching { Color(parseColor(background)) }.getOrDefault(Color.White)
    return CardPicture.Poster(picture.asImageBitmap(), PosterPlacement(zoom, x, y), color, corners)
}
