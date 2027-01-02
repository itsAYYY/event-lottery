package io.github.itsayyy.eventlottery.navigation

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import io.github.itsayyy.eventlottery.assertTextFits
import io.github.itsayyy.eventlottery.saveScreenshot
import io.github.itsayyy.eventlottery.theme.EventLotteryTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Pictures of the empty app with its floating bar. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w412dp-h400dp-xhdpi")
class FloatingBarScreenshots {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun barInLightMode() = save("bar-light", dark = false)

    @Test
    fun barInDarkMode() = save("bar-dark", dark = true)

    @Test
    fun barWithAlertsWaiting() = saveBars("bar-waiting")

    @Test
    @Config(qualifiers = "w320dp-h400dp-xhdpi")
    fun barOnASmallPhone() = saveBars("bar-small")

    @Test
    @Config(qualifiers = "w360dp-h400dp-xhdpi", fontScale = 2f)
    fun barWithTheLargestText() = saveBars("bar-text")

    /** Every tab open once, with and without a number. */
    private fun saveBars(name: String) {
        compose.setContent {
            EventLotteryTheme(dark = false) {
                Column { listOf(Tab.WhatsOn to 0, Tab.Alerts to 0, Tab.Mine to 3, Tab.Alerts to 12).forEach { (tab, waiting) -> FloatingBar(tab, {}, waiting = waiting) } }
            }
        }
        compose.onRoot().saveScreenshot(name)
        compose.assertTextFits()
    }

    private fun save(name: String, dark: Boolean) {
        compose.setContent { EventLotteryTheme(dark) { AppNavigation() } }
        compose.onRoot().saveScreenshot(name)
    }
}
