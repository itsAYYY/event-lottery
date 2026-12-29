package io.github.itsayyy.eventlottery.organizing

import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.Transaction
import com.google.firebase.firestore.toObject
import io.github.itsayyy.eventlottery.data.Database
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.data.Invite
import io.github.itsayyy.eventlottery.data.InviteCode
import io.github.itsayyy.eventlottery.data.InviteKind
import io.github.itsayyy.eventlottery.data.InviteStatus
import io.github.itsayyy.eventlottery.data.Profile
import io.github.itsayyy.eventlottery.data.ScannedInvite
import io.github.itsayyy.eventlottery.data.inviteLink
import io.github.itsayyy.eventlottery.finding.Problem
import io.github.itsayyy.eventlottery.finding.problem
import io.github.itsayyy.eventlottery.profile.PhoneAccount
import java.security.SecureRandom
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.tasks.await

/** How scanning a private event's QR code went. */
enum class InviteScan {
    /** They have an invite now, so the event's page opens. */
    Invited,

    /** They didn't need the code: they were invited or joined before, they run the event, or it's public now. */
    CanAlreadySee,

    /** Its ten minutes are over, or it never was a real code. The organizer can show a new one. */
    NoLongerWorks,
    NoConnection,
    SomethingElse,
}

/** The QR codes of private events, for the organizers who show them and the people who scan them. */
class InviteCodeRepository(private val database: Database, private val account: PhoneAccount) {
    /** A new code each time this is collected, and another one whenever the last is about to run out. */
    fun codesFor(eventId: String): Flow<ShownCode> = freshCodes { newCode(eventId) }

    private suspend fun newCode(eventId: String): ShownCode {
        val me = account.userId.first()
        val secret = newSecret()
        val saving = database.saveOnline { transaction ->
            val event = transaction.get(database.events.document(eventId)).toObject<Event>()
            if (event == null || event.removed || !event.inviteOnly) {
                Saving.Failed(Saving.Reason.EventChanged)
            } else {
                transaction.set(database.codes(eventId).document(secret), InviteCode(createdBy = me, eventName = event.name))
                Saving.Done
            }
        }
        return when (saving) {
            Saving.Done -> ShownCode.Works(inviteLink(eventId, secret))
            is Saving.Failed -> ShownCode.Missing(saving.why)
        }
    }

    /**
     * Turns a scanned code into an invite for whoever scanned it. After that they can take as long as they want
     * to join, while joining is open. It doesn't put them in the draw yet.
     */
    suspend fun scan(scanned: ScannedInvite): InviteScan {
        val me = account.userId.first()
        return try {
            database.firestore.runTransaction { it.useCode(scanned, me) }.await()
        } catch (failure: FirebaseFirestoreException) {
            when (failure.problem) {
                Problem.NoConnection -> InviteScan.NoConnection
                Problem.NotAllowed -> whyRefused(scanned.eventId, me)
                Problem.SomethingElse -> InviteScan.SomethingElse
            }
        }
    }

    private fun Transaction.useCode(scanned: ScannedInvite, me: String): InviteScan {
        val eventId = scanned.eventId
        val invitePlace = database.invite(eventId, me)
        val earlier = get(invitePlace).toObject<Invite>()
        if (get(database.entry(eventId, me)).exists() || earlier?.stillCounts == true) return InviteScan.CanAlreadySee
        // Someone who isn't invited can't look at the event, so the code itself says what it's called.
        val code = get(database.codes(eventId).document(scanned.secret)).toObject<InviteCode>() ?: return InviteScan.NoLongerWorks
        val profile = get(database.users.document(me)).toObject<Profile>()

        val invite = Invite(
            userId = me,
            eventId = eventId,
            eventName = code.eventName,
            name = profile?.name.orEmpty(),
            kind = InviteKind.WAITING_LIST,
            invitedBy = code.createdBy,
            code = scanned.secret,
        )
        set(invitePlace, invite)
        return InviteScan.Invited
    }

    /** The rules refuse old codes, but also organizers who scan their own, and codes for an event that went public. */
    private suspend fun whyRefused(eventId: String, me: String): InviteScan = try {
        val event = database.events.document(eventId).get(Source.SERVER).await().toObject<Event>()
        val canSee = event != null && (!event.inviteOnly || me in event.organizerIds)
        if (canSee) InviteScan.CanAlreadySee else InviteScan.NoLongerWorks
    } catch (failure: FirebaseFirestoreException) {
        if (failure.problem == Problem.NoConnection) InviteScan.NoConnection else InviteScan.NoLongerWorks
    }
}

/** Not one they said no to, or a finished one from when they helped organize. */
private val Invite.stillCounts: Boolean
    get() = status == InviteStatus.PENDING || (status == InviteStatus.ACCEPTED && kind == InviteKind.WAITING_LIST)

/** Twenty random letters and digits. The rules ask for exactly that, so nobody can use one that's easy to guess. */
private fun newSecret(): String {
    val random = SecureRandom()
    return String(CharArray(20) { SECRET_LETTERS[random.nextInt(SECRET_LETTERS.length)] })
}

private const val SECRET_LETTERS = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789"
