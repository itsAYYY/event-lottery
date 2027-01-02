package io.github.itsayyy.eventlottery.finding

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import com.google.firebase.firestore.Blob
import io.github.itsayyy.eventlottery.data.CancelledBy
import io.github.itsayyy.eventlottery.data.Comment
import io.github.itsayyy.eventlottery.data.Entry
import io.github.itsayyy.eventlottery.data.EntryStatus
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.data.Poster
import io.github.itsayyy.eventlottery.saveScreenshot
import io.github.itsayyy.eventlottery.theme.EventLotteryTheme
import io.github.itsayyy.eventlottery.theme.Lottery
import java.io.ByteArrayOutputStream
import java.time.Duration
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Pictures of the event page at every moment. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w412dp-h915dp-xhdpi")
class EventPageScreenshots {
    @get:Rule
    val compose = createComposeRule()

    private val swim = openEvent().copy(
        description = "Six lessons for adults who never learned. The water is warm and nobody watches from the side.",
        priceCents = 1500,
        repeatsWeekly = true,
        waitingCount = 48,
        registrationClosesAt = (noon + Duration.ofDays(2)).saved(),
    )
    private val closed = swim.copy(registrationClosesAt = noon.saved())
    private val drawn = closed.copy(drawnAt = noon.saved(), takenSpots = 19)
    private val waiting = Entry("ana", "swim")
    private val picked = waiting.copy(status = EntryStatus.SELECTED, selectedAt = noon.saved(), seenDrawAt = noon.saved())

    private fun save(name: String, state: EventPageState, dark: Boolean = false) = show(name, dark) {
        EventPage(state, noon, EventPageTaps({}, {}, {}, {}, {}, {}))
    }

    private fun save(name: String, event: Event, entry: Entry? = null, isOld: Boolean = false, me: String = "ana", dark: Boolean = false) {
        val details = EventDetails(event, event.standingOf(me, entry, noon))
        save(name, EventPageState(Live.Here(details, isOld)), dark)
    }

    private fun show(name: String, dark: Boolean = false, content: @Composable () -> Unit) {
        compose.setContent { EventLotteryTheme(dark, content) }
        compose.onRoot().saveScreenshot(name)
    }

    @Test
    fun youCanJoin() = save("event-join", swim)

    @Test
    fun youCanJoinInDarkMode() = save("event-join-dark", swim, dark = true)

    @Test
    fun inTheDraw() = save("event-in-draw", swim, waiting)

    @Test
    fun notOpenYet() = save("event-soon", swim.copy(registrationOpensAt = (noon + Duration.ofDays(1)).saved()))

    @Test
    fun full() = save("event-full", swim.copy(waitingListLimit = 48, needsLocation = true))

    @Test
    fun resultReady() = save("event-result-ready", drawn.copy(drawnFrom = 52, drawnNames = 14), picked.copy(seenDrawAt = null))

    @Test
    fun picked() = save("event-picked", drawn, picked)

    @Test
    fun pickedInDarkMode() = save("event-picked-dark", drawn, picked, dark = true)

    @Test
    fun going() = save("event-going", drawn, picked.copy(status = EntryStatus.ENROLLED))

    @Test
    fun gaveUp() = save("event-gave-up", drawn, picked.copy(status = EntryStatus.CANCELLED, cancelledBy = CancelledBy.ENTRANT))

    @Test
    fun notPicked() = save("event-not-picked", drawn, waiting)

    @Test
    fun yourOwn() = save("event-yours", swim, me = "olga")

    @Test
    fun removed() = save("event-removed", swim.copy(removed = true), waiting)

    @Test
    fun noConnection() = save("event-offline", swim, isOld = true)

    @Test
    fun joiningDidNotWork() {
        val details = EventDetails(swim, swim.standingOf("ana", null, noon))
        save("event-problem", EventPageState(Live.Here(details), Action.CouldNotJoin(JoinResult.NoConnection)))
    }

    @Test
    fun loading() = save("event-loading", EventPageState())

    @Test
    fun willNotLoad() = save("event-failed", EventPageState(Live.Failed(Problem.NoConnection)))

    @Test
    fun noEvent() = save("event-none", EventPageState(Live.Here(null)))

    /** What the page looks like while the card slams, in milliseconds after joining. */
    @Test
    fun framesOfTheSlam() {
        var state by mutableStateOf(EventPageState(Live.Here(EventDetails(swim, swim.standingOf("ana", null, noon)))))
        compose.setContent {
            EventLotteryTheme(dark = false) { EventPage(state, noon, EventPageTaps({}, {}, {}, {}, {}, {}), chooseSlam = { Slam.Grand }) }
        }
        compose.mainClock.autoAdvance = false
        state = EventPageState(Live.Here(EventDetails(swim, swim.standingOf("ana", waiting, noon))))
        var passed = 0
        for (moment in listOf(150, 300, 550, 720, 800, 1000, 1300)) {
            compose.mainClock.advanceTimeBy((moment - passed).toLong())
            passed = moment
            compose.onRoot().saveScreenshot("slam-$moment")
        }
    }

    @Test
    @Config(qualifiers = "w412dp-h1500dp-xhdpi")
    fun comments() {
        fun comment(name: String, text: String, hoursAgo: Long) =
            Comment(name, name, name, text, createdAt = (noon - Duration.ofHours(hoursAgo)).saved())
        val all = listOf(comment("Olga", "They do.", 5), comment("Ravi", "Do beginners get their own lane?", 26), comment("Mei", "Where do we park?", 50))
        val details = EventDetails(swim, swim.standingOf("ana", null, noon))
        save("event-comments", EventPageState(Live.Here(details), comments = Live.Here(all)))
    }

    @Test
    fun wholePosterWide() = savePoster("event-poster-wide", width = 1600, height = 900, entry = null)

    @Test
    fun wholePosterTall() = savePoster("event-poster-tall", width = 850, height = 1100, entry = waiting)

    private fun savePoster(name: String, width: Int, height: Int, entry: Entry?) {
        val picture = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFFE8502A.toInt()) }
        val file = ByteArrayOutputStream().also { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        val event = swim.copy(hasPoster = true)
        val details = EventDetails(event, event.standingOf("ana", entry, noon), Poster("swim", image = Blob.fromBytes(file)))
        compose.setContent {
            EventLotteryTheme(dark = false) { EventPage(EventPageState(Live.Here(details)), noon, EventPageTaps({}, {}, {}, {}, {}, {})) }
        }
        // The poster is unpacked in the background.
        compose.waitUntil(10_000) { compose.onAllNodesWithText("Riverside Rec Centre").fetchSemanticsNodes().isNotEmpty() }
        compose.waitForIdle()
        compose.onRoot().saveScreenshot(name)
    }

    @Test
    fun askingForALocation() = saveQuestion("question-location", Question.ShareLocation)

    @Test
    fun askingForAnAccount() = saveQuestion("question-account", Question.NeedsAccount, dark = true)

    private fun saveQuestion(name: String, question: Question, dark: Boolean = false) = show(name, dark) {
        Box(Modifier.background(Lottery.colors.raised)) {
            QuestionContent(question, "Olga", "ana@example.com", QuestionTaps({}, {}, {}, {}, {}, {}, {}))
        }
    }
}
