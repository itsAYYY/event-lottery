package io.github.itsayyy.eventlottery.organizing

import android.annotation.SuppressLint
import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorSpace
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import androidx.annotation.RequiresApi
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.nio.ByteBuffer
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A poster that's ready to be saved: small enough for the database, and the right way up. */
class PosterPicture(
    val file: ByteArray,
    /** The colour that covers the most of it, written like #E8502A. It fills the card around a smaller poster. */
    val mainColor: String,
)

/** Opens the pictures that organizers pick from their phone. */
class PosterReader(
    private val phoneFiles: ContentResolver,
    private val background: CoroutineDispatcher = Dispatchers.Default,
) {
    /** Takes a few seconds for a big photo. Null when the phone can't open the file, or it isn't a picture. */
    suspend fun read(picked: Uri): PosterPicture? = withContext(background) {
        try {
            phoneFiles.openInputStream(picked)?.use { it.readBytes() }?.let(::posterFrom)
        } catch (_: IOException) {
            null
        } catch (_: SecurityException) {
            null // Another app took back its permission to see the file.
        }
    }
}

/** The rules refuse anything bigger, because a document can hold 1 MB at most. */
internal const val LARGEST_POSTER = 700 * 1024

/**
 * Shrinks a picked file until it fits. It's always saved again, even when it's small, because photos can say
 * where they were taken.
 */
internal fun posterFrom(picked: ByteArray, largestFile: Int = LARGEST_POSTER): PosterPicture? {
    val picture = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) decode(picked) else decodeOnAndroid8(picked)
    val file = picture?.onWhite(LONGEST_SIDE)?.squeezedInto(largestFile) ?: return null
    return PosterPicture(file, hexColor(mainColor(aFewPixelsOf(file))))
}

/** Understands every kind of photo a phone takes, and turns it the right way up. */
@RequiresApi(Build.VERSION_CODES.P)
private fun decode(picked: ByteArray): Bitmap? = try {
    ImageDecoder.decodeBitmap(ImageDecoder.createSource(ByteBuffer.wrap(picked))) { decoder, info, _ ->
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        decoder.setTargetSampleSize(sampleSize(info.size.width, info.size.height))
        decoder.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB))
    }
} catch (_: IOException) {
    null
}

/** [ImageDecoder] came with Android 9. Before that, turning a photo the right way up was up to the app. */
@SuppressLint("ExifInterface") // The newer one is an extra library, and all this needs is which way is up.
internal fun decodeOnAndroid8(picked: ByteArray): Bitmap? {
    val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(picked, 0, picked.size, size)
    if (size.outWidth <= 0) return null
    val options = BitmapFactory.Options().apply {
        inSampleSize = sampleSize(size.outWidth, size.outHeight)
        inPreferredColorSpace = ColorSpace.get(ColorSpace.Named.SRGB)
    }
    val asSaved = BitmapFactory.decodeByteArray(picked, 0, picked.size, options) ?: return null
    val way = ExifInterface(picked.inputStream()).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
    return Bitmap.createBitmap(asSaved, 0, 0, asSaved.width, asSaved.height, turnedUpright(way), true)
}

private fun turnedUpright(way: Int) = Matrix().apply {
    when (way) {
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> postScale(-1f, 1f)
        ExifInterface.ORIENTATION_ROTATE_180 -> postRotate(180f)
        ExifInterface.ORIENTATION_FLIP_VERTICAL -> postScale(1f, -1f)
        ExifInterface.ORIENTATION_TRANSPOSE -> { postRotate(90f); postScale(-1f, 1f) }
        ExifInterface.ORIENTATION_ROTATE_90 -> postRotate(90f)
        ExifInterface.ORIENTATION_TRANSVERSE -> { postRotate(-90f); postScale(-1f, 1f) }
        ExifInterface.ORIENTATION_ROTATE_270 -> postRotate(-90f)
    }
}

/** Opens a huge photo at a half or a third of its size, but never smaller than the poster will be. */
internal fun sampleSize(width: Int, height: Int): Int = max(1, max(width, height) / LONGEST_SIDE)

/** Never makes it bigger. See-through parts would turn black in some places, so they become white. */
private fun Bitmap.onWhite(longestSide: Int): Bitmap {
    val scale = (longestSide.toFloat() / max(width, height)).coerceAtMost(1f)
    val scaled = scaledBy(scale)
    return Bitmap.createBitmap(scaled.width, scaled.height, Bitmap.Config.ARGB_8888).also {
        val canvas = Canvas(it)
        canvas.drawColor(Color.WHITE)
        canvas.drawBitmap(scaled, 0f, 0f, null)
    }
}

private fun Bitmap.scaledBy(scale: Float): Bitmap = Bitmap.createScaledBitmap(
    this,
    (width * scale).roundToInt().coerceAtLeast(1),
    (height * scale).roundToInt().coerceAtLeast(1),
    true,
)

/**
 * The sharpest file that fits. A simple poster often fits without losing anything. A busy one loses as little
 * as it can, and only gets smaller when it would start to look rough.
 *
 * Measured on a photo collage, a flat design and a mix of both: WebP was as sharp as JPEG or sharper, and
 * [LONGEST_SIDE] was as big as a busy poster could be before the pixels got worse faster than they got finer.
 */
private fun Bitmap.squeezedInto(largestFile: Int): ByteArray {
    fun fits(file: ByteArray) = file.size <= largestFile
    val nearlyPerfect = saved(quality = 99)
    if (fits(nearlyPerfect)) return savedWithoutLoss().takeIf(::fits) ?: nearlyPerfect

    var sharpest: ByteArray? = null
    var lowest = LOOKS_ROUGH_BELOW
    var highest = 98
    while (lowest <= highest) {
        val middle = (lowest + highest) / 2
        val file = saved(middle)
        if (fits(file)) {
            sharpest = file
            lowest = middle + 1
        } else {
            highest = middle - 1
        }
    }
    return sharpest ?: scaledBy(0.75f).squeezedInto(largestFile)
}

private fun Bitmap.saved(quality: Int): ByteArray {
    @Suppress("DEPRECATION") // The newer name came with Android 11 and does the same.
    val webp = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP
    return ByteArrayOutputStream().also { compress(webp, quality, it) }.toByteArray()
}

private fun Bitmap.savedWithoutLoss(): ByteArray {
    val file = ByteArrayOutputStream()
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        // Here the number is how hard it tries to make the file small.
        compress(Bitmap.CompressFormat.WEBP_LOSSLESS, 50, file)
    } else {
        @Suppress("DEPRECATION")
        compress(Bitmap.CompressFormat.WEBP, 100, file)
    }
    return file.toByteArray()
}

/**
 * Looks at the saved file, so the colour around a poster is the same as the one in it. Shrinking the picture
 * first would be quicker, but it mixes colours, and even plain white comes out slightly grey.
 */
private fun aFewPixelsOf(file: ByteArray): IntArray {
    val poster = BitmapFactory.decodeByteArray(file, 0, file.size)
    val columns = 0 until poster.width step 16
    return (0 until poster.height step 16).flatMap { y -> columns.map { x -> poster.getPixel(x, y) } }.toIntArray()
}

internal const val LONGEST_SIDE = 2400
private const val LOOKS_ROUGH_BELOW = 70
