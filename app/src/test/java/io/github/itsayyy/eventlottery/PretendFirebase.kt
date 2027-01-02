package io.github.itsayyy.eventlottery

import android.os.Looper
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.GeoPoint
import com.google.firebase.firestore.firestoreSettings
import com.google.firebase.firestore.memoryCacheSettings
import com.google.firebase.firestore.util.CustomClassMapper
import io.github.itsayyy.eventlottery.data.Database
import io.github.itsayyy.eventlottery.organizing.DraftStore
import io.github.itsayyy.eventlottery.profile.AccountMove
import io.github.itsayyy.eventlottery.profile.FirebaseSignIn
import io.github.itsayyy.eventlottery.profile.PhoneAccount
import io.github.itsayyy.eventlottery.profile.PretendSignIn
import java.net.HttpURLConnection
import java.net.URI
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assume.assumeTrue
import org.junit.rules.ExternalResource
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

/**
 * The real Firebase library and the real database rules, talking to the emulators on this computer. Use
 * it to test that a repository saves things the way the rules want them.
 *
 * `npm run test:app` starts the emulators and then the tests. Without them, these tests are skipped.
 */
class PretendFirebase : ExternalResource() {
    private val phones = mutableListOf<FirebaseApp>()

    /** One person's phone, already signed in. */
    class Phone(val userId: String, val database: Database, val account: PhoneAccount)

    override fun before() {
        // The Firebase tools set these when they start the emulators.
        assumeTrue("The Firebase emulators aren't running", firestoreHost != null && authHost != null)
        send("DELETE", "http://$firestoreHost/emulator/v1/$DOCUMENTS")
    }

    override fun after() = phones.forEach(FirebaseApp::delete)

    suspend fun phoneOf(userId: String): Phone {
        val app = appCalled(userId)
        val auth = authOf(app)
        // The emulator takes any ID this way, so tests can use names instead of random letters.
        auth.signInWithCustomToken(JSONObject().put("uid", userId).toString()).await()

        return Phone(
            userId,
            databaseOf(app),
            PhoneAccount(PretendSignIn(savedUserId = userId), CoroutineScope(Dispatchers.Default)),
        )
    }

    /** A phone that nobody has used yet, with the real sign-in. Its emails arrive in [openConfirmationEmail]. */
    class NewPhone(val database: Database, val account: PhoneAccount)

    fun newPhone(): NewPhone {
        val app = appCalled("new")
        val database = databaseOf(app)
        val spareApp = appCalled("spare")
        val drafts = DraftStore(RuntimeEnvironment.getApplication().filesDir)
        val signIn = FirebaseSignIn(
            auth = authOf(app),
            spareAuth = authOf(spareApp),
            accountMove = AccountMove(asPhone = database, asAccount = databaseOf(spareApp), drafts),
            forgetGoogleAccount = {},
        )
        return NewPhone(database, PhoneAccount(signIn, CoroutineScope(Dispatchers.Default)))
    }

    /** Opens the link in the newest email to [address], like the person would. */
    fun openConfirmationEmail(address: String) {
        val sent = JSONObject(send("GET", "http://$authHost/emulator/v1/projects/$PROJECT/oobCodes")).getJSONArray("oobCodes")
        val newest = (0 until sent.length()).map(sent::getJSONObject).last { it.getString("email") == address }
        send("GET", newest.getString("oobLink"))
    }

    private fun databaseOf(app: FirebaseApp): Database {
        val firestore = FirebaseFirestore.getInstance(app)
        firestore.firestoreSettings = firestoreSettings { setLocalCacheSettings(memoryCacheSettings {}) }
        firestore.useEmulator(firestoreHost!!.substringBefore(':'), firestoreHost.substringAfter(':').toInt())
        return Database(firestore)
    }

    private fun appCalled(name: String): FirebaseApp {
        val options = FirebaseOptions.Builder()
            .setProjectId(PROJECT)
            .setApplicationId("1:1:android:1")
            // Firebase remembers phones by their key, even after a test deleted them. So no two are the same.
            .setApiKey(UUID.randomUUID().toString())
            .build()
        return FirebaseApp.initializeApp(RuntimeEnvironment.getApplication(), options, name).also(phones::add)
    }

