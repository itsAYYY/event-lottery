package io.github.itsayyy.eventlottery.profile

import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.toObject
import com.google.firebase.firestore.toObjects
import io.github.itsayyy.eventlottery.PretendFirebase
import io.github.itsayyy.eventlottery.alerts.InviteRepository
import io.github.itsayyy.eventlottery.alerts.PeopleSearch
import io.github.itsayyy.eventlottery.alerts.Person
import io.github.itsayyy.eventlottery.data.Alert
import io.github.itsayyy.eventlottery.data.Comment
import io.github.itsayyy.eventlottery.data.Database
import io.github.itsayyy.eventlottery.data.Entry
import io.github.itsayyy.eventlottery.data.EntryStatus
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.data.Handover
import io.github.itsayyy.eventlottery.data.Invite
import io.github.itsayyy.eventlottery.data.InviteStatus
import io.github.itsayyy.eventlottery.draw.AnswerRepository
import io.github.itsayyy.eventlottery.draw.AnswerResult
import io.github.itsayyy.eventlottery.draw.DrawOutcome
import io.github.itsayyy.eventlottery.draw.DrawRepository
import io.github.itsayyy.eventlottery.draw.closedEvent
import io.github.itsayyy.eventlottery.draw.daysAgo
import io.github.itsayyy.eventlottery.finding.EntryRepository
import io.github.itsayyy.eventlottery.finding.LeaveResult
import io.github.itsayyy.eventlottery.finding.openEvent
import io.github.itsayyy.eventlottery.organizing.DraftStore
import io.github.itsayyy.eventlottery.organizing.EventForm
import io.github.itsayyy.eventlottery.organizing.FormStep
import io.github.itsayyy.eventlottery.organizing.KeptDraft
import io.github.itsayyy.eventlottery.organizing.OfflinePhone
import io.github.itsayyy.eventlottery.organizing.Saving
import io.github.itsayyy.eventlottery.runForReal
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.tasks.await
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/**
 * Ana made an account earlier. Now she uses a phone without logging in, does some things on it, and then logs
 * in. This runs the real sign-in and the real database rules on the emulators.
 */
@RunWith(RobolectricTestRunner::class)
class AccountMoveTest {
    @get:Rule
    val firebase = PretendFirebase()

    private lateinit var phone: PhoneAccount
    private lateinit var database: Database
    private lateinit var accountId: String
    private lateinit var phoneId: String

    // Every test uses its own email, because the emulators remember the earlier ones.
    private val email = "ana-${UUID.randomUUID()}@example.com"
    private val password = "secret123"
    private val drafts by lazy { DraftStore(RuntimeEnvironment.getApplication().filesDir) }

    private val now get() = phone.state.value as SignIn.Done

    @Before
    fun anaHasAnAccountAndAFreshPhone() = runForReal {
        val newPhone = firebase.newPhone()
        phone = newPhone.account
        database = newPhone.database
        phone.signIn()
        phone.userId.first()
        phone.createAccount(email, password)
        firebase.openConfirmationEmail(email)
        phone.signIn()
        phone.state.first { it.isVerified }
        accountId = now.userId
        saveProfile("Ana Osei", email)
        phone.logOut()
        phoneId = now.userId
        saveProfile("Ana", "phone-$email", "780 555 0100")
    }

    private suspend fun saveProfile(name: String, address: String, number: String = "") =
        assertEquals(Saving.Done, ProfileRepository(database, phone, drafts).save(Details(name, address, number)))

    private suspend fun whatMoves(): Moving = (phone.logIn(email, password) as AccountResult.Moves).moving

    private suspend fun logInAndMove() {
        assertEquals(AccountResult.Done, phone.logIn(email, password, agreedTo = whatMoves()))
        assertEquals(accountId, now.userId)
    }

