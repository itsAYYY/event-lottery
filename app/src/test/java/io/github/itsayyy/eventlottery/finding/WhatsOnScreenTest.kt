package io.github.itsayyy.eventlottery.finding

import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import io.github.itsayyy.eventlottery.data.Entry
import io.github.itsayyy.eventlottery.navigation.MyProfile
import io.github.itsayyy.eventlottery.navigation.WhatsOn
import io.github.itsayyy.eventlottery.organizing.DraftStore
import io.github.itsayyy.eventlottery.parts.BottomMessages
import io.github.itsayyy.eventlottery.parts.LocalBottomMessages
import io.github.itsayyy.eventlottery.parts.Page
import io.github.itsayyy.eventlottery.profile.SignIn
import io.github.itsayyy.eventlottery.theme.EventLotteryTheme
import java.time.Instant
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** What the messages at the bottom offer, also after someone went to another screen. */
@RunWith(RobolectricTestRunner::class)
class WhatsOnScreenTest {
    @get:Rule
    val compose = createComposeRule()

    @get:Rule
    val folder = TemporaryFolder()

    private val messages = BottomMessages()
    private lateinit var navController: NavHostController
    private val entries = MutableStateFlow<Live<List<Entry>>>(Live.Here(listOf(Entry("ana", "swim"))))
    private var whyNot: JoinResult? = null

    private fun openTheList() {
        val now = Instant.now()
        val model = WhatsOnViewModel(
            publicEvents = flowOf(Live.Here(listOf(openEvent("swim", now)))),
            myEntries = entries,
            minutes = flowOf(now),
            signIn = flowOf(SignIn.Done("ana")),
            drafts = DraftStore(folder.root),
            changes = WhatsOnChanges(
                join = { eventId, _ ->
                    if (whyNot == null) entries.value = Live.Here(listOf(Entry("ana", eventId)))
                    whyNot ?: JoinResult.Joined
                },
                leave = {
                    entries.value = Live.Here(emptyList())
                    LeaveResult.Left
                },
                findPhone = { null },
                sendConfirmation = {},
                signInAgain = {},
            ),
            poster = { flowOf(Live.Here(null)) },
        )
        compose.setContent {
            navController = rememberNavController()
            EventLotteryTheme {
                CompositionLocalProvider(LocalBottomMessages provides messages) {
                    NavHost(navController, startDestination = WhatsOn) {
                        composable<WhatsOn> { WhatsOnScreen(navController, model) }
                        composable<MyProfile> { Page("Profile") { Text("Their name") } }
                    }
                }
            }
        }
    }

    private fun leaveAndOpenTheProfile() {
        openTheList()
        compose.onNodeWithText("Leave the draw").performClick()
        compose.onNodeWithText("You left the draw.").assertIsDisplayed()
        compose.runOnIdle { navController.navigate(MyProfile) }
        compose.onNodeWithText("Their name").assertIsDisplayed()
    }

    @Test
    fun leavingCanBeUndone() {
        openTheList()
        compose.onNodeWithText("Leave the draw").performClick()
        compose.onNodeWithText("Join the draw").assertExists()
        compose.onNodeWithText("Undo").performClick()
        compose.onNodeWithText("Leave the draw").assertExists()
        compose.onNodeWithText("You left the draw.").assertDoesNotExist()
    }

    @Test
    fun undoOnAnotherScreenGoesBackAndJoinsAgain() {
        leaveAndOpenTheProfile()
        compose.onNodeWithText("Undo").performClick()
        compose.onNodeWithText("Leave the draw").assertExists()
        assertEquals(Live.Here(listOf(Entry("ana", "swim"))), entries.value)
    }

    @Test
    fun whatUndoNeedsIsAskedEvenFromAnotherScreen() {
        leaveAndOpenTheProfile()
        whyNot = JoinResult.NeedsLocation
        compose.onNodeWithText("Undo").performClick()
        compose.onNodeWithText("Share where you are?").assertExists()
    }

    @Test
    fun whenUndoComesTooLateItSaysWhy() {
        leaveAndOpenTheProfile()
        whyNot = JoinResult.Full
        compose.onNodeWithText("Undo").performClick()
        compose.onNodeWithText("The waiting list just filled up.").assertIsDisplayed()
    }
}
