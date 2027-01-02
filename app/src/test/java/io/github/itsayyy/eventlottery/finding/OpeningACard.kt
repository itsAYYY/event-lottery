package io.github.itsayyy.eventlottery.finding

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.performScrollToNode
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import io.github.itsayyy.eventlottery.card.CardPicture
import io.github.itsayyy.eventlottery.navigation.Comments
import io.github.itsayyy.eventlottery.navigation.EventPage
import io.github.itsayyy.eventlottery.navigation.WhatsOn
import io.github.itsayyy.eventlottery.theme.EventLotteryTheme
import java.time.Duration

/** What's on with an event's page behind every card, connected like in the app but without a database. */
class OpeningACard(private val compose: ComposeContentTestRule) {
    val cards = OpenableCards()
    lateinit var navController: NavHostController
    var pageState by mutableStateOf(EventPageState())

    private val names = listOf("Balcony garden", "Swimming", "Painting", "Disco", "Films", "Kites", "Pottery", "Trivia", "River run")

    /** The first six are in the hand, and every third one has a poster. */
    val events = names.mapIndexed { index, name ->
        val event = openEvent(name).copy(
            name = name,
            hasPoster = index % 3 == 0,
            registrationClosesAt = (noon + Duration.ofDays(index + 1L)).saved(),
        )
        ListedEvent(event, isInDraw = name == "Trivia")
    }

    /** Wider than it's high, so its page shows a card of another shape. */
    private val poster = Bitmap.createBitmap(640, 480, Bitmap.Config.ARGB_8888).also {
        val sky = LinearGradient(0f, 0f, 0f, 480f, 0xFF8FD3F4.toInt(), 0xFFE8502A.toInt(), Shader.TileMode.CLAMP)
        Canvas(it).drawPaint(Paint().apply { shader = sky })
    }.asImageBitmap()

    fun show() {
        compose.setContent {
            navController = rememberNavController()
            EventLotteryTheme(dark = false) {
                CompositionLocalProvider(LocalOpenableCards provides cards) {
                    NavHost(navController, WhatsOn, enterTransition = { fadeIn(tween(200)) }, exitTransition = { fadeOut(tween(200)) }) {
                        screenWithCards<WhatsOn> {
                            val flownOff = transition.animateFloat({ tween(300) }, label = "flown off") { if (it == EnterExitState.Visible) 0f else 1f }
                            val taps = WhatsOnTaps({}, {}, {}, onOpen = ::open, {}, {}, {}, {}, {})
                            WhatsOnPage(
                                WhatsOnState(Live.Here(events)),
                                noon,
                                taps,
                                posterFor = { _, _ -> Live.Here(CardPicture.Poster(poster, background = Color.White)) },
                                flownOff = { flownOff.value },
                            )
                        }
                        eventPage { _, arrival ->
                            EventPage(pageState, noon, EventPageTaps({}, {}, {}, {}, {}, {}), arrival = arrival)
                        }
                        composable<Comments> { Text("Everything people said") }
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    fun open(name: String) {
        cards.open(name)
        navController.navigate(EventPage(name))
    }

    fun scrollTo(name: String) {
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasContentDescription(name, substring = true))
        compose.waitForIdle()
    }

    fun stopTheClock() {
        compose.mainClock.autoAdvance = false
    }
}