    private val picked = Entry(status = EntryStatus.SELECTED, selectedAt = daysAgo(1), joinedAt = daysAgo(3))
    private val going = picked.copy(status = EntryStatus.ENROLLED, answeredAt = daysAgo(0))
    private val waiting = Entry(joinedAt = daysAgo(3))

    private fun givenEntry(userId: String, entry: Entry, eventId: String = "swim") {
        val named = if (userId == phoneId) entry.copy(name = "Ana", email = "phone-$email") else entry.copy(name = "Ana Osei", email = email)
        firebase.given("events/$eventId/entries/$userId", named.copy(userId = userId, eventId = eventId))
    }

    private fun givenDrawn(waitingCount: Int, takenSpots: Int, change: Event.() -> Event = { this }) =
        firebase.given("events/swim", closedEvent(spots = 2, waitingCount, takenSpots).copy(drawnAt = daysAgo(1)).change())

    private suspend fun event(id: String = "swim"): Event =
        database.events.document(id).get(Source.SERVER).await().toObject<Event>()!!

    private suspend fun counts() = event().let { it.waitingCount to it.takenSpots }

    private suspend fun myEntries() = database.entriesOf(now.userId).get(Source.SERVER).await().toObjects<Entry>()

    private suspend fun Query.howMany() = get(Source.SERVER).await().size()

    @Test
    fun aPhoneThatDidNothingLogsInRightAway() = runForReal {
        ProfileRepository(database, phone, drafts).delete()
        assertEquals(AccountResult.Done, phone.logIn(email, password))
        assertEquals(accountId, now.userId)
    }

    @Test
    fun nothingMovesBeforeTheyAgree() = runForReal {
        firebase.given("events/swim", openEvent().copy(waitingCount = 1))
        givenEntry(phoneId, waiting)
        assertEquals(Moving(name = "Ana", draws = 1), whatMoves())
        assertEquals(phoneId, now.userId)
        assertEquals(listOf(phoneId), myEntries().map { it.userId })
        assertFalse(database.moves.document(phoneId).get(Source.SERVER).await().exists())
    }

    @Test
    fun everythingMovesToTheAccount() = runForReal {
        val alert = Alert(eventId = "swim", eventName = "Learn to swim", text = "Bring a towel.", logId = "one", sentAt = daysAgo(1))
        val turnedOver = picked.copy(seenDrawAt = picked.selectedAt)
        givenDrawn(waitingCount = 5, takenSpots = 1)
        givenEntry(phoneId, turnedOver)
        firebase.given("events/choir", openEvent("choir").copy(waitingCount = 1))
        givenEntry(phoneId, waiting, "choir")
        firebase.given("events/chess", openEvent("chess").copy(ownerId = phoneId, ownerName = "Ana", organizerIds = listOf(phoneId, "omar")))
        firebase.given("events/party", openEvent("party").copy(inviteOnly = true))
        val invitedAt = daysAgo(1)
        firebase.given("events/party/invites/$phoneId", Invite(phoneId, "party", "Party", "Ana", invitedBy = "olga", invitedAt = invitedAt))
        firebase.given("users/$phoneId/alerts/one", alert)
        firebase.given("events/swim/comments/hers", Comment(authorId = phoneId, authorName = "Ana", text = "Is parking free?", createdAt = daysAgo(1)))
        val draft = KeptDraft("new", EventForm(), FormStep.entries.first())
        drafts.keep(phoneId, draft)

        val expected = Moving(name = "Ana", draws = 1, spots = 1, events = 1, invites = 1, alerts = 1, comments = 1, hasDraft = true)
        assertEquals(expected, whatMoves())
        logInAndMove()

        val entries = myEntries().associateBy { it.eventId }
        val asAna = { entry: Entry, id: String -> entry.copy(userId = accountId, eventId = id, name = "Ana Osei", email = email) }
        assertEquals("with the same deadline, and still turned over", asAna(turnedOver, "swim"), entries["swim"])
        assertEquals(asAna(waiting, "choir"), entries["choir"])
        assertEquals("the counts stay the same", 5 to 1, counts())
        val chess = event("chess")
        assertEquals(listOf(accountId, "omar"), chess.organizerIds)
        assertEquals(accountId to "Ana Osei", chess.ownerId to chess.ownerName)
        val invite = database.invite("party", accountId).get(Source.SERVER).await().toObject<Invite>()
        assertEquals(InviteStatus.PENDING to invitedAt.seconds, invite?.status to invite?.invitedAt?.seconds)
        assertEquals(alert.copy(id = "one"), database.alerts(accountId).get(Source.SERVER).await().toObjects<Alert>().single())
        assertEquals("Ana Osei", database.commentsBy(accountId).get(Source.SERVER).await().toObjects<Comment>().single().authorName)
        assertEquals(draft, drafts.read(accountId))
    }

