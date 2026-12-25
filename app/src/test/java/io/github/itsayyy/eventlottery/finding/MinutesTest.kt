package io.github.itsayyy.eventlottery.finding

import java.time.Instant
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class MinutesTest {
    @Test
    fun startsNowThenFollowsTheStartOfEachMinute() = runTest {
        val seen = clockFrom(Instant.parse("2027-01-04T16:59:20.500Z")).minutes().take(3).toList()
        assertEquals(
            listOf("2027-01-04T16:59:20.500Z", "2027-01-04T17:00:00Z", "2027-01-04T17:01:00Z").map(Instant::parse),
            seen,
        )
    }
}
