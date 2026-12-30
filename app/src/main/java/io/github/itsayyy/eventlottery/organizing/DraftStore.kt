package io.github.itsayyy.eventlottery.organizing

import android.util.AtomicFile
import io.github.itsayyy.eventlottery.card.PosterPlacement
import java.io.File
import java.io.FileOutputStream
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
data class KeptDraft(val eventId: String, val form: EventForm, val step: FormStep, val poster: PlacedPoster? = null)

/**
 * Keeps one unfinished event on the phone, so leaving halfway or losing the connection never loses it.
 *
 * [folder] is the app's own, and each account has its own files in it, because people can share a phone. The
 * poster's picture has a file to itself, so it isn't written again for every letter someone types.
 */
class DraftStore(private val folder: File, private val io: CoroutineDispatcher = Dispatchers.IO) {
    /** One at a time, so a draft that's still being written can't come back after it's forgotten. */
    private val turns = Mutex()

    /** What's in the picture files already, as far as this store knows. */
    private val savedPictures = mutableMapOf<String, PosterPicture>()

    suspend fun read(userId: String): KeptDraft? = withContext(io) {
        try {
            val draft = json.decodeFromString<SavedDraft>(fileOf(userId).readFully().decodeToString())
            KeptDraft(draft.eventId, draft.form, draft.step, draft.poster?.let { turns.withLock { posterOf(userId, it) } })
        } catch (_: IOException) {
            null // Nothing was kept.
        } catch (_: SerializationException) {
            null // An older version of the app wrote it in a way this one can't read.
        }
    }

    suspend fun keep(userId: String, draft: KeptDraft) {
        // The screen may close right after the last letter, which would cancel this halfway.
        withContext(io + NonCancellable) {
            turns.withLock {
                // The picture goes first, so the draft never points to one that isn't there.
                val picture = draft.poster?.picture
                if (picture != null && savedPictures[userId] !== picture && pictureOf(userId).write(picture.file)) savedPictures[userId] = picture
                fileOf(userId).write(json.encodeToString(draft.toSaved()).encodeToByteArray())
                if (picture == null) forgetPicture(userId)
            }
        }
    }

    suspend fun forget(userId: String) = withContext(io + NonCancellable) {
        turns.withLock {
            fileOf(userId).delete()
            forgetPicture(userId)
        }
    }

    private fun posterOf(userId: String, saved: SavedPoster): PlacedPoster? = try {
        val picture = PosterPicture(pictureOf(userId).readFully(), saved.mainColor)
        savedPictures[userId] = picture
        PlacedPoster(picture, PosterPlacement(saved.zoom, saved.x, saved.y), saved.corners)
    } catch (_: IOException) {
        null // The rest of the event is still worth keeping without it.
    }

    private fun forgetPicture(userId: String) {
        savedPictures -= userId
        pictureOf(userId).delete()
    }

    /** False when the phone is full. The organizer still has the form in front of them. */
    private fun AtomicFile.write(content: ByteArray): Boolean {
        var stream: FileOutputStream? = null
        return try {
            stream = startWrite()
            stream.write(content)
            finishWrite(stream)
            true
        } catch (_: IOException) {
            failWrite(stream)
            false
        }
    }

    private fun fileOf(userId: String) = AtomicFile(File(folder, "event-draft-$userId.json"))

    private fun pictureOf(userId: String) = AtomicFile(File(folder, "event-draft-$userId.webp"))

    private companion object {
        val json = Json { ignoreUnknownKeys = true }
    }
}

/** What's in the file. Everything about the poster is here except the picture itself. */
@Serializable
private data class SavedDraft(val eventId: String, val form: EventForm, val step: FormStep, val poster: SavedPoster? = null)

@Serializable
private data class SavedPoster(val mainColor: String, val zoom: Float, val x: Float, val y: Float, val corners: Boolean)

private fun KeptDraft.toSaved() = SavedDraft(
    eventId,
    form,
    step,
    poster?.run { SavedPoster(picture.mainColor, placement.zoom, placement.x, placement.y, corners) },
)