    @Test
    fun nothingStaysOnThePhonesOldId() = runForReal {
        givenDrawn(waitingCount = 1, takenSpots = 0)
        givenEntry(phoneId, waiting)
        logInAndMove()
        assertFalse(database.moves.document(accountId).get(Source.SERVER).await().exists())
        firebase.given("admins/amir", emptyMap<String, Any>())
        val amir = firebase.phoneOf("amir")
        assertEquals(0, amir.database.entriesOf(phoneId).howMany())
        assertFalse(amir.database.users.document(phoneId).get(Source.SERVER).await().exists())
        val found = InviteRepository(amir.database, amir.account).findPeople("780 555 0100") as PeopleSearch.Found
        assertEquals("nobody finds the old ID", emptyList<Person>(), found.people)
    }

    @Test
    fun anAcceptedSpotOnThePhoneWins() = runForReal {
        givenDrawn(waitingCount = 4, takenSpots = 1)
        givenEntry(phoneId, going)
        givenEntry(accountId, waiting)
        assertEquals(Moving(name = "Ana", spots = 1), whatMoves())
        logInAndMove()
        assertEquals(EntryStatus.ENROLLED, myEntries().single().status)
        assertEquals(3 to 1, counts())
    }

    @Test
    fun anUnansweredSpotIsGivenUpAndCanBeDrawnAgain() = runForReal {
        givenDrawn(waitingCount = 1, takenSpots = 2)
        givenEntry(phoneId, picked)
        givenEntry(accountId, waiting)
        assertEquals(listOf(LostSpot("swim", "Learn to swim", LostSpot.Why.NotAnswered)), whatMoves().lostSpots)
        logInAndMove()
        assertEquals(EntryStatus.WAITING, myEntries().single().status)
        assertEquals(1 to 1, counts())
        val drawn = DrawRepository(firebase.phoneOf("olga").database).drawNames("swim") as DrawOutcome.Drawn
        assertEquals("the account is still in the draw", listOf(accountId), drawn.picked.map { it.userId })
    }

    @Test
    fun answeringFirstKeepsTheSpot() = runForReal {
        givenDrawn(waitingCount = 1, takenSpots = 1)
        givenEntry(phoneId, picked)
        givenEntry(accountId, waiting)
        assertEquals(1, whatMoves().lostSpots.size)
        assertEquals(AnswerResult.Saved, AnswerRepository(database, phone).accept("swim"))
        assertEquals(emptyList<LostSpot>(), whatMoves().lostSpots)
        logInAndMove()
        assertEquals(EntryStatus.ENROLLED, myEntries().single().status)
        assertEquals(0 to 1, counts())
    }

    @Test
    fun beingPickedAfterAgreeingAsksAgain() = runForReal {
        givenDrawn(waitingCount = 2, takenSpots = 0)
        givenEntry(phoneId, waiting)
        givenEntry(accountId, waiting)
        val agreed = whatMoves()
        givenDrawn(waitingCount = 1, takenSpots = 1)
        givenEntry(phoneId, picked)

        val again = phone.logIn(email, password, agreedTo = agreed) as AccountResult.Moves

        assertEquals(listOf(LostSpot.Why.NotAnswered), again.moving.lostSpots.map { it.why })
        assertEquals(phoneId, now.userId)
        assertEquals(1 to 1, counts())
    }

