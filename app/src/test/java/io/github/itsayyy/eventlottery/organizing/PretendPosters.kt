package io.github.itsayyy.eventlottery.organizing

import android.graphics.Bitmap
import io.github.itsayyy.eventlottery.card.PosterPlacement
import io.github.itsayyy.eventlottery.finding.Live
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.flow.MutableStateFlow

/** A small poster in one colour, as if someone just picked it. */
fun plainPoster(color: Int, width: Int = 60, height: Int = 90): PosterPicture {
    val picture = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }
    val file = ByteArrayOutputStream().also { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
    return posterFrom(file)!!
}

/** Keeps a poster like the database does, and answers with [answer]. */
class PretendKeeper(poster: PlacedPoster? = null, override val isShared: Boolean = true) : PosterKeeper {
    override val current = MutableStateFlow<Live<PlacedPoster?>>(Live.Here(poster))
    var answer: Saving = Saving.Done
    val happened = mutableListOf<String>()

    val poster: PlacedPoster? get() = (current.value as Live.Here).value

    /** What comes back from a database is never the same object that went in. */
    private fun keep(change: String, poster: PlacedPoster?): Saving {
        happened += change
        if (answer == Saving.Done) {
            current.value = Live.Here(poster?.let { it.copy(picture = PosterPicture(it.picture.file.copyOf(), it.picture.mainColor)) })
        }
        return answer
    }

    override suspend fun save(poster: PlacedPoster) = keep("saved", poster)

    override suspend fun place(placement: PosterPlacement, corners: Boolean) =
        keep("placed", poster?.copy(placement = placement, corners = corners))

    override suspend fun remove() = keep("removed", null)
}
