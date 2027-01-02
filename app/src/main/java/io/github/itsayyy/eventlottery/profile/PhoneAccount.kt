package io.github.itsayyy.eventlottery.profile

import io.github.itsayyy.eventlottery.data.cleanEmail
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** What the app needs from Firebase to know who someone is. Tests use a pretend one. */
interface SignInService {
    /** Who this phone is signed in as, or null the first time the app opens. */
    val current: SignIn.Done?

    /** Gets the phone its own ID. Returns [SignIn.Done] or [SignIn.Failed]. */
    suspend fun signIn(): SignIn

    /** Turns the phone's own ID into an account and sends the email that confirms it. The ID stays the same. */
    suspend fun addEmail(email: String, password: String): AccountResult

    /** Same as [addEmail], with the proof Google gives after someone picks their account. */
    suspend fun addGoogle(idToken: String): AccountResult

    /**
     * Swaps an email that was never confirmed for another one, and sends the email that confirms it. The ID
     * stays the same. Firebase needs the password again for this.
     */
    suspend fun replaceEmail(email: String, password: String): AccountResult

    /** Finds out if logging in would work, without switching to that account. [moveThings] needs this first. */
    suspend fun check(email: String, password: String): AccountResult

    /** Same as [check], for a Google account that somebody already uses. */
    suspend fun checkGoogle(idToken: String): AccountResult

    /** Moves what this phone did to the account that was checked. See [AccountMove.run]. */
    suspend fun moveThings(agreedTo: Moving?): AccountResult

    /** Forgets the account that was checked. */
    suspend fun endCheck()

    suspend fun logIn(email: String, password: String): AccountResult

    suspend fun logInWithGoogle(idToken: String): AccountResult

    suspend fun sendConfirmation(): AccountResult

    /** The same for an account that this phone isn't logged in to. Needs the password, so nobody can do it to others. */
    suspend fun sendConfirmationTo(email: String, password: String): AccountResult

    suspend fun sendPasswordReset(email: String): AccountResult

    /** Asks Firebase for news about this person, such as an email they just confirmed. */
    suspend fun refresh()

    suspend fun signOut()

    /** Makes sure that this is really the person whose account is logged in. */
    suspend fun confirmIdentity(proof: Proof): AccountResult

    /** Deletes the email, password and Google account, and signs out. Only works soon after [confirmIdentity]. */
    suspend fun deleteAccount(): AccountResult
}

/**
 * Who is using this phone.
 *
 * The phone gets an ID the first time the app opens, without a password. That needs a connection. After
 * that it keeps the ID and works offline. Deleting the app deletes the ID, so people can add an email or
 * Google account to get back in, on this phone or another one.
 */
class PhoneAccount(private val service: SignInService, private val scope: CoroutineScope) {
    private val currentState = MutableStateFlow(service.current ?: SignIn.Working)
    val state: StateFlow<SignIn> = currentState.asStateFlow()

    /**
     * This person's ID, as soon as there is one. It changes when someone logs in or out, so collect it with
     * `flatMapLatest` and the old person's data goes away by itself.
     */
    val userId: Flow<String> = state.filterIsInstance<SignIn.Done>().map { it.userId }.distinctUntilChanged()

    private var attempt: Job? = null
    private val oneAtATime = Mutex()

    /**
     * Called whenever the app comes to the front. Gets the phone its ID, or tries again after a failure. If
     * someone is waiting to confirm their email, it checks whether they just did.
     */
    fun signIn() {
        if (attempt?.isActive == true) return
        val now = state.value
        if (now is SignIn.Done && now.account?.isConfirmed != false) return
        if (now !is SignIn.Done) currentState.value = SignIn.Working
        attempt = scope.launch {
            oneAtATime.withLock {
                if (service.current == null) {
                    currentState.value = service.signIn()
                } else {
                    service.refresh()
                    showCurrent()
                }
            }
        }
    }

    /** Creates an account for the person using this phone. They keep their ID, and everything they did. */
    suspend fun createAccount(email: String, password: String): AccountResult = change({ it != null }) {
        service.addEmail(cleanEmail(email), password)
    }

    /**
     * For someone who made a typing mistake in their email. The confirmation goes to [email] instead, and they
     * keep their ID and everything they did. Only works until the email is confirmed.
     *
     * [AccountResult.Problem.EmailTaken] means that [email] already has an account. Then [logIn] works from
     * here, and moves everything to it.
     */
    suspend fun changeEmail(email: String, password: String): AccountResult = finish {
        // They may have opened the link a moment ago.
        service.refresh()
        val account = service.current?.account
        val address = cleanEmail(email)
        when {
            // An earlier try took the old email away and then lost the connection.
            account == null -> service.addEmail(address, password)
            account.isConfirmed -> AccountResult.Problem.AlreadyConfirmed
            account.email == address -> service.sendConfirmation()
            else -> service.replaceEmail(address, password)
        }.also { if (service.current != null) showCurrent() }
    }

