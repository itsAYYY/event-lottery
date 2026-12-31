package io.github.itsayyy.eventlottery.profile

import kotlinx.coroutines.CompletableDeferred

/** Behaves like Firebase, with the accounts kept in a list. Google's proof is simply the email here. */
class PretendSignIn(savedUserId: String? = null) : SignInService {
    class Saved(val userId: String, val email: String, val password: String?, var isConfirmed: Boolean)

    override var current: SignIn.Done? = savedUserId?.let { SignIn.Done(it) }
        private set
    val accounts = mutableListOf<Saved>()

    /** What [moveThings] does. [AccountMoveTest] tests the real one. */
    var move: (agreedTo: Moving?) -> AccountResult = { AccountResult.Done }
    var isChecking = false
        private set
    var isOnline = true
    var phoneIds = 0
        private set
    var emailsSent = 0
        private set

    /** Everything waits for this. Set a new one to see what happens in the meantime. */
    var ready = CompletableDeferred(Unit)

    override suspend fun signIn(): SignIn {
        ready.await()
        if (!isOnline) return SignIn.Failed(SignIn.Reason.NoConnection)
        return SignIn.Done("phone${++phoneIds}").also { current = it }
    }

    override suspend fun addEmail(email: String, password: String) = add(Saved(id(), email, password, isConfirmed = false))
        .also { if (it == AccountResult.Done) emailsSent++ }

    override suspend fun replaceEmail(email: String, password: String): AccountResult {
        val old = accounts.first { it.userId == id() }
        if (old.password != password) return AccountResult.Problem.WrongEmailOrPassword
        accounts -= old
        val added = addEmail(email, password)
        if (added != AccountResult.Done) accounts += old
        return added
    }

    override suspend fun addGoogle(idToken: String) = add(Saved(id(), idToken, password = null, isConfirmed = true))

    private suspend fun add(account: Saved): AccountResult {
        ready.await()
        if (!isOnline) return AccountResult.Problem.NoConnection
        if (accounts.any { it.email == account.email }) return AccountResult.Problem.EmailTaken
        accounts += account
        show(account)
        return AccountResult.Done
    }

    override suspend fun check(email: String, password: String): AccountResult {
        isChecking = true
        val account = accounts.find { it.email == email && it.password == password }
        return when {
            !isOnline -> AccountResult.Problem.NoConnection
            account == null -> AccountResult.Problem.WrongEmailOrPassword
            !account.isConfirmed -> AccountResult.Problem.EmailNotConfirmed
            else -> AccountResult.Done
        }
    }

    override suspend fun checkGoogle(idToken: String): AccountResult {
        isChecking = true
        return AccountResult.Done
    }

    override suspend fun moveThings(agreedTo: Moving?): AccountResult {
        check(isChecking) { "There's no account to move things to" }
        return move(agreedTo)
    }

    override suspend fun endCheck() {
        isChecking = false
    }

    override suspend fun logIn(email: String, password: String) = switchTo(email)

    override suspend fun logInWithGoogle(idToken: String) = switchTo(idToken)

    private fun switchTo(email: String): AccountResult {
        show(accounts.first { it.email == email })
        return AccountResult.Done
    }

    override suspend fun sendConfirmation(): AccountResult = AccountResult.Done.also { emailsSent++ }

    override suspend fun sendConfirmationTo(email: String, password: String): AccountResult =
        if (accounts.any { it.email == email && it.password == password }) sendConfirmation() else AccountResult.Problem.WrongEmailOrPassword

    override suspend fun sendPasswordReset(email: String): AccountResult = AccountResult.Done

    override suspend fun refresh() {
        accounts.find { it.userId == current?.userId }?.let(::show)
    }

    override suspend fun signOut() {
        current = null
    }

    override suspend fun confirmIdentity(proof: Proof): AccountResult {
        val mine = accounts.first { it.userId == id() }
        val isRight = when (proof) {
            is Proof.Password -> proof.password == mine.password
            is Proof.Google -> proof.idToken == mine.email
        }
        return if (isRight) AccountResult.Done else AccountResult.Problem.WrongEmailOrPassword
    }

    override suspend fun deleteAccount(): AccountResult {
        accounts.removeAll { it.userId == id() }
        current = null
        return AccountResult.Done
    }

    private fun id() = checkNotNull(current).userId

    private fun show(account: Saved) {
        current = SignIn.Done(account.userId, Account(account.email, account.isConfirmed, hasPassword = account.password != null))
    }
}
