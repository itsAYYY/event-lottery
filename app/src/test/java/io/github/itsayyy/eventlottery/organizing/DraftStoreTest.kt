package io.github.itsayyy.eventlottery.organizing

import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DraftStoreTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val drafts by lazy { DraftStore(folder.root, Dispatchers.Unconfined) }
    private val chess = KeptDraft(
        eventId = "chess",
        form = EventForm(name = "Chess night", date = LocalDate.of(2027, 1, 28), time = LocalTime.of(19, 0), hasLimit = true, limit = "4"),
        step = FormStep.WhoGetsIn,
    )

    @Test
    fun aKeptDraftComesBackAsItWas() = runTest {
        drafts.keep("olga", chess)
        assertEquals(chess, drafts.read("olga"))
    }

    @Test
    fun theLastOneKeptWins() = runTest {
        drafts.keep("olga", chess)
        drafts.keep("olga", chess.copy(step = FormStep.Extras))
        assertEquals(FormStep.Extras, drafts.read("olga")?.step)
    }

    @Test
    fun nobodySeesSomeoneElsesDraft() = runTest {
        drafts.keep("olga", chess)
        assertNull(drafts.read("ana"))
    }

    @Test
    fun aForgottenDraftIsGone() = runTest {
        drafts.keep("olga", chess)
        drafts.forget("olga")
        assertNull(drafts.read("olga"))
    }

    @Test
    fun aDraftThatCannotBeReadIsLikeHavingNone() = runTest {
        File(folder.root, "event-draft-olga.json").writeText("{ not a draft")
        assertNull(drafts.read("olga"))
    }
}
