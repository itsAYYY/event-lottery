package io.github.itsayyy.eventlottery.finding

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.rememberNavController
import io.github.itsayyy.eventlottery.card.CardPicture
import io.github.itsayyy.eventlottery.navigation.FloatingBar
import io.github.itsayyy.eventlottery.navigation.Tab
import io.github.itsayyy.eventlottery.parts.BottomMessageArea
import io.github.itsayyy.eventlottery.parts.BottomMessages
import io.github.itsayyy.eventlottery.parts.LocalBottomMessages
import io.github.itsayyy.eventlottery.profile.FirstOpenSheet
import io.github.itsayyy.eventlottery.saveAllWindows
import io.github.itsayyy.eventlottery.saveScreenshot
import io.github.itsayyy.eventlottery.theme.EventLotteryTheme
import java.time.Duration
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Pictures of the events list at every moment, on phones of different sizes. */
@RunWith(RobolectricTestRunner::class)
class WhatsOnScreenshots {
    @get:Rule
    val compose = createComposeRule()

    private val names = listOf(
        "Balcony garden", "Learn to swim", "Watercolour painting for complete beginners", "Roller disco", "Film night", "Kite day",
        "Pottery class", "Trivia night", "River run", "Night market", "Beginner watercolour workshop", "Book swap",
    )
    private val all = names.mapIndexed { index, name ->
        val event = openEvent("event-$index").copy(
            name = name,
            spots = listOf(14, 20, 120, 60)[index % 4],
            waitingCount = listOf(52, 48, 1248, 112)[index % 4],
            startsAt = (noon + Duration.ofDays(9L + index)).saved(),
            repeatsWeekly = index % 3 == 1,
            registrationClosesAt = (noon + Duration.ofDays(index + 1L)).saved(),
            hasPoster = index % 3 == 0,
        )
        ListedEvent(event, isInDraw = index == 0 || index == 7, role = OrganizerRole.Owner.takeIf { index == 8 })
    }

    private val poster = Bitmap.createBitmap(500, 700, Bitmap.Config.ARGB_8888).also {
        val sky = LinearGradient(0f, 0f, 0f, 700f, 0xFF8FD3F4.toInt(), 0xFFE8502A.toInt(), Shader.TileMode.CLAMP)
        Canvas(it).drawPaint(Paint().apply { shader = sky })
    }.asImageBitmap()

    private var shown by mutableStateOf("" to WhatsOnState())
    private var dark by mutableStateOf(false)

    private fun open() = compose.setContent {
        EventLotteryTheme(dark) {
            key(shown.first) {
                Box(Modifier.fillMaxSize()) {
                    val taps = WhatsOnTaps({}, {}, {}, {}, {}, {}, {}, {}, {})
                    WhatsOnPage(shown.second, noon, taps, posterFor = { _, _ -> Live.Here(CardPicture.Poster(poster, background = Color.White)) }, chooseSlam = { Slam.Grand })
                    if ("message" in shown.first) {
                        val messages = remember { BottomMessages().apply { show("Your unfinished event is gone.", "Undo") } }
                        CompositionLocalProvider(LocalBottomMessages provides messages) {
                            BottomMessageArea(Modifier.align(Alignment.BottomCenter).padding(bottom = 86.dp))
                        }
                    }
                    FloatingBar(Tab.WhatsOn, {}, Modifier.align(Alignment.BottomCenter))
                    if ("first-open" in shown.first) FirstOpenSheet(rememberNavController())
                }
            }
        }
    }

    private fun save(name: String, state: WhatsOnState) {
        shown = name to state
        // Notices the change first, so the time below counts from there.
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(700)
        compose.saveAllWindows(name)
    }

    private fun saveEverything(size: String) {
        open()
        val list = WhatsOnState(Live.Here(all))
        save("$size-list", list)
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Create an event"))
        compose.onRoot().saveScreenshot("$size-list-end")
        save("$size-list-joined", WhatsOnState(Live.Here(all.mapIndexed { i, it -> it.copy(isInDraw = i != 1).takeIf { i < 2 } ?: it.copy(isInDraw = true) })))
        save("$size-list-long-name", WhatsOnState(Live.Here(all.drop(2))))
        save("$size-list-unfinished", list.copy(hasUnfinishedEvent = true))
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("More events"))
        compose.onRoot().saveScreenshot("$size-list-unfinished-scrolled")
        save("$size-list-offline", WhatsOnState(Live.Here(all, isOld = true)))
        save("$size-list-loading", WhatsOnState())
        save("$size-list-nothing", WhatsOnState(Live.Here(emptyList())))
        save("$size-list-failed", WhatsOnState(Live.Failed(Problem.SomethingElse)))
        save("$size-list-no-connection", WhatsOnState(Live.Failed(Problem.NoConnection)))
        save("$size-list-message", list)
        saveFirstOpen(size, list)
    }

    /** The question about an account is a sheet over the list, in a window of its own. */
    private fun saveFirstOpen(size: String, list: WhatsOnState) {
        save("$size-list-first-open", list)
        compose.onNodeWithText("Not now").performClick()
        compose.waitForIdle()
        compose.saveAllWindows("$size-list-first-open-without")
    }

    @Test
    @Config(qualifiers = "w412dp-h915dp-xhdpi")
    fun onANormalPhone() = saveEverything("normal")

    @Test
    @Config(qualifiers = "w412dp-h915dp-xhdpi")
    fun inDarkMode() {
        dark = true
        open()
        save("dark-list", WhatsOnState(Live.Here(all), hasUnfinishedEvent = true))
        save("dark-list-nothing", WhatsOnState(Live.Here(emptyList())))
        saveFirstOpen("dark", WhatsOnState(Live.Here(all)))
    }

    @Test
    @Config(qualifiers = "w320dp-h568dp-xhdpi")
    fun onASmallPhone() = saveEverything("small")

    @Test
    @Config(qualifiers = "w480dp-h1040dp-xhdpi")
    fun onABigPhone() = saveEverything("big")

    @Test
    @Config(qualifiers = "w360dp-h640dp-xhdpi", fontScale = 2f)
    fun onASmallPhoneWithTheLargestText() = saveEverything("text")

    /** The slam in the hand, in milliseconds after joining. */
    @Test
    @Config(qualifiers = "w412dp-h915dp-xhdpi")
    fun framesOfTheSlam() {
        open()
        save("list-slam-0", WhatsOnState(Live.Here(all)))
        compose.mainClock.autoAdvance = false
        shown = shown.first to WhatsOnState(Live.Here(all.mapIndexed { i, it -> if (i == 1) it.copy(isInDraw = true) else it }))
        Snapshot.sendApplyNotifications()
        var passed = 0
        for (moment in listOf(300, 500, 720, 850, 1000)) {
            compose.mainClock.advanceTimeBy((moment - passed).toLong())
            passed = moment
            compose.onRoot().saveScreenshot("list-slam-$moment")
        }
    }
}
