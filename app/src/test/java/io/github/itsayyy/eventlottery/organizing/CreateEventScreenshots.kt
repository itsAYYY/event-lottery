package io.github.itsayyy.eventlottery.organizing

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import com.google.zxing.BinaryBitmap
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import io.github.itsayyy.eventlottery.card.CardFace
import io.github.itsayyy.eventlottery.card.CardPicture
import io.github.itsayyy.eventlottery.card.SpadePosition
import io.github.itsayyy.eventlottery.data.ScannedInvite
import io.github.itsayyy.eventlottery.data.eventIdIn
import io.github.itsayyy.eventlottery.data.eventLink
import io.github.itsayyy.eventlottery.data.inviteIn
import io.github.itsayyy.eventlottery.data.inviteLink
import io.github.itsayyy.eventlottery.picture
import io.github.itsayyy.eventlottery.saveScreenshot
import io.github.itsayyy.eventlottery.theme.EventLotteryTheme
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Pictures of creating an event, at every step and when something's wrong. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w412dp-h915dp-xhdpi")
class CreateEventScreenshots {
    @get:Rule
    val compose = createComposeRule()

    private val eventId = "Xk29fLq0aBcDeFgHiJkL"
    private val today = LocalDate.of(2027, 1, 4)
    private val noon = Instant.parse("2027-01-04T12:00:00Z")
    private val chess = EventForm(
        name = "Rooftop chess night",
        description = "Boards are set up, and beginners are welcome.",
        date = LocalDate.of(2027, 1, 28),
        time = LocalTime.of(19, 0),
        place = "Oak Hall, rooftop",
        price = "5",
        spots = "16",
        opensOn = today,
        closesOn = LocalDate.of(2027, 1, 18),
    )
    private val noTaps = CreateEventTaps(FormTaps({ _, _ -> }, {}, {}, {}, {}, {}), {}, {}, {}, {})

    private fun show(dark: Boolean = false, content: @Composable () -> Unit) = compose.setContent { EventLotteryTheme(dark, content) }

    private fun save(name: String, state: CreateEventState, dark: Boolean = false) {
        show(dark) { CreateEventPage(state, today, noTaps) }
        compose.onRoot().saveScreenshot(name)
    }

    private fun at(step: FormStep, form: EventForm = chess) = CreateEventState(eventId, FormState(form, step))

    private fun withMistakes(step: FormStep, form: EventForm) =
        CreateEventState(eventId, FormState(form, step, form.problems(noon, ZoneOffset.UTC), checked = Field.entries.toSet()))

    @Test
    fun anEmptyForm() = save("create-1-empty", at(FormStep.About, EventForm(opensOn = today)))

    @Test
    fun aboutTheEvent() = save("create-1", at(FormStep.About).copy(wasKept = true))

    @Test
    fun whenAndWhere() = save("create-2", at(FormStep.WhenAndWhere))

    @Test
    fun whoGetsIn() = save("create-3", at(FormStep.WhoGetsIn))

    @Test
    fun whoGetsInInDarkMode() = save("create-3-dark", at(FormStep.WhoGetsIn), dark = true)

    @Test
    fun extras() = save("create-4", at(FormStep.Extras, chess.copy(needsLocation = true, hasLimit = true, limit = "40")))

    @Test
    fun missingDays() = save("create-2-mistakes", withMistakes(FormStep.WhenAndWhere, EventForm(opensOn = today)))

    @Test
    fun wrongDaysInDarkMode() =
        save("create-3-mistakes-dark", withMistakes(FormStep.WhoGetsIn, chess.copy(spots = "0", closesOn = chess.date)), dark = true)

    @Test
    fun noConnection() = save("create-offline", at(FormStep.Extras).copy(progress = Progress.Failed(Saving.Reason.NoConnection)))

    @Test
    fun noProfile() = save("create-no-name", at(FormStep.Extras).copy(progress = Progress.Failed(Saving.Reason.NoProfile)))

    private val face = CardFace(
        name = chess.name,
        spots = 16,
        picture = CardPicture.Spade("Thursday, Jan 28", "7:00 PM", SpadePosition.forEvent(eventId)),
    )

    private val invite = ScannedInvite(eventId, "Qw3rTyUiOpAsDfGhJkL9")
    private val publicCode = ShownCode.Works(eventLink(eventId))
    private val privateCode = ShownCode.Works(inviteLink(invite.eventId, invite.secret))

    private fun ready(code: ShownCode, isPrivate: Boolean = false, opensAt: Instant? = null, dark: Boolean = false) = show(dark) {
        EventReadyPage(face, code, isPrivate, opensAt, EventReadyTaps({}, {}, {}))
    }

    @Test
    fun readyWithItsCode() {
        ready(publicCode)
        compose.waitForIdle()
        compose.onRoot().saveScreenshot("create-ready")
        assertEquals(eventId, eventIdIn(scan(compose.onRoot().picture())))
    }

    @Test
    fun readyInDarkModeStillScans() {
        ready(publicCode, dark = true)
        compose.waitForIdle()
        compose.onRoot().saveScreenshot("create-ready-dark")
        assertEquals(eventId, eventIdIn(scan(compose.onRoot().picture())))
    }

    @Test
    fun readyAndPrivate() {
        ready(privateCode, isPrivate = true, opensAt = Instant.parse("2027-01-11T12:00:00Z"))
        compose.waitForIdle()
        compose.onRoot().saveScreenshot("create-ready-private")
        assertEquals(invite, inviteIn(scan(compose.onRoot().picture())))
    }

    @Test
    fun readyAndPrivateWithoutAConnection() {
        ready(ShownCode.Missing(Saving.Reason.NoConnection), isPrivate = true, dark = true)
        compose.waitForIdle()
        compose.onRoot().saveScreenshot("create-ready-private-offline")
    }

    @Test
    fun theSharedPictureScans() {
        val picture = RuntimeEnvironment.getApplication().codePicture(chess.name, codeSquares(eventLink(eventId)))
        assertEquals(eventId, eventIdIn(scan(picture)))
        File("build/screenshots").mkdirs()
        File("build/screenshots/create-shared-code.png").outputStream().use {
            picture.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    private fun scan(picture: Bitmap): String {
        val pixels = IntArray(picture.width * picture.height)
        picture.getPixels(pixels, 0, picture.width, 0, 0, picture.width, picture.height)
        val source = RGBLuminanceSource(picture.width, picture.height, pixels)
        return QRCodeReader().decode(BinaryBitmap(HybridBinarizer(source))).text
    }
}
