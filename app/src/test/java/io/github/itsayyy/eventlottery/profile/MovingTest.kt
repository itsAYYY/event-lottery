package io.github.itsayyy.eventlottery.profile

import io.github.itsayyy.eventlottery.data.Alert
import io.github.itsayyy.eventlottery.data.Entry
import io.github.itsayyy.eventlottery.data.EntryStatus
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.data.Invite
import io.github.itsayyy.eventlottery.data.InviteKind
import io.github.itsayyy.eventlottery.data.InviteStatus
import io.github.itsayyy.eventlottery.data.Profile
import io.github.itsayyy.eventlottery.finding.noon
import io.github.itsayyy.eventlottery.finding.openEvent
import io.github.itsayyy.eventlottery.finding.saved
import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** What someone gets to see before anything moves from their phone to their account. */
class MovingTest {
    private val swim = openEvent("swim")
    private val yesterday = (noon - Duration.ofDays(1)).saved()

    private val waiting = Entry(eventId = "swim", status = EntryStatus.WAITING)
    private val picked = Entry(eventId = "swim", status = EntryStatus.SELECTED, selectedAt = yesterday)
    private val going = picked.copy(status = EntryStatus.ENROLLED, answeredAt = yesterday)
    private val declined = picked.copy(status = EntryStatus.CANCELLED)

    private fun things(
        phones: Entry? = null,
        accounts: Entry? = null,
        event: Event = swim,
        invite: Invite? = null,
        accountInvite: Invite? = null,
        profile: Profile? = null,
        alerts: List<Alert> = emptyList(),
    ) = FoundThings(
        phoneId = "phone",
        accountId = "ana",
        profile = profile,
        accountProfile = Profile("Ana"),
        entries = listOfNotNull(phones).associateBy { it.eventId },
        accountEntries = listOfNotNull(accounts).associateBy { it.eventId },
        events = mapOf(event.id to event),
        invites = listOfNotNull(invite).associateBy { it.eventId },
        accountInvites = listOfNotNull(accountInvite).associateBy { it.eventId },
        alerts = alerts,
        comments = 0,
        hasDraft = false,
    )

    private fun staysOf(phones: Entry?, accounts: Entry?, event: Event = swim) =
        things(phones, accounts, event).eventMoves().single().stays

    private fun lostSpots(phones: Entry?, accounts: Entry?, event: Event = swim) =
        things(phones, accounts, event).moving(noon).lostSpots.map { it.why }

    // Which entry stays

    @Test
    fun anEntryMovesWhenTheAccountIsNotInTheDraw() {
        listOf(waiting, picked, going, declined).forEach { assertEquals(Stays.Phones, staysOf(it, null)) }
    }

    @Test
    fun anAcceptedSpotWins() {
        listOf(waiting, picked, declined).forEach { assertEquals(Stays.Phones, staysOf(going, it)) }
    }

    @Test
    fun theAccountsEntryStaysWhenBothAcceptedOrThePhoneDidNot() {
        assertEquals(Stays.Accounts, staysOf(going, going))
        listOf(waiting, picked, declined).forEach { phones ->
            listOf(waiting, picked, going, declined).forEach { assertEquals(Stays.Accounts, staysOf(phones, it)) }
        }
    }

    @Test
    fun nobodyStaysInTheDrawOfTheirOwnEvent() {
        assertEquals(Stays.Neither, staysOf(going, null, swim.copy(organizerIds = listOf("olga", "ana"))))
        assertEquals(Stays.Neither, staysOf(null, going, swim.copy(organizerIds = listOf("olga", "phone"))))
    }

    // Spots they'd give up

    @Test
    fun aSpotThatMovesIsNotLost() {
        assertEquals(emptyList<LostSpot.Why>(), lostSpots(picked, null))
        assertEquals(emptyList<LostSpot.Why>(), lostSpots(going, waiting))
        assertEquals("only the worse of two spots goes", emptyList<LostSpot.Why>(), lostSpots(going, picked))
    }

    @Test
    fun anUnansweredSpotIsLostToTheAccountsEntry() {
        listOf(waiting, picked, declined).forEach { assertEquals(listOf(LostSpot.Why.NotAnswered), lostSpots(picked, it)) }
    }

    @Test
    fun aSecondSpotIsGivenUpWhenTheyAreGoingAlready() {
        assertEquals(listOf(LostSpot.Why.AlreadyGoing), lostSpots(picked, going))
        assertEquals(listOf(LostSpot.Why.AlreadyGoing), lostSpots(going, going))
    }

    @Test
    fun aSpotIsLostWhenTheyOrganizeTheEvent() {
        val byAna = swim.copy(organizerIds = listOf("ana"))
        val byPhone = swim.copy(organizerIds = listOf("phone"))
        assertEquals(listOf(LostSpot.Why.OrganizesIt), lostSpots(picked, null, byAna))
        assertEquals(listOf(LostSpot.Why.OrganizesIt), lostSpots(null, going, byPhone))
        assertEquals("there was no spot to lose", emptyList<LostSpot.Why>(), lostSpots(waiting, null, byAna))
    }

