package io.github.itsayyy.eventlottery

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import io.github.itsayyy.eventlottery.data.ALERTS_LINK
import io.github.itsayyy.eventlottery.data.eventLink
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** Opening the app from something outside it, like a notification. An event's page has no tabs under it. */
@RunWith(RobolectricTestRunner::class)
class OpeningAnEventTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val context: Context get() = RuntimeEnvironment.getApplication()
    private val whatsOnTab = hasText("What's on") and isSelectable()

    private fun intentFor(link: String) = Intent(context, MainActivity::class.java).setData(Uri.parse(link))

    @Test
    fun aLinkOpensItsEventAndBackLeadsToTheEventsList() {
        ActivityScenario.launch<MainActivity>(intentFor(eventLink("swim"))).use { app ->
            compose.onNode(whatsOnTab).assertDoesNotExist()
            app.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            compose.onNode(whatsOnTab).assertIsDisplayed()
        }
    }

    @Test
    fun aLinkAlsoOpensItsEventWhenTheAppWasAlreadyOpen() {
        ActivityScenario.launch<MainActivity>(Intent(context, MainActivity::class.java)).use { app ->
            compose.onNode(whatsOnTab).assertIsDisplayed()
            app.onActivity {
                InstrumentationRegistry.getInstrumentation().callActivityOnNewIntent(it, intentFor(eventLink("swim")))
            }
            compose.onNode(whatsOnTab).assertDoesNotExist()
        }
    }

    @Test
    fun comingBackFromTheRecentAppsDoesNotOpenTheEventAgain() {
        val again = intentFor(eventLink("swim")).addFlags(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY)
        ActivityScenario.launch<MainActivity>(again).use { compose.onNode(whatsOnTab).assertIsDisplayed() }
    }

    @Test
    fun theLinkForAlertsOpensTheirTabAndBackLeadsToTheEventsList() {
        ActivityScenario.launch<MainActivity>(intentFor(ALERTS_LINK)).use { app ->
            compose.onNode(hasText("Alerts") and isSelectable()).assertIsSelected()
            app.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            compose.onNode(whatsOnTab).assertIsSelected()
        }
    }

    @Test
    fun theLinkForAlertsWorksFromInsideAnEventThatWasOpenedThere() {
        ActivityScenario.launch<MainActivity>(intentFor(ALERTS_LINK)).use { app ->
            fun open(link: String) =
                app.onActivity { InstrumentationRegistry.getInstrumentation().callActivityOnNewIntent(it, intentFor(link)) }
            compose.waitForIdle()
            open(eventLink("swim"))
            compose.onNode(whatsOnTab).assertDoesNotExist()
            open(ALERTS_LINK)
            compose.onNode(hasText("Alerts") and isSelectable()).assertIsSelected()
        }
    }

    @Test
    fun aLinkToSomethingElseOpensTheEventsList() {
        ActivityScenario.launch<MainActivity>(intentFor("https://example.com/swim")).use {
            compose.onNode(whatsOnTab).assertIsDisplayed()
        }
    }
}
