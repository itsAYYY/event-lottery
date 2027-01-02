package io.github.itsayyy.eventlottery.profile

import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import io.github.itsayyy.eventlottery.alerts.Person
import io.github.itsayyy.eventlottery.finding.openEvent
import io.github.itsayyy.eventlottery.navigation.DeleteProfile
import io.github.itsayyy.eventlottery.navigation.MyProfile
import io.github.itsayyy.eventlottery.organizing.HandoverPlan
import io.github.itsayyy.eventlottery.parts.BottomMessages
import io.github.itsayyy.eventlottery.parts.LocalBottomMessages
import io.github.itsayyy.eventlottery.parts.Page
import io.github.itsayyy.eventlottery.theme.EventLotteryTheme
import java.time.Instant
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Olga deletes her profile, from choosing what happens to her swimming lessons until she's back on her profile. */
@RunWith(RobolectricTestRunner::class)
class DeleteProfileScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val messages = BottomMessages()
    private lateinit var navController: NavHostController
    private val carriedOut = mutableListOf<Map<String, EventPlan>>()
    private var answer: AccountResult = AccountResult.Done

    private fun openThePage(helper: Person, account: Account? = null) {
        val swim = openEvent("swim", Instant.now()).copy(organizerIds = listOf("olga", helper.userId))
        val model = DeleteProfileViewModel(
            account = MutableStateFlow(SignIn.Done("olga", account)),
            findEvents = { OwnEvents.Found(listOf(OwnEvent(swim, listOf(helper)))) },
            delete = { _, plans ->
                carriedOut += plans
                answer
            },
        )
        compose.setContent {
            navController = rememberNavController()
            EventLotteryTheme {
                CompositionLocalProvider(LocalBottomMessages provides messages) {
                    NavHost(navController, startDestination = MyProfile) {
                        composable<MyProfile> { Page("Profile") { Text("Your own card") } }
                        composable<DeleteProfile> { DeleteProfileScreen(navController, model) }
                    }
                }
            }
        }
        compose.runOnIdle { navController.navigate(DeleteProfile) }
    }

    private fun tapDelete() = compose.onNode(hasText("Delete my profile") and hasClickAction()).performClick()

    private fun handItOverTo(name: String) {
        compose.onNodeWithText("Hand it over").performScrollTo().performClick()
        compose.onNodeWithText(name).performScrollTo().performClick()
        compose.onNode(hasText("Ask ", substring = true) and hasClickAction()).performClick()
    }

    @Test
    fun anEventWithoutAChoiceStopsIt() {
        openThePage(Person("priya", "Priya Raman"))
        tapDelete()
        compose.onNodeWithText("Choose what happens to each event first.").assertIsDisplayed()
        compose.onNodeWithText("Delete your profile?").assertDoesNotExist()
    }

    @Test
    fun handingOverAndDeletingEndsOnTheProfile() {
        openThePage(Person("priya", "Priya Raman"))
        handItOverTo("Priya Raman")
        compose.onNodeWithText("Priya gets asked once your profile is deleted.").assertIsDisplayed()
        tapDelete()
        assertEquals("not before she says yes", 0, carriedOut.size)
        compose.onNodeWithText("Delete it").performClick()

        val plan = HandoverPlan(
            people = listOf("priya"),
            hoursEach = 24,
            askText = "Olga wants you to be the owner of Learn to swim. You have 1 day to answer.",
            refusedText = "Learn to swim isn't happening any more, because nobody could take it over.",
        )
        assertEquals(mapOf("swim" to EventPlan.HandOver(plan)), carriedOut.single())
        compose.onNodeWithText("Your own card").assertIsDisplayed()
        compose.onNodeWithText("Your profile is gone.").assertIsDisplayed()
    }

    @Test
    fun thePageScrollsToWhatWentWrong() {
        answer = AccountResult.Problem.NoConnection
        openThePage(Person("priya", "Priya Raman"), Account("olga@example.com", isConfirmed = true))
        compose.onNodeWithText("Take it down").performScrollTo().performClick()
        compose.onNodeWithText("You leave every draw", substring = true).performScrollTo()
        tapDelete()
        compose.onNodeWithText("Type your password to delete your profile.").assertIsDisplayed()

        compose.onNode(hasSetTextAction()).performTextInput("secret")
        tapDelete()
        compose.onNodeWithText("Delete it").performClick()
        val notice = compose.onNodeWithText("You're offline, so your profile isn't deleted yet. Try again once you're connected.")
        notice.assertIsDisplayed()
        val title = compose.onNode(hasText("Delete my profile") and !hasClickAction())
        assertTrue("it isn't under the title", notice.getBoundsInRoot().top >= title.getBoundsInRoot().bottom)
    }

    @Test
    fun aCoOrganizerWithoutANameCanBeAskedToo() {
        openThePage(Person("scanned", ""))
        handItOverTo("No name yet")
        compose.onNodeWithText("They get asked once your profile is deleted.").assertIsDisplayed()
    }
}
