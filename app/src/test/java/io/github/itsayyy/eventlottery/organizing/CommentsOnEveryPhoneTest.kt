package io.github.itsayyy.eventlottery.organizing

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.google.firebase.Timestamp
import io.github.itsayyy.eventlottery.Phone
import io.github.itsayyy.eventlottery.check
import io.github.itsayyy.eventlottery.checkToTheEnd
import io.github.itsayyy.eventlottery.data.Comment
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.Problem
import io.github.itsayyy.eventlottery.parts.AskContent
import io.github.itsayyy.eventlottery.theme.Lottery
import java.time.Duration
import java.time.Instant
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.ParameterizedRobolectricTestRunner.Parameters

/** Comments on a small phone, a big one, and with very large text. */
@RunWith(ParameterizedRobolectricTestRunner::class)
class CommentsOnEveryPhoneTest(private val phone: Phone) {
    @get:Rule(order = 0)
    val onThisPhone = phone.onThisPhone()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private val noon = Instant.parse("2027-01-04T12:00:00Z")
    private val event = Event(
        id = "supper",
        name = "Supper club at the Riverside Recreation Centre",
        ownerId = "olga",
        organizerIds = listOf("olga", "maya"),
    )
    private val all = listOf(
        comment("maya", "Maya Papadopoulos", minutesAgo = 0, "Yes, there's a ramp at the back door. Ring the bell and someone comes down.", byOrganizer = true),
        comment("ana", "Ana", minutesAgo = 14, "Is it okay for wheelchairs?"),
        comment("ben", "Ben Okafor", minutesAgo = 60 * 26, "Went last year. The dumplings are worth the wait, and everyone at my table stayed in touch."),
        comment("olga", "Olga", minutesAgo = 60 * 24 * 3, "Tell us about allergies here, or in private.", byOrganizer = true),
        comment("zoe", "Zoe", minutesAgo = 60 * 24 * 4, "Can I bring my sister?"),
    )

    private fun comment(author: String, name: String, minutesAgo: Long, text: String, byOrganizer: Boolean = false) =
        Comment("$author-$minutesAgo", author, name, text, byOrganizer, Timestamp(noon - Duration.ofMinutes(minutesAgo)))

    private fun page(
        me: String = "ana",
        comments: Live<List<Comment>> = Live.Here(all),
        typed: String = "",
        doing: CommentsDoing = CommentsDoing(),
    ): @Composable () -> Unit = {
        CommentsPage(CommentsState(event, me, comments, doing), typed, noon, CommentsTaps({}, {}, {}, {}, {}))
    }

    @Test
    fun aFew() = compose.checkToTheEnd(phone, "comments", content = page())

    @Test
    fun forTheOrganizer() = compose.check(phone, "comments-organizer", content = page(me = "olga"))

    @Test
    fun inDarkMode() = compose.check(phone, "comments-dark", dark = true, page())

    @Test
    fun noneYet() = compose.checkToTheEnd(phone, "comments-none", content = page(comments = Live.Here(emptyList())))

    @Test
    fun savedEarlier() = compose.check(phone, "comments-old", content = page(comments = Live.Here(all, isOld = true)))

    @Test
    fun almostTooLong() = compose.check(phone, "comments-long", content = page(typed = "I'm bringing dumplings. ".repeat(20)))

    @Test
    fun tooLong() = compose.check(phone, "comments-too-long", content = page(typed = "I'm bringing dumplings. ".repeat(22)))

    @Test
    fun posting() = compose.check(phone, "comments-posting", content = page(typed = "See you there!", doing = CommentsDoing(isPosting = true)))

    @Test
    fun notPosted() = compose.check(
        phone,
        "comments-not-posted",
        content = page(typed = "See you there!", doing = CommentsDoing(whyNotPosted = Saving.Reason.NoConnection)),
    )

    @Test
    fun loading() = compose.check(phone, "comments-loading", content = page(comments = Live.Loading))

    @Test
    fun willNotLoad() = compose.checkToTheEnd(phone, "comments-failed", content = page(comments = Live.Failed(Problem.SomethingElse)))

    @Test
    fun onAnEventTheyCannotSee() = compose.checkToTheEnd(phone, "comments-hidden", content = page(comments = Live.Failed(Problem.NotAllowed)))

    @Test
    fun offline() = compose.checkToTheEnd(phone, "comments-offline", content = page(comments = Live.Failed(Problem.NoConnection)))

    private fun question(question: CommentQuestion): @Composable () -> Unit = {
        Box(Modifier.background(Lottery.colors.raised)) { AskContent(question.words(), {}, {}, {}) }
    }

    @Test
    fun beforeDeletingSomeoneElses() = compose.check(phone, "comments-delete", content = question(CommentQuestion.Delete(all.first())))

    @Test
    fun withoutAName() = compose.check(phone, "comments-name", content = question(CommentQuestion.AddName))

    companion object {
        @JvmStatic
        @Parameters(name = "{0}")
        fun phones() = Phone.entries.map { arrayOf(it) }
    }
}
