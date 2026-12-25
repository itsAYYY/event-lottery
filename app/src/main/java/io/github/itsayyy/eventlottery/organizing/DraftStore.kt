package io.github.itsayyy.eventlottery.organizing

import android.util.AtomicFile
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** A new event that isn't finished, and how far the organizer got. */
@Serializable
data class KeptDraft(val eventId: String, val form: EventForm, val step: FormStep)

/**
 * Keeps one unfinished event on the phone, so leaving halfway or losing the connection never loses it.
 *
 * [folder] is the app's own, and each account has its own file in it, because people can share a phone.
 */
class DraftStore(private val folder: File, private val io: CoroutineDispatcher = Dispatchers.IO) {
    /** One at a time, so a draft that's still being written can't come back after it's forgotten. */
    private val turns = Mutex()

    suspend fun read(userId: String): KeptDraft? = withContext(io) {
        try {
            json.decodeFromString<KeptDraft>(fileOf(userId).readFully().decodeToString())
        } catch (_: IOException) {
            null // Nothing was kept.
        } catch (_: SerializationException) {
            null // An older version of the app wrote it in a way this one can't read.
        }
    }

    suspend fun keep(userId: String, draft: KeptDraft) {
        // The screen may close right after the last letter, which would cancel this halfway.
        withContext(io + NonCancellable) {
            turns.withLock { write(fileOf(userId), draft) }
        }
    }

    suspend fun forget(userId: String) = withContext(io + NonCancellable) {
        turns.withLock { fileOf(userId).delete() }
    }

    private fun write(file: AtomicFile, draft: KeptDraft) {
        val stream = file.startWrite()
        try {
            stream.write(json.encodeToString(draft).encodeToByteArray())
            file.finishWrite(stream)
        } catch (_: IOException) {
            // The phone is full. The organizer still has the form in front of them.
            file.failWrite(stream)
        }
    }

    private fun fileOf(userId: String) = AtomicFile(File(folder, "event-draft-$userId.json"))

    private companion object {
        val json = Json { ignoreUnknownKeys = true }
    }
}
