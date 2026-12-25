package io.github.itsayyy.eventlottery.organizing

import com.google.zxing.BinaryBitmap
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.BitMatrix
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.data.eventIdIn
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EventCodePictureTest {
    private val event = Event(id = "Xk29fLq0aBcDeFgHiJkL")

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
    fun scanningTheCodeOpensItsEvent() = assertEquals(event.id, eventIdIn(scan(event.codeSquares()!!)))

    @Test
    fun theCodeStillScansWithATornPatch() {
        val torn = event.codeSquares()!!
        torn.setRegion(torn.width / 2, torn.height / 2, 6, 6)
        assertEquals(event.id, eventIdIn(scan(torn)))
    }

    @Test
    fun aPrivateEventHasNoCode() = assertNull(event.copy(inviteOnly = true).codeSquares())
}
