package io.github.itsayyy.eventlottery.profile

import com.google.firebase.FirebaseException
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SignInProblemsTest {
    @Test
    fun aLostConnection() =
        assertEquals(AccountResult.Problem.NoConnection, problemWith(FirebaseNetworkException("offline")))

    @Test
    fun tooManyTries() =
        assertEquals(AccountResult.Problem.TooManyTries, problemWith(FirebaseTooManyRequestsException("slow down")))

    @Test
    fun anEmailThatIsTaken() = assertEquals(
        AccountResult.Problem.EmailTaken,
        problemWith(FirebaseAuthUserCollisionException("ERROR_EMAIL_ALREADY_IN_USE", "taken")),
    )

    @Test
    fun aGoogleAccountThatIsTaken() = assertEquals(
        AccountResult.Problem.EmailTaken,
        problemWith(FirebaseAuthUserCollisionException("ERROR_CREDENTIAL_ALREADY_IN_USE", "taken")),
    )

    @Test
    fun aWeakPassword() = assertEquals(
        AccountResult.Problem.PasswordTooWeak,
        problemWith(FirebaseAuthWeakPasswordException("ERROR_WEAK_PASSWORD", "weak", "too short")),
    )

    @Test
    fun anEmailThatIsNotAnEmail() = assertEquals(
        AccountResult.Problem.EmailInvalid,
        problemWith(FirebaseAuthInvalidCredentialsException("ERROR_INVALID_EMAIL", "bad email")),
    )

    @Test
    fun aWrongPasswordAndAnUnknownEmailLookTheSame() {
        val wrongPassword = FirebaseAuthInvalidCredentialsException("ERROR_WRONG_PASSWORD", "wrong")
        val unknownEmail = FirebaseAuthInvalidUserException("ERROR_USER_NOT_FOUND", "unknown")
        assertEquals(AccountResult.Problem.WrongEmailOrPassword, problemWith(wrongPassword))
        assertEquals(AccountResult.Problem.WrongEmailOrPassword, problemWith(unknownEmail))
    }

    @Test
    fun anythingElse() =
        assertEquals(AccountResult.Problem.SomethingElse, problemWith(FirebaseException("surprise")))
}
