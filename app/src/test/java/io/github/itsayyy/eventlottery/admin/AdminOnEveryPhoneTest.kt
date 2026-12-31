package io.github.itsayyy.eventlottery.admin

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import com.google.firebase.firestore.Blob
import io.github.itsayyy.eventlottery.Phone
import io.github.itsayyy.eventlottery.assertTextFits
import io.github.itsayyy.eventlottery.data.AlertLogLine
import io.github.itsayyy.eventlottery.data.Comment
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.data.Poster
import io.github.itsayyy.eventlottery.data.Profile
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.Problem
import io.github.itsayyy.eventlottery.finding.noon
import io.github.itsayyy.eventlottery.finding.openEvent
import io.github.itsayyy.eventlottery.finding.saved
import io.github.itsayyy.eventlottery.parts.AskContent
import io.github.itsayyy.eventlottery.saveScreenshot
import io.github.itsayyy.eventlottery.theme.EventLotteryTheme
import io.github.itsayyy.eventlottery.theme.Lottery
import java.io.ByteArrayOutputStream
import java.time.Duration
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.ParameterizedRobolectricTestRunner.Parameters

/** The admin page on a small phone, a big one, and with very large text. */
@RunWith(ParameterizedRobolectricTestRunner::class)
class AdminOnEveryPhoneTest(private val phone: Phone) {
    @get:Rule(order = 0)
    val onThisPhone = phone.onThisPhone()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private fun event(id: String, name: String, by: String, waiting: Int) =
        openEvent(id).copy(name = name, ownerName = by, waitingCount = waiting, hasPoster = id != "swim")

    private val events: List<Event> = listOf(
        event("swim", "Learn to swim", "Riverside Recreation Centre", 48),
        event("chess", "Chess club", "Priya Raman", 24).copy(inviteOnly = true),
        event("disco", "Roller disco", "Northside Arena", 1),
        event("yoga", "Sunrise yoga", "Hill Park Neighbours", 0).copy(removed = true),
        event("paint", "Beginner watercolour workshop", "Oak Hall", 1248),
        event("run", "River run", "Hill Park Neighbours", 41),
    )
    private val people = listOf(
        "Aymaan Khan" to "7805550142",
        "Amara Osei" to null,
        "Bartholomew Featherstonehaugh" to "7805550145",
        "Clara Engel" to null,
        "Dev Farooq" to null,
    ).map { (name, number) ->
        val id = name.substringBefore(' ').lowercase()
        AdminLine.OfPerson(Member(id, Profile(name, "${name.replace(' ', '.').lowercase()}@example.com", number)))
    }

    private fun ago(minutes: Long) = (noon - Duration.ofMinutes(minutes)).saved()

    private val comments = listOf(
        Comment("1", "r", "Riverside Recreation Centre", "Yes, we move it to the greenhouse.", createdAt = ago(300)),
        Comment("2", "t", "Tomas", "Do I need goggles?", createdAt = ago(4_500)),
        Comment("3", "g", "Grace", "I went last year. Bring an old shirt, because the paint doesn't come out.", createdAt = ago(0)),
    ).mapIndexed { index, comment -> AdminLine.OfComment(PostedComment(events[index * 2].id, comment)) }

    private val messages = listOf(
        AlertLogLine("1", "swim", "Learn to swim", "r", "Riverside Recreation Centre", text = "We're meeting at the front desk at 5:45.", recipients = 48, sentAt = ago(10)),
        AlertLogLine("2", "chess", "Chess club", "p", "Priya Raman", text = "You can join the draw for Chess club.", recipients = 1, sentAt = ago(3_000)),
    ).map(AdminLine::OfMessage)