    @Test
    fun whenBothAcceptedOneSpotIsFree() = runForReal {
        givenDrawn(waitingCount = 0, takenSpots = 2)
        givenEntry(phoneId, going)
        val joinedAt = daysAgo(5)
        givenEntry(accountId, going.copy(joinedAt = joinedAt))
        assertEquals(listOf(LostSpot.Why.AlreadyGoing), whatMoves().lostSpots.map { it.why })
        logInAndMove()
        assertEquals(joinedAt.seconds, myEntries().single().joinedAt?.seconds)
        assertEquals(0 to 1, counts())
    }

    @Test
    fun thePhoneLeavesTheDrawOfAnEventTheAccountOrganizes() = runForReal {
        givenDrawn(waitingCount = 3, takenSpots = 1) { copy(organizerIds = listOf("olga", accountId)) }
        givenEntry(phoneId, going)
        assertEquals(listOf(LostSpot.Why.OrganizesIt), whatMoves().lostSpots.map { it.why })
        logInAndMove()
        assertEquals(emptyList<Entry>(), myEntries())
        assertEquals(3 to 0, counts())
    }

    @Test
    fun theAccountLeavesTheDrawOfAnEventThePhoneOrganizes() = runForReal {
        givenDrawn(waitingCount = 3, takenSpots = 1) { copy(ownerId = phoneId, ownerName = "Ana", organizerIds = listOf(phoneId)) }
        givenEntry(accountId, picked)
        val moving = whatMoves()
        assertEquals(1, moving.events)
        assertEquals(listOf(LostSpot.Why.OrganizesIt), moving.lostSpots.map { it.why })
        logInAndMove()
        assertEquals(emptyList<Entry>(), myEntries())
        assertEquals(3 to 0, counts())
        assertEquals(accountId, event().ownerId)
    }

    @Test
    fun helpingWithAnEventMovesToo() = runForReal {
        firebase.given("events/swim", openEvent().copy(organizerIds = listOf("olga", phoneId, "omar")))
        firebase.given("events/chess", openEvent("chess").copy(organizerIds = listOf("olga", phoneId, accountId)))
        firebase.given("events/choir", openEvent("choir").copy(ownerId = phoneId, ownerName = "Ana", organizerIds = listOf(phoneId, "olga", accountId)))
        logInAndMove()
        assertEquals(listOf("olga", "omar", accountId), event().organizerIds)
        assertEquals("nobody is on it twice", listOf("olga", accountId), event("chess").organizerIds)
        assertEquals("the owner stays first", listOf(accountId, "olga"), event("choir").organizerIds)
        assertEquals("Olga", event().ownerName)
    }

    @Test
    fun aPlaceOnTheListToTakeOverAnEventMovesToo() = runForReal {
        firebase.given("events/swim", openEvent().copy(organizerIds = listOf("olga", "omar", phoneId)))
        firebase.given("handovers/swim", Handover("swim", listOf("omar", phoneId), 24, 0, daysAgo(0), "Can you?", "Nobody.", "one"))
        logInAndMove()
        val olga = firebase.phoneOf("olga")
        val people = olga.database.handovers.document("swim").get(Source.SERVER).await().toObject<Handover>()?.people
        assertEquals(listOf("omar", accountId), people)
    }

