package io.github.itsayyy.eventlottery

import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.firestoreSettings
import com.google.firebase.firestore.memoryCacheSettings
import io.github.itsayyy.eventlottery.data.Database
import io.github.itsayyy.eventlottery.profile.GoogleAccountPicker
import io.github.itsayyy.eventlottery.profile.PhoneAccount
import io.github.itsayyy.eventlottery.profile.PretendSignIn
import java.util.UUID
import kotlinx.coroutines.MainScope

/**
 * Robolectric uses this in place of [EventLotteryApp] because of its name, so tests never reach Firebase.
 *
 * Every screen opens in it, like on a phone with no connection. To test what a screen does with real
 * documents, use [PretendFirebase].
 */
class TestEventLotteryApp : EventLotteryApp() {
    override val dependencies = object : AppDependencies {
        override val database by lazy { databaseWithoutConnection() }
        override val account = PhoneAccount(PretendSignIn(), MainScope())
        override val googleAccounts = GoogleAccountPicker(this@TestEventLotteryApp)
    }

    private fun databaseWithoutConnection(): Database {
        val options = FirebaseOptions.Builder().setProjectId("demo-no-connection").setApplicationId("1:1:android:1").setApiKey("demo").build()
        // Firebase keeps the ones from earlier tests, so each test needs a name of its own.
        val firebase = FirebaseApp.initializeApp(this, options, "no-connection-${UUID.randomUUID()}")
        val firestore = FirebaseFirestore.getInstance(firebase)
        firestore.firestoreSettings = firestoreSettings { setLocalCacheSettings(memoryCacheSettings {}) }
        // Nothing ever listens on port 1.
        firestore.useEmulator("127.0.0.1", 1)
        return Database(firestore)
    }
}
