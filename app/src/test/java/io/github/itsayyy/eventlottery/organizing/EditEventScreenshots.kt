package io.github.itsayyy.eventlottery.organizing

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import io.github.itsayyy.eventlottery.data.Audience
import io.github.itsayyy.eventlottery.finding.Problem
import io.github.itsayyy.eventlottery.parts.AskContent
import io.github.itsayyy.eventlottery.saveScreenshot
import io.github.itsayyy.eventlottery.theme.EventLotteryTheme
import io.github.itsayyy.eventlottery.theme.Lottery
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Pictures of changing an event, and the questions it can ask. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w412dp-h915dp-xhdpi")
class EditEventScreenshots {
    @get:Rule
    val compose = createComposeRule()

    private val today = LocalDate.of(2027, 1, 4)
    private val form = EventForm(
        name = "Rooftop chess night",
        date = LocalDate.of(2027, 1, 28),
        time = LocalTime.of(19, 0),
        place = "Oak Hall, rooftop",
        spots = "16",
        opensOn = today,
        closesOn = LocalDate.of(2027, 1, 18),
    )
    private val event = form.toDraft(ZoneId.systemDefault()).toEvent("olga", "Olga").copy(id = "chess", waitingCount = 41, takenSpots = 2)
    private val open = EditEventState.Open(event, FormState(form, FormStep.WhenAndWhere))
    private val moved = open.copy(filled = FormState(form.copy(date = LocalDate.of(2027, 1, 29), place = "Library")))

    private fun save(name: String, dark: Boolean = false, content: @Composable () -> Unit) {
        compose.setContent { EventLotteryTheme(dark, content) }
        compose.onRoot().saveScreenshot(name)
    }

    private fun save(name: String, state: EditEventState, dark: Boolean = false) = save(name, dark) {
        EditEventPage(state, poster = null, today, EditEventTaps(FormTaps({ _, _ -> }, {}, {}, {}, {}, {}), {}, {}, {}, {}))
    }

    private fun save(name: String, question: EditQuestion, dark: Boolean = false) = save(name, dark) {
        Box(Modifier.background(Lottery.colors.raised)) { AskContent(question.words(moved), {}, {}, {}) }
    }

    @Test
    fun editing() = save("edit", open)

    @Test
    fun editingInDarkMode() = save("edit-dark", open.copy(filled = FormState(form, FormStep.Extras)), dark = true)

    @Test
    fun noConnection() = save("edit-offline", open.copy(progress = EditProgress.Failed(Saving.Reason.NoConnection)))

    @Test
    fun peopleWereNotTold() = save("edit-not-told", open.copy(progress = EditProgress.NotTold(setOf(Audience.WAITING))))

    @Test
    fun notYours() = save("edit-not-yours", EditEventState.NotYours)

    @Test
    fun willNotLoad() = save("edit-unreachable", EditEventState.Unreachable(Problem.NoConnection))

    @Test
    fun savingFirst() = save("question-save-first", EditQuestion.SaveFirst)

    @Test
    fun tellingPeople() {
        save("question-tell", EditQuestion.TellPeople, dark = true)
        compose.onNodeWithText("43 people joined this event. They'll get an alert with the new date and place.").assertIsDisplayed()
    }
}
