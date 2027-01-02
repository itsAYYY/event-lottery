package io.github.itsayyy.eventlottery.finding

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import io.github.itsayyy.eventlottery.Phone
import io.github.itsayyy.eventlottery.assertTextFits
import io.github.itsayyy.eventlottery.check
import io.github.itsayyy.eventlottery.checkToTheEnd
import io.github.itsayyy.eventlottery.data.Event
import java.time.DayOfWeek
import java.time.Duration
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.ParameterizedRobolectricTestRunner.Parameters

/** Search at every moment, on a small phone, a big one, and with very large text. */
@RunWith(ParameterizedRobolectricTestRunner::class)
class SearchOnEveryPhoneTest(private val phone: Phone) {
    @get:Rule(order = 0)
    val onThisPhone = phone.onThisPhone()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private fun found(name: String, change: Event.() -> Event = { this }) =
        ListedEvent(openEvent().copy(id = name, name = name).change(), isInDraw = false)

    private val events = listOf(
        found("Balcony garden").copy(isInDraw = true),
        found("Learn to swim") { copy(repeatsWeekly = true) },
        found("Watercolour painting for complete beginners"),
        found("Salsa basics") { copy(waitingListLimit = 5, waitingCount = 5) },
        found("Candle making") { copy(registrationOpensAt = (noon + Duration.ofDays(2)).saved()) },
        found("Film night").copy(role = OrganizerRole.Owner),
    )

    private fun page(state: SearchState): @Composable () -> Unit = {
        SearchPage(state, noon, SearchTaps({}, {}, {}, {}, {}, {}), posterFor = { _, _ -> Live.Here(null) })
    }

    private fun show(name: String, state: SearchState, dark: Boolean = false) = compose.check(phone, "search-$name", dark, page(state))

    @Test
    fun everyEvent() {
        compose.checkToTheEnd(phone, "search-all", content = page(SearchState(Live.Here(events))))
        compose.assertTextFits()
    }

    @Test
    fun narrowedDown() =
        show("typed", SearchState(Live.Here(events.take(2)), "oak hall", Filters(setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY), stillHasRoom = true)))

    @Test
    fun inDarkMode() = show("dark", SearchState(Live.Here(events), "oak hall", Filters(setOf(DayOfWeek.WEDNESDAY))), dark = true)

    @Test
    fun nothingFits() = show("none", SearchState(Live.Here(emptyList()), "tennis", Filters(stillHasRoom = true)))

    @Test
    fun noEvents() = show("empty", SearchState(Live.Here(emptyList())))

    @Test
    fun savedEarlier() = show("old", SearchState(Live.Here(events, isOld = true)))

    @Test
    fun loading() = show("loading", SearchState())

    @Test
    fun noConnection() = show("offline", SearchState(Live.Failed(Problem.NoConnection)))

    companion object {
        @JvmStatic
        @Parameters(name = "{0}")
        fun phones() = Phone.entries
    }
}
