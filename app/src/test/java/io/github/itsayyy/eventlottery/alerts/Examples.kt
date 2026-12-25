package io.github.itsayyy.eventlottery.alerts

import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.toObjects
import io.github.itsayyy.eventlottery.PretendFirebase
import io.github.itsayyy.eventlottery.data.Alert
import io.github.itsayyy.eventlottery.data.AlertLogLine
import io.github.itsayyy.eventlottery.data.Database
import io.github.itsayyy.eventlottery.data.Entry
import io.github.itsayyy.eventlottery.data.EntryStatus
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.data.Profile
import io.github.itsayyy.eventlottery.finding.openEvent
import io.github.itsayyy.eventlottery.finding.saved
import java.time.Instant
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.tasks.await
import org.robolectric.RuntimeEnvironment

/** Without the part of a second that's too small for the database to keep. */
val now: Instant = Instant.now().truncatedTo(ChronoUnit.MILLIS)

/** Olga's swimming lessons, with joining open right now. */
val swim: Event = openEvent("swim", now)

/** A signed-in phone whose owner filled in their profile. Their ID is their name in lower case. */
suspend fun PretendFirebase.personCalled(name: String, wantsNotifications: Boolean = true): PretendFirebase.Phone {
    val id = name.lowercase()
    given("users/$id", Profile(name, "$id@example.com", wantsNotifications = wantsNotifications, createdAt = now.saved()))
    return phoneOf(id)
}

fun PretendFirebase.givenEntry(name: String, status: EntryStatus = EntryStatus.WAITING) {
    val id = name.lowercase()
    given("events/swim/entries/$id", Entry(id, "swim", name, "$id@example.com", status, joinedAt = now.saved()))
}

/**
 * A database that can't be reached. Turning Firestore's network off isn't enough for transactions, which
 * talk to the server directly.
 */
suspend fun <T> withoutConnection(use: suspend (Database) -> T): T {
    val app = FirebaseApp.initializeApp(
        RuntimeEnvironment.getApplication(),
        FirebaseOptions.Builder().setProjectId("demo-offline").setApplicationId("1:1:android:1").setApiKey("demo").build(),
        "offline",
    )
    // Nothing listens on port 1.
    val database = Database(FirebaseFirestore.getInstance(app).apply { useEmulator("127.0.0.1", 1) })
    return try {
        use(database)
    } finally {
        app.delete()
    }
}

suspend fun PretendFirebase.Phone.myAlerts(): List<Alert> =
    database.alerts(userId).get(Source.SERVER).await().toObjects<Alert>()

/** The lines for messages that this person sent. */
suspend fun PretendFirebase.Phone.myLogLines(): List<AlertLogLine> =
    database.alertLog.whereEqualTo("senderId", userId).get(Source.SERVER).await().toObjects<AlertLogLine>()
