package io.github.itsayyy.eventlottery.finding

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollToNode
import io.github.itsayyy.eventlottery.Phone
import io.github.itsayyy.eventlottery.assertTextFits
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.navigation.FloatingBar
import io.github.itsayyy.eventlottery.navigation.Tab
import io.github.itsayyy.eventlottery.saveScreenshot
import io.github.itsayyy.eventlottery.theme.EventLotteryTheme
import java.time.Duration
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.ParameterizedRobolectricTestRunner.Parameters

/** Mine at every moment, on a small phone, a big one, and with very large text. */
@RunWith(ParameterizedRobolectricTestRunner::class)
class MineOnEveryPhoneTest(private val phone: Phone) {
    @get:Rule(order = 0)
    val onThisPhone = phone.onThisPhone()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private val owner = Standing.Organizer(OrganizerRole.Owner, canTakeDown = true)
    private val helper = Standing.Organizer(OrganizerRole.CoOrganizer, canTakeDown = false)
    private val closed = openEvent().copy(registrationClosesAt = noon.saved(), waitingCount = 48)

    private fun card(name: String, standing: Standing, event: Event = openEvent()) = EventDetails(event.copy(id = name, name = name), standing)

    private val all = MyCards(
        joined = listOf(
            card("Balcony garden", Standing.ResultReady),
            card("Film night", Standing.Picked(noon + Duration.ofDays(4))),
            card("Watercolour painting for complete beginners", Standing.InDraw(canComeBack = true)),
            card("River run", Standing.NotPicked),
            card("Pottery class", Standing.Going),
        ),
        running = listOf(
            card("Plant swap", owner, closed),
            card("Board game night", owner, closed.copy(drawnAt = noon.saved(), takenSpots = 18)),
            card("Learn to knit", owner, openEvent().copy(waitingCount = 1248)),
            card("Supper club", helper),
        ),
        earlier = listOf(
            card("Morning yoga", Standing.Removed),
            card("Trivia night", Standing.GaveUpSpot(canUndo = false)),
            card("Night market", Standing.DidNotAnswer),
            card("Roller disco", Standing.CancelledByOrganizer),
        ),
    )

    private fun show(name: String, state: MineState, dark: Boolean = false) {
        compose.setContent {
            EventLotteryTheme(dark) {
                Box(Modifier.fillMaxSize()) {
                    MinePage(state, noon, MineTaps({}, {}, {}, {}, {}, {}), posterFor = { _, _ -> Live.Here(null) })
                    FloatingBar(Tab.Mine, {}, Modifier.align(Alignment.BottomCenter))
                }
            }
        }
        save(name)
    }

    private fun save(name: String) {
        compose.waitForIdle()
        compose.onRoot().saveScreenshot("$phone-mine-$name")
        compose.assertTextFits()
    }

    private fun scrollTo(text: String) = compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(text))

    @Test
    fun everyCard() {
        show("all", MineState(Live.Here(all)))
        scrollTo("Create an event")
        save("running")
        scrollTo("The organizer took back your spot")
        save("earlier")
    }

    @Test
    fun inDarkMode() = show("dark", MineState(Live.Here(all)), dark = true)

    @Test
    fun onlyWaiting() = show("waiting", MineState(Live.Here(all), onlyWaiting = true))

    @Test
    fun nothingWaiting() = show("none-waiting", MineState(Live.Here(all.copy(joined = emptyList())), onlyWaiting = true))

    @Test
    fun noCards() = show("empty", MineState(Live.Here(MyCards())))

    @Test
    fun savedEarlier() = show("old", MineState(Live.Here(all, isOld = true)))

    @Test
    fun loading() = show("loading", MineState())

    @Test
    fun noConnection() = show("offline", MineState(Live.Failed(Problem.NoConnection)))

    companion object {
        @JvmStatic
        @Parameters(name = "{0}")
        fun phones() = Phone.entries
    }
}
