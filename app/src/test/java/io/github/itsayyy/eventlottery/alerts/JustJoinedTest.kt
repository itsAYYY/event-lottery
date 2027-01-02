package io.github.itsayyy.eventlottery.alerts

import io.github.itsayyy.eventlottery.data.Entry
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.saved
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** The two small things that listen in the background: who just joined, and how many alerts are waiting. */
@OptIn(ExperimentalCoroutinesApi::class)
class JustJoinedTest {
    @Before
    fun useTestTime() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun stopTestTime() = Dispatchers.resetMain()

    private fun joined(at: Instant) = Entry("ana", "swim", joinedAt = at.saved())

    @Test
    fun onlyAJoinWhileTheAppIsOpenCounts() = runTest(UnconfinedTestDispatcher()) {
        val entries = MutableStateFlow<Live<List<Entry>>>(Live.Here(listOf(joined(now - Duration.ofDays(2)))))
        val model = JustJoinedViewModel(entries, wantsAlerts = flowOf(Live.Here(true)), openedAt = now)
        backgroundScope.launch { model.isTimeToOffer.collect {} }
        assertFalse("joined days ago", model.isTimeToOffer.value)
        entries.value = Live.Here(listOf(joined(now + Duration.ofSeconds(5)), joined(now - Duration.ofDays(2))))
        assertTrue("joined just now", model.isTimeToOffer.value)
    }

    @Test
    fun someoneWhoTurnedAlertsOffGetsNoOffer() = runTest(UnconfinedTestDispatcher()) {
        val entries = flowOf(Live.Here(listOf(joined(now + Duration.ofSeconds(5)))))
        val model = JustJoinedViewModel(entries, wantsAlerts = flowOf(Live.Here(false)), openedAt = now)
        backgroundScope.launch { model.isTimeToOffer.collect {} }
        assertFalse(model.isTimeToOffer.value)
    }

    @Test
    fun theBarOnlyCountsWhatNeedsAnAnswer() = runTest(UnconfinedTestDispatcher()) {
        fun row(news: News) = AlertRow(news.toString(), news, "swim", "Learn to swim", swim, null, now, isNew = true)
        val news = MutableStateFlow<Live<List<AlertRow>>>(Live.Here(listOf(row(News.Invited(true)), row(News.AskedToHelp(null)), row(News.Going))))
        val model = WaitingAlertsViewModel(news)
        backgroundScope.launch { model.count.collect {} }
        assertEquals(2, model.count.value)
    }
}
