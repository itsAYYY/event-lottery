package io.github.itsayyy.eventlottery.finding

import io.github.itsayyy.eventlottery.data.Event
import org.junit.Assert.assertEquals
import org.junit.Test

class SearchTest {
    private val swim = openEvent("swim").copy(name = "Learn to swim", description = "Six lessons for adults.")
    private val cafe = openEvent("cafe").copy(name = "Café concert", description = "Jazz and cake.", place = "The Lister", ownerName = "Ravi")
    private val cakes = openEvent("cakes").copy(name = "Cake decorating", description = "Bring an apron.", place = "Old Strathcona")

    private fun found(typed: String, vararg events: Event = arrayOf(swim, cafe, cakes)) =
        events.map { ListedEvent(it, isInDraw = false) }.matching(typed).map { it.event.id }

    @Test
    fun findsWordsInTheNameDescriptionPlaceAndOrganizer() {
        assertEquals(listOf("swim"), found("learn"))
        assertEquals(listOf("swim"), found("lessons"))
        assertEquals(listOf("cafe"), found("lister"))
        assertEquals(listOf("cafe"), found("ravi"))
    }

    @Test
    fun ignoresCapitalsAndAccents() {
        assertEquals(listOf("cafe"), found("CAFE"))
        assertEquals(listOf("cafe"), found("café"))
        assertEquals(listOf("resume"), found("resume", openEvent("resume").copy(name = "Résumé help")))
    }

    @Test
    fun findsPartOfAWordWhileSomeoneIsStillTyping() = assertEquals(listOf("swim"), found("swi"))

    @Test
    fun everyWordHasToMatchInAnyOrder() {
        assertEquals(listOf("swim"), found("swim adults"))
        assertEquals(emptyList<String>(), found("swim jazz"))
    }

    @Test
    fun eventsThatMatchByNameComeFirst() = assertEquals(listOf("cakes", "cafe"), found("cake"))

    @Test
    fun matchesKeepTheirOrderOtherwise() = assertEquals(listOf("swim", "cafe", "cakes"), found("e"))

    @Test
    fun anEmptySearchShowsEverything() {
        assertEquals(listOf("swim", "cafe", "cakes"), found(""))
        assertEquals(listOf("swim", "cafe", "cakes"), found("   "))
    }

    @Test
    fun extraSpacesDoNotMatter() = assertEquals(listOf("swim"), found("  swim   adults "))

    @Test
    fun wordsDoNotMatchAcrossTwoFields() =
        assertEquals(emptyList<String>(), found("swimsix", openEvent().copy(name = "Swim", description = "Six lessons")))
}
