package io.github.itsayyy.eventlottery.navigation

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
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

    private fun save(name: String, dark: Boolean) {
        compose.setContent { EventLotteryTheme(dark) { AppNavigation() } }
        compose.onRoot().saveScreenshot(name)
    }
}
