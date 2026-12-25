package io.github.itsayyy.eventlottery.profile

import com.google.firebase.FirebaseException
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.tasks.await

/**
 * Uses Firebase's anonymous accounts. Firebase vouches for the ID on every request, which is what lets
 * the database rules trust it. An ID the app made up or read from the phone could be faked.
 */
class FirebaseSignIn(private val auth: FirebaseAuth) : SignInService {
    override val savedUserId: String? get() = auth.currentUser?.uid

    override suspend fun signIn(): SignIn = try {
        val user = auth.signInAnonymously().await().user
        if (user != null) SignIn.Done(user.uid) else SignIn.Failed(SignIn.Reason.SomethingElse)
    } catch (_: FirebaseNetworkException) {
        SignIn.Failed(SignIn.Reason.NoConnection)
    } catch (_: FirebaseException) {
        SignIn.Failed(SignIn.Reason.SomethingElse)
    }
}
