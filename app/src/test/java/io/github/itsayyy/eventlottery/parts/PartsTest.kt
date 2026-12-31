package io.github.itsayyy.eventlottery.parts

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.google.firebase.firestore.Blob
import io.github.itsayyy.eventlottery.card.CardPicture
import io.github.itsayyy.eventlottery.data.Poster
import io.github.itsayyy.eventlottery.finding.openEvent
import io.github.itsayyy.eventlottery.theme.EventLotteryTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PartsTest {
    @get:Rule
    val compose = createComposeRule()

    private val messages = BottomMessages()

    private var isOnAnotherScreen by mutableStateOf(false)

    private fun showMessages() = compose.setContent {
        BottomMessageTimer(messages)
        CompositionLocalProvider(LocalBottomMessages provides messages) {
            EventLotteryTheme(dark = false) { if (!isOnAnotherScreen) BottomMessageArea() }
        }
    }

    @Test
    fun initialsAreTheFirstAndLastName() {
        assertEquals("AK", initialsOf("Aymaan Khan"))
        assertEquals("AK", initialsOf("  aymaan  de la khan "))
        assertEquals("B", initialsOf("Bo"))
        assertEquals("", initialsOf("  "))
        assertEquals("a letter that takes two Chars", "\uD83C\uDF1E", initialsOf("\uD83C\uDF1Eshine"))
    }

    @Test
    fun aMessageGoesAwayByItself() {
        messages.show("Saved.")
        showMessages()
        compose.onNodeWithText("Saved.").assertExists()
        compose.mainClock.advanceTimeBy(7_000)
        compose.onNodeWithText("Saved.").assertDoesNotExist()
        assertNull(messages.current)
    }

    @Test
    fun aMessageDoesNotWaitOnAScreenThatHidesIt() {
        messages.show("You left the draw.")
        showMessages()
        isOnAnotherScreen = true
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(7_000)
        isOnAnotherScreen = false
        compose.onNodeWithText("You left the draw.").assertDoesNotExist()
    }

    @Test
    fun undoRunsOnceAndClosesTheMessage() {
        var undone = 0
        messages.show("Removed.", "Undo") { undone++ }
        showMessages()
        compose.onNodeWithText("Undo").performClick()
        compose.waitForIdle()
        assertEquals(1, undone)
        assertNull(messages.current)
    }

    @Test
    fun aPosterThatCannotBeReadLeavesTheSpade() {
        var picture: CardPicture? = null
        compose.setContent {
            picture = faceOf(openEvent(), Poster("swim", Blob.fromBytes(byteArrayOf(1, 2, 3)), background = "nothing")).picture
        }
        compose.waitForIdle()
        assertTrue(picture is CardPicture.Spade)
    }
}
