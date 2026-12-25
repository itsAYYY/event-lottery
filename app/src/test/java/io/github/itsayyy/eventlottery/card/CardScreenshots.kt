package io.github.itsayyy.eventlottery.card

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import io.github.itsayyy.eventlottery.picture
import io.github.itsayyy.eventlottery.theme.EventLotteryTheme
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Saves pictures of every kind of card to app/build/screenshots, to look at after each run. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w860dp-h620dp-xhdpi")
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

    private fun save(name: String, dark: Boolean, cards: @Composable () -> Unit) {
        compose.setContent { EventLotteryTheme(dark, cards) }
        val file = File("build/screenshots/$name.png")
        file.parentFile?.mkdirs()
        file.outputStream().use {
            compose.onRoot().picture().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }
}
