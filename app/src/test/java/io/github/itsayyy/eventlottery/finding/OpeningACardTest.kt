package io.github.itsayyy.eventlottery.finding

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import io.github.itsayyy.eventlottery.navigation.Comments
import io.github.itsayyy.eventlottery.navigation.EventPage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A card in the list growing into its event's page, and shrinking back. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w412dp-h915dp-mdpi")
class OpeningACardTest {
    @get:Rule
    val compose = createComposeRule()

    private val app by lazy { OpeningACard(compose) }

    @Before
    fun showTheList() = app.show()

    private fun growing(): Rect = compose.onNodeWithTag(GROWING_CARD_TAG, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

    /** A few frames after the start or before the end, so it has moved a little. */
    private fun assertSamePlace(expected: Rect, actual: Rect) {
        assertEquals("left", expected.left, actual.left, 8f)
        assertEquals("top", expected.top, actual.top, 8f)
        assertEquals("width", expected.width, actual.width, 8f)
        assertEquals("height", expected.height, actual.height, 8f)
    }

    private fun goBack() = compose.runOnUiThread { app.navController.popBackStack() }

    @Test
    fun theCardGrowsFromWhereItWasToItsPlaceOnThePage() {
        app.scrollTo("Trivia")
        app.stopTheClock()
        compose.runOnUiThread { app.open("Trivia") }
        val inTheList = app.cards.opened!!.place!!
        repeat(3) { compose.mainClock.advanceTimeByFrame() }
        assertSamePlace(inTheList, growing())
        compose.mainClock.advanceTimeBy(200)
        val halfway = growing()
        assertTrue("it gets bigger", halfway.width > inTheList.width + 20)
        assertTrue("it goes up", halfway.top < inTheList.top - 20)
        compose.mainClock.autoAdvance = true
        compose.onNodeWithTag(GROWING_CARD_TAG, useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithContentDescription("Trivia, you're in the draw").assertIsDisplayed()
    }

    @Test
    fun thePageStartsWithWhatTheListKnew() {
        compose.runOnUiThread { app.open("Balcony garden") }
        compose.onNodeWithText("Getting the event").assertDoesNotExist()
        compose.onNodeWithText("0 waiting for 20 spots").assertIsDisplayed()
        compose.onNodeWithText("Join the draw").assertIsDisplayed()
    }

    @Test
    fun anEventThatWasNotOpenedFromACardStillLoads() {
        compose.runOnUiThread { app.navController.navigate(EventPage("Swimming")) }
        compose.onNodeWithText("Getting the event").assertIsDisplayed()
        compose.onNodeWithTag(GROWING_CARD_TAG, useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun whatTheListKnewGoesOnceThePageKnowsMore() {
        compose.runOnUiThread { app.open("Balcony garden") }
        app.pageState = EventPageState(Live.Here(null))
        compose.onNodeWithText("No event here").assertIsDisplayed()
    }

    @Test
    fun goingBackShrinksItIntoItsPlaceInTheList() {
        app.scrollTo("Trivia")
        compose.runOnUiThread { app.open("Trivia") }
        compose.waitForIdle()
        assertNull("the list is gone", app.cards.opened!!.place)
        assertTrue(app.cards.isAway("Trivia"))

        app.stopTheClock()
        goBack()
        repeat(3) { compose.mainClock.advanceTimeByFrame() }
        val inTheList = app.cards.opened!!.place
        assertNotNull("the list is back", inTheList)
        assertTrue("it starts big", growing().width > inTheList!!.width + 20)
        compose.mainClock.advanceTimeBy(270)
        assertSamePlace(inTheList, growing())
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        assertFalse("its place is filled again", app.cards.isAway("Trivia"))
    }

    @Test
    fun goingOnToAnotherPageAndBackDoesNotMoveTheCard() {
        compose.runOnUiThread { app.open("Balcony garden") }
        compose.waitForIdle()
        compose.runOnUiThread { app.navController.navigate(Comments("Balcony garden")) }
        compose.onNodeWithText("Everything people said").assertIsDisplayed()
        goBack()
        compose.onNodeWithText("0 waiting for 20 spots").assertIsDisplayed()
        goBack()
        compose.onNodeWithText("What's on").assertIsDisplayed()
        assertFalse(app.cards.isAway("Balcony garden"))
    }
}
