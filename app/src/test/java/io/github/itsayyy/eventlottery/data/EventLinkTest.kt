package io.github.itsayyy.eventlottery.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EventLinkTest {
    @Test
    fun aScannedLinkLeadsBackToItsEvent() =
        assertEquals("Xk29fLq0aBcDeFgHiJkL", eventIdIn(eventLink("Xk29fLq0aBcDeFgHiJkL")))

    @Test
    fun linksOnPaperKeepWorking() =
        assertEquals("swim", eventIdIn("eventlottery://event/swim"))

    @Test
    fun spacesAroundALinkAreIgnored() = assertEquals("swim", eventIdIn(" eventlottery://event/swim\n"))

    @Test
    fun otherCodesAreNotEvents() {
        assertNull(eventIdIn("https://example.com/event/swim"))
        assertNull(eventIdIn("swim"))
        assertNull(eventIdIn(""))
    }

    @Test
    fun aLinkWithoutAnEventIsNotAnEvent() = assertNull(eventIdIn("eventlottery://event/"))

    @Test
    fun aLinkCannotPointSomewhereElseInTheDatabase() =
        assertNull(eventIdIn("eventlottery://event/swim/entries/ana"))
}
