package io.github.itsayyy.eventlottery.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import io.github.itsayyy.eventlottery.Phone
import io.github.itsayyy.eventlottery.assertTextFits
import io.github.itsayyy.eventlottery.data.Profile
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.Problem
import io.github.itsayyy.eventlottery.finding.openEvent
import io.github.itsayyy.eventlottery.navigation.FloatingBar
import io.github.itsayyy.eventlottery.navigation.Tab
import io.github.itsayyy.eventlottery.parts.Ask
import io.github.itsayyy.eventlottery.parts.AskContent
import io.github.itsayyy.eventlottery.profile.AccountResult.Problem as Trouble
import io.github.itsayyy.eventlottery.saveScreenshot
import io.github.itsayyy.eventlottery.theme.EventLotteryTheme
import io.github.itsayyy.eventlottery.theme.Lottery
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.ParameterizedRobolectricTestRunner.Parameters

/** The profile and account screens on a small phone, a big one, and with very large text. */
@RunWith(ParameterizedRobolectricTestRunner::class)
class ProfileOnEveryPhoneTest(private val phone: Phone) {
    @get:Rule(order = 0)
    val onThisPhone = phone.onThisPhone()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private val aymaan = Profile("Aymaan Khan", "aymaan@example.com", "7805550142")
    private val email = "aymaan@example.com"
    private val nothing = ProfileTaps({}, {}, {}, {})
    private val accountTaps = AccountTaps({})

    private fun check(name: String, dark: Boolean = false, content: @Composable () -> Unit) {
        compose.setContent { EventLotteryTheme(dark, content) }
        compose.waitForIdle()
        compose.onRoot().saveScreenshot("$phone-$name")
        compose.assertTextFits()
        val page = compose.onAllNodes(hasScrollAction() and hasSetTextAction().not())
        if (page.fetchSemanticsNodes().isEmpty()) return
        repeat(4) { page[0].performTouchInput { swipeUp() } }
        compose.waitForIdle()
        compose.onRoot().saveScreenshot("$phone-$name-end")
    }

    private fun checkProfile(name: String, state: ProfileState, form: ProfileForm = ProfileForm(), dark: Boolean = false) = check(name, dark) {
        Box {
            ProfilePage(state, form, getsAlerts = true, nothing)
            FloatingBar(Tab.Profile, {}, Modifier.align(Alignment.BottomCenter))
        }
    }

    private fun checkQuestion(name: String, question: @Composable () -> Ask) = check(name) {
        Box(Modifier.background(Lottery.colors.raised)) { AskContent(question(), {}, {}, {}) }
    }

    @Test
    fun withoutAnAccount() = checkProfile("profile", ProfileState(Live.Here(aymaan)))

    @Test
    fun inTheDark() = checkProfile("profile-dark", ProfileState(Live.Here(aymaan)), dark = true)

    @Test
    fun someoneNew() = checkProfile("profile-new", ProfileState(Live.Here(null)))

    @Test
    fun withEveryMistake() {
        val typed = Details("", "aymaan@", "12")
        checkProfile("profile-mistakes", ProfileState(Live.Here(aymaan)), ProfileForm(typed, typed.problems()))
    }

    @Test
    fun savedWithoutAConnection() =
        checkProfile("profile-offline", ProfileState(Live.Here(aymaan)), ProfileForm(Details("Aymaan K", email), saving = ProfileSaving.NoConnection))

    @Test
    fun waitingForTheEmail() = checkProfile("profile-confirm", ProfileState(Live.Here(aymaan), Account(email, isConfirmed = false)))

    @Test
    fun anAdminWhoIsLoggedIn() = checkProfile("profile-admin", ProfileState(Live.Here(aymaan), Account(email, isConfirmed = true), isAdmin = true))

    @Test
    fun wontLoad() = checkProfile("profile-failed", ProfileState(Live.Failed(Problem.SomethingElse)))

    @Test
    fun addingANameFirst() = check("add-name") { AddNamePage(ProfileState(Live.Here(null)), ProfileForm(Details("Aymaan", "")), {}, nothing) }

    @Test
    fun createAccount() = check("create-account") { CreateAccountPage(AccountForm(email), accountTaps) }

    @Test
    fun createAccountWithMistakes() = check("create-account-mistakes") {
        CreateAccountPage(AccountForm("aymaan@", "abc", "abd", AccountMistake.entries.toSet(), Trouble.NoConnection), accountTaps)
    }

    @Test
    fun emailIsTaken() = check("create-account-taken") { CreateAccountPage(AccountForm(email, "secret", "secret", problem = Trouble.EmailTaken), accountTaps) }

    @Test
    fun logIn() = check("log-in") { LogInPage(AccountForm(email, "secret", problem = Trouble.WrongEmailOrPassword), accountTaps) }

    @Test
    fun logInBeforeConfirming() = check("log-in-confirm") { LogInPage(AccountForm(email, "secret", problem = Trouble.EmailNotConfirmed), accountTaps) }

    @Test
    fun changeEmail() = check("change-email") { ChangeEmailPage("ayman@example.com", AccountForm(email, problem = Trouble.EmailTaken), accountTaps) }

    @Test
    fun changeEmailTooLate() = check("change-email-confirmed") { ChangeEmailPage(email, AccountForm(problem = Trouble.AlreadyConfirmed), accountTaps) }

    @Test
    fun whatMoves() = check("moving") {
        val lost = listOf("Film night" to LostSpot.Why.NotAnswered, "River run" to LostSpot.Why.AlreadyGoing, "Supper club" to LostSpot.Why.OrganizesIt)
            .map { (name, why) -> LostSpot(openEvent().copy(id = name, name = name), why) }
        MovingPage(Moving("Aymaan Khan", 4, 1, 2, 2, 6, 3, hasDraft = true, alreadyIn = 1, earlier = 5, lost), AccountForm(hasChanged = true), {}, {})
    }

    @Test
    fun onlyAlertsMove() = check("moving-little") { MovingPage(Moving(alerts = 2), AccountForm(), {}, {}) }

    @Test
    fun firstOpen() = checkQuestion("first-open") { firstOpenQuestion() }

    @Test
    fun withoutOne() = checkQuestion("first-open-without") { withoutAccountQuestion() }

    @Test
    fun logOut() = checkQuestion("log-out") { logOutQuestion(isConfirmed = true) }

    @Test
    fun logOutTooSoon() = checkQuestion("log-out-lost") { logOutQuestion(isConfirmed = false) }

    companion object {
        @JvmStatic
        @Parameters(name = "{0}")
        fun phones() = Phone.entries
    }
}
