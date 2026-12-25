package io.github.itsayyy.eventlottery.profile

import io.github.itsayyy.eventlottery.PretendFirebase
import io.github.itsayyy.eventlottery.runForReal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class FirebaseSignInTest {
    @get:Rule
    val firebase = PretendFirebase()

    @Test
    fun aNewPhoneGetsAnIdAndKeepsIt() = runForReal {
        val service = FirebaseSignIn(firebase.newPhone())
        assertNull(service.savedUserId)
        val signedIn = service.signIn() as SignIn.Done
        assertEquals(signedIn.userId, service.savedUserId)
    }
}
