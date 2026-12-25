package io.github.itsayyy.eventlottery

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import io.github.itsayyy.eventlottery.data.Database
import io.github.itsayyy.eventlottery.profile.FirebaseSignIn
import io.github.itsayyy.eventlottery.profile.PhoneAccount
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** What the whole app shares. ViewModels get theirs from here, and tests swap it for a pretend one. */
interface AppDependencies {
    val database: Database
    val account: PhoneAccount
}

class FirebaseDependencies(context: Context) : AppDependencies {
    private val hasOwnProject = FirebaseApp.getApps(context).isNotEmpty()

    init {
        if (!hasOwnProject) FirebaseApp.initializeApp(context, pretendProject)
    }

    override val database = Database(
        FirebaseFirestore.getInstance().apply { if (!hasOwnProject) useEmulator(COMPUTER, 8080) },
    )

    override val account = PhoneAccount(
        FirebaseSignIn(FirebaseAuth.getInstance().apply { if (!hasOwnProject) useEmulator(COMPUTER, 9099) }),
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
    )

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
