package io.github.itsayyy.eventlottery.finding

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.google.firebase.firestore.Blob
import io.github.itsayyy.eventlottery.Phone
import io.github.itsayyy.eventlottery.assertTextFits
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.data.Poster
import io.github.itsayyy.eventlottery.data.inviteLink
import io.github.itsayyy.eventlottery.organizing.Saving
import io.github.itsayyy.eventlottery.organizing.ShownCode
import io.github.itsayyy.eventlottery.parts.AskContent
import io.github.itsayyy.eventlottery.saveScreenshot
import io.github.itsayyy.eventlottery.theme.EventLotteryTheme
import io.github.itsayyy.eventlottery.theme.Lottery
import java.io.ByteArrayOutputStream
import java.time.Duration
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.ParameterizedRobolectricTestRunner.Parameters

/** An organizer's own event on every phone, with the list of what they can do and the QR code. */
@RunWith(ParameterizedRobolectricTestRunner::class)
class RunThisEventOnEveryPhoneTest(private val phone: Phone) {
    @get:Rule(order = 0)
    val onThisPhone = phone.onThisPhone()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private val swim = openEvent().copy(
        organizerIds = listOf("olga", "carl", "dana"),
        waitingCount = 1248,
        needsLocation = true,
        registrationClosesAt = (noon + Duration.ofDays(2)).saved(),
    )
    private val closed = swim.copy(registrationClosesAt = noon.saved())
    private val hidden = swim.copy(inviteOnly = true)

    private fun open(
        event: Event,
        me: String = "olga",
        isOld: Boolean = false,
        dark: Boolean = false,
        poster: Poster? = null,
        code: ShownCode = ShownCode.Works(inviteLink("swim", "aB3dE6gH9jK2mN5pQ8sT")),
    ) {
        val details = EventDetails(event, event.standingOf(me, null, noon), poster)
        compose.setContent {
            EventLotteryTheme(dark) {
                EventPage(EventPageState(Live.Here(details, isOld)), noon, EventPageTaps({}, {}, {}, {}, {}, {}), inviteCode = { code })
            }
        }
        compose.waitForIdle()
    }

    private fun save(name: String) {
        compose.waitForIdle()
        compose.onRoot().saveScreenshot("$phone-run-$name")
        compose.assertTextFits()
    }

    private fun turnTheCard() = compose.onNodeWithContentDescription("Learn to swim").performClick()

    private fun scrollTo(row: String) = compose.onNodeWithText(row).performScrollTo()

    @Test
    fun theOwnersPage() {
        open(swim)
        save("owner")
        scrollTo("Hand it over")
        save("owner-list")
        scrollTo("You're running this event")
        save("owner-list-end")
    }

    @Test
    fun aPublicCode() {
        open(swim)
        turnTheCard()
        save("code")
    }

    @Test
    fun aPublicCodeInDarkMode() {
        open(swim, dark = true)
        turnTheCard()
        save("code-dark")
    }

    @Test
    fun aPrivateCode() {
        open(hidden)
        turnTheCard()
        save("private-code")
    }

    @Test
    fun aPrivateEventWithoutAConnection() {
        open(hidden, isOld = true, code = ShownCode.Missing(Saving.Reason.NoConnection))
        turnTheCard()
        save("private-offline")
    }

    @Test
    fun aCoOrganizer() {
        open(swim, me = "carl")
        save("co-organizer")
        scrollTo("Stop co-organizing")
        save("co-organizer-list")
    }

    @Test
    fun timeToDraw() {
        open(closed)
        save("draw")
    }

    @Test
    fun aWidePosterTurnsIntoANormalCard() {
        val picture = Bitmap.createBitmap(1600, 900, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFFE8502A.toInt()) }
        val file = ByteArrayOutputStream().also { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        open(swim.copy(hasPoster = true), poster = Poster("swim", image = Blob.fromBytes(file)))
        // The poster is unpacked in the background.
        compose.waitUntil(10_000) { compose.onAllNodesWithContentDescription("Learn to swim").fetchSemanticsNodes().isNotEmpty() }
        save("poster")
        turnTheCard()
        save("poster-code")
    }

    @Test
    fun stoppingAsksFirst() {
        compose.setContent {
            EventLotteryTheme(dark = false) { Box(Modifier.background(Lottery.colors.raised)) { AskContent(stopHelpingQuestion(), {}, {}, {}) } }
        }
        save("stop")
    }

    companion object {
        @JvmStatic
        @Parameters(name = "{0}")
        fun phones() = Phone.entries
    }
}
