package io.github.itsayyy.eventlottery.profile

import android.annotation.SuppressLint
import android.content.Context
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.ClearCredentialException
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential

sealed interface GooglePick {
    /** Proof from Google of who this is, for [PhoneAccount.continueWithGoogle]. */
    data class Picked(val idToken: String) : GooglePick

    /** They closed it themselves, so there's nothing to tell them. */
    data object Cancelled : GooglePick

    /** Google sign-in doesn't work here, like on a phone without Google Play. */
    data object Unavailable : GooglePick
}

/** Android's own window for choosing a Google account. */
class GoogleAccountPicker(private val context: Context) {
    private val credentials by lazy { CredentialManager.create(context) }

    /** Shows the window. It opens on top of a screen, so it needs that screen's [activity]. */
    suspend fun pick(activity: Context): GooglePick {
        val clientId = webClientId() ?: return GooglePick.Unavailable
        val request = GetCredentialRequest(listOf(GetSignInWithGoogleOption.Builder(clientId).build()))
        return try {
            val picked = credentials.getCredential(activity, request).credential
            if (picked is CustomCredential && picked.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                GooglePick.Picked(GoogleIdTokenCredential.createFrom(picked.data).idToken)
            } else {
                GooglePick.Unavailable
            }
        } catch (_: GetCredentialCancellationException) {
            GooglePick.Cancelled
        } catch (_: GetCredentialException) {
            GooglePick.Unavailable
        }
    }

    suspend fun forget() {
        try {
            credentials.clearCredentialState(ClearCredentialStateRequest())
        } catch (_: ClearCredentialException) {
            // The person is logged out either way. Google may just suggest the same account next time.
        }
    }

    /**
     * Says which Firebase project is asking. It comes from google-services.json, and only once Google sign-in
     * is turned on there, so R.string can't be used: without that file the app wouldn't build.
     */
    @SuppressLint("DiscouragedApi")
    private fun webClientId(): String? {
        val id = context.resources.getIdentifier("default_web_client_id", "string", context.packageName)
        return if (id == 0) null else context.getString(id)
    }
}
