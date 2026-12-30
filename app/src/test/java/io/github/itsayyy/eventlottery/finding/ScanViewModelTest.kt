package io.github.itsayyy.eventlottery.finding

import io.github.itsayyy.eventlottery.data.ScannedInvite
import io.github.itsayyy.eventlottery.organizing.InviteScan
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ScanViewModelTest {
    private val swimInvite = ScannedInvite("swim", "Qw3rTyUiOpAsDfGhJkL9")
    private val swimCode = Scan.InviteCode(swimInvite)

    @Before
    fun useTheTestsOwnTime() = Dispatchers.setMain(StandardTestDispatcher())

    @After
    fun stopUsingIt() = Dispatchers.resetMain()

    private fun modelWhere(result: InviteScan) = ScanViewModel { result }

    @Test
    fun aPublicEventsCodeOpensItWithoutAnInvite() {
        val model = ScanViewModel { error("A public event needs no invite") }
        model.saw(Scan.NoCode)
        assertEquals(Scanning.Looking, model.scanning.value)
        model.saw(Scan.EventCode("swim"))
        assertEquals(Scanning.Found("swim"), model.scanning.value)
    }

    @Test
    fun aPrivateEventsCodeOpensItOnceTheInviteIsThere() = runTest {
        val scanned = mutableListOf<ScannedInvite>()
        val result = CompletableDeferred<InviteScan>()
        val model = ScanViewModel { scanned += it; result.await() }
        model.saw(swimCode)
        runCurrent()
        assertEquals(Scanning.Checking, model.scanning.value)
        result.complete(InviteScan.Invited)
        runCurrent()
        assertEquals(Scanning.Found("swim"), model.scanning.value)
        assertEquals(listOf(swimInvite), scanned)
    }

    @Test
    fun someoneWhoCanAlreadySeeTheEventJustOpensIt() = runTest {
        val model = modelWhere(InviteScan.CanAlreadySee)
        model.saw(swimCode)
        runCurrent()
        assertEquals(Scanning.Found("swim"), model.scanning.value)
    }

    @Test
    fun theSameCodeInManyPicturesIsUsedOnce() = runTest {
        var uses = 0
        val model = ScanViewModel { uses++; InviteScan.NoLongerWorks }
        model.saw(swimCode)
        model.saw(swimCode)
        runCurrent()
        model.saw(swimCode)
        runCurrent()
        assertEquals(1, uses)
    }

    @Test
    fun aCodeThatRanOutSaysSoUntilTheyLookAgain() = runTest {
        val model = modelWhere(InviteScan.NoLongerWorks)
        model.saw(swimCode)
        runCurrent()
        model.saw(Scan.EventCode("chess"))
        assertEquals(Scanning.CouldNotInvite(InviteScan.NoLongerWorks), model.scanning.value)
        model.lookAgain()
        assertEquals(Scanning.Looking, model.scanning.value)
        model.saw(Scan.EventCode("chess"))
        assertEquals(Scanning.Found("chess"), model.scanning.value)
    }

    @Test
    fun aLostConnectionIsNotAnOldCode() = runTest {
        val model = modelWhere(InviteScan.NoConnection)
        model.saw(swimCode)
        runCurrent()
        assertEquals(Scanning.CouldNotInvite(InviteScan.NoConnection), model.scanning.value)
    }

    @Test
    fun someoneElsesCodeDoesNotStopTheCamera() {
        val model = ScanViewModel { error("Nobody scans a private event's code in this test") }
        model.saw(Scan.OtherCode)
        assertEquals(Scanning.NotOurs, model.scanning.value)
        model.saw(Scan.EventCode("swim"))
        assertEquals(Scanning.Found("swim"), model.scanning.value)
    }

    @Test
    fun lookingAgainDoesNotInterruptACodeThatIsBeingChecked() = runTest {
        val model = ScanViewModel { CompletableDeferred<InviteScan>().await() }
        model.saw(swimCode)
        model.lookAgain()
        assertEquals(Scanning.Checking, model.scanning.value)
    }
}
