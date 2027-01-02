package io.github.itsayyy.eventlottery.draw

import com.google.firebase.firestore.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Test

class JoinGroupsTest {
    private val library = entryOf("Ana").copy(location = GeoPoint(53.5230, -113.5260))
    private val nextDoor = entryOf("Ben").copy(location = GeoPoint(53.5240, -113.5250))
    private val calgary = entryOf("Cara").copy(location = GeoPoint(51.0450, -114.0720))

    private fun List<JoinGroup>.names() = map { group -> group.people.map { it.name } }

    @Test
    fun peopleWhoAreCloseTogetherShareASpade() =
        assertEquals(listOf(listOf("Ana", "Ben"), listOf("Cara")), groupsOf(listOf(library, nextDoor, calgary), zoom = 10f).names())

    @Test
    fun zoomingInTakesThemApart() =
        assertEquals(listOf(listOf("Ana"), listOf("Ben"), listOf("Cara")), groupsOf(listOf(library, nextDoor, calgary), zoom = 18f).names())

    @Test
    fun zoomingOutPutsEveryoneTogether() =
        assertEquals(1, groupsOf(listOf(library, nextDoor, calgary), zoom = 2f).size)

    @Test
    fun aGroupIsInTheMiddleOfItsPeople() {
        val group = groupsOf(listOf(library, nextDoor), zoom = 10f).single()
        assertEquals(53.5235, group.latitude, 0.00001)
        assertEquals(-113.5255, group.longitude, 0.00001)
    }

    @Test
    fun someoneWithoutALocationIsNotOnTheMap() = assertEquals(emptyList<JoinGroup>(), groupsOf(listOf(entryOf("Dev")), zoom = 10f))
}
