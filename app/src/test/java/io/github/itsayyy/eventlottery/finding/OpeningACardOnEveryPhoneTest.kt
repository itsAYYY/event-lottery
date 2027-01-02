package io.github.itsayyy.eventlottery.finding

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import io.github.itsayyy.eventlottery.Phone
import io.github.itsayyy.eventlottery.saveScreenshot
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.ParameterizedRobolectricTestRunner.Parameters

/** Pictures of a card growing into its event's page and back, a few milliseconds apart. */
@RunWith(ParameterizedRobolectricTestRunner::class)
class OpeningACardOnEveryPhoneTest(private val phone: Phone) {
    @get:Rule(order = 0)
    val onThisPhone = phone.onThisPhone()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private val app by lazy { OpeningACard(compose) }

    private fun saveFrames(name: String) {
        var passed = 0
        for (moment in listOf(48, 112, 176, 256, 400)) {
            compose.mainClock.advanceTimeBy((moment - passed).toLong())
            passed = moment
            compose.onRoot().saveScreenshot("$phone-grow-$name-$moment")
        }
    }

    private fun openAndGoBack(name: String) {
        app.stopTheClock()
        compose.runOnUiThread { app.open(name) }
        saveFrames("$name-in")
        compose.mainClock.advanceTimeBy(500)
        compose.runOnUiThread { app.navController.popBackStack() }
        saveFrames("$name-out")
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
    }

    @Test
    fun fromTheGrid() {
        app.show()
        app.scrollTo("Trivia")
        openAndGoBack("Trivia")
    }

    @Test
    fun withAWidePosterFromTheGrid() {
        app.show()
        app.scrollTo("Pottery")
        openAndGoBack("Pottery")
    }

    @Test
    fun fromTheHand() {
        app.show()
        openAndGoBack("Balcony garden")
    }

    companion object {
        @JvmStatic
        @Parameters(name = "{0}")
        fun phones() = Phone.entries
    }
}
