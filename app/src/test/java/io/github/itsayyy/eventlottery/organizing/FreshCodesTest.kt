package io.github.itsayyy.eventlottery.organizing

import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FreshCodesTest {
    private val shown = mutableListOf<ShownCode>()
    private val offline = ShownCode.Missing(Saving.Reason.NoConnection)

    private fun TestScope.show(make: suspend () -> ShownCode) {
        backgroundScope.launch { freshCodes(testScheduler.timeSource, make).collect(shown::add) }
        runCurrent()
    }

    private fun TestScope.wait(time: Duration) {
        advanceTimeBy(time)
        runCurrent()
    }

    @Test
    fun aCodeStaysUntilJustBeforeItRunsOut() = runTest {
        var made = 0
        show { ShownCode.Works("code ${++made}") }
        assertEquals(listOf(ShownCode.Making, ShownCode.Works("code 1")), shown)

        wait(CODE_LASTS - HEAD_START - 1.seconds)
        assertEquals(ShownCode.Works("code 1"), shown.last())
        wait(1.seconds)
        assertEquals(ShownCode.Works("code 2"), shown.last())
    }

    @Test
    fun theTimeItTakesToMakeACodeCounts() = runTest {
        var made = 0
        show {
            delay(10.seconds)
            ShownCode.Works("code ${++made}")
        }
        // The second one is asked for 9:45 after the first was asked for, and is there ten seconds later.
        wait(CODE_LASTS - HEAD_START + 9.seconds)
        assertEquals(ShownCode.Works("code 1"), shown.last())
        wait(1.seconds)
        assertEquals(ShownCode.Works("code 2"), shown.last())
    }

    @Test
    fun aCodeThatCannotBeReplacedInTimeGoesAway() = runTest {
        var made = 0
        show { if (made++ == 0) ShownCode.Works("code 1") else awaitCancellation() }
        wait(CODE_LASTS - 1.seconds)
        assertEquals(ShownCode.Works("code 1"), shown.last())
        wait(1.seconds)
        assertEquals(offline, shown.last())
    }

    @Test
    fun withoutAConnectionItKeepsTrying() = runTest {
        var made = 0
        show { if (made++ < 2) offline else ShownCode.Works("code") }
        assertEquals(offline, shown.last())
        wait(TRY_AGAIN * 2)
        assertEquals(ShownCode.Works("code"), shown.last())
    }
}
