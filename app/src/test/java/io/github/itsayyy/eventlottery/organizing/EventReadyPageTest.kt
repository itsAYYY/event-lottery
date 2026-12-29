package io.github.itsayyy.eventlottery.organizing

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import io.github.itsayyy.eventlottery.card.CardFace
import io.github.itsayyy.eventlottery.card.CardPicture
import io.github.itsayyy.eventlottery.card.SpadePosition
import io.github.itsayyy.eventlottery.data.eventLink
import io.github.itsayyy.eventlottery.data.inviteLink
import io.github.itsayyy.eventlottery.theme.EventLotteryTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class EventReadyPageTest {
    @get:Rule
    val compose = createComposeRule()

    private val face = CardFace("Chess night", spots = 16, CardPicture.Spade("Thursday, Jan 28", "7:00 PM", SpadePosition.forEvent("chess")))

    private var shown by mutableStateOf<ShownCode>(ShownCode.Making)

    private fun showPublic() = show(ShownCode.Works(eventLink("chess")), isPrivate = false)

    private fun show(code: ShownCode, isPrivate: Boolean) {
        shown = code
        compose.setContent { EventLotteryTheme { EventReadyPage(face, shown, isPrivate, null, EventReadyTaps({}, {}, {})) } }
    }

    private val code get() = compose.onNodeWithContentDescription("QR code for Chess night")
    private val front get() = compose.onNodeWithContentDescription("Chess night", substring = false)

    @Test
    fun theFrontShowsFirstAndTheCodeAfterTheSlam() {
        compose.mainClock.autoAdvance = false
        showPublic()
        compose.mainClock.advanceTimeBy(300)
        code.assertDoesNotExist()
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        code.assertIsDisplayed()
    }

    @Test
    fun aTapTurnsTheCardOverAndBack() {
        showPublic()
        code.performClick()
        compose.waitForIdle()
        code.assertDoesNotExist()
        front.performClick()
        compose.waitForIdle()
        code.assertIsDisplayed()
    }

    @Test
    fun aPrivateEventTurnsToItsCodeButCannotShareIt() {
        show(ShownCode.Works(inviteLink("chess", "one")), isPrivate = true)
        compose.waitForIdle()
        code.assertIsDisplayed()
        compose.onNodeWithText("Share the code").assertDoesNotExist()
        compose.onNodeWithText("See the event").assertIsDisplayed()
    }

    @Test
    fun aCodeThatComesLaterStillTurnsTheCard() {
        show(ShownCode.Making, isPrivate = true)
        compose.waitForIdle()
        front.assertIsDisplayed()
        compose.onNodeWithText("See the event").assertIsDisplayed()

        shown = ShownCode.Works(inviteLink("chess", "one"))
        compose.waitForIdle()
        code.assertIsDisplayed()
    }

    @Test
    fun aCodeThatRanOutWithoutANewOneGoesAway() {
        show(ShownCode.Works(inviteLink("chess", "one")), isPrivate = true)
        compose.waitForIdle()

        shown = ShownCode.Missing(Saving.Reason.NoConnection)
        compose.waitForIdle()
        code.assertDoesNotExist()
        front.assertIsDisplayed()
        compose.onNodeWithText("You're offline", substring = true).performScrollTo().assertIsDisplayed()
        // There's nothing on the back to turn to.
        front.performScrollTo().performClick()
        compose.waitForIdle()
        front.assertIsDisplayed()
    }

    @Test
    fun losingTheCodeInTheMiddleOfTheTurnStillBringsInTheButtons() {
        compose.mainClock.autoAdvance = false
        show(ShownCode.Works(inviteLink("chess", "one")), isPrivate = true)
        // The code appears when the card is on its edge, which is halfway through the turn.
        compose.mainClock.advanceTimeUntil(timeoutMillis = 5_000) {
            compose.onAllNodesWithContentDescription("QR code for Chess night").fetchSemanticsNodes().isNotEmpty()
        }
        shown = ShownCode.Missing(Saving.Reason.NoConnection)
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        front.assertIsDisplayed()
        compose.onNodeWithText("See the event").assertIsDisplayed()
    }

    @Test
    fun aNewCodeLeavesTheCardAsItWas() {
        show(ShownCode.Works(inviteLink("chess", "one")), isPrivate = true)
        code.performClick()
        compose.waitForIdle()
        shown = ShownCode.Works(inviteLink("chess", "two"))
        compose.waitForIdle()
        front.assertIsDisplayed()
    }
}
