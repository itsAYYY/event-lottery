package io.github.itsayyy.eventlottery.draw

import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import io.github.itsayyy.eventlottery.Phone
import io.github.itsayyy.eventlottery.assertTextFits
import io.github.itsayyy.eventlottery.data.CancelledBy
import io.github.itsayyy.eventlottery.data.Entry
import io.github.itsayyy.eventlottery.data.EntryStatus
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.Problem
import io.github.itsayyy.eventlottery.finding.noon
import io.github.itsayyy.eventlottery.finding.openEvent
import io.github.itsayyy.eventlottery.finding.saved
import io.github.itsayyy.eventlottery.saveAllWindows
import io.github.itsayyy.eventlottery.saveScreenshot
import io.github.itsayyy.eventlottery.theme.EventLotteryTheme
import java.time.Duration
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.ParameterizedRobolectricTestRunner.Parameters

/** The four lists at every moment, on a small phone, a big one, and with very large text. */
@RunWith(ParameterizedRobolectricTestRunner::class)
class PeopleOnEveryPhoneTest(private val phone: Phone) {
    @get:Rule(order = 0)
    val onThisPhone = phone.onThisPhone()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private val drawn = openEvent().copy(registrationClosesAt = noon.saved(), needsLocation = true, drawnAt = noon.saved(), takenSpots = 17)

    private fun someone(name: String, status: EntryStatus = EntryStatus.WAITING, by: CancelledBy? = null) = Entry(
        userId = name,
        eventId = "swim",
        name = name,
        email = name.lowercase().replace(Regex("[^a-z]+"), ".") + "@example.com",
        status = status,
        selectedAt = (noon - Duration.ofDays(1)).saved(),
        cancelledBy = by,
    )

    private val everyone = EventPeople(
        waiting = listOf("Amara Osei", "Daniel Kowalski", "", "Mei-Ling Tran", "Maximiliana Papadopoulos-Montgomery", "Priya Raman").map { someone(it) },
        selected = listOf("Zoe Abbott", "Ben Castillo", "Maximiliana Montgomery", "Elena Greco").map { someone(it, EntryStatus.SELECTED) },
        enrolled = listOf("Grace Hollis", "Hana Jovic", "Isaac Kim").map { someone(it, EntryStatus.ENROLLED) },
        cancelled = listOf(
            someone("Ivan Orlov", EntryStatus.CANCELLED, CancelledBy.ENTRANT),
            someone("Jada Morris", EntryStatus.CANCELLED, CancelledBy.NO_ANSWER),
            someone("Quinn Talbot", EntryStatus.CANCELLED, CancelledBy.ORGANIZER),
        ),
    )

    private fun show(live: Live<EventWithPeople?>, dark: Boolean = false) =
        compose.setContent { EventLotteryTheme(dark) { PeoplePage(PeopleState(live), PeopleTaps({}, {}, {}, {}, {}, {}, {})) } }

    private fun here(people: EventPeople = everyone, isOld: Boolean = false) = Live.Here(EventWithPeople(drawn, people, noon), isOld)

    private fun open(tab: String) = compose.onNode(hasText(tab) and isSelectable()).performClick()

    private fun save(name: String) {
        compose.waitForIdle()
        compose.onRoot().saveScreenshot("$phone-people-$name")
        compose.assertTextFits()
    }

    @Test
    fun everyList() {
        show(here())
        save("selected")
        open("Waiting")
        save("waiting")
        open("Enrolled")
        save("enrolled")
        open("Cancelled")
        save("cancelled")
    }

    @Test
    fun inDarkMode() {
        show(here(), dark = true)
        save("dark")
    }

    @Test
    fun takingBackASpot() {
        show(here())
        compose.onAllNodesWithText("Take back").onFirst().performClick()
        compose.waitForIdle()
        compose.saveAllWindows("$phone-people-take-back")
    }

    @Test
    fun whileJoiningIsOpen() {
        show(Live.Here(EventWithPeople(openEvent(), EventPeople(waiting = everyone.waiting), noon)))
        save("early")
    }

    @Test
    fun nobody() {
        show(here(EventPeople()))
        open("Enrolled")
        save("nobody")
    }

    @Test
    fun savedEarlier() {
        show(here(isOld = true))
        save("old")
    }

    @Test
    fun loading() {
        show(Live.Loading)
        save("loading")
    }

    @Test
    fun noConnection() {
        show(Live.Failed(Problem.NoConnection))
        save("offline")
    }

    companion object {
        @JvmStatic
        @Parameters(name = "{0}")
        fun phones() = Phone.entries
    }
}
