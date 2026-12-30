package io.github.itsayyy.eventlottery.organizing

import android.graphics.BitmapFactory
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.toColorInt
import io.github.itsayyy.eventlottery.card.CardPicture
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Null when the picture is broken. */
internal suspend fun PosterPicture.unpacked(): ImageBitmap? = withContext(Dispatchers.Default) {
    BitmapFactory.decodeByteArray(file, 0, file.size)?.asImageBitmap()
}

/** How this poster looks on its card. While it's being unpacked, the card already has the poster's main colour. */
@Composable
internal fun PlacedPoster.onCard(): CardPicture.Poster {
    val image by produceState<ImageBitmap?>(null, picture) { value = picture.unpacked() }
    return onCard(image ?: remember { ImageBitmap(1, 1) })
}

internal fun PlacedPoster.onCard(image: ImageBitmap) =
    CardPicture.Poster(image, placement, Color(picture.mainColor.toColorInt()), corners)
