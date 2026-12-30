package io.github.itsayyy.eventlottery.organizing

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import io.github.itsayyy.eventlottery.Phone
import io.github.itsayyy.eventlottery.assertTextFits
import io.github.itsayyy.eventlottery.card.CardFace
import io.github.itsayyy.eventlottery.card.CardPicture
import io.github.itsayyy.eventlottery.card.SpadePosition
import io.github.itsayyy.eventlottery.data.eventLink
import io.github.itsayyy.eventlottery.saveScreenshot
import io.github.itsayyy.eventlottery.theme.EventLotteryTheme
import io.github.itsayyy.eventlottery.theme.Lottery
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.ParameterizedRobolectricTestRunner.Parameters

/** Creating and changing an event on a small phone, a big one, and with very large text. */
@RunWith(ParameterizedRobolectricTestRunner::class)
class OrganizingOnEveryPhoneTest(private val phone: Phone) {
    @get:Rule(order = 0)
    val onThisPhone = phone.onThisPhone()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private val today = LocalDate.of(2027, 1, 4)
    private val noon = Instant.parse("2027-01-04T12:00:00Z")

    /** Sixty letters, which is the longest name there can be. */
    private val longName = "Neighbourhood chess championship and pancake breakfast party"
    private val form = EventForm(
        name = longName,
        description = "Boards are set up, and beginners are welcome.",
        date = LocalDate.of(2027, 9, 29),
        time = LocalTime.of(10, 30),
        place = "Riverside Recreation Centre, second floor",
        price = "12.50",
        spots = "999",
        opensOn = today,
        closesOn = LocalDate.of(2027, 9, 22),
        answerDays = 14,
        hasLimit = true,
        limit = "1500",
    )
    private val formTaps = FormTaps({ _, _ -> }, {}, {}, {}, {}, {})

    private fun check(name: String, content: @Composable () -> Unit) {
        compose.setContent { EventLotteryTheme(dark = false, content) }
        compose.waitForIdle()
        compose.onRoot().saveScreenshot("$phone-$name")
        compose.assertTextFits()
    }

    /** Also takes a picture of the end of a page that scrolls. */
    private fun checkToTheEnd(name: String, content: @Composable () -> Unit) {
        check(name, content)
        repeat(3) { compose.onNode(hasScrollAction() and hasSetTextAction().not()).performTouchInput { swipeUp() } }
        compose.waitForIdle()
        compose.onRoot().saveScreenshot("$phone-$name-end")
    }

    private fun create(step: FormStep, form: EventForm = this.form, progress: Progress = Progress.Editing): @Composable () -> Unit {
        val filled = FormState(form, step, form.problems(noon, ZoneOffset.UTC), checked = Field.entries.toSet())
        return { CreateEventPage(CreateEventState("chess", filled, wasKept = true, progress = progress), today, CreateEventTaps(formTaps, {}, {}, {})) }
    }

    @Test
    fun about() = checkToTheEnd("create-1", create(FormStep.About))

    @Test
    fun whenAndWhere() = checkToTheEnd("create-2", create(FormStep.WhenAndWhere))

    @Test
    fun whenAndWhereWithMistakes() = checkToTheEnd("create-2-mistakes", create(FormStep.WhenAndWhere, EventForm(opensOn = today)))

    @Test
    fun whoGetsIn() = checkToTheEnd("create-3", create(FormStep.WhoGetsIn))

    @Test
    fun whoGetsInWithMistakes() =
        checkToTheEnd("create-3-mistakes", create(FormStep.WhoGetsIn, form.copy(spots = "0", closesOn = form.date)))

    @Test
    fun extrasWithoutAConnection() =
        checkToTheEnd("create-4-offline", create(FormStep.Extras, progress = Progress.Failed(Saving.Reason.NoConnection)))

    private val face = CardFace(longName, 999, CardPicture.Spade("Wednesday, Sep 29", "10:30 AM", SpadePosition.forEvent("chess")))

    @Test
    fun ready() = checkToTheEnd("ready") {
        EventReadyPage(face, ShownCode.Works(eventLink("Xk29fLq0aBcDeFgHiJkL")), isPrivate = false, noon, EventReadyTaps({}, {}, {}))
    }

    @Test
    fun readyAndPrivateWithoutAConnection() = checkToTheEnd("ready-offline") {
        EventReadyPage(face, ShownCode.Missing(Saving.Reason.NoConnection), isPrivate = true, noon, EventReadyTaps({}, {}, {}))
    }

    private val event = form.toDraft(ZoneId.systemDefault()).toEvent("olga", "Olga").copy(id = "chess", waitingCount = 1340, takenSpots = 2)
    private val open = EditEventState.Open(event, FormState(form, FormStep.WhenAndWhere))

    private fun edit(state: EditEventState): @Composable () -> Unit = { EditEventPage(state, today, EditEventTaps(formTaps, {}, {}, {})) }

    private fun question(question: EditQuestion): @Composable () -> Unit = {
        val moved = open.copy(filled = FormState(form.copy(date = today.plusDays(300), time = LocalTime.NOON, place = "Library")))
        Box(Modifier.background(Lottery.colors.raised)) { EditQuestionContent(question, moved, EditQuestionTaps({}, {}, {}, {})) }
    }

    @Test
    fun editing() = checkToTheEnd("edit", edit(open))

    @Test
    fun editingWithoutTellingPeople() = checkToTheEnd("edit-not-told", edit(open.copy(progress = EditProgress.NotTold(emptySet()))))

    @Test
    fun notYours() = check("edit-not-yours", edit(EditEventState.NotYours))

    @Test
    fun willNotLoad() = check("edit-unreachable", edit(EditEventState.Unreachable))

    @Test
    fun tellingPeople() = check("question-tell", question(EditQuestion.TellPeople))

    @Test
    fun savingFirst() = check("question-save-first", question(EditQuestion.SaveFirst))

    @Test
    fun pickingADay() = checkDialog("pick-day") { PickDay(form.date, today, {}, {}) }

    @Test
    fun pickingATime() = checkDialog("pick-time") { PickTime(form.time, {}, {}) }

    /** What's inside these is Android's own, so only the picture is worth a look. */
    private fun checkDialog(name: String, content: @Composable () -> Unit) {
        compose.setContent { EventLotteryTheme(dark = false, content) }
        compose.waitForIdle()
        compose.onNode(isDialog()).saveScreenshot("$phone-$name")
    }

    companion object {
        @JvmStatic
        @Parameters(name = "{0}")
        fun phones() = Phone.entries.map { arrayOf(it) }
    }
}
