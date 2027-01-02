package io.github.itsayyy.eventlottery.navigation

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import io.github.itsayyy.eventlottery.theme.EventLotteryTheme
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AppNavigationTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private lateinit var navController: NavHostController

    @Before
    fun openTheApp() {
        compose.setContent {
            navController = rememberNavController()
            EventLotteryTheme { AppNavigation(navController) }
        }
    }

    private fun tab(name: String) = compose.onNode(hasText(name) and isSelectable())

    private fun open(route: Any) = compose.runOnIdle { navController.navigate(route) }

    @Test
    fun startsOnWhatsOn() {
        tab("What's on").assertIsSelected()
    }

    @Test
    fun eachTabOpensItsSection() {
        tab("Mine").performClick()
        tab("Mine").assertIsSelected()
        tab("Alerts").performClick()
        tab("Alerts").assertIsSelected()
        tab("Profile").performClick()
        tab("Profile").assertIsSelected()
    }

    @Test
    fun backFromAnotherTabReturnsToWhatsOn() {
        tab("Mine").performClick()
        tab("Alerts").performClick()
        tab("Alerts").assertIsSelected()
        compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
        tab("What's on").assertIsSelected()
    }

    @Test
    fun theBarIsHiddenInsideAnEvent() {
        open(EventPage("swim"))
        compose.onNodeWithText("Getting the event").assertIsDisplayed()
        tab("What's on").assertDoesNotExist()
    }

    @Test
    fun backFromAScreenInsideATabReturnsToThatTab() {
        tab("Profile").performClick()
        open(Admin)
        compose.onNodeWithText("Admin").assertIsDisplayed()
        compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
        tab("Profile").assertIsSelected()
    }

    @Test
    fun screensFromEveryFolderCanBeOpened() {
        open(AddPoster("swim"))
        compose.onNodeWithText("Add a poster").assertIsDisplayed()
        open(Draw("swim"))
        compose.onNodeWithText("The draw").assertIsDisplayed()
        open(SendMessage("swim"))
        compose.onNodeWithText("Send a message").assertIsDisplayed()
        open(Search)
        compose.onNodeWithText("Search").assertIsDisplayed()
        open(ScanCode)
        compose.onNodeWithText("Scan a code to open its event").assertIsDisplayed()
    }
}