    @Test
    fun aSpotIsOnlyLostWhileThereWasTimeToAnswer() {
        val threeDaysAgo = noon - Duration.ofDays(3)
        fun pickedAt(seconds: Long) = picked.copy(selectedAt = threeDaysAgo.plusSeconds(seconds).saved())
        assertEquals(listOf(LostSpot.Why.NotAnswered), lostSpots(pickedAt(1), waiting))
        assertEquals(listOf(LostSpot.Why.NotAnswered), lostSpots(pickedAt(0), waiting))
        assertEquals(emptyList<LostSpot.Why>(), lostSpots(pickedAt(-1), waiting))
    }

    @Test
    fun nothingIsLostWithAnEventThatWasRemoved() {
        assertEquals(emptyList<LostSpot.Why>(), lostSpots(picked, waiting, swim.copy(removed = true)))
    }

    // Counting

    @Test
    fun aNewPhoneHasNothingToMove() {
        assertEquals(Moving(), things(event = swim).moving(noon))
    }

    @Test
    fun everythingIsCountedOnce() {
        val ana = Profile("Ana")
        assertEquals(Moving(name = "Ana", draws = 1), things(waiting, profile = ana).moving(noon))
        assertEquals(Moving(name = "Ana", spots = 1), things(picked, profile = ana).moving(noon))
        assertEquals(Moving(name = "Ana", spots = 1), things(going, profile = ana).moving(noon))
        assertEquals(Moving(name = "Ana", earlier = 1), things(declined, profile = ana).moving(noon))
        assertEquals(Moving(name = "Ana", earlier = 1), things(waiting, event = swim.copy(removed = true), profile = ana).moving(noon))
        assertEquals(Moving(name = "Ana", alreadyIn = 1), things(waiting, waiting, profile = ana).moving(noon))
        assertEquals(Moving(events = 1), things(event = swim.copy(organizerIds = listOf("phone"))).moving(noon))
        assertEquals(Moving(alerts = 2), things(alerts = List(2) { Alert() }).moving(noon))
    }

    // Invites

    private val invite = Invite("phone", "swim", kind = InviteKind.WAITING_LIST)
    private val answered = invite.copy(userId = "ana", status = InviteStatus.DECLINED)

    @Test
    fun anUnansweredInviteStaysSoItCanBeAnswered() {
        assertEquals(listOf(invite), things(invite = invite).movingInvites())
        assertEquals(listOf(invite), things(invite = invite, accountInvite = answered).movingInvites())
        assertEquals(1, things(invite = invite).moving(noon).invites)
    }

    @Test
    fun otherwiseTheAccountKeepsItsOwnInvite() {
        assertEquals(emptyList<Invite>(), things(invite = invite, accountInvite = invite.copy(userId = "ana")).movingInvites())
        val phoneAnswered = invite.copy(status = InviteStatus.ACCEPTED)
        assertEquals(emptyList<Invite>(), things(invite = phoneAnswered, accountInvite = answered).movingInvites())
    }

    @Test
    fun anInviteToADrawTheyAreInOrAnEventTheyOrganizeGoesAway() {
        assertEquals(emptyList<Invite>(), things(accounts = waiting, invite = invite).movingInvites())
        val byAna = swim.copy(organizerIds = listOf("ana"))
        assertEquals(emptyList<Invite>(), things(event = byAna, invite = invite).movingInvites())
        val toHelp = invite.copy(kind = InviteKind.CO_ORGANIZER)
        assertEquals("helping is still possible from the draw", listOf(toHelp), things(accounts = waiting, invite = toHelp).movingInvites())
    }

    // Asking again

    @Test
    fun lessThanTheyAgreedToIsFine() {
        val lost = LostSpot("swim", "Learn to swim", LostSpot.Why.NotAnswered)
        val agreed = Moving(name = "Ana", draws = 2, spots = 1, alerts = 5, lostSpots = listOf(lost))
        assertTrue(agreed.isCoveredBy(agreed))
        assertTrue(Moving(name = "Ana", draws = 1).isCoveredBy(agreed))
    }

    @Test
    fun anythingNewMeansAskingAgain() {
        val agreed = Moving(name = "Ana", draws = 2)
        val lost = LostSpot("swim", "Learn to swim", LostSpot.Why.NotAnswered)
        val news = listOf(
            agreed.copy(name = "Ben"), agreed.copy(draws = 3), agreed.copy(spots = 1), agreed.copy(events = 1),
            agreed.copy(invites = 1), agreed.copy(alerts = 1), agreed.copy(comments = 1), agreed.copy(hasDraft = true),
            agreed.copy(alreadyIn = 1), agreed.copy(earlier = 1), agreed.copy(lostSpots = listOf(lost)),
        )
        news.forEach { assertFalse("$it", it.isCoveredBy(agreed)) }
    }
}
