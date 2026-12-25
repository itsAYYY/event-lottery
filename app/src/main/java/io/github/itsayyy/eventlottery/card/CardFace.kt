package io.github.itsayyy.eventlottery.card

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap

/** Everything printed on one event's card. */
@Immutable
data class CardFace(
    val name: String,
    /** How many people get in. It's the number in the card's corners. */
    val spots: Int,
    val picture: CardPicture,
    /** Turns the card to foil with this word on it. Null for someone who isn't in the draw. */
    val foil: FoilWord? = null,
)

/** What a foil card says. Joining isn't winning, so it never says more than what's true. */
enum class FoilWord { InDraw, Picked, Going }

@Immutable
sealed interface CardPicture {
    /** What an event shows until it has a poster: its name and date over a big cropped spade. */
    data class Spade(
        val day: String,
        val time: String,
        val position: SpadePosition,
    ) : CardPicture

    data class Poster(
        val image: ImageBitmap,
        val placement: PosterPlacement = PosterPlacement(),
        /** Fills the space around a poster that's smaller than the card. */
        val background: Color = Color.White,
        /** Uploaded posters start with the corners off, and the organizer can turn them on. */
        val corners: Boolean = false,
    ) : CardPicture
}

/** Where the big spade sits and how it leans, so cards without posters don't all look alike. */
enum class SpadePosition(
    internal val x: Float,
    internal val y: Float,
    internal val size: Float,
    internal val degrees: Float,
) {
    RightLeaningRight(x = 176f, y = 128f, size = 275f, degrees = 14f),
    LeftLeaningRight(x = 84f, y = 130f, size = 280f, degrees = 17f),
    LeftLeaningLeft(x = 78f, y = 150f, size = 285f, degrees = -15f),
    RightLeaningLeft(x = 178f, y = 150f, size = 280f, degrees = -17f),
    ;

    companion object {
        /** An event always gets the same position, so its card never changes between visits. */
        fun forEvent(eventId: String): SpadePosition = entries[eventId.hashCode().mod(entries.size)]
    }
}

internal val CardFace.showsCorners: Boolean
    get() = when (picture) {
        is CardPicture.Spade -> true
        is CardPicture.Poster -> picture.corners
    }
