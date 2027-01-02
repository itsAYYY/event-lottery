package io.github.itsayyy.eventlottery.profile

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.itsayyy.eventlottery.EventLotteryApp
import io.github.itsayyy.eventlottery.data.cleanEmail
import kotlinx.coroutines.launch

/** What someone types to create an account, log in or fix their email. Passwords stay in memory and nowhere else. */
data class AccountForm(
    val email: String = "",
    val password: String = "",
    val passwordAgain: String = "",
    val mistakes: Set<AccountMistake> = emptySet(),
    /** Null until something went wrong. It goes away with the next letter they type. */
    val problem: AccountResult.Problem? = null,
    val isBusy: Boolean = false,
    /** What logging in would move from this phone. Set means asking "Is this your phone?" first. */
    val moving: Moving? = null,
    /** They already agreed once, and then something changed. */
    val hasChanged: Boolean = false,
    val done: AccountDone? = null,
)

enum class AccountMistake { EmailInvalid, PasswordShort, PasswordMissing, PasswordsDiffer }

/** What worked, so the screen can say it and close. */
sealed interface AccountDone {
    /** There's an account now, and a link to confirm it is on its way to [email]. */
    data class LinkSent(val email: String) : AccountDone

    data class LoggedIn(val hasMoved: Boolean) : AccountDone
}

/** Behind the screens for creating an account, logging in and fixing a wrong email. */
class AccountViewModel(private val account: PhoneAccount, email: String = "") : ViewModel() {
    /** Changes with every letter, so it isn't a flow. See [ProfileViewModel.form]. */
    var form by mutableStateOf(AccountForm(email))
        private set

    /** What to do again once they agree to move things. */
    private var logIn: (suspend (agreedTo: Moving?) -> AccountResult)? = null

    fun type(email: String = form.email, password: String = form.password, passwordAgain: String = form.passwordAgain) {
        val typed = form.copy(email = email, password = password, passwordAgain = passwordAgain, problem = null)
        // A mistake goes away as soon as it's fixed, and new ones wait for the button.
        form = typed.copy(mistakes = typed.mistakes intersect typed.mistakesFor(hasTwoPasswords = true))
    }

    fun createAccount() {
        if (!isFilledIn(hasTwoPasswords = true)) return
        val email = cleanEmail(form.email)
        run(done = AccountDone.LinkSent(email)) { account.createAccount(email, form.password) }
    }

    fun logIn() {
        if (!isFilledIn()) return
        val (email, password) = form
        startLogIn { agreedTo -> account.logIn(email, password, agreedTo) }
    }

    /** Creates an account or logs in, whichever fits the Google account they picked. */
    fun continueWithGoogle(idToken: String) = startLogIn { agreedTo -> account.continueWithGoogle(idToken, agreedTo) }

    fun changeEmail() {
        if (!isFilledIn()) return
        val email = cleanEmail(form.email)
        run(done = AccountDone.LinkSent(email)) { account.changeEmail(email, form.password) }
    }

    /** For someone who can't log in because their email was never confirmed. */
    suspend fun sendConfirmationAgain(): AccountResult = account.sendConfirmationTo(form.email, form.password)

    /** Null when they have to type their email first. */
    suspend fun forgotPassword(): AccountResult? {
        if (!canBeEmail(form.email)) {
            form = form.copy(mistakes = setOf(AccountMistake.EmailInvalid))
            return null
        }
        return account.sendPasswordReset(form.email)
    }

    private fun startLogIn(attempt: suspend (agreedTo: Moving?) -> AccountResult) {
        logIn = attempt
        run(done = AccountDone.LoggedIn(hasMoved = false)) { attempt(null) }
    }

    /** They saw what moves, and it's their phone. */
    fun moveEverything() {
        val attempt = logIn ?: return
        val agreedTo = form.moving ?: return
        run(done = AccountDone.LoggedIn(hasMoved = true)) { attempt(agreedTo) }
    }

    fun notMyPhone() {
        form = form.copy(moving = null, hasChanged = false, problem = null)
    }

    private fun isFilledIn(hasTwoPasswords: Boolean = false): Boolean {
        form = form.copy(mistakes = form.mistakesFor(hasTwoPasswords), problem = null)
        return form.mistakes.isEmpty()
    }

    private fun run(done: AccountDone, change: suspend () -> AccountResult) {
        if (form.isBusy) return
        form = form.copy(isBusy = true, problem = null)
        viewModelScope.launch {
            val result = change()
            form = form.copy(isBusy = false)
            form = when (result) {
                AccountResult.Done -> form.copy(done = done)
                is AccountResult.Moves -> form.copy(moving = result.moving, hasChanged = form.moving != null)
                is AccountResult.Problem -> form.copy(problem = result)
                is AccountResult.EventsNeedPlans -> error("Only deleting a profile asks for plans")
            }
        }
    }

    companion object {
        fun factory(email: String) = viewModelFactory {
            initializer { AccountViewModel((this[APPLICATION_KEY] as EventLotteryApp).dependencies.account, email) }
        }
    }
}

/** Firebase refuses shorter ones. */
private const val SHORTEST_PASSWORD = 6

private fun AccountForm.mistakesFor(hasTwoPasswords: Boolean): Set<AccountMistake> = buildSet {
    if (!canBeEmail(email)) add(AccountMistake.EmailInvalid)
    if (password.isEmpty()) add(AccountMistake.PasswordMissing)
    if (hasTwoPasswords) {
        if (password.length < SHORTEST_PASSWORD) add(AccountMistake.PasswordShort)
        if (password != passwordAgain) add(AccountMistake.PasswordsDiffer)
    }
}
