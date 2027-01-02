package io.github.itsayyy.eventlottery.alerts

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import io.github.itsayyy.eventlottery.Phone
import io.github.itsayyy.eventlottery.check
import io.github.itsayyy.eventlottery.checkToTheEnd
import io.github.itsayyy.eventlottery.data.Invite
import io.github.itsayyy.eventlottery.data.InviteKind
import io.github.itsayyy.eventlottery.data.InviteStatus
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.Problem
import io.github.itsayyy.eventlottery.finding.noon
import io.github.itsayyy.eventlottery.finding.openEvent
import java.time.Duration
import java.time.Instant
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.ParameterizedRobolectricTestRunner.Parameters

/** Inviting people on a small phone, a big one, and with very large text. */
@RunWith(ParameterizedRobolectricTestRunner::class)
class InvitesOnEveryPhoneTest(private val phone: Phone) {
    @get:Rule(order = 0)
    val onThisPhone = phone.onThisPhone()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private val club = openEvent("club").copy(name = "Chess club", inviteOnly = true)
    private val hana = Person("hana", "Hana Jovic")

    private fun invite(name: String, status: InviteStatus, kind: InviteKind = InviteKind.WAITING_LIST) =
        Invite(userId = name.ifEmpty { "scanned" }, eventId = "club", eventName = "Chess club", name = name, kind = kind, status = status)

    private val invites = listOf(
        invite("Dev Farooq", InviteStatus.ACCEPTED),
        invite("Lena Olsen", InviteStatus.PENDING),
        invite("Marcus Pike", InviteStatus.DECLINED),
        invite("Maximiliana Papadopoulos-Montgomery", InviteStatus.DECLINED),
        invite("", InviteStatus.PENDING),
    )
    private val here = InviteState(Live.Here(EventInvites(club, invites, "olga")))

    private fun page(state: InviteState, typed: String = "Hana Jovic", now: Instant = noon): @Composable () -> Unit =
        { InvitePeoplePage(state, typed, now, InviteTaps({}, {}, {}, {}, {}, {})) }

    @Test
    fun beforeLookingForSomeone() = compose.checkToTheEnd(phone, "invite", content = page(here, typed = ""))

    @Test
    fun foundThem() = compose.check(phone, "invite-found", content = page(here.copy(search = SearchOutcome.OnePerson(hana))))

    @Test
    fun foundThemInDarkMode() = compose.check(phone, "invite-found-dark", dark = true, page(here.copy(search = SearchOutcome.OnePerson(hana))))

    @Test
    fun theInviteDidNotGoThrough() =
        compose.check(phone, "invite-already", content = page(here.copy(search = SearchOutcome.OnePerson(hana, InviteResult.AlreadyInvited))))

    @Test
    fun theConnectionDropped() =
        compose.check(phone, "invite-offline", content = page(here.copy(search = SearchOutcome.OnePerson(hana, InviteResult.NoConnection))))

    @Test
    fun twoPeopleWithOneName() =
        compose.check(phone, "invite-same-name", content = page(here.copy(search = SearchOutcome.SeveralPeople(TypedContact.Name))))

    @Test
    fun nobodyFound() = compose.check(phone, "invite-nobody", content = page(here.copy(search = SearchOutcome.Nobody)))

    @Test
    fun nothingTyped() = compose.check(phone, "invite-nothing", content = page(here.copy(search = SearchOutcome.NothingTyped), typed = ""))

    @Test
    fun joiningHasClosed() = compose.check(phone, "invite-closed", content = page(here, now = noon + Duration.ofDays(3)))

    @Test
    fun nobodyInvitedYet() = compose.checkToTheEnd(phone, "invite-first", content = page(InviteState(Live.Here(EventInvites(club, emptyList(), "olga"))), typed = ""))

    @Test
    fun aPublicEvent() =
        compose.check(phone, "invite-public", content = page(InviteState(Live.Here(EventInvites(club.copy(inviteOnly = false), emptyList(), "olga")))))

    @Test
    fun itWillNotLoad() = compose.check(phone, "invite-failed", content = page(InviteState(Live.Failed(Problem.NoConnection))))

    companion object {
        @JvmStatic
        @Parameters(name = "{0}")
        fun phones() = Phone.entries.map { arrayOf(it) }
    }
}