    /**
     * Logs in to an account made earlier, and moves everything this phone did without one to it. Returns
     * [AccountResult.Moves] first, so people can see what moves and stop when it isn't their phone. Give that
     * back as [agreedTo] to go on.
     */
    suspend fun logIn(email: String, password: String, agreedTo: Moving? = null): AccountResult = change {
        val address = cleanEmail(email)
        moveAfter(service.check(address, password), agreedTo).then { service.logIn(address, password) }
    }

    /**
     * Works for "Create account" and "Log in" alike. A new Google account is added to this phone's ID. One
     * that already has an account logs in to it, the same way as [logIn].
     */
    suspend fun continueWithGoogle(idToken: String, agreedTo: Moving? = null): AccountResult = change {
        when (val added = service.addGoogle(idToken)) {
            AccountResult.Problem.EmailTaken ->
                moveAfter(service.checkGoogle(idToken), agreedTo).then { service.logInWithGoogle(idToken) }
            else -> added
        }
    }

    suspend fun sendConfirmation(): AccountResult = service.sendConfirmation()

    /** For someone who can't log in because they never confirmed their email. */
    suspend fun sendConfirmationTo(email: String, password: String): AccountResult =
        finish { service.sendConfirmationTo(cleanEmail(email), password) }

    /** Says it worked even when nobody has an account with this email, so it can't be used to find out. */
    suspend fun sendPasswordReset(email: String): AccountResult = service.sendPasswordReset(cleanEmail(email))

    /**
     * Logs out and gives the phone a new ID of its own. Someone without an account can't log out, because
     * they could never get back in.
     */
    suspend fun logOut() = finish {
        if (service.current?.account == null) return@finish
        service.signOut()
        startOver()
    }

    /**
     * Deletes everything about this person, and gives the phone a new ID. Someone with an account has to give
     * their password or pick their Google account first, so nobody can do this on a phone they borrowed.
     *
     * [deleteThings] deletes what they have in the database. It goes before the account, because afterwards
     * nobody is allowed to.
     */
    suspend fun delete(proof: Proof?, deleteThings: suspend (userId: String) -> AccountResult): AccountResult = finish {
        val person = service.current ?: return@finish AccountResult.Done
        val hasAccount = person.account != null
        val confirmed = when {
            !hasAccount -> AccountResult.Done
            proof == null -> AccountResult.Problem.WrongEmailOrPassword
            else -> service.confirmIdentity(proof)
        }
        confirmed
            .then { deleteThings(person.userId) }
            .then { if (hasAccount) service.deleteAccount() else AccountResult.Done.also { service.signOut() } }
            .then { AccountResult.Done.also { startOver() } }
    }

    private suspend fun startOver() {
        currentState.value = SignIn.Working
        currentState.value = service.signIn()
    }

    /**
     * Runs one change to the account. A second tap finds that it [isDone] and changes nothing. Someone who
     * hasn't confirmed their email can still log in to another account, because theirs can't be used yet.
     */
    private suspend fun change(
        isDone: (Account?) -> Boolean = { it?.isConfirmed == true },
        change: suspend () -> AccountResult,
    ): AccountResult = finish {
        if (isDone(service.current?.account)) return@finish AccountResult.Done
        change().also { if (service.current != null) showCurrent() }
    }

    /**
     * Runs in the app's own scope. If it stopped halfway because someone closed the screen, Firebase could
     * have switched accounts without the rest of the app hearing about it.
     */
    private suspend fun <T> finish(block: suspend () -> T): T =
        scope.async { oneAtATime.withLock { block() } }.await()

    /** The phone only switches after this. Until then it still has its own ID, so nothing can get lost. */
    private suspend fun moveAfter(checked: AccountResult, agreedTo: Moving?): AccountResult = try {
        checked.then { service.moveThings(agreedTo) }
    } finally {
        service.endCheck()
    }

    private fun showCurrent() {
        currentState.value = service.current ?: SignIn.Working
    }
}

/** Goes on with the next step only if this one worked. */
internal suspend fun AccountResult.then(next: suspend () -> AccountResult): AccountResult =
    if (this == AccountResult.Done) next() else this
