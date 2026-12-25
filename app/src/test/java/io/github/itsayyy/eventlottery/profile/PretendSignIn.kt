package io.github.itsayyy.eventlottery.profile

import kotlinx.coroutines.CompletableDeferred

/** Signs in without Firebase. [answers] are given in order, and [requests] counts how often it was asked. */
class PretendSignIn(
    override val savedUserId: String? = null,
    private vararg val answers: SignIn = arrayOf(SignIn.Done("ana")),
) : SignInService {
    var requests = 0
        private set

    /** Completing this lets the answer through. Set a new one to see what happens while waiting. */
    var ready = CompletableDeferred(Unit)

    override suspend fun signIn(): SignIn {
        val answer = answers[requests++]
        ready.await()
        return answer
    }
}
