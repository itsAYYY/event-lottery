package io.github.itsayyy.eventlottery.alerts

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import io.github.itsayyy.eventlottery.Phone
import io.github.itsayyy.eventlottery.assertTextFits
import io.github.itsayyy.eventlottery.check
import io.github.itsayyy.eventlottery.checkToTheEnd
import io.github.itsayyy.eventlottery.data.Entry
import io.github.itsayyy.eventlottery.data.EntryStatus
import io.github.itsayyy.eventlottery.draw.EventPeople
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.Problem
import io.github.itsayyy.eventlottery.parts.AskContent
import io.github.itsayyy.eventlottery.theme.EventLotteryTheme
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.ParameterizedRobolectricTestRunner.Parameters

/** Sending a message on a small phone, a big one, and with very large text. */
@RunWith(ParameterizedRobolectricTestRunner::class)
class SendMessageOnEveryPhoneTest(private val phone: Phone) {
    @get:Rule(order = 0)
    val onThisPhone = phone.onThisPhone()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private fun some(count: Int, status: EntryStatus) = List(count) { Entry("$status$it", "swim", status = status) }

    private val people = EventPeople(
        waiting = some(28, EntryStatus.WAITING),
        selected = some(6, EntryStatus.SELECTED),
        enrolled = some(14, EntryStatus.ENROLLED),
        cancelled = some(1, EntryStatus.CANCELLED),
    )
    private val here = MessageState(Live.Here(people))
    private val gate = "We're meeting at the south gate, because the north one is locked. Bring a towel."
    private val happened = mutableListOf<String>()

    private val taps = MessageTaps(
        onBack = { happened += "back" },
        onChoose = { happened += "$it" },
        onType = { happened += "typed" },
        onSend = { happened += "send" },
        onDone = { happened += "done" },
        onTryAgain = { happened += "retry" },
    )

    private fun page(state: MessageState, typed: String = gate): @Composable () -> Unit = { SendMessagePage(state, typed, taps) }

    private fun checkToTheEnd(name: String, content: @Composable () -> Unit) {
        compose.checkToTheEnd(phone, name, content = content)
        compose.assertTextFits()
    }

    @Test
    fun toTheWaitingList() = checkToTheEnd("message", page(here, typed = ""))

    @Test
    fun toPeopleWhoWerePicked() = checkToTheEnd("message-selected", page(here.copy(to = MessageTo.Everyone)))

    @Test
    fun toPeopleWhoHaveNotAnsweredInDarkMode() =
        compose.check(phone, "message-not-answered-dark", dark = true, page(here.copy(to = MessageTo.NotAnswered)))

    @Test
    fun aLongMessageIsCounted() = checkToTheEnd("message-long", page(here, typed = "Bring a towel. ".repeat(30)))

    @Test
    fun withoutAConnection() = checkToTheEnd("message-offline", page(here.copy(sending = Sending.Failed(Problem.NoConnection))))

    @Test
    fun itWasSent() = compose.check(phone, "message-sent", content = page(here.copy(sending = Sending.Sent(28))))

    @Test
    fun itIsOnItsWay() = compose.check(phone, "message-on-its-way", content = page(here.copy(sending = Sending.OnItsWay(28))))

    @Test
    fun beforeThrowingItAway() = compose.check(phone, "message-leave") { AskContent(leaveMessageQuestion(), {}, {}, {}) }

    @Test
    fun nobodyIsThere() {
        compose.check(phone, "message-nobody", content = page(MessageState(Live.Here(EventPeople()))))
        compose.onNodeWithText("Nobody to send it to").assertIsNotEnabled()
    }

    @Test
    fun theButtonSaysHowManyPeopleGetIt() {
        var state by mutableStateOf(here)
        compose.setContent { EventLotteryTheme { SendMessagePage(state, gate, taps) } }
        compose.onNodeWithText("Send to 28 people").performClick()
        state = here.copy(to = MessageTo.NotAnswered)
        compose.onNodeWithText("Send to 6 people").assertIsDisplayed()
        state = here.copy(to = MessageTo.Cancelled)
        compose.onNodeWithText("Send to 1 person").assertIsDisplayed()
        assertEquals(listOf("send"), happened)
    }

    @Test
    fun partsOfTheSelectedPeopleCanBeChosen() {
        compose.setContent { EventLotteryTheme { SendMessagePage(here.copy(to = MessageTo.Everyone), gate, taps) } }
        compose.onNodeWithText("Said yes, 14").performScrollTo().performClick()
        // Already chosen, so it doesn't go back to everyone.
        compose.onNodeWithText("Selected").performScrollTo().performClick()
        assertEquals(listOf("Accepted"), happened)
    }

    @Test
    fun sendingNothingScrollsToWhatIsMissing() {
        var state by mutableStateOf(here)
        val sending = MessageTaps({}, {}, {}, { state = state.copy(saysNothing = true) }, {}, {})
        compose.setContent { EventLotteryTheme { SendMessagePage(state, typed = "", sending) } }
        compose.onNodeWithText("Send to 28 people").performClick()
        compose.onNodeWithText("Write something first.").assertIsDisplayed()
    }

    @Test
    fun suggestionsOpenItWithTheRightPeople() {
        val event = swim
        assertEquals(MessageTo.Accepted, News.Suggestion(Nudge.Tomorrow(event, going = 3, LocalDate.of(2027, 1, 9))).messageTo)
        assertEquals(MessageTo.NotAnswered, News.Suggestion(Nudge.NotAnswered(event, people = 3, deadline = now)).messageTo)
    }

    companion object {
        @JvmStatic
        @Parameters(name = "{0}")
        fun phones() = Phone.entries.map { arrayOf(it) }
    }
}
