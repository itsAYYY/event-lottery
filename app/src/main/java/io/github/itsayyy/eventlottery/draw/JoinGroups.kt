package io.github.itsayyy.eventlottery.draw

import io.github.itsayyy.eventlottery.data.Entry
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.tan

/** People who joined so close together that their spades would cover each other. */
internal data class JoinGroup(val people: List<Entry>) {
    /** In the middle of them. Everyone in here has a location. */
    val latitude: Double = people.mapNotNull { it.location?.latitude }.average()
    val longitude: Double = people.mapNotNull { it.location?.longitude }.average()
}

/**
 * Puts people together who are less than [CLOSE] apart on the screen. Zooming in gives them more room, so groups come
 * apart until everyone has their own spade.
 */
internal fun groupsOf(people: List<Entry>, zoom: Float): List<JoinGroup> {
    val groups = mutableListOf<Pair<ScreenPlace, MutableList<Entry>>>()
    people.forEach { entry ->
        val at = entry.placeAt(zoom) ?: return@forEach
        val close = groups.firstOrNull { (place, _) -> hypot(place.x - at.x, place.y - at.y) < CLOSE }
        if (close != null) close.second += entry else groups += at to mutableListOf(entry)
    }
    return groups.map { (_, together) -> JoinGroup(together) }
}

private class ScreenPlace(val x: Double, val y: Double)

/**
 * Where someone is on Google's map, in dp from its corner. The whole world is 256 dp wide at zoom 0, and twice as wide
 * with every step. https://developers.google.com/maps/documentation/javascript/coordinates explains the formula.
 */
private fun Entry.placeAt(zoom: Float): ScreenPlace? {
    val place = location ?: return null
    val world = 256 * 2.0.pow(zoom.toDouble())
    val latitude = place.latitude.coerceIn(-85.0, 85.0) * PI / 180
    return ScreenPlace(
        x = (place.longitude + 180) / 360 * world,
        y = (1 - ln(tan(latitude) + 1 / cos(latitude)) / PI) / 2 * world,
    )
}

private const val CLOSE = 44.0
