package io.github.itsayyy.eventlottery.draw

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.google.firebase.firestore.GeoPoint
import io.github.itsayyy.eventlottery.Phone
import io.github.itsayyy.eventlottery.assertTextFits
import io.github.itsayyy.eventlottery.data.Entry
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.Problem
import io.github.itsayyy.eventlottery.finding.openEvent
import io.github.itsayyy.eventlottery.saveScreenshot
import io.github.itsayyy.eventlottery.theme.EventLotteryTheme
import io.github.itsayyy.eventlottery.theme.Lottery
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.ParameterizedRobolectricTestRunner.Parameters
import org.robolectric.RuntimeEnvironment

/**
 * Everything around the map, on a small phone, a big one, and with very large text. Google's map can't run in a test, so
 * a plain one with the same spades stands in for it.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
class JoinMapTest(private val phone: Phone) {
    @get:Rule(order = 0)
    val onThisPhone = phone.onThisPhone()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private val asking = openEvent().copy(needsLocation = true)
    private val people = listOf("Amara Osei", "Daniel Kowalski", "Mei-Ling Tran", "Priya Raman")
        .map { entryOf(it).copy(email = it.lowercase().replace(" ", ".") + "@example.com", location = GeoPoint(53.5, -113.5)) }
    private val tapped = mutableListOf<String>()

    private val plainMap: JoinMapDrawer = { all, chosen, onChoose ->
        Row(Modifier.fillMaxSize().background(Lottery.colors.line), Arrangement.SpaceEvenly, Alignment.CenterVertically) {
            Pin("the first", all.take(1), chosen, onChoose)
            Pin("the others", all.drop(1), chosen, onChoose)
        }
    }

    @Composable
    private fun Pin(name: String, people: List<Entry>, chosen: List<Entry>, onChoose: (List<Entry>) -> Unit) =
        Box(Modifier.semantics { contentDescription = name }.clickable { onChoose(people) }) { JoinPin(people.size, people.first() in chosen) }

    private fun show(state: Live<JoinPlaces>, map: JoinMapDrawer? = plainMap) =
        compose.setContent { EventLotteryTheme { JoinMapPage(state, JoinMapTaps({}, { tapped += "edit" }, { tapped += "try again" }), map) } }

    private fun save(name: String) {
        compose.waitForIdle()
        compose.onRoot().saveScreenshot("$phone-map-$name")
        compose.assertTextFits()
    }

    private fun words(text: String) = compose.onNodeWithText(text)

    @Test
    fun tappingASpadeShowsWhoJoinedThere() {
        show(Live.Here(JoinPlaces(asking, people)))
        words("Tap a spade to see who joined there.").assertIsDisplayed()
        save("many")
        compose.onNodeWithContentDescription("the first").performClick()
        words("Amara Osei").assertIsDisplayed()
        save("one-chosen")
        compose.onNodeWithContentDescription("the others").performClick()
        words("3 people joined around here").assertIsDisplayed()
        words("Amara Osei").assertDoesNotExist()
        save("group-chosen")
    }

    @Test
    fun onItsSideTheMapGetsTheRoom() {
        compose.setContent {
            EventLotteryTheme { Box(Modifier.height(320.dp)) { JoinMapPage(Live.Here(JoinPlaces(asking, people)), JoinMapTaps({}, {}, {}), plainMap) } }
        }
        compose.onNodeWithText("with their location", substring = true).assertDoesNotExist()
        compose.onNodeWithContentDescription("the first").assertIsDisplayed()
        save("short")
    }

    @Test
    fun withoutAKeyTheMapWillNotLoad() {
        show(Live.Here(JoinPlaces(asking, people)), map = null)
        words("The map won't load").assertIsDisplayed()
        save("no-key")
    }

    @Test
    fun thisBuildHasNoKey() = assertFalse(RuntimeEnvironment.getApplication().hasMapsKey())

    @Test
    fun nobodySharedAPlaceYet() {
        show(Live.Here(JoinPlaces(asking, emptyList())), map = null)
        words("Nobody on the map yet").assertIsDisplayed()
        save("nobody")
    }

    @Test
    fun anEventThatDoesNotAskCanBeEdited() {
        show(Live.Here(JoinPlaces(openEvent(), emptyList())))
        words("This event doesn't ask").assertIsDisplayed()
        words("Edit the event").performClick()
        assertEquals(listOf("edit"), tapped)
        save("not-asked")
    }

    @Test
    fun theMapNeedsAConnection() {
        show(Live.Failed(Problem.NoConnection))
        words("The map needs a connection.").assertIsDisplayed()
        words("Try again").performClick()
        assertEquals(listOf("try again"), tapped)
        save("offline")
    }

    companion object {
        @JvmStatic
        @Parameters(name = "{0}")
        fun phones() = Phone.entries
    }
}
