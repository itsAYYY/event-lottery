package io.github.itsayyy.eventlottery.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import io.github.itsayyy.eventlottery.Phone
import io.github.itsayyy.eventlottery.alerts.Person
import io.github.itsayyy.eventlottery.check
import io.github.itsayyy.eventlottery.checkToTheEnd
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.Problem
import io.github.itsayyy.eventlottery.finding.noon
import io.github.itsayyy.eventlottery.finding.openEvent
import io.github.itsayyy.eventlottery.parts.AskContent
import io.github.itsayyy.eventlottery.theme.Lottery
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.ParameterizedRobolectricTestRunner.Parameters

/** Deleting a profile on a small phone, a big one, and with very large text. */
@RunWith(ParameterizedRobolectricTestRunner::class)
class DeletingOnEveryPhoneTest(private val phone: Phone) {
    @get:Rule(order = 0)
    val onThisPhone = phone.onThisPhone()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private val helpers = listOf(Person("priya", "Priya Raman"), Person("grace", "Grace Hollis-Montgomery"))
    private val knitting = OwnEvent(openEvent("knit").copy(name = "Learn to knit", organizerIds = listOf("olga", "priya", "grace")), helpers)
    private val games = OwnEvent(openEvent("games").copy(name = "Board game night"), emptyList())
    private val both = DeletingState(Live.Here(listOf(knitting, games)))
    private val account = Account("olga@example.com", isConfirmed = true)

    private fun checkPage(name: String, state: DeletingState, account: Account? = null, dark: Boolean = false) = compose.checkToTheEnd(phone, "delete-$name", dark) {
        DeleteProfilePage(state, me = "olga", account, noon, posterOf = { Live.Here(null) }, DeletingTaps({}))
    }

    @Test
    fun nothingChosenYet() = checkPage("events", both)

    @Test
    fun everythingChosen() = checkPage(
        "chosen",
        both.copy(choices = mapOf("knit" to EventChoice.HandOver(helpers, 24), "games" to EventChoice.TakeDown), isBusy = true),
        account,
        dark = true,
    )

    @Test
    fun withoutEvents() = checkPage("simple", DeletingState(Live.Here(emptyList())))

    @Test
    fun wrongPassword() = checkPage("password", both.copy(password = "secret", problem = DeletingProblem.PasswordWrong), account)

    @Test
    fun withGoogle() = checkPage("google", DeletingState(Live.Here(emptyList()), problem = DeletingProblem.NoConnection), account.copy(hasPassword = false))

    @Test
    fun somethingChanged() = checkPage("changed", both.copy(changed = listOf("Learn to knit")))

    @Test
    fun wontLoad() = checkPage("failed", DeletingState(Live.Failed(Problem.NoConnection)))

    @Test
    fun askingIfTheyAreSure() = compose.check(phone, "delete-sure") { Box(Modifier.background(Lottery.colors.raised)) { AskContent(deleteQuestion(), {}, {}, {}) } }

    companion object {
        @JvmStatic
        @Parameters(name = "{0}")
        fun phones() = Phone.entries
    }
}
