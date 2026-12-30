package io.github.itsayyy.eventlottery.alerts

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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import io.github.itsayyy.eventlottery.card.FoilWord
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.Problem
import io.github.itsayyy.eventlottery.finding.noon
import io.github.itsayyy.eventlottery.finding.openEvent
import io.github.itsayyy.eventlottery.finding.saved
import io.github.itsayyy.eventlottery.navigation.FloatingBar
import io.github.itsayyy.eventlottery.navigation.Tab
import io.github.itsayyy.eventlottery.saveScreenshot
import io.github.itsayyy.eventlottery.theme.EventLotteryTheme
import io.github.itsayyy.eventlottery.theme.Lottery
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.flow.flowOf
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The list of alerts at every moment, on a normal phone, a small one, a big one, and with the largest text. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w412dp-h915dp-xhdpi")
class AlertsScreenshots {
    @get:Rule
    val compose = createComposeRule()

    private val dueSoon: Instant = noon + Duration.ofHours(23)
    private val due: Instant = noon + Duration.ofDays(3)

    private fun event(id: String, name: String, owner: String = "Riverside Rec Centre") =
        openEvent(id).copy(name = name, ownerName = owner, waitingCount = 48, startsAt = (noon + Duration.ofDays(12)).saved())

    private fun row(event: Event, news: News, hoursAgo: Long, foil: FoilWord? = null, isNew: Boolean = false) =
        AlertRow("${event.id} ${news::class.simpleName}", news, event.id, event.name, event, foil, noon - Duration.ofHours(hoursAgo), isNew)

    private fun suggestion(nudge: Nudge) = nudge.asRow(ZoneOffset.UTC)

    private val garden = event("garden", "Balcony garden")
    private val club = event("club", "Chess club", owner = "Priya Raman")
    private val swap = event("swap", "Book swap")
    private val supper = event("supper", "Supper club", owner = "Maya Chen")
    private val games = event("games", "Board game night")
    private val film = event("film", "Beginner watercolour workshop", owner = "Oak Hall")

    private val waiting = listOf(
        row(garden, News.ResultReady(due, isLastDay = false), hoursAgo = 0, isNew = true),
        row(club, News.Invited(byOwner = true), hoursAgo = 1, isNew = true),
        row(swap, News.AskedToHelp(HelpResult.LeavesDraw), hoursAgo = 3, FoilWord.InDraw),
        row(supper, News.AskedToTakeOver(dueSoon), hoursAgo = 5),
        row(film, News.Picked(dueSoon, isLastDay = true), hoursAgo = 20, FoilWord.Picked, isNew = true),
    )
    private val suggestions = listOf(
        suggestion(Nudge.DrawNames(games, people = 48)),
        suggestion(Nudge.Tomorrow(film, going = 18, LocalDate.of(2027, 1, 9))),
        suggestion(Nudge.NotAnswered(swap, people = 3, deadline = dueSoon)),
    )
    private val earlier = listOf(
        row(club, News.InDraw, hoursAgo = 26, FoilWord.InDraw),
        row(garden, News.Going, hoursAgo = 30, FoilWord.Going),
        row(swap, News.NotPicked, hoursAgo = 50, FoilWord.InDraw),
        row(supper, News.SaidNo(toHelping = true, canUndo = true), hoursAgo = 60),
        row(games, News.Message("We're meeting at the south gate, because the north one is locked."), hoursAgo = 70),
        row(film, News.EventRemoved("The room flooded. Sorry, everyone."), hoursAgo = 96),
        row(swap, News.InviteOver, hoursAgo = 120).copy(event = null),
    )
    private val everything = AlertsList(waiting, suggestions, earlier)

    private var shown by mutableStateOf<@Composable () -> Unit>({})
    private var dark by mutableStateOf(false)
    private var isStarted = false

    private fun save(name: String, content: @Composable () -> Unit) {
        shown = { key(name) { content() } }
        if (!isStarted) compose.setContent { EventLotteryTheme(dark) { shown() } }
        isStarted = true
        compose.waitForIdle()
        compose.onRoot().saveScreenshot(name)
    }

    private fun savePage(name: String, list: Live<AlertsList>, isOnHere: Boolean = true, note: Note? = null) = save(name) {
        Box(Modifier.fillMaxSize()) {
            AlertsPage(AlertsState(list, Doing(note = note)), noon, isOnHere, { flowOf() }, AlertsTaps({}, {}, {}, {}, {}, { _, _ -> }, {}, {}))
            FloatingBar(Tab.Alerts, {}, Modifier.align(Alignment.BottomCenter))
        }
    }

    private fun saveSheet(name: String, content: @Composable () -> Unit) = save(name) {
        Box(Modifier.fillMaxSize().background(Lottery.colors.page), Alignment.BottomCenter) {
            Box(Modifier.background(Lottery.colors.raised)) { content() }
        }
    }

    private fun saveScrolled(name: String, times: Int) = repeat(times) {
        compose.onNode(hasScrollAction()).performTouchInput { swipeUp(startY = height * 0.8f, endY = height * 0.2f) }
        compose.waitForIdle()
        compose.onRoot().saveScreenshot("$name-${it + 1}")
    }

    @Test
    fun aFewAlerts() {
        savePage("alerts-list", Live.Here(everything))
        saveScrolled("alerts-list", times = 4)
    }

    @Test
    fun inDarkMode() {
        dark = true
        savePage("alerts-dark", Live.Here(everything), isOnHere = false)
        saveScrolled("alerts-dark", times = 2)
    }

    @Test
    fun everyOtherMoment() {
        savePage("alerts-loading", Live.Loading)
        savePage("alerts-failed", Live.Failed(Problem.NoConnection))
        savePage("alerts-none", Live.Here(AlertsList(emptyList(), emptyList(), emptyList())))
        savePage("alerts-offline", Live.Here(everything, isOld = true))
        savePage("alerts-off", Live.Here(everything), isOnHere = false)
        savePage("alerts-removed", Live.Here(everything.copy(earlier = emptyList())), note = Note.Removed(several = true))
    }

    @Test
    fun slidingOneAway() {
        savePage("alerts-slide", Live.Here(AlertsList(emptyList(), emptyList(), earlier)))
        val row = compose.onNodeWithText("You're going")
        fun drag(by: Float, name: String) {
            row.performTouchInput { moveBy(Offset(by * density, 0f), delayMillis = 100) }
            compose.waitForIdle()
            compose.onRoot().saveScreenshot(name)
        }
        row.performTouchInput { down(center) }
        drag(-60f, "alerts-slide-a-bit")
        drag(-60f, "alerts-slide-short")
        drag(-120f, "alerts-slide-far")
    }

    private fun saveEverything(size: String) {
        savePage("$size-alerts", Live.Here(everything))
        saveScrolled("$size-alerts", times = 7)
        savePage("$size-alerts-failed", Live.Failed(Problem.NoConnection))
        savePage("$size-alerts-none", Live.Here(AlertsList(emptyList(), emptyList(), emptyList())))
        savePage("$size-alerts-off", Live.Here(everything), isOnHere = false, note = Note.Removed(several = true))
        saveSheet("$size-alerts-settings") { AlertSettingsContent(isOn = true, {}, {}) }
        saveSheet("$size-alerts-leave") { AlertQuestionContent(AlertQuestion.LeaveDraw(waiting[2], HelpResult.LeavesUnseenResult), {}, {}) }
        saveSheet("$size-alerts-refuse") { AlertQuestionContent(AlertQuestion.RefuseEvent(waiting[3]), {}, {}) }
    }

    @Test
    fun onANormalPhone() = saveEverything("normal")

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
