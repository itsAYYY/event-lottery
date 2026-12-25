package io.github.itsayyy.eventlottery.card

import org.junit.Assert.assertEquals
import org.junit.Test

class PosterPlacementTest {
    @Test
    fun newPosterFillsTheCard() {
        val rect = PosterPlacement().rectFor(1600f, 900f, corners = false)
        assertEquals(PICTURE_HEIGHT, rect.height, 0.001f)
        assertEquals(0f, rect.top, 0.001f)
        assertEquals((PICTURE_WIDTH - rect.width) / 2, rect.left, 0.001f)
    }

    @Test
    fun zoomedOutWithoutCornersTheWholePosterFits() {
        val rect = PosterPlacement(zoom = 0f).rectFor(1600f, 900f, corners = false)
        assertEquals(PICTURE_WIDTH, rect.width, 0.001f)
        assertEquals(0f, rect.left, 0.001f)
    }

    @Test
    fun zoomedOutWithCornersATallPosterFitsBetweenThem() {
        val rect = PosterPlacement(zoom = 0f).rectFor(850f, 1100f, corners = true)
        assertEquals(18.8f, rect.height, 0.001f)
    }

    @Test
    fun aBigPosterCannotBeDraggedUntilItLeavesAGap() {
        val rect = PosterPlacement(zoom = 2f, x = 500f, y = -500f).rectFor(1000f, 1000f, corners = false)
        assertEquals(0f, rect.left, 0.001f)
        assertEquals(PICTURE_HEIGHT, rect.top + rect.height, 0.001f)
    }

    @Test
    fun aSmallPosterCannotBeDraggedOffTheCard() {
        val rect = PosterPlacement(zoom = 0f, y = 500f).rectFor(1600f, 900f, corners = false)
        assertEquals(PICTURE_HEIGHT, rect.top + rect.height, 0.001f)
    }

    @Test
    fun zoomStopsAtTheLargest() {
        assertEquals(3f, PosterPlacement(zoom = 9f).within(1000f, 1000f, corners = false).zoom, 0f)
    }

    @Test
    fun turningCornersOnMakesRoomForAPosterThatNoLongerFits() {
        val fitted = PosterPlacement(zoom = 0f).within(850f, 1100f, corners = false)
        val withCorners = smallestZoom(850f, 1100f, corners = true)
        assertEquals(true, withCorners < fitted.zoom)
    }
}
