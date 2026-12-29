package io.github.itsayyy.eventlottery.organizing

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.media.ExifInterface
import android.net.Uri
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.abs
import kotlin.random.Random
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class PosterPictureTest {
    @get:Rule
    val folder = TemporaryFolder()

    /** Mostly red, with blue on the right. */
    private fun flat(width: Int, height: Int): Bitmap = picture(width, height) { canvas ->
        canvas.drawColor(RED)
        canvas.drawRect(width * 0.7f, 0f, width.toFloat(), height.toFloat(), Paint().apply { color = BLUE })
    }

    /** Every pixel is different, which is the hardest picture there is to make small. */
    private fun noise(width: Int, height: Int): Bitmap {
        val random = Random(1)
        val pixels = IntArray(width * height) { random.nextInt() or (0xFF shl 24) }
        return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
    }

    private fun picture(width: Int, height: Int, draw: (Canvas) -> Unit): Bitmap =
        Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { draw(Canvas(it)) }

    private fun Bitmap.file(format: Bitmap.CompressFormat = Bitmap.CompressFormat.PNG): ByteArray =
        ByteArrayOutputStream().also { compress(format, 95, it) }.toByteArray()

    private fun ByteArray.opened(): Bitmap = BitmapFactory.decodeByteArray(this, 0, size)

    /** A photo from a phone that was held sideways: saved lying down, with a note on which way is up. */
    private fun sideways(photo: Bitmap, notes: Map<String, String> = emptyMap()): ByteArray {
        val file = folder.newFile("${notes.size}-photo.jpg")
        file.writeBytes(photo.file(Bitmap.CompressFormat.JPEG))
        ExifInterface(file.path).apply {
            setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_ROTATE_90.toString())
            notes.forEach(::setAttribute)
            saveAttributes()
        }
        return file.readBytes()
    }

    private fun assertLooksLike(expected: Int, actual: Int) {
        val parts = listOf<(Int) -> Int>(Color::red, Color::green, Color::blue)
        val difference = parts.maxOf { part -> abs(part(expected) - part(actual)) }
        assertTrue("${hexColor(actual)} isn't ${hexColor(expected)}", difference <= 6)
    }

    @Test
    fun aSimplePosterLosesNothing() {
        val original = flat(1200, 1600)
        val poster = posterFrom(original.file())!!.file.opened()
        assertEquals(1200 to 1600, poster.width to poster.height)
        val before = IntArray(1200 * 1600).also { original.getPixels(it, 0, 1200, 0, 0, 1200, 1600) }
        val after = IntArray(1200 * 1600).also { poster.getPixels(it, 0, 1200, 0, 0, 1200, 1600) }
        assertArrayEquals(before, after)
    }

    @Test
    fun aBigPhotoIsShrunkToTheLongestSide() {
        val poster = posterFrom(flat(6000, 4000).file())!!.file.opened()
        assertEquals(LONGEST_SIDE to 1600, poster.width to poster.height)
    }

    @Test
    fun theBusiestPictureStillFitsAndUsesTheRoomItHas() {
        val file = posterFrom(noise(1500, 2000).file())!!.file
        assertTrue("${file.size} is too big", file.size <= LARGEST_POSTER)
        assertTrue("${file.size} leaves too much unused", file.size > LARGEST_POSTER / 2)
        val poster = file.opened()
        assertEquals(0.75f, poster.width.toFloat() / poster.height, 0.01f)
    }

    @Test
    fun aPictureThatBarelyFitsKeepsItsSize() {
        val busy = noise(300, 400)
        val lossless = posterFrom(busy.file())!!.file
        // A little too small for that file, so it has to give up some quality first.
        val squeezed = posterFrom(busy.file(), largestFile = lossless.size / 3)!!.file
        assertTrue(squeezed.size <= lossless.size / 3)
        assertEquals(300, squeezed.opened().width)
    }

    @Test
    fun aSidewaysPhotoIsTurnedUpright() {
        val poster = posterFrom(sideways(flat(800, 600)))!!.file.opened()
        assertEquals(600 to 800, poster.width to poster.height)
        // What was on the left is on top now.
        assertLooksLike(RED, poster.getPixel(300, 100))
        assertLooksLike(BLUE, poster.getPixel(300, 750))
    }

    @Test
    fun android8TurnsItUprightToo() {
        val poster = decodeOnAndroid8(sideways(flat(800, 600)))!!
        assertEquals(600 to 800, poster.width to poster.height)
        assertLooksLike(RED, poster.getPixel(300, 100))
        assertLooksLike(BLUE, poster.getPixel(300, 750))
        assertNull(decodeOnAndroid8("not a picture".toByteArray()))
    }

    @Test
    fun whereAPhotoWasTakenIsNotSaved() {
        val place = mapOf(
            ExifInterface.TAG_GPS_LATITUDE to "53/1,31/1,0/1",
            ExifInterface.TAG_GPS_LATITUDE_REF to "N",
            ExifInterface.TAG_GPS_LONGITUDE to "113/1,31/1,0/1",
            ExifInterface.TAG_GPS_LONGITUDE_REF to "W",
        )
        val photo = sideways(flat(400, 300), place)
        assertNotNull(ExifInterface(photo.inputStream()).getAttribute(ExifInterface.TAG_GPS_LATITUDE))
        val poster = posterFrom(photo)!!.file
        assertNull(ExifInterface(poster.inputStream()).getAttribute(ExifInterface.TAG_GPS_LATITUDE))
        assertTrue("EXIF" !in poster.decodeToString())
    }

    @Test
    fun seeThroughPartsBecomeWhite() {
        val poster = posterFrom(picture(400, 400) { it.drawCircle(200f, 200f, 50f, Paint().apply { color = BLUE }) }.file())!!
        assertEquals(Color.WHITE, poster.file.opened().getPixel(5, 5))
        assertEquals("#FFFFFF", poster.mainColor)
    }

    @Test
    fun theMainColourIsTheOneThatCoversTheMost() = assertEquals(hexColor(RED), posterFrom(flat(1200, 1600).file())!!.mainColor)

    @Test
    fun aFileThatIsNoPictureIsRefused() {
        assertNull(posterFrom("not a picture".toByteArray()))
        assertNull(posterFrom(ByteArray(0)))
        val cutOff = flat(400, 400).file(Bitmap.CompressFormat.JPEG).copyOf(300)
        assertNull(posterFrom(cutOff))
    }

    @Test
    fun aPickedFileIsReadFromThePhone() = runTest {
        val phoneFiles = RuntimeEnvironment.getApplication().contentResolver
        val file = folder.newFile("poster.png").apply { writeBytes(flat(300, 400).file()) }
        assertEquals(300, PosterReader(phoneFiles).read(Uri.fromFile(file))!!.file.opened().width)
        assertNull(PosterReader(phoneFiles).read(Uri.fromFile(File(folder.root, "gone.png"))))
    }

    private companion object {
        val RED = 0xFFD7263D.toInt()
        val BLUE = 0xFF1E3FAE.toInt()
    }
}
