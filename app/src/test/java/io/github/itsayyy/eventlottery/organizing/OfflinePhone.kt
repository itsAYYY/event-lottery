package io.github.itsayyy.eventlottery.organizing

import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.firestore.FirebaseFirestore
import io.github.itsayyy.eventlottery.data.Database
import io.github.itsayyy.eventlottery.profile.PhoneAccount
import io.github.itsayyy.eventlottery.profile.PretendSignIn
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.rules.ExternalResource
import org.robolectric.RuntimeEnvironment

/** A phone that can't reach Firebase. Nothing ever answers on port 1. */
class OfflinePhone : ExternalResource() {
    private lateinit var app: FirebaseApp
    lateinit var database: Database
        private set
    lateinit var account: PhoneAccount
        private set

    override fun before() {
        val options = FirebaseOptions.Builder().setProjectId("demo-offline").setApplicationId("1:1:android:1").setApiKey("demo").build()
        app = FirebaseApp.initializeApp(RuntimeEnvironment.getApplication(), options, "offline")
        database = Database(FirebaseFirestore.getInstance(app).apply { useEmulator("127.0.0.1", 1) })
        account = PhoneAccount(PretendSignIn(savedUserId = "olga"), CoroutineScope(Dispatchers.Default))
    }

    override fun after() = app.delete()
}
