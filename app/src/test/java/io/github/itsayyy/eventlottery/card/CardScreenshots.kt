package io.github.itsayyy.eventlottery.card

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import io.github.itsayyy.eventlottery.saveScreenshot
import io.github.itsayyy.eventlottery.theme.EventLotteryTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Pictures of every kind of card. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w860dp-h760dp-xhdpi")
class CardScreenshots {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun cardsInLightMode() = save("cards-light", dark = false) { CardGallery() }

    @Test
    fun cardsInDarkMode() = save("cards-dark", dark = true) { CardGallery() }

    @Test
    fun backsInLightMode() = save("backs-light", dark = false) { BackGallery() }

    @Test
    fun backsInDarkMode() = save("backs-dark", dark = true) { BackGallery() }

    @Test
    fun foilInLightMode() = save("foil-light", dark = false) { FoilGallery() }

    private fun save(name: String, dark: Boolean, cards: @Composable () -> Unit) {
        compose.setContent { EventLotteryTheme(dark, cards) }
        compose.onRoot().saveScreenshot(name)
    }
}
