package io.github.itsayyy.eventlottery.organizing

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import io.github.itsayyy.eventlottery.theme.EventLotteryTheme
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Goes through the form like the organizer does, on a phone with no connection. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w412dp-h915dp-xhdpi")
class CreateEventPageTest {
    @get:Rule
    val compose = createComposeRule()

    @get:Rule
    val phone = OfflinePhone()

    @get:Rule
    val folder = TemporaryFolder()

    private val today = LocalDate.now()
    private lateinit var model: CreateEventViewModel

    @Before
    fun openTheForm() {
        model = CreateEventViewModel(
            EventRepository(phone.database, phone.account),
            DraftStore(folder.root),
            userId = flowOf("olga"),
        )
        compose.setContent {
            val state by model.state.collectAsState()
            EventLotteryTheme {
                CreateEventPage(
                    state,
                    today,
                    CreateEventTaps(
                        FormTaps(model::change, model::change, model::leaveField),
                        onBack = { model.back() },
                        onNext = model::next,
                        onCreate = model::create,
                        onStartOver = model::startOver,
                        onOpenProfile = {},
                        onJumped = model::jumped,
                    ),
                )
            }
        }
    }

    @Test
    fun theNameAppearsOnTheCardWhileTyping() {
        compose.onNodeWithContentDescription("Your event").assertExists()
        compose.onNodeWithContentDescription("Name").performTextInput("Chess night")
        compose.onNodeWithContentDescription("Chess night").assertExists()
    }

    @Test
    fun goingOnWithoutANameSaysWhatIsMissing() {
        compose.onNodeWithText("Next").performClick()
        compose.onNodeWithText("Give your event a name.").assertIsDisplayed()
        compose.onNodeWithContentDescription("Name").assertIsFocused()
        compose.onNodeWithContentDescription("Step 1 of 4").assertExists()
    }

    @Test
    fun theStepsFollowEachOther() {
        compose.onNodeWithContentDescription("Name").performTextInput("Chess night")
        compose.onNodeWithText("Next").performClick()
        compose.onNodeWithText("When and where?").assertIsDisplayed()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText("What's the event?").assertIsDisplayed()
    }

    @Test
    fun onlyAPriceCanBeTypedAsAPrice() {
        toWhenAndWhere()
        compose.onNodeWithContentDescription("Price").performScrollTo().performTextInput("7.50")
        compose.onNodeWithContentDescription("Price").performTextInput("x")
        assertEquals("7.50", model.state.value.form.price)
    }

    @Test
    fun theButtonsChangeTheNumberOfSpots() {
        toWhoGetsIn()
        compose.onNodeWithContentDescription("One more spot").performClick()
        assertEquals("21", model.state.value.form.spots)
        repeat(2) { compose.onNodeWithContentDescription("One less spot").performClick() }
        assertEquals("19", model.state.value.form.spots)
    }

    @Test
    fun theLimitOnlyShowsOnceItIsOn() {
        toExtras()
        compose.onNodeWithText("Most people on the list").assertDoesNotExist()
        compose.onNodeWithText("Limit the waiting list").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Most people on the list").assertExists()
    }

    private fun toWhenAndWhere() {
        compose.onNodeWithContentDescription("Name").performTextInput("Chess night")
        compose.onNodeWithText("Next").performClick()
    }

    private fun toWhoGetsIn() {
        toWhenAndWhere()
        model.change(Field.Date) { copy(date = today.plusDays(20)) }
        model.change(Field.Time) { copy(time = LocalTime.of(19, 0)) }
        model.change(Field.Place) { copy(place = "Oak Hall") }
        compose.onNodeWithText("Next").performClick()
    }

    private fun toExtras() {
        toWhoGetsIn()
        model.change(Field.Closes) { copy(closesOn = today.plusDays(10)) }
        compose.onNodeWithText("Next").performClick()
    }
}
