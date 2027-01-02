package io.github.itsayyy.eventlottery.finding

import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.toColorInt
import io.github.itsayyy.eventlottery.card.CardPicture
import io.github.itsayyy.eventlottery.card.PosterPlacement
import io.github.itsayyy.eventlottery.data.Poster
import kotlin.math.max
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** How big a card is on the screen, and so how sharp its poster has to be. */
enum class PosterSharpness(internal val longestSide: Int) {
    BigCard(1000),
    SmallCard(500),
}

/**
 * The posters of the cards in a list. A full poster takes up to 16 MB of memory, so each one is unpacked only
 * as big as its card needs, and forgotten a few seconds after the card leaves the screen.
 */
class CardPosters(
    private val poster: (eventId: String) -> Flow<Live<Poster?>>,
    private val scope: CoroutineScope,
    private val unpacker: CoroutineDispatcher = Dispatchers.Default,
) {
    private val followed = mutableMapOf<Pair<String, PosterSharpness>, StateFlow<Live<CardPicture.Poster?>>>()

    /** Null inside [Live.Here] when the event has no poster, or one that can't be read. */
    fun of(eventId: String, sharpness: PosterSharpness): StateFlow<Live<CardPicture.Poster?>> =
        followed.getOrPut(eventId to sharpness) {
            poster(eventId)
                // An old copy looks the same, so there's no reason to unpack it twice.
                .map { if (it is Live.Here) Live.Here(it.value) else it }
                .distinctUntilChanged()
                .map { it.map { poster -> poster?.unpackedFor(sharpness) } }
                .flowOn(unpacker)
                .stateIn(scope, SharingStarted.WhileSubscribed(KEEP_READY_MILLISECONDS, replayExpirationMillis = 0), Live.Loading)
        }
}

internal fun Poster.unpackedFor(sharpness: PosterSharpness): CardPicture.Poster? {
    val file = image.toBytes()
    val shape = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(file, 0, file.size, shape)
    val options = BitmapFactory.Options().apply {
        inSampleSize = shrinkingFor(max(shape.outWidth, shape.outHeight), sharpness.longestSide)
    }
    val picture = BitmapFactory.decodeByteArray(file, 0, file.size, options) ?: return null
    return CardPicture.Poster(picture.asImageBitmap(), PosterPlacement(zoom, x, y), Color(background.toColorInt()), corners)
}

/** Android can only skip whole points: every second one, every fourth, and so on. This never goes below [needed]. */
internal fun shrinkingFor(longestSide: Int, needed: Int): Int {
    var shrinking = 1
    while (longestSide / (shrinking * 2) >= needed) shrinking *= 2
    return shrinking
}
