package io.github.itsayyy.eventlottery.data

import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.Timestamp
import com.google.firebase.firestore.Blob
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.GeoPoint
import com.google.firebase.firestore.util.CustomClassMapper
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/**
 * Saves each kind of document and reads it back, the way Firestore does it but without a database. This
 * catches a field that Firestore can't handle or would save under another name.
 */
@RunWith(RobolectricTestRunner::class)
class DocumentsTest {
    private val moment = Timestamp(1_800_000_000, 0)

    private fun saved(document: Any) = CustomClassMapper.convertToPlainJavaTypes(document) as Map<*, *>

    private fun <T : Any> savedAndReadBack(document: T): T {
        // The database only has one kind of decimal number.
        val saved = saved(document).mapValues { (_, value) -> if (value is Float) value.toDouble() else value }
        return CustomClassMapper.convertToCustomClass(saved, document.javaClass, swim())
    }

    /** Pointing at a document doesn't connect to anything. */
    private fun swim() = FirebaseFirestore.getInstance(
        FirebaseApp.getApps(RuntimeEnvironment.getApplication()).firstOrNull() ?: FirebaseApp.initializeApp(
            RuntimeEnvironment.getApplication(),
            FirebaseOptions.Builder().setProjectId("demo-documents").setApplicationId("1:1:android:1").setApiKey("demo").build(),
        ),
    ).document("events/swim")

    @Test
    fun event() {
        val event = Event(
            id = "swim", name = "Learn to swim", place = "Rec centre", startsAt = moment, repeatsWeekly = true,
            priceCents = 1500, ownerId = "olga", ownerName = "Olga", organizerIds = listOf("olga", "omar"),
            inviteOnly = true, verifiedOnly = true, registrationOpensAt = moment, registrationClosesAt = moment, spots = 20,
            waitingListLimit = 50, needsLocation = true, answerDays = 5, waitingCount = 4, takenSpots = 2,
            drawnAt = moment, drawnFrom = 6, drawnNames = 2, hasPoster = true, removed = true, createdAt = moment,
        )
        assertEquals(event, savedAndReadBack(event))
    }

    @Test
    fun entry() {
        val entry = Entry(
            "ana", "swim", "Ana", "ana@example.com", EntryStatus.CANCELLED, moment,
            GeoPoint(53.5, -113.5), moment, moment, CancelledBy.NO_ANSWER, moment,
        )
        assertEquals(entry, savedAndReadBack(entry))
    }

    @Test
    fun aNewEntryLeavesTheTimeToTheServer() {
        val saved = CustomClassMapper.convertToPlainJavaTypes(Entry()) as Map<*, *>
        assertEquals(FieldValue.serverTimestamp(), saved["joinedAt"])
    }

    @Test
    fun invite() {
        val invite = Invite("ana", "swim", "Learn to swim", "Ana", InviteKind.CO_ORGANIZER, InviteStatus.DECLINED, "olga", moment, moment, "Qw3rTy")
        assertEquals(invite, savedAndReadBack(invite))
    }

    @Test
    fun inviteCode() {
        val code = InviteCode("olga", "Learn to swim", moment)
        assertEquals(code, savedAndReadBack(code))
    }

    @Test
    fun poster() {
        val poster = Poster("swim", Blob.fromBytes(byteArrayOf(1, 2)), 1.5f, 2.25f, -3f, "#E8502A", corners = true, updatedAt = moment)
        assertEquals(poster, savedAndReadBack(poster))
    }

    @Test
    fun profile() {
        val profile = Profile("Ana", "ana@example.com", "+17805550100", wantsNotifications = false, createdAt = moment)
        assertEquals(profile, savedAndReadBack(profile))
    }

    @Test
    fun comment() {
        val comment = Comment("swim", "ana", "Ana", "Is parking free?", byOrganizer = true, createdAt = moment)
        assertEquals(comment, savedAndReadBack(comment))
    }

    @Test
    fun newDocumentsLeaveTheTimeToTheServer() {
        val server = FieldValue.serverTimestamp()
        assertEquals(server, saved(Event())["createdAt"])
        assertEquals(server, saved(Comment())["createdAt"])
        assertEquals(server, saved(Poster())["updatedAt"])
        assertEquals(server, saved(InviteCode())["createdAt"])
    }

    @Test
    fun alertAndItsLogLine() {
        val alert = Alert("swim", AlertKind.NOT_CHOSEN, "swim", "Learn to swim", "Not this time.", "one", moment, moment)
        val line = AlertLogLine("swim", "swim", "Learn to swim", "olga", "Olga", AlertKind.CHOSEN, Audience.SELECTED, "You got a spot.", 20, moment)
        assertEquals(alert, savedAndReadBack(alert))
        assertEquals(line, savedAndReadBack(line))
    }

    @Test
    fun handover() {
        val handover = Handover("swim", listOf("omar", "ana"), 6, 1, moment, "Can you take over?", "Nobody could.", "one")
        assertEquals(handover, savedAndReadBack(handover))
        assertEquals(FieldValue.serverTimestamp(), saved(Handover())["turnStartedAt"])
    }

    @Test
    fun newAlertsAndInvitesLeaveTheTimeToTheServer() {
        fun timeOf(document: Any, field: String) = (CustomClassMapper.convertToPlainJavaTypes(document) as Map<*, *>)[field]
        assertEquals(FieldValue.serverTimestamp(), timeOf(Alert(), "sentAt"))
        assertEquals(FieldValue.serverTimestamp(), timeOf(AlertLogLine(), "sentAt"))
        assertEquals(FieldValue.serverTimestamp(), timeOf(Invite(), "invitedAt"))
    }
}
