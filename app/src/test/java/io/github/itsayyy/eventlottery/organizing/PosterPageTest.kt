package io.github.itsayyy.eventlottery.organizing

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import io.github.itsayyy.eventlottery.card.CardFace
import io.github.itsayyy.eventlottery.card.CardPicture
import io.github.itsayyy.eventlottery.card.SpadePosition
import io.github.itsayyy.eventlottery.parts.BottomMessages
import io.github.itsayyy.eventlottery.parts.LocalBottomMessages
import io.github.itsayyy.eventlottery.theme.EventLotteryTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w412dp-h915dp-mdpi")
class PosterPageTest {
    @get:Rule
    val compose = createComposeRule()

    private val card = CardFace("Chili cook-off", 40, CardPicture.Spade("Saturday, Jan 30", "12:00 PM", SpadePosition.LeftLeaningRight))
    private val placing = PosterStage.OnCard(PlacedPoster(PosterPicture(byteArrayOf(), "#E8502A")), ImageBitmap(600, 900), isKept = false)
    private val happened = mutableListOf<String>()
    private var moved = Offset.Zero
    private var zoomed = 1f
    private val taps = PosterTaps(
        onBack = { happened += "back" },
        onChoose = { happened += "choose" },
        onMove = { right, down, zoomBy ->
            moved += Offset(right, down)
            zoomed *= zoomBy
        },
        onZoom = { happened += "zoom" },
        onCorners = { happened += "corners $it" },
        onUse = { happened += "use" },
        onChange = { happened += "change" },
        onRemove = { happened += "remove" },
        onTryAgain = { happened += "again" },
    )

    /** With messages of its own, so they don't show up in the pictures of other tests. */
    private fun show(state: PosterState) = compose.setContent {
        CompositionLocalProvider(LocalBottomMessages provides remember { BottomMessages() }) {
            EventLotteryTheme { PosterPage(state, card, taps) }
        }
    }

    private val desk get() = compose.onNodeWithContentDescription("Your poster on the card")

    @Test
    fun draggingMovesThePosterAsFarAsTheFinger() {
        show(PosterState(placing))
        // On this phone a card unit is 12 pixels.
        desk.performTouchInput {
            down(center)
            repeat(10) { moveBy(Offset(6f, -12f)) }
            up()
        }
        assertEquals(5f, moved.x, 0.1f)
        assertEquals(-10f, moved.y, 0.1f)
        assertEquals(1f, zoomed)
    }

    @Test
    fun twoFingersZoom() {
        show(PosterState(placing))
        desk.performTouchInput {
            pinch(center - Offset(20f, 0f), center - Offset(60f, 0f), center + Offset(20f, 0f), center + Offset(60f, 0f))
        }
        assertEquals(3f, zoomed, 0.1f)
        assertEquals(0f, moved.x, 0.1f)
    }

    @Test
    fun screenReadersCanMoveItToo() {
        show(PosterState(placing))
        val actions = desk.fetchSemanticsNode().config[SemanticsActions.CustomActions]
        compose.runOnIdle { actions.single { it.label == "Move the poster up" }.action() }
        assertEquals(Offset(0f, -1f), moved)
    }

    @Test
    fun aPosterInUseHasNothingToMoveOrTurnOn() {
        show(PosterState(placing.copy(isKept = true)))
        desk.assertDoesNotExist()
        compose.onNodeWithText("Spots and spade in the corners").assertDoesNotExist()
        compose.onNodeWithText("Change it").performClick()
        compose.onNodeWithText("Remove it").performClick()
        assertEquals(listOf("change", "remove"), happened)
    }

    @Test
    fun whileItIsSavedNothingCanBeTapped() {
        show(PosterState(placing, isBusy = true))
        desk.assertDoesNotExist()
        compose.onNodeWithText("Saving…").assertIsNotEnabled()
        compose.onNodeWithText("Choose a picture").assertIsNotEnabled()
    }

    @Test
    fun withoutAConnectionItSaysThePosterIsStillHere() {
        show(PosterState(placing, whyNot = Saving.Reason.NoConnection))
        compose.onNodeWithText("You're offline, so it isn't saved. The poster is still here.").assertIsDisplayed()
        compose.onNodeWithText("Try again").performClick()
        assertEquals(listOf("use"), happened)
    }

    @Test
    fun afterItIsUsedTheFormComesBackOnce() {
        var state by mutableStateOf(PosterState(placing))
        var timesDone = 0
        compose.setContent { EventLotteryTheme { PosterPage(state, card, taps, onUsed = { timesDone++ }) } }
        compose.waitForIdle()
        assertEquals(0, timesDone)
        compose.runOnIdle { state = PosterState(placing.copy(isKept = true), timesUsed = 1) }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(5_000)
        compose.waitForIdle()
        assertEquals(1, timesDone)
    }

    @Test
    fun theFormSaysWhetherThereIsAPoster() {
        var hasPoster by mutableStateOf(false)
        compose.setContent { EventLotteryTheme { PosterButton(hasPoster) { happened += "poster" } } }
        compose.onNodeWithText("Add a poster").performClick()
        hasPoster = true
        compose.onNodeWithText("Change the poster").performClick()
        assertEquals(listOf("poster", "poster"), happened)
    }
}