    private fun authOf(app: FirebaseApp) = FirebaseAuth.getInstance(app).apply {
        useEmulator(authHost!!.substringBefore(':'), authHost.substringAfter(':').toInt())
    }

    /** Puts a document in place before a test, with the rules off. */
    fun given(path: String, document: Any) {
        val fields = CustomClassMapper.convertToPlainJavaTypes(document) as Map<*, *>
        val saved = JSONObject().put("name", "$DOCUMENTS/$path").put("fields", fieldsOf(fields))
        val writes = JSONArray().put(JSONObject().put("update", saved))
        send("POST", "http://$firestoreHost/v1/$DOCUMENTS:commit", JSONObject().put("writes", writes).toString())
    }

    private fun fieldsOf(fields: Map<*, *>) = JSONObject().apply {
        fields.forEach { (name, value) -> put(name as String, saved(value)) }
    }

    /** How Firestore's web address writes each kind of value. */
    private fun saved(value: Any?): JSONObject = when (value) {
        null -> JSONObject().put("nullValue", JSONObject.NULL)
        is Boolean -> JSONObject().put("booleanValue", value)
        is Int, is Long -> JSONObject().put("integerValue", value.toString())
        is Number -> JSONObject().put("doubleValue", value.toDouble())
        is Timestamp -> JSONObject().put("timestampValue", Instant.ofEpochSecond(value.seconds, value.nanoseconds.toLong()).toString())
        is GeoPoint -> JSONObject().put("geoPointValue", JSONObject().put("latitude", value.latitude).put("longitude", value.longitude))
        // What an empty time turns into when the server is supposed to fill it in.
        is FieldValue -> saved(Timestamp.now())
        is List<*> -> JSONObject().put("arrayValue", JSONObject().put("values", JSONArray(value.map(::saved))))
        else -> JSONObject().put("stringValue", value as String)
    }

    /** The emulator sometimes answers with an error when other phones are still busy with it, so this tries again. */
    private fun send(method: String, address: String, body: String? = null): String {
        repeat(2) {
            runCatching { sendOnce(method, address, body) }.onSuccess { return it }
            Thread.sleep(200)
        }
        return sendOnce(method, address, body)
    }

    private fun sendOnce(method: String, address: String, body: String?): String {
        val connection = URI(address).toURL().openConnection() as HttpURLConnection
        connection.requestMethod = method
        // The emulator's own way of saying that the rules don't apply.
        connection.setRequestProperty("Authorization", "Bearer owner")
        if (body != null) {
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            connection.outputStream.use { it.write(body.toByteArray()) }
        }
        check(connection.responseCode == HttpURLConnection.HTTP_OK) {
            "$method $address: ${connection.responseCode} ${connection.errorStream?.reader()?.readText()}"
        }
        return connection.inputStream.reader().readText()
    }

    private companion object {
        const val PROJECT = "demo-event-lottery"
        const val DOCUMENTS = "projects/$PROJECT/databases/(default)/documents"
        val firestoreHost: String? = System.getenv("FIRESTORE_EMULATOR_HOST")
        val authHost: String? = System.getenv("FIREBASE_AUTH_EMULATOR_HOST")
    }
}

/**
 * Runs a test that really waits for something, like the emulators. Firebase finishes some of its work on
 * the main thread, which is the one the test itself is on, so that thread has to keep going meanwhile.
 *
 * Without a connection, Firestore tries for several seconds before it gives up, and longer on a busy computer.
 * So a test gets a lot of time, and only one that is really stuck runs out of it.
 */
fun runForReal(test: suspend () -> Unit) {
    val work = CoroutineScope(Dispatchers.Default).async { withTimeout(90_000) { test() } }
    while (!work.isCompleted) {
        shadowOf(Looper.getMainLooper()).idle()
        Thread.sleep(5)
    }
    runBlocking { work.await() }
}
