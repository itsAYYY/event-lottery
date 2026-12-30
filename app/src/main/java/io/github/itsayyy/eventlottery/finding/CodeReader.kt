package io.github.itsayyy.eventlottery.finding

import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.ReaderException
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import io.github.itsayyy.eventlottery.data.ScannedInvite
import io.github.itsayyy.eventlottery.data.eventIdIn
import io.github.itsayyy.eventlottery.data.inviteIn

/** What one picture from the camera had in it. */
sealed interface Scan {
    /** Nothing readable, so keep looking. */
    data object NoCode : Scan

    /** A QR code, but not one of ours. */
    data object OtherCode : Scan

    data class EventCode(val eventId: String) : Scan

    /** A private event's code. It has to be turned into an invite before the event can be opened. */
    data class InviteCode(val invite: ScannedInvite) : Scan
}

/** Looks for a QR code in pictures from the camera. The pictures stay on the phone. */
class CodeReader {
    private val reader = QRCodeReader()

    /**
     * [brightness] has one byte for every point, from black to white. It's the first part of every picture
     * that Android's camera gives. Some cameras add filler at the end of each row, so [rowLength] can be
     * more than [width].
     */
    fun read(brightness: ByteArray, width: Int, height: Int, rowLength: Int = width): Scan {
        val picture = PlanarYUVLuminanceSource(brightness, rowLength, height, 0, 0, width, height, false)
        val text = try {
            reader.decode(BinaryBitmap(HybridBinarizer(picture)), hints).text
        } catch (_: ReaderException) {
            // How ZXing says there's no code, or that it's too blurry to read.
            return Scan.NoCode
        }
        return eventIdIn(text)?.let(Scan::EventCode) ?: inviteIn(text)?.let(Scan::InviteCode) ?: Scan.OtherCode
    }

    private companion object {
        val hints = mapOf(DecodeHintType.TRY_HARDER to true)
    }
}
