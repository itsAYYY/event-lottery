package io.github.itsayyy.eventlottery.organizing

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import com.google.zxing.common.BitMatrix
import io.github.itsayyy.eventlottery.R
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Opens the phone's share menu with a picture of the code, big enough to print. */
suspend fun Context.shareCode(eventName: String, code: BitMatrix) {
    val file = withContext(Dispatchers.IO) {
        // Always the same file, so shared codes don't pile up.
        File(cacheDir, "shared").apply { mkdirs() }.resolve("event-code.png").also { file ->
            file.outputStream().use { codePicture(eventName, code).compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
    val picture = FileProvider.getUriForFile(this, "$packageName.files", file)
    val send = Intent(Intent.ACTION_SEND)
        .setType("image/png")
        .putExtra(Intent.EXTRA_STREAM, picture)
        .putExtra(Intent.EXTRA_TEXT, getString(R.string.code_message, eventName))
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    // This is what lets the share menu show the picture itself.
    send.clipData = ClipData.newRawUri(null, picture)
    startActivity(Intent.createChooser(send, null))
}

/** The code on cream with the event's name under it, like the back of the card. */
internal fun Context.codePicture(eventName: String, code: BitMatrix): Bitmap {
    // Whole pixels for every square, because a blurry edge is harder to scan.
    val square = PICTURE_WIDTH / (code.width + 2 * QUIET_SQUARES)
    val codeSize = square * code.width
    val left = (PICTURE_WIDTH - codeSize) / 2

    val ink = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF1E1B18.toInt()
        textSize = 92f
        typeface = ResourcesCompat.getFont(this@codePicture, R.font.tall_soft)
    }
    val name = StaticLayout.Builder.obtain(eventName, 0, eventName.length, ink, codeSize)
        .setAlignment(Layout.Alignment.ALIGN_CENTER)
        .setMaxLines(2)
        .setEllipsize(TextUtils.TruncateAt.END)
        .build()

    val picture = Bitmap.createBitmap(PICTURE_WIDTH, left + codeSize + left + name.height + left, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(picture)
    canvas.drawColor(0xFFFFFBF4.toInt())
    val dark = Paint().apply { color = 0xFF17267F.toInt() }
    for (row in 0 until code.height) {
        for (column in 0 until code.width) {
            if (!code[column, row]) continue
            val x = (left + column * square).toFloat()
            val y = (left + row * square).toFloat()
            canvas.drawRect(x, y, x + square, y + square, dark)
        }
    }
    canvas.translate(left.toFloat(), (left + codeSize + left).toFloat())
    name.draw(canvas)
    return picture
}

private const val PICTURE_WIDTH = 1080
