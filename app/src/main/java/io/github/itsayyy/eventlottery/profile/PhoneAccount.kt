package io.github.itsayyy.eventlottery.profile

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

sealed interface SignIn {
    data object Working : SignIn

    data class Done(val userId: String) : SignIn

    data class Failed(val why: Reason) : SignIn

    enum class Reason { NoConnection, SomethingElse }
}

/** Gives this phone its ID. Tests use a pretend one. */
interface SignInService {
    /** The ID this phone already has, or null the first time the app opens. */
    val savedUserId: String?

    /** Asks for a new ID. Returns [SignIn.Done] or [SignIn.Failed]. */
    suspend fun signIn(): SignIn
}

/**
 * Who this phone belongs to. The phone itself is the account, so there is no user name or password.
 *
 * The phone gets its ID the first time the app opens, which needs a connection. After that it keeps
 * the ID and works offline. Deleting the app deletes the ID too.
 */
class PhoneAccount(private val service: SignInService, private val scope: CoroutineScope) {
    private val currentState = MutableStateFlow(service.savedUserId?.let(SignIn::Done) ?: SignIn.Working)
    val state: StateFlow<SignIn> = currentState.asStateFlow()

    /** This person's ID, as soon as there is one. */
    val userId: Flow<String> = state.filterIsInstance<SignIn.Done>().map { it.userId }.distinctUntilChanged()

    private var attempt: Job? = null

    /** Signs in, or tries again after a failure. Does nothing when that's already done or on its way. */
    fun signIn() {
        if (state.value is SignIn.Done || attempt?.isActive == true) return
        currentState.value = SignIn.Working
        attempt = scope.launch { currentState.value = service.signIn() }
    }
}
