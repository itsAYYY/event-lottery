package io.github.itsayyy.eventlottery.organizing

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.google.firebase.Timestamp
import io.github.itsayyy.eventlottery.Phone
import io.github.itsayyy.eventlottery.alerts.Person
import io.github.itsayyy.eventlottery.check
import io.github.itsayyy.eventlottery.checkToTheEnd
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.Problem
import io.github.itsayyy.eventlottery.saveScreenshot
import io.github.itsayyy.eventlottery.theme.EventLotteryTheme
import java.time.Duration
import java.time.Instant
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.ParameterizedRobolectricTestRunner.Parameters

/** Handing over and taking down an event on a small phone, a big one, and with very large text. */
@RunWith(ParameterizedRobolectricTestRunner::class)
class RunningAnEventOnEveryPhoneTest(private val phone: Phone) {
    @get:Rule(order = 0)
    val onThisPhone = phone.onThisPhone()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private val noon = Instant.parse("2027-01-04T12:00:00Z")
    private val event = Event(
        id = "supper",
        name = "Supper club",
        startsAt = Timestamp(noon + Duration.ofDays(12)),
        ownerId = "maya",
        ownerName = "Maya Papadopoulos",
        organizerIds = listOf("maya", "priya", "tomas", "grace", "scanned"),
        spots = 24,
    )
    private val priya = Person("priya", "Priya Raman")
    private val tomas = Person("tomas", "Tomas Herrera")
    private val grace = Person("grace", "Grace Hollis-Montgomery")
    private val choosing = HandOverStage.Choosing(
        people = listOf(priya, tomas, grace, Person("scanned", "")),
        chosen = listOf(tomas, priya),
        hoursEach = 24,
        hoursThatFit = HandOverViewModel.ANSWER_HOURS,
        startsAt = noon + Duration.ofDays(12),
        hasTimeForMore = true,
    )
    private val noTaps = HandOverTaps({}, {}, {}, {}, {}, {}, {}, {}, {})

    private fun handOver(state: HandOverState): @Composable () -> Unit = { HandOverPage(state, noon, noTaps) }

    private fun handOver(stage: HandOverStage) = handOver(HandOverState(stage, event))

    @Test
    fun choosing() = compose.checkToTheEnd(phone, "hand-over", content = handOver(choosing))

    @Test
    fun choosingInDarkMode() = compose.check(phone, "hand-over-dark", dark = true, handOver(choosing))

    @Test
    fun nobodyChosenYet() = compose.checkToTheEnd(phone, "hand-over-start", content = handOver(choosing.copy(chosen = emptyList())))

    @Test
    fun choosingAgain() = compose.check(phone, "hand-over-again", content = handOver(choosing.copy(stillAsked = grace)))

    @Test
    fun aTimeStoppedFitting() =
        compose.checkToTheEnd(phone, "hand-over-does-not-fit", content = handOver(HandOverState(choosing, event, whyNot = HandoverStart.DoesNotFit)))

    @Test
    fun asking() =
        compose.checkToTheEnd(phone, "hand-over-asking", content = handOver(HandOverStage.Asking(tomas, noon + Duration.ofDays(1), listOf(priya, grace))))

    @Test
    fun everyoneSaidNo() = compose.checkToTheEnd(phone, "hand-over-refused", content = handOver(HandOverStage.EveryoneSaidNo))

    @Test
    fun someoneSaidYes() = compose.checkToTheEnd(phone, "hand-over-done", content = handOver(HandOverStage.TakenOver("Priya Raman")))

    @Test
    fun nobodyToAsk() = compose.checkToTheEnd(phone, "hand-over-nobody", content = handOver(HandOverStage.Nobody))

    @Test
    fun tooLate() = compose.checkToTheEnd(phone, "hand-over-late", content = handOver(HandOverStage.TooLate(hasStarted = true)))

    private val sure = TakeDownState(event = Live.Here(event), me = "maya", people = 26)
    private val alert = "Supper club isn't happening any more. Sorry about that."

    private fun takeDown(state: TakeDownState, text: String = alert): @Composable () -> Unit =
        { TakeDownPage(state, text, TakeDownTaps({}, {}, {}, {}, {}, {})) }

    @Test
    fun beforeTakingItDown() = compose.checkToTheEnd(phone, "take-down", content = takeDown(sure))

    @Test
    fun beforeTakingItDownInDarkMode() = compose.check(phone, "take-down-dark", dark = true, takeDown(sure))

    @Test
    fun withoutWords() = compose.checkToTheEnd(phone, "take-down-empty", content = takeDown(sure.copy(saysNothing = true), text = ""))

    @Test
    fun tappingWithoutWordsScrollsToWhatIsMissing() {
        var state by mutableStateOf(sure)
        val taps = TakeDownTaps({}, {}, { state = state.copy(saysNothing = true) }, {}, {}, {})
        compose.setContent { EventLotteryTheme { TakeDownPage(state, text = "", taps) } }
        compose.onNode(hasText("Take it down") and hasClickAction()).performClick()
        compose.onNodeWithText("Say something, even if it's short.").assertIsDisplayed()
        compose.onRoot().saveScreenshot("$phone-take-down-without-words")
    }

    @Test
    fun withoutAConnection() = compose.check(phone, "take-down-offline", content = takeDown(sure.copy(people = null, whyNot = Problem.NoConnection)))

    @Test
    fun nobodyJoined() = compose.check(phone, "take-down-nobody", content = takeDown(sure.copy(people = 0)))

    @Test
    fun itIsDown() = compose.checkToTheEnd(phone, "take-down-done", content = takeDown(sure.copy(event = Live.Here(event.copy(removed = true)), told = 26)))

    companion object {
        @JvmStatic
        @Parameters(name = "{0}")
        fun phones() = Phone.entries.map { arrayOf(it) }
    }
}
