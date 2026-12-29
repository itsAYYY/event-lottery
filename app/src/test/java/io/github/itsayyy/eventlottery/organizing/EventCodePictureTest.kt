package io.github.itsayyy.eventlottery.organizing

import com.google.zxing.BinaryBitmap
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.BitMatrix
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import io.github.itsayyy.eventlottery.data.ScannedInvite
import io.github.itsayyy.eventlottery.data.eventIdIn
import io.github.itsayyy.eventlottery.data.eventLink
import io.github.itsayyy.eventlottery.data.inviteIn
import io.github.itsayyy.eventlottery.data.inviteLink
import org.junit.Assert.assertEquals
import org.junit.Test

class EventCodePictureTest {
    private val eventId = "Xk29fLq0aBcDeFgHiJkL"

    /** Draws the code the way a screen does, with room around it, and reads it like a camera. */
    private fun scan(squares: BitMatrix): String {
        val scale = 8
        val side = (squares.width + 2 * QUIET_SQUARES) * scale
        val pixels = IntArray(side * side) { pixel ->
            val column = pixel % side / scale - QUIET_SQUARES
            val row = pixel / side / scale - QUIET_SQUARES
            val dark = column in 0 until squares.width && row in 0 until squares.height && squares[column, row]
            if (dark) 0x000000 else 0xFFFFFF
        }
        return QRCodeReader().decode(BinaryBitmap(HybridBinarizer(RGBLuminanceSource(side, side, pixels)))).text
    }

    @Test
    fun scanningTheCodeOpensItsEvent() = assertEquals(eventId, eventIdIn(scan(codeSquares(eventLink(eventId)))))

    @Test
    fun theCodeStillScansWithATornPatch() {
        val torn = codeSquares(eventLink(eventId))
        torn.setRegion(torn.width / 2, torn.height / 2, 6, 6)
        assertEquals(eventId, eventIdIn(scan(torn)))
    }

    @Test
    fun aPrivateEventsCodeScansToo() {
        val scanned = scan(codeSquares(inviteLink(eventId, "Qw3rTyUiOpAsDfGhJkL9")))
        assertEquals(ScannedInvite(eventId, "Qw3rTyUiOpAsDfGhJkL9"), inviteIn(scanned))
    }
}
