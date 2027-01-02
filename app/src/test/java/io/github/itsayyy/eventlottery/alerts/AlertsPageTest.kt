package io.github.itsayyy.eventlottery.alerts

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.noon
import io.github.itsayyy.eventlottery.finding.openEvent
import io.github.itsayyy.eventlottery.theme.EventLotteryTheme
import java.time.Duration
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Tapping and sliding in the list of alerts. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w412dp-h915dp-xhdpi")
class AlertsPageTest {
    @get:Rule
    val compose = createComposeRule()

    private val swim = openEvent()
    private val ready = row("ready", News.ResultReady(noon + Duration.ofDays(2), isHurrying = false))
    private val going = row("going", News.Going)
    private val notPicked = row("not picked", News.NotPicked)

    private val opened = mutableListOf<AlertRow>()
    private val removed = mutableListOf<List<AlertRow>>()
    private val tapped = mutableListOf<RowTap>()

    private fun row(key: String, news: News) = AlertRow(key, news, "swim", "Learn to swim", swim, null, noon, isNew = false)

    private fun show(list: AlertsList) = compose.setContent {
        EventLotteryTheme(dark = false) {
            val taps = AlertsTaps({}, {}, {}, {}, { opened += it }, { _, tap -> tapped += tap }, { removed += it }, {})
            AlertsPage(AlertsState(Live.Here(list)), noon, isOnHere = true, { flowOf() }, taps)
        }
    }

    private fun showEarlier() = show(AlertsList(emptyList(), emptyList(), listOf(going, notPicked)))

    private fun slide(text: String, by: Float) = compose.onNodeWithText(text).performTouchInput {
        down(center)
        repeat(10) { moveBy(Offset(-by / 10 * density, 0f), delayMillis = 30) }
        up()
    }

    private val removeActions = SemanticsMatcher("can be removed") { node ->
        node.config.getOrNull(SemanticsActions.CustomActions).orEmpty().any { it.label == "Remove" }
    }

    @Test
    fun tappingAnAlertOpensIt() {
        showEarlier()
        compose.onNodeWithText("You're going").performClick()
        assertEquals(listOf(going), opened)
    }

    @Test
    fun theButtonSaysWhatItDoes() {
        show(AlertsList(listOf(ready), emptyList(), emptyList()))
        compose.onNodeWithText("Turn your card").performClick()
        assertEquals(listOf(RowTap.TurnCard), tapped)
    }

    @Test
    fun aLongSlideRemovesAnAlert() {
        showEarlier()
        slide("You're going", by = 300f)
        compose.waitForIdle()
        assertEquals(listOf(listOf(going)), removed)
    }

    @Test
    fun aShortSlideOnlyBringsOutTheButton() {
        showEarlier()
        slide("You're going", by = 130f)
        compose.waitForIdle()
        assertEquals(emptyList<List<AlertRow>>(), removed)
        // The next tap puts it back, instead of opening something by accident.
        compose.onNodeWithText("Not picked this time").performClick()
        assertEquals(emptyList<AlertRow>(), opened)
        compose.onNodeWithText("Not picked this time").performClick()
        assertEquals(listOf(notPicked), opened)
    }

    @Test
    fun screenReadersCanRemoveAnEarlierAlertButNotOneThatNeedsAnAnswer() {
        show(AlertsList(listOf(ready), emptyList(), listOf(going)))
        val removable = compose.onNode(removeActions).assertIsDisplayed().fetchSemanticsNode()
        assertEquals("You're going", removable.config[SemanticsProperties.Text].first().text)
        compose.runOnIdle { removable.config[SemanticsActions.CustomActions].single().action() }
        assertEquals(listOf(listOf(going)), removed)
    }

    @Test
    fun removingAllLeavesWhatNeedsAnAnswer() {
        show(AlertsList(listOf(ready), emptyList(), listOf(going, notPicked)))
        compose.onNode(hasText("Remove all")).performClick()
        assertEquals(listOf(listOf(going, notPicked)), removed)
    }
}
