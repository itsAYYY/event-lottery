package io.github.itsayyy.eventlottery.alerts

import androidx.work.ListenableWorker
import androidx.work.NetworkType
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import java.time.Duration
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class AlertCheckWorkerTest {
    private val context = RuntimeEnvironment.getApplication()

    @Before
    fun startWorkManager() = WorkManagerTestInitHelper.initializeTestWorkManager(context)

    private fun checks(): List<WorkInfo> = WorkManager.getInstance(context).getWorkInfosForUniqueWork(AlertCheckWorker.NAME).get()

    @Test
    fun itChecksEvery15MinutesWhenThereIsAConnection() {
        AlertCheckWorker.start(context)
        val check = checks().single()
        assertEquals(Duration.ofMinutes(15).toMillis(), check.periodicityInfo?.repeatIntervalMillis)
        assertEquals(NetworkType.CONNECTED, check.constraints.requiredNetworkType)
    }

    @Test
    fun openingTheAppAgainDoesNotStartOver() {
        AlertCheckWorker.start(context)
        val first = checks().single().id
        AlertCheckWorker.start(context)
        assertEquals(first, checks().single().id)
    }

    @Test
    fun itKeepsGoingWhenNobodyIsSignedInYet() = runBlocking {
        val worker = TestListenableWorkerBuilder<AlertCheckWorker>(context).build()
        assertEquals(ListenableWorker.Result.success(), worker.doWork())
    }
}
