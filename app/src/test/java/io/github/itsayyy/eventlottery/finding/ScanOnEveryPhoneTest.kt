package io.github.itsayyy.eventlottery.finding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import io.github.itsayyy.eventlottery.Phone
import io.github.itsayyy.eventlottery.checkToTheEnd
import io.github.itsayyy.eventlottery.data.eventLink
import io.github.itsayyy.eventlottery.organizing.CodeCard
import io.github.itsayyy.eventlottery.organizing.InviteScan
import io.github.itsayyy.eventlottery.organizing.codeSquares
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.ParameterizedRobolectricTestRunner.Parameters

/** Scanning at every moment, on a small phone, a big one, and with very large text. The camera's picture is drawn. */
@RunWith(ParameterizedRobolectricTestRunner::class)
class ScanOnEveryPhoneTest(private val phone: Phone) {
    @get:Rule(order = 0)
    val onThisPhone = phone.onThisPhone()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private fun show(name: String, scanning: Scanning = Scanning.Looking, camera: CameraAccess = CameraAccess.Open, dark: Boolean = false) =
        compose.checkToTheEnd(phone, "scan-$name", dark) {
            ScanPage(camera, scanning, noon, ScanTaps({}, {}, {}, {}, {}, {}), picture = { modifier ->
                Box(modifier.background(Color(0xFF6B5F52)), Alignment.Center) {
                    CodeCard("Learn to swim", codeSquares(eventLink("swim")), 6.dp, Modifier.rotate(-4f))
                }
            })
        }

    @Test
    fun beforeThePhoneAsks() = show("ask", camera = CameraAccess.NotAsked)

    @Test
    fun afterANo() = show("refused", camera = CameraAccess.Refused)

    @Test
    fun aCameraThatWillNotOpen() = show("wont-open", camera = CameraAccess.WillNotOpen)

    @Test
    fun looking() = show("look")

    @Test
    fun lookingInDarkMode() = show("look-dark", dark = true)

    @Test
    fun someoneElsesCode() = show("other", Scanning.NotOurs)

    @Test
    fun checking() = show("checking", Scanning.Checking)

    @Test
    fun foundIt() = show("found", Scanning.Ready("swim", ScannedCard(ListedEvent(openEvent("swim"), isInDraw = false))))

    @Test
    fun aCodeThatRanOut() = show("ran-out", Scanning.CouldNotInvite(InviteScan.NoLongerWorks))

    @Test
    fun noConnection() = show("offline", Scanning.CouldNotInvite(InviteScan.NoConnection))

    @Test
    fun somethingElse() = show("failed", Scanning.CouldNotInvite(InviteScan.SomethingElse))

    companion object {
        @JvmStatic
        @Parameters(name = "{0}")
        fun phones() = Phone.entries
    }
}
