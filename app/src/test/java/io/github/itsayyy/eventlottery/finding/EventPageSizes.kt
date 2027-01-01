package io.github.itsayyy.eventlottery.finding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import io.github.itsayyy.eventlottery.data.Comment
import io.github.itsayyy.eventlottery.data.Entry
import io.github.itsayyy.eventlottery.data.EntryStatus
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.saveScreenshot
import io.github.itsayyy.eventlottery.theme.EventLotteryTheme
import io.github.itsayyy.eventlottery.theme.Lottery
import java.time.Duration
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The event page with long words in it, on a small phone, a big phone and with the largest text. */
@RunWith(RobolectricTestRunner::class)
class EventPageSizes {
    @get:Rule
    val compose = createComposeRule()

    private val watercolour = openEvent().copy(
        name = "Watercolour painting for complete beginners",
        description = "Six evenings with paper and paint included. Bring an old shirt.",
        place = "Riverside Recreation and Community Centre",
        ownerName = "Riverside Recreation and Community Centre",
        priceCents = 12050,
        repeatsWeekly = true,
        spots = 120,
        waitingCount = 1248,
        needsLocation = true,
        registrationClosesAt = (noon + Duration.ofDays(12)).saved(),
    )
    private val closed = watercolour.copy(registrationClosesAt = noon.saved())
    private val drawn = closed.copy(drawnAt = noon.saved())
    private val waiting = Entry("ana", "swim")
    private val picked = waiting.copy(status = EntryStatus.SELECTED, selectedAt = noon.saved(), seenDrawAt = noon.saved())
    private val comments = listOf(
        Comment("1", "olga", "Riverside Recreation and Community Centre", "Yes, all of it is included.", createdAt = (noon - Duration.ofHours(5)).saved()),
        Comment("2", "mei", "Mei", "Do we need our own brushes, or is that part of the price too?", createdAt = (noon - Duration.ofHours(26)).saved()),
        Comment("3", "ravi", "Ravi", "Where do we park?", createdAt = (noon - Duration.ofHours(50)).saved()),
    )

    private var shown by mutableStateOf<@Composable () -> Unit>({})

    private fun page(event: Event, entry: Entry? = null, isOld: Boolean = false, me: String = "ana") =
        EventPageState(Live.Here(EventDetails(event, event.standingOf(me, entry, noon)), isOld), comments = Live.Here(comments))

    private fun save(name: String, content: @Composable () -> Unit) {
        shown = content
        compose.waitForIdle()
        compose.onRoot().saveScreenshot(name)
    }

    private fun savePage(name: String, state: EventPageState) =
        save(name) { key(name) { EventPage(state, noon, EventPageTaps({}, {}, {}, {}, {}, {})) } }

    private fun saveQuestion(name: String, question: Question) = save(name) {
        Box(Modifier.fillMaxSize().background(Lottery.colors.page), Alignment.BottomCenter) {
            Box(Modifier.background(Lottery.colors.raised)) {
                QuestionContent(question, "Riverside Recreation and Community Centre", "ana.osei@example.com", QuestionTaps({}, {}, {}, {}, {}, {}, {}))
            }
        }
    }

    private fun saveEverything(size: String) {
        compose.setContent { EventLotteryTheme(dark = false) { shown() } }
        savePage("$size-join", page(watercolour))
        repeat(2) {
            compose.onNode(hasScrollAction()).performTouchInput { swipeUp() }
            compose.waitForIdle()
            compose.onRoot().saveScreenshot("$size-join-scrolled-${it + 1}")
        }
        savePage("$size-soon", page(watercolour.copy(registrationOpensAt = (noon + Duration.ofDays(1)).saved())))
        savePage("$size-in-draw", page(watercolour, waiting))
        savePage("$size-picked", page(drawn, picked))
        savePage("$size-going", page(drawn, picked.copy(status = EntryStatus.ENROLLED)))
        savePage("$size-yours", page(watercolour, me = "olga"))
        savePage("$size-offline", page(watercolour, isOld = true))
        savePage("$size-problem", page(watercolour).copy(action = Action.CouldNotJoin(JoinResult.NoConnection)))
        savePage("$size-failed", EventPageState(Live.Failed(Problem.NoConnection)))
        Question.entries.forEach { saveQuestion("$size-question-${it.name}", it) }
    }

    @Test
    @Config(qualifiers = "w320dp-h568dp-xhdpi")
    fun onASmallPhone() = saveEverything("small")

    @Test
    @Config(qualifiers = "w480dp-h1040dp-xhdpi")
    fun onABigPhone() = saveEverything("big")

    @Test
    @Config(qualifiers = "w360dp-h740dp-xhdpi", fontScale = 2f)
    fun withTheLargestText() = saveEverything("text")
}
