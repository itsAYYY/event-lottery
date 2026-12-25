package io.github.itsayyy.eventlottery.draw

import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.FirebaseFirestoreException.Code

/**
 * Runs [save] again when the database refuses it, up to 3 times in all.
 *
 * When two people change the same thing at once, the rules can refuse the slower one even though it did
 * nothing wrong. The next try sees what changed. If the last one is refused too, there's a real reason.
 */
internal suspend fun <T> tryAgainWhenRefused(save: suspend () -> T): T {
    repeat(2) {
        try {
            return save()
        } catch (refusal: FirebaseFirestoreException) {
            if (refusal.code !in SOMEONE_WAS_FASTER) throw refusal
        }
    }
    return save()
}

private val SOMEONE_WAS_FASTER = setOf(Code.PERMISSION_DENIED, Code.NOT_FOUND, Code.ABORTED)
