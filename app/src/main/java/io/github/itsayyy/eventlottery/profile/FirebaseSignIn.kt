package io.github.itsayyy.eventlottery.profile

import android.os.Handler
import android.os.Looper
import com.google.firebase.FirebaseException
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await

/**
 * Firebase Authentication. It vouches for the ID on every request, which is what lets the database rules
 * trust it. It also keeps the passwords: they go straight to Firebase and are never saved by the app.
 *
 * The phone starts with an anonymous account. Adding an email or Google account to it is called linking,
 * and keeps the ID.
 */
class FirebaseSignIn(
    private val auth: FirebaseAuth,
    /**
     * A second, separate sign-in. Firebase can only check a password by logging in, and logging in on [auth]
     * would drop the phone's own ID before we know whether the email was confirmed. It's also how the account
     * can agree to take over what the phone did, while the phone still has its own ID.
     */
    private val spareAuth: FirebaseAuth,
    private val accountMove: AccountMove,
    /** Makes Google ask which account to use next time, instead of reusing the last one. */
    private val forgetGoogleAccount: suspend () -> Unit,
) : SignInService {
    override val current: SignIn.Done? get() = auth.currentUser?.let { SignIn.Done(it.uid, it.toAccount()) }

    override suspend fun signIn(): SignIn = when (attempt { auth.signInAnonymously().await() }) {
        AccountResult.Done -> current ?: SignIn.Failed(SignIn.Reason.SomethingElse)
        AccountResult.Problem.NoConnection -> SignIn.Failed(SignIn.Reason.NoConnection)
        else -> SignIn.Failed(SignIn.Reason.SomethingElse)
    }

    override suspend fun addEmail(email: String, password: String): AccountResult {
        val added = attempt { phoneUser().linkWithCredential(EmailAuthProvider.getCredential(email, password)).await() }
        // The account exists either way. If this email doesn't go out, there's a button to send it again.
        if (added == AccountResult.Done) sendConfirmation()
        return added
    }

    /**
     * Firebase has a method for changing an email, but it can't be used here: it doesn't say when the new
     * address already has an account, and it keeps the wrong one until the new one is confirmed. So this takes
     * the old email off the ID and adds the new one.
     */
    override suspend fun replaceEmail(email: String, password: String): AccountResult {
        val old = phoneUser().email.orEmpty()
        val removed = confirmIdentity(Proof.Password(password))
            .then { attempt { phoneUser().unlink(EmailAuthProvider.PROVIDER_ID).await() } }
        if (removed != AccountResult.Done) return removed
        val added = addEmail(email, password)
        if (added != AccountResult.Done) {
            attempt { phoneUser().linkWithCredential(EmailAuthProvider.getCredential(old, password)).await() }
        }
        return added
    }

    override suspend fun addGoogle(idToken: String) = attempt {
        val linked = phoneUser().linkWithCredential(GoogleAuthProvider.getCredential(idToken, null)).await().user
        // An email that was never confirmed can have a typing mistake in it, and Google's is right for sure.
        if (linked != null && linked.hasPassword && !linked.isEmailVerified) {
            linked.unlink(EmailAuthProvider.PROVIDER_ID).await()
        }
        // The database rules read the new account from the token, so get one that mentions it.
        auth.currentUser?.getIdToken(true)?.await()
    }

    override suspend fun check(email: String, password: String): AccountResult {
        var isConfirmed = false
        val checked = attempt {
            isConfirmed = spareAuth.signInWithEmailAndPassword(email, password).await().user?.isEmailVerified == true
        }
        return if (checked == AccountResult.Done && !isConfirmed) AccountResult.Problem.EmailNotConfirmed else checked
    }

    override suspend fun checkGoogle(idToken: String) = attempt {
        spareAuth.signInWithCredential(GoogleAuthProvider.getCredential(idToken, null)).await()
    }

    override suspend fun moveThings(agreedTo: Moving?): AccountResult {
        // If the first sign-in never worked, this phone hasn't done anything yet.
        val phone = auth.currentUser ?: return AccountResult.Done
        return accountMove.run(phone.uid, accountId = checkNotNull(spareAuth.currentUser).uid, agreedTo)
    }

    override suspend fun endCheck() = spareAuth.signOut()

    override suspend fun logIn(email: String, password: String) = attempt {
        auth.signInWithEmailAndPassword(email, password).await()
    }

    override suspend fun logInWithGoogle(idToken: String) = attempt {
        auth.signInWithCredential(GoogleAuthProvider.getCredential(idToken, null)).await()
    }

    override suspend fun sendConfirmation() = attempt {
        auth.useAppLanguage()
        auth.currentUser?.sendEmailVerification()?.await()
    }

    override suspend fun sendConfirmationTo(email: String, password: String): AccountResult = try {
        attempt {
            val user = spareAuth.signInWithEmailAndPassword(email, password).await().user
            spareAuth.useAppLanguage()
            user?.sendEmailVerification()?.await()
        }
    } finally {
        endCheck()
    }

    override suspend fun sendPasswordReset(email: String): AccountResult {
        val sent = attempt {
            auth.useAppLanguage()
            auth.sendPasswordResetEmail(email).await()
        }
        // Older Firebase projects say when an email has no account. Keep that to ourselves.
        return if (sent == AccountResult.Problem.WrongEmailOrPassword) AccountResult.Done else sent
    }

    override suspend fun refresh() {
        // Without a connection nothing changes, and it's tried again the next time the app opens.
        attempt {
            val user = auth.currentUser ?: return@attempt
            user.reload().await()
            if (user.isEmailVerified) user.getIdToken(true).await()
        }
    }

    override suspend fun signOut() {
        auth.signOut()
        waitUntilTheDatabaseKnows()
        forgetGoogleAccount()
    }

    override suspend fun confirmIdentity(proof: Proof) = attempt {
        val user = phoneUser()
        val credential = when (proof) {
            is Proof.Password -> EmailAuthProvider.getCredential(user.email.orEmpty(), proof.password)
            is Proof.Google -> GoogleAuthProvider.getCredential(proof.idToken, null)
        }
        user.reauthenticate(credential).await()
    }

    override suspend fun deleteAccount(): AccountResult {
        val deleted = attempt { phoneUser().delete().await() }
        if (deleted == AccountResult.Done) forgetGoogleAccount()
        return deleted
    }

    /** The person on this phone. If the first sign-in hasn't worked yet, this does it now. */
    private suspend fun phoneUser(): FirebaseUser =
        auth.currentUser ?: checkNotNull(auth.signInAnonymously().await().user)

    private val FirebaseUser.hasPassword get() = providerData.any { it.providerId == EmailAuthProvider.PROVIDER_ID }

    /** Null when there's nothing to log in with. Firebase can still know an email that was taken off the ID. */
    private fun FirebaseUser.toAccount(): Account? {
        val google = providerData.find { it.providerId == GoogleAuthProvider.PROVIDER_ID }
        if (google == null && !hasPassword) return null
        val address = if (hasPassword) email else google?.email
        return Account(address.orEmpty(), isConfirmed = isEmailVerified || google != null, hasPassword)
    }

    /**
     * Firebase tells the database who is signed in a moment later, on the main thread. Something saved before
     * that would be filed under the previous person and never sent. The main thread does things in order, so
     * once it gets to this, the database has heard.
     */
    private suspend fun waitUntilTheDatabaseKnows() = suspendCancellableCoroutine { goOn ->
        Handler(Looper.getMainLooper()).post { goOn.resume(Unit) }
    }

    private suspend fun attempt(request: suspend () -> Unit): AccountResult = try {
        request()
        waitUntilTheDatabaseKnows()
        AccountResult.Done
    } catch (failure: FirebaseException) {
        problemWith(failure)
    }
}

/** Turns Firebase's errors into the ones the app has something to say about. */
internal fun problemWith(failure: FirebaseException): AccountResult.Problem = when (failure) {
    is FirebaseNetworkException -> AccountResult.Problem.NoConnection
    is FirebaseTooManyRequestsException -> AccountResult.Problem.TooManyTries
    is FirebaseAuthUserCollisionException -> AccountResult.Problem.EmailTaken
    // Firebase counts a weak password as a kind of wrong one, so this has to come first.
    is FirebaseAuthWeakPasswordException -> AccountResult.Problem.PasswordTooWeak
    is FirebaseAuthInvalidUserException -> AccountResult.Problem.WrongEmailOrPassword
    is FirebaseAuthInvalidCredentialsException ->
        if (failure.errorCode == "ERROR_INVALID_EMAIL") {
            AccountResult.Problem.EmailInvalid
        } else {
            AccountResult.Problem.WrongEmailOrPassword
        }
    else -> AccountResult.Problem.SomethingElse
}