    private val poster = Poster("chess", pretendPicture(), background = "#E8502A")
    private val lookups = AdminLookups(
        poster = { id -> if (id == "paint") Live.Loading else Live.Here(poster) },
        eventName = { id -> events.first { it.id == id }.name },
        eventsRunBy = { if (it == "amara") 2 else 0 },
    )
    private val numbers = mapOf(AdminList.Events to 31, AdminList.People to 1480, AdminList.Posters to 12, AdminList.Comments to 63, AdminList.Messages to 27)
    private val nothing = AdminTaps({}, {}, {}, {}, {})

    private fun pretendPicture(): Blob {
        val picture = Bitmap.createBitmap(250, 350, Bitmap.Config.ARGB_8888)
        val paint = Paint().apply { color = Color.rgb(255, 201, 60) }
        Canvas(picture).apply { drawColor(Color.rgb(232, 80, 42)) }.drawCircle(125f, 150f, 80f, paint)
        return Blob.fromBytes(ByteArrayOutputStream().also { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray())
    }

    private fun check(name: String, dark: Boolean = false, content: @Composable () -> Unit) {
        compose.setContent { EventLotteryTheme(dark, content) }
        compose.waitForIdle()
        compose.onRoot().saveScreenshot("$phone-$name")
        compose.assertTextFits()
        val page = compose.onAllNodes(hasScrollAction())
        if (page.fetchSemanticsNodes().isEmpty()) return
        // Only what's on the screen is drawn, so look again further down.
        repeat(4) {
            page[0].performTouchInput { swipeUp(durationMillis = 400) }
            compose.waitForIdle()
            compose.assertTextFits()
        }
        compose.onRoot().saveScreenshot("$phone-$name-end")
    }

    private fun checkList(open: AdminList, lines: List<AdminLine>, state: AdminState = AdminState(), dark: Boolean = false) =
        check("admin-${open.name.lowercase()}" + if (dark) "-dark" else "", dark) {
            AdminPage(state.copy(open = open, numbers = numbers, lines = Live.Here(lines)), noon, lookups, nothing)
        }

    private fun checkQuestion(name: String, question: RemoveQuestion) = check("admin-ask-$name") {
        Box(Modifier.background(Lottery.colors.raised)) { AskContent(question.asAsk(), {}, {}, {}) }
    }

    @Test
    fun allEvents() = checkList(AdminList.Events, events.map(AdminLine::OfEvent), AdminState(hasMore = true, busy = setOf("event disco")))

    @Test
    fun eventsInTheDark() = checkList(AdminList.Events, events.map(AdminLine::OfEvent), dark = true)

    @Test
    fun everyone() = checkList(AdminList.People, people, AdminState(me = "aymaan"))

    @Test
    fun allPosters() = checkList(AdminList.Posters, events.drop(1).map(AdminLine::OfPoster), AdminState(busy = setOf("poster disco")))

    @Test
    fun allComments() = checkList(AdminList.Comments, comments)

    @Test
    fun allMessages() = checkList(AdminList.Messages, messages)

    @Test
    fun anOldListWithoutAConnection() = check("admin-old") {
        AdminPage(AdminState(AdminList.People, lines = Live.Here(people, isOld = true)), noon, lookups, nothing)
    }

    @Test
    fun nothingInTheList() = check("admin-empty") {
        AdminPage(AdminState(AdminList.Comments, numbers + (AdminList.Comments to 0), Live.Here(emptyList())), noon, lookups, nothing)
    }

    @Test
    fun wontLoad() = check("admin-failed") { AdminPage(AdminState(lines = Live.Failed(Problem.SomethingElse)), noon, lookups, nothing) }

    @Test
    fun askingAboutAnEvent() = checkQuestion("event", RemoveQuestion(AdminLine.OfEvent(events[4])))

    @Test
    fun askingAboutAnOrganizer() = checkQuestion("person", RemoveQuestion(people[2], listOf("Pottery class", "Open mic", "Choir", "Chess")))

    companion object {
        @JvmStatic
        @Parameters(name = "{0}")
        fun phones() = Phone.entries
    }
}