    @Test
    fun anAccountWithoutAProfileGetsThePhones() = runForReal {
        firebase.given("events/swim", openEvent().copy(waitingCount = 1))
        givenEntry(phoneId, waiting)
        // Taken away the way an admin does it, so the account itself stays.
        firebase.given("admins/amir", emptyMap<String, Any>())
        PersonRemover(firebase.phoneOf("amir").database).remove(accountId)
        logInAndMove()
        assertEquals("Ana", myEntries().single().name)
        assertEquals("phone-$email", database.users.document(accountId).get(Source.SERVER).await().getString("email"))
        val olga = firebase.phoneOf("olga")
        val found = InviteRepository(olga.database, olga.account).findPeople("780 555 0100") as PeopleSearch.Found
        assertEquals(listOf(Person(accountId, "Ana")), found.people)
    }

    @Test
    fun continueWithGoogleMovesEverythingToo() = runForReal {
        givenDrawn(waitingCount = 0, takenSpots = 1)
        givenEntry(phoneId, picked)
        val proof = """{"sub": "${UUID.randomUUID()}", "email": "$email", "email_verified": true}"""
        val moving = (phone.continueWithGoogle(proof) as AccountResult.Moves).moving
        assertEquals(Moving(name = "Ana", spots = 1), moving)
        assertEquals(phoneId, now.userId)
        assertEquals(AccountResult.Done, phone.continueWithGoogle(proof, agreedTo = moving))
        assertEquals(accountId, now.userId)
        assertEquals(EntryStatus.SELECTED, myEntries().single().status)
    }

    @Test
    fun loggingInAgainMovesWhatALostConnectionLeft() = runForReal {
        givenDrawn(waitingCount = 0, takenSpots = 1)
        firebase.given("events/choir", openEvent("choir").copy(waitingCount = 1))
        givenEntry(phoneId, waiting, "choir")
        givenEntry(phoneId, picked)
        val agreed = whatMoves()
        // The first of the two got through before the connection was gone.
        assertEquals(LeaveResult.Left, EntryRepository(database, phone).leave("choir"))
        givenEntry(accountId, waiting, "choir")
        firebase.given("events/choir", openEvent("choir").copy(waitingCount = 1))

        assertEquals("without asking again", AccountResult.Done, phone.logIn(email, password, agreedTo = agreed))

        assertEquals(setOf("choir", "swim"), myEntries().map { it.eventId }.toSet())
        assertEquals(1, event("choir").waitingCount)
    }

    @Test
    fun anAlertBothGotIsKeptOnceTheWayTheAccountHasIt() = runForReal {
        val alert = Alert(eventId = "swim", eventName = "Learn to swim", text = "Bring a towel.", logId = "one", sentAt = daysAgo(1))
        firebase.given("users/$phoneId/alerts/one", alert)
        val readAt = daysAgo(0)
        firebase.given("users/$accountId/alerts/one", alert.copy(readAt = readAt))
        logInAndMove()
        val alerts = database.alerts(accountId).get(Source.SERVER).await().toObjects<Alert>()
        assertEquals(listOf(readAt), alerts.map { it.readAt })
    }

    @Test
    fun thirtyDrawsAndFortyAlertsAreNoProblem() = runForReal {
        repeat(30) {
            firebase.given("events/swim$it", openEvent("swim$it").copy(waitingCount = 1))
            givenEntry(phoneId, waiting, "swim$it")
        }
        repeat(40) { firebase.given("users/$phoneId/alerts/$it", Alert(eventId = "swim1", eventName = "Learn to swim", text = "Hello", logId = "$it", sentAt = daysAgo(1))) }
        logInAndMove()
        assertEquals(30, myEntries().size)
        assertEquals(40, database.alerts(accountId).howMany())
    }
}

@RunWith(RobolectricTestRunner::class)
class AccountMoveWithoutConnectionTest {
    @get:Rule
    val phone = OfflinePhone()

    @Test
    fun itSaysThereIsNoConnection() = runForReal {
        val drafts = DraftStore(RuntimeEnvironment.getApplication().filesDir)
        val result = AccountMove(phone.database, phone.database, drafts).run("phone", "ana", agreedTo = null)
        assertEquals(AccountResult.Problem.NoConnection, result)
    }
}
