package io.github.itsayyy.eventlottery.organizing

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.itsayyy.eventlottery.card.CardFace
import io.github.itsayyy.eventlottery.card.CardPicture
import io.github.itsayyy.eventlottery.card.SpadePosition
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

    private fun show(isPrivate: Boolean) = compose.setContent {
        EventLotteryTheme { EventReadyPage(face, codeSquares("chess", isPrivate), null, EventReadyTaps({}, {}, {})) }
    }

    private val code get() = compose.onNodeWithContentDescription("QR code for Chess night")
    private val front get() = compose.onNodeWithContentDescription("Chess night", substring = false)

    @Test
    fun theFrontShowsFirstAndTheCodeAfterTheSlam() {
        compose.mainClock.autoAdvance = false
        show(isPrivate = false)
        compose.mainClock.advanceTimeBy(300)
        code.assertDoesNotExist()
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        code.assertIsDisplayed()
    }

    @Test
    fun aTapTurnsTheCardOverAndBack() {
        show(isPrivate = false)
        code.performClick()
        compose.waitForIdle()
        code.assertDoesNotExist()
        front.performClick()
        compose.waitForIdle()
        code.assertIsDisplayed()
    }

    @Test
    fun aPrivateEventHasNoCodeToShare() {
        show(isPrivate = true)
        compose.waitForIdle()
        front.assertIsDisplayed()
        code.assertDoesNotExist()
        compose.onNodeWithText("Share the code").assertDoesNotExist()
        compose.onNodeWithText("See the event").assertIsDisplayed()
    }
}
