package io.github.itsayyy.eventlottery.admin

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.itsayyy.eventlottery.data.AlertLogLine
import io.github.itsayyy.eventlottery.data.Comment
import io.github.itsayyy.eventlottery.data.Poster
import io.github.itsayyy.eventlottery.data.Profile
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.noon
import io.github.itsayyy.eventlottery.finding.openEvent
import io.github.itsayyy.eventlottery.organizing.Saving
import io.github.itsayyy.eventlottery.parts.AskContent
import io.github.itsayyy.eventlottery.theme.EventLotteryTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** What the admin page offers for each kind of line, and what its questions say. */
@RunWith(RobolectricTestRunner::class)
class AdminPageTest {
    @get:Rule
    val compose = createComposeRule()

    private val asked = mutableListOf<AdminLine>()
    private val opened = mutableListOf<AdminList>()
    private var timesMore = 0
    private val taps = AdminTaps({}, { opened += it }, { asked += it }, { timesMore++ }, {})
    private val lookups = AdminLookups({ Live.Here<Poster?>(null) }, { "Learn to swim" }, { if (it == "ana") 2 else 0 })

    private fun show(open: AdminList, vararg lines: AdminLine, state: AdminState = AdminState()) = compose.setContent {
        EventLotteryTheme { AdminPage(state.copy(open = open, lines = Live.Here(lines.toList())), noon, lookups, taps) }
    }

    private fun showQuestion(question: RemoveQuestion) =
        compose.setContent { EventLotteryTheme { AskContent(question.asAsk(), {}, {}, {}) } }

    private fun person(id: String, name: String) = AdminLine.OfPerson(Member(id, Profile(name, "$id@example.com")))

    @Test
    fun aRemovedEventCannotBeRemovedAgain() {
        val swim = AdminLine.OfEvent(openEvent("swim"))
        show(AdminList.Events, swim, AdminLine.OfEvent(openEvent("yoga").copy(name = "Sunrise yoga", removed = true)))
        compose.onNodeWithText("Removed").assertExists()
        compose.onNodeWithContentDescription("Remove Sunrise yoga").assertDoesNotExist()
        compose.onNodeWithContentDescription("Remove Learn to swim").performClick()
        assertEquals(listOf<AdminLine>(swim), asked)
    }

    @Test
    fun adminsDeleteTheirOwnProfileSomewhereElse() {
        show(AdminList.People, person("amir", "Amir"), person("ana", "Ana"), state = AdminState(me = "amir"))
        compose.onNodeWithText("This is you").assertExists()
        compose.onNodeWithContentDescription("Remove Amir").assertDoesNotExist()
        compose.onNodeWithContentDescription("Remove Ana").assertExists()
        compose.onNodeWithText("Runs 2 events").assertExists()
    }

    @Test
    fun somethingThatIsBeingRemovedCannotBeTappedAgain() {
        val ana = person("ana", "Ana")
        show(AdminList.People, ana, state = AdminState(busy = setOf(ana.key)))
        compose.onNodeWithContentDescription("Remove Ana").assertIsNotEnabled().performClick()
        assertEquals(emptyList<AdminLine>(), asked)
    }

    @Test
    fun messagesCanOnlyBeRead() {
        val message = AlertLogLine("one", "swim", "Learn to swim", "olga", "Olga", text = "Bring a towel.", recipients = 1)
        show(AdminList.Messages, AdminLine.OfMessage(message))
        compose.onNodeWithText("Bring a towel.").assertExists()
        compose.onNodeWithText("To 1 person, about Learn to swim").assertExists()
        compose.onNodeWithText("Remove").assertDoesNotExist()
    }

    @Test
    fun aCommentSaysWhichEventItIsOn() {
        show(AdminList.Comments, AdminLine.OfComment(PostedComment("swim", Comment("one", "ana", "Ana", "Do I need goggles?"))))
        compose.onNodeWithText("On Learn to swim").assertExists()
        compose.onNodeWithContentDescription("Remove Ana's comment").assertExists()
    }

    @Test
    fun theTabsOpenTheOtherLists() {
        show(AdminList.Comments)
        compose.onNodeWithText("Comments").assertIsSelected()
        compose.onNodeWithText("No comments").assertExists()
        compose.onNodeWithText("Posters").performClick()
        assertEquals(listOf(AdminList.Posters), opened)
    }

    @Test
    fun theEndOfTheListAsksForMoreOnce() {
        show(AdminList.People, person("ana", "Ana"), state = AdminState(hasMore = true))
        compose.onNodeWithText("Getting more").assertExists()
        assertEquals(1, timesMore)
    }

    @Test
    fun theQuestionAboutAnEventSaysHowManyPeopleJoined() {
        showQuestion(RemoveQuestion(AdminLine.OfEvent(openEvent().copy(waitingCount = 1200, takenSpots = 34))))
        compose.onNodeWithText("Remove Learn to swim?").assertExists()
        compose.onNodeWithText("The 1,234 people who joined don't get an alert", substring = true).assertExists()
    }

    @Test
    fun theQuestionAboutAnOrganizerNamesTheirEvents() {
        showQuestion(RemoveQuestion(person("ana", "Ana"), listOf("Pottery class", "Open mic", "Choir", "Chess")))
        compose.onNodeWithText("The 4 events they run come down: Pottery class, Open mic and 2 more.", substring = true).assertExists()
    }

    @Test
    fun theQuestionAboutSomeoneWithoutEventsDoesNotMentionAny() {
        showQuestion(RemoveQuestion(person("ana", "Ana")))
        compose.onNodeWithText("They leave every draw", substring = true).assertExists()
        compose.onNodeWithText("they run", substring = true).assertDoesNotExist()
    }

    @Test
    fun aConnectionThatDropsHalfwayIsNotTheSameAsNotStarting() {
        val ana = person("ana", "Ana")
        compose.setContent {
            Column {
                Text(RemoveNote(ana, Saving.Reason.NoConnection).text())
                Text(RemoveNote(ana, Saving.Reason.NoConnection, hasStarted = false).text())
            }
        }
        compose.onNodeWithText("The connection dropped, so Ana may not be gone completely. Try again.").assertExists()
        compose.onNodeWithText("You're offline, so nothing was removed.").assertExists()
    }
}
