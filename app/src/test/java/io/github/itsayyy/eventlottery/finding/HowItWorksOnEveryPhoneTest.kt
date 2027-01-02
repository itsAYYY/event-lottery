package io.github.itsayyy.eventlottery.finding

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import io.github.itsayyy.eventlottery.Phone
import io.github.itsayyy.eventlottery.checkToTheEnd
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.ParameterizedRobolectricTestRunner.Parameters

/** How the draw works, on a small phone, a big one, and with very large text. */
@RunWith(ParameterizedRobolectricTestRunner::class)
class HowItWorksOnEveryPhoneTest(private val phone: Phone) {
    @get:Rule(order = 0)
    val onThisPhone = phone.onThisPhone()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private val painting = openEvent().copy(name = "Watercolour painting for complete beginners", waitingCount = 1240, answerDays = 1)

    private fun show(name: String, state: HowItWorksState, dark: Boolean = false) =
        compose.checkToTheEnd(phone, "how-$name", dark) { HowItWorksPage(state, onBack = {}) }

    @Test
    fun fromProfile() {
        show("profile", HowItWorksState())
        compose.onNodeWithText("It's not over").assertExists()
    }

    @Test
    fun fromAnEvent() {
        show("event", HowItWorksState(painting, painting.chances(noon)))
        compose.onNodeWithText("1,240 waiting for 20 spots. Drawn right now, about 1\u00A0in\u00A060 people would get one.").assertExists()
        compose.onNodeWithText("If you got a spot, you have 1 day to say yes.", substring = true).assertExists()
    }

    @Test
    fun withASpotForEveryone() {
        show("everyone", HowItWorksState(openEvent().copy(waitingCount = 3), Chances(1, 1)), dark = true)
        compose.onNodeWithText("3 waiting for 20 spots. Drawn right now, everyone would get one.").assertExists()
    }

    companion object {
        @JvmStatic
        @Parameters(name = "{0}")
        fun phones() = Phone.entries
    }
}
