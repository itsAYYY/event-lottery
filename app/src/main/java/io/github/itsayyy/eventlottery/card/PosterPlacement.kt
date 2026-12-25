package io.github.itsayyy.eventlottery.card

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * How the organizer placed their poster on the card.
 *
 * A [zoom] of 1 just fills the card. [x] and [y] move the poster away from the middle. They are in
 * card units (the card is 25.4 wide), so a placement looks the same at every card size.
 */
data class PosterPlacement(val zoom: Float = 1f, val x: Float = 0f, val y: Float = 0f)

/** Where the poster lands inside the card's picture area, in card units. */
data class PosterRect(val left: Float, val top: Float, val width: Float, val height: Float)

/** The card's picture area, inside the border. */
const val PICTURE_WIDTH = 23.4f
const val PICTURE_HEIGHT = 33.4f

/** The space between the two corners, so a poster this tall isn't covered by either. */
private const val HEIGHT_BETWEEN_CORNERS = 18.8f

const val LARGEST_ZOOM = 3f

/**
 * How far out the organizer can zoom: until the whole poster fits on the card, or between the
 * corners when those are on.
 */
fun smallestZoom(posterWidth: Float, posterHeight: Float, corners: Boolean): Float {
    val room = if (corners) HEIGHT_BETWEEN_CORNERS else PICTURE_HEIGHT
    return min(PICTURE_WIDTH / posterWidth, room / posterHeight) / fillScale(posterWidth, posterHeight)
}

/** Keeps a placement within its limits: a big poster leaves no gap, and a small one stays on the card. */
fun PosterPlacement.within(posterWidth: Float, posterHeight: Float, corners: Boolean): PosterPlacement {
    val zoom = zoom.coerceIn(smallestZoom(posterWidth, posterHeight, corners), LARGEST_ZOOM)
    val scale = fillScale(posterWidth, posterHeight) * zoom
    val roomX = abs(posterWidth * scale - PICTURE_WIDTH) / 2
    val roomY = abs(posterHeight * scale - PICTURE_HEIGHT) / 2
    return PosterPlacement(zoom, x.coerceIn(-roomX, roomX), y.coerceIn(-roomY, roomY))
}

/** Works out where a poster of this size is drawn. */
fun PosterPlacement.rectFor(posterWidth: Float, posterHeight: Float, corners: Boolean): PosterRect {
    val placed = within(posterWidth, posterHeight, corners)
    val scale = fillScale(posterWidth, posterHeight) * placed.zoom
    val width = posterWidth * scale
    val height = posterHeight * scale
    return PosterRect(
        left = (PICTURE_WIDTH - width) / 2 + placed.x,
        top = (PICTURE_HEIGHT - height) / 2 + placed.y,
        width = width,
        height = height,
    )
}

private fun fillScale(posterWidth: Float, posterHeight: Float) =
    max(PICTURE_WIDTH / posterWidth, PICTURE_HEIGHT / posterHeight)
