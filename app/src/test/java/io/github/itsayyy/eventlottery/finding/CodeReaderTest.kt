package io.github.itsayyy.eventlottery.finding

import com.google.zxing.BarcodeFormat
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.QRCodeWriter
import io.github.itsayyy.eventlottery.data.ScannedInvite
import io.github.itsayyy.eventlottery.data.eventLink
import io.github.itsayyy.eventlottery.data.inviteLink
import org.junit.Assert.assertEquals
import org.junit.Test

class CodeReaderTest {
    private val swimCode = codeFor(eventLink("swim"))

    private fun codeFor(text: String): BitMatrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 200, 200)

    /** The code as a camera would see it, in grey instead of clean black and white. */
    private fun BitMatrix.photo(filler: Int = 0) = ByteArray((width + filler) * height) { i ->
        val x = i % (width + filler)
        val isDark = x < width && get(x, i / (width + filler))
        (if (isDark) 60 else 190).toByte()
    }

    @Test
    fun anEventsCodeLeadsToTheEvent() =
        assertEquals(Scan.EventCode("swim"), CodeReader().read(swimCode.photo(), 200, 200))

    @Test
    fun aPrivateEventsCodeHasAnInviteInIt() {
        val code = codeFor(inviteLink("swim", "Qw3rTyUiOpAsDfGhJkL9"))
        assertEquals(Scan.InviteCode(ScannedInvite("swim", "Qw3rTyUiOpAsDfGhJkL9")), CodeReader().read(code.photo(), 200, 200))
    }

    @Test
    fun aCodeCanBeSidewaysOrUpsideDown() {
        val sideways = swimCode.clone().apply { rotate90() }
        val upsideDown = swimCode.clone().apply { rotate180() }
        assertEquals(Scan.EventCode("swim"), CodeReader().read(sideways.photo(), 200, 200))
        assertEquals(Scan.EventCode("swim"), CodeReader().read(upsideDown.photo(), 200, 200))
    }

    @Test
    fun fillerAtTheEndOfEachRowIsSkipped() =
        assertEquals(Scan.EventCode("swim"), CodeReader().read(swimCode.photo(filler = 56), 200, 200, rowLength = 256))

    @Test
    fun someoneElsesCodeIsToldApart() =
        assertEquals(Scan.OtherCode, CodeReader().read(codeFor("https://example.com").photo(), 200, 200))

    @Test
    fun aPictureWithoutACodeHasNoCode() =
        assertEquals(Scan.NoCode, CodeReader().read(ByteArray(200 * 200) { 120 }, 200, 200))

    @Test
    fun theNextPictureIsReadAfterOneWithoutACode() {
        val reader = CodeReader()
        reader.read(ByteArray(200 * 200) { 120 }, 200, 200)
        assertEquals(Scan.EventCode("swim"), reader.read(swimCode.photo(), 200, 200))
    }
}
