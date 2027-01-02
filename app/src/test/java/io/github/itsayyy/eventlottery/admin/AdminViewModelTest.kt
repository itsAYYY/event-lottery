package io.github.itsayyy.eventlottery.admin

import com.google.firebase.firestore.Source
import io.github.itsayyy.eventlottery.PretendFirebase
import io.github.itsayyy.eventlottery.alerts.personCalled
import io.github.itsayyy.eventlottery.data.Comment
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.draw.daysAgo
import io.github.itsayyy.eventlottery.draw.savedEvent
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.Problem
import io.github.itsayyy.eventlottery.finding.openEvent
import io.github.itsayyy.eventlottery.organizing.Saving
import io.github.itsayyy.eventlottery.runForReal
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Amir is an admin with the admin page open, against the real rules. */
@RunWith(RobolectricTestRunner::class)
class AdminViewModelTest {
    @get:Rule
    val firebase = PretendFirebase()

    private val screen = CoroutineScope(Dispatchers.Default)

    @After
    fun leave() = screen.cancel()

    private suspend fun openPage(isAdmin: Boolean = true, page: Int = 20): AdminViewModel {
        if (isAdmin) firebase.given("admins/amir", emptyMap<String, Any>())
        val phone = firebase.phoneOf("amir")
        val model = AdminViewModel(AdminRepository(phone.database, phone.account), phone.account.userId, work = screen, page)
        screen.launch { model.state.collect {} }
        return model
    }

    private suspend fun AdminViewModel.whenever(isIt: (AdminState) -> Boolean): AdminState = state.first(isIt)

    private suspend fun AdminViewModel.linesOf(list: AdminList): List<AdminLine> {
        open(list)
        return (whenever { it.open == list && it.lines is Live.Here }.lines as Live.Here).value
    }

    private fun given(event: Event) = firebase.given("events/${event.id}", event)

    @Test
    fun everyListHasItsNumber() = runForReal {
        given(openEvent("swim").copy(hasPoster = true))
        given(openEvent("chess").copy(removed = true))
        firebase.personCalled("Ana")
        firebase.given("events/swim/comments/one", Comment(authorId = "ana", authorName = "Ana", text = "Hello", createdAt = daysAgo(1)))
        val numbers = openPage().whenever { it.numbers.size == AdminList.entries.size }.numbers
        assertEquals(
            mapOf(AdminList.Events to 2, AdminList.People to 1, AdminList.Posters to 1, AdminList.Comments to 1, AdminList.Messages to 0),
            numbers,
        )
    }

    @Test
    fun aRemovedEventStaysInTheListMarkedAsRemoved() = runForReal {
        given(openEvent("swim"))
        val model = openPage()
        val line = model.linesOf(AdminList.Events).single()
        model.ask(line)
        assertEquals(RemoveQuestion(line), model.whenever { it.question != null }.question)
        model.remove()
        val done = model.whenever { it.note != null }
        assertEquals(RemoveNote(line, why = null), done.note)
        assertNull(done.question)
        assertEquals(emptySet<String>(), done.busy)
        model.whenever { state -> ((state.lines as? Live.Here)?.value?.single() as? AdminLine.OfEvent)?.event?.removed == true }
    }

    @Test
    fun keepingSomethingChangesNothing() = runForReal {
        given(openEvent("swim"))
        val model = openPage()
        model.ask(model.linesOf(AdminList.Events).single())
        model.whenever { it.question != null }
        model.keep()
        model.whenever { it.question == null }
        model.remove()
        assertFalse(firebase.phoneOf("olga").database.savedEvent().removed)
    }

    @Test
    fun theQuestionAboutAPersonNamesTheEventsThatComeDown() = runForReal {
        val ana = firebase.personCalled("Ana")
        given(openEvent("chess").copy(name = "Chess club", ownerId = "ana", ownerName = "Ana", organizerIds = listOf("ana")))
        given(openEvent("choir").copy(name = "Choir", ownerId = "ana", ownerName = "Ana", organizerIds = listOf("ana"), removed = true))
        given(openEvent("swim").copy(organizerIds = listOf("olga", "ana")))
        val model = openPage()
        val line = model.linesOf(AdminList.People).single()
        assertEquals(1, model.howManyEventsRunBy("ana"))
        model.ask(line)
        assertEquals("not the removed one, or the one she only helps with", listOf("Chess club"), model.whenever { it.question != null }.question?.events)

        model.remove()
        assertEquals(RemoveNote(line, why = null), model.whenever { it.note != null }.note)
        model.whenever { (it.lines as? Live.Here)?.value?.isEmpty() == true && it.numbers[AdminList.People] == 0 }
        assertTrue(ana.database.events.document("chess").get(Source.SERVER).await().getBoolean("removed") == true)
    }

    @Test
    fun aRemovedCommentLeavesTheList() = runForReal {
        given(openEvent("swim"))
        firebase.given("events/swim/comments/one", Comment(authorId = "ana", authorName = "Ana", text = "Rude", createdAt = daysAgo(1)))
        val model = openPage()
        model.ask(model.linesOf(AdminList.Comments).single())
        model.whenever { it.question != null }
        model.remove()
        model.whenever { (it.lines as? Live.Here)?.value?.isEmpty() == true && it.numbers[AdminList.Comments] == 0 }
    }

    @Test
    fun scrollingDownLoadsMoreUntilThereIsNoMore() = runForReal {
        (1..5L).forEach { given(openEvent("event$it").copy(createdAt = daysAgo(it))) }
        val model = openPage(page = 2)
        assertEquals(2, model.linesOf(AdminList.Events).size)
        fun isShowing(count: Int): (AdminState) -> Boolean = { (it.lines as? Live.Here)?.value?.size == count }
        assertTrue(model.whenever(isShowing(2)).hasMore)
        model.loadMore()
        model.loadMore()
        assertTrue("a second time before it arrives doesn't count", model.whenever(isShowing(4)).hasMore)
        model.loadMore()
        val all = model.whenever(isShowing(5))
        assertFalse(all.hasMore)
        assertEquals("event1", ((all.lines as Live.Here).value.first() as AdminLine.OfEvent).event.id)
    }

    @Test
    fun someoneWhoIsNotAnAdminSeesNothing() = runForReal {
        given(openEvent("swim"))
        val state = openPage(isAdmin = false).whenever { it.lines != Live.Loading }
        assertEquals(Live.Failed(Problem.NotAllowed), state.lines)
        assertEquals(emptyMap<AdminList, Int>(), state.numbers)
    }

    @Test
    fun nobodyIsAskedAnythingWhenTheServerDoesNotSayWhatComesDown() = runForReal {
        firebase.personCalled("Ana")
        val line = openPage().linesOf(AdminList.People).single()
        // Ben isn't an admin, so the server refuses to tell him.
        val ben = firebase.phoneOf("ben")
        val model = AdminViewModel(AdminRepository(ben.database, ben.account), ben.account.userId, work = screen)
        screen.launch { model.state.collect {} }
        model.open(AdminList.People)
        model.ask(line)
        val state = model.whenever { it.note != null }
        assertEquals(RemoveNote(line, Saving.Reason.NoConnection, hasStarted = false), state.note)
        assertNull(state.question)
        assertEquals(emptySet<String>(), state.busy)
    }
}
