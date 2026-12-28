package io.github.itsayyy.eventlottery

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.firestoreSettings
import com.google.firebase.firestore.memoryCacheSettings
import io.github.itsayyy.eventlottery.data.Database
import io.github.itsayyy.eventlottery.organizing.DraftStore
import io.github.itsayyy.eventlottery.profile.AccountMove
import io.github.itsayyy.eventlottery.profile.FirebaseSignIn
import io.github.itsayyy.eventlottery.profile.GoogleAccountPicker
import io.github.itsayyy.eventlottery.profile.PhoneAccount
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** What the whole app shares. ViewModels get theirs from here, and tests swap it for a pretend one. */
interface AppDependencies {
    val database: Database
    val account: PhoneAccount
    val googleAccounts: GoogleAccountPicker
}

class FirebaseDependencies(context: Context) : AppDependencies {
    private val hasOwnProject = FirebaseApp.getApps(context).isNotEmpty()

    private val firebase: FirebaseApp =
        if (hasOwnProject) FirebaseApp.getInstance() else FirebaseApp.initializeApp(context, pretendProject)

    override val database = Database(
        FirebaseFirestore.getInstance(firebase).apply { if (!hasOwnProject) useEmulator(COMPUTER, 8080) },
    )

    /** For logging in to an account while the phone still has its own ID. [FirebaseSignIn] explains why. */
    private val spareFirebase = FirebaseApp.initializeApp(context, firebase.options, "checking-an-account")

    /** Nothing from it is kept on the phone, because someone may still decide not to log in. */
    private val spareDatabase = Database(
        FirebaseFirestore.getInstance(spareFirebase).also { spare ->
            spare.firestoreSettings = firestoreSettings { setLocalCacheSettings(memoryCacheSettings {}) }
            if (!hasOwnProject) spare.useEmulator(COMPUTER, 8080)
        },
    )

    override val googleAccounts = GoogleAccountPicker(context)

    override val account = PhoneAccount(
        FirebaseSignIn(
            auth = authFor(firebase),
            spareAuth = authFor(spareFirebase),
            accountMove = AccountMove(asPhone = database, asAccount = spareDatabase, DraftStore(context.filesDir)),
            forgetGoogleAccount = googleAccounts::forget,
        ),
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
    )

    private fun authFor(app: FirebaseApp) =
        FirebaseAuth.getInstance(app).apply { if (!hasOwnProject) useEmulator(COMPUTER, 9099) }

    private companion object {
        /** How the Android emulator reaches the computer it runs on. */
        const val COMPUTER = "10.0.2.2"

        /**
         * Used until there's a google-services.json. Firebase never sends anything from a project whose
         * name starts with "demo-" to its real servers, so this can only reach the emulators.
         */
        val pretendProject: FirebaseOptions = FirebaseOptions.Builder()
            .setProjectId("demo-event-lottery")
            .setApplicationId("1:1:android:1")
            .setApiKey("demo")
            .build()
    }
}
