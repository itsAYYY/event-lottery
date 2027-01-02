package io.github.itsayyy.eventlottery.alerts

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.google.firebase.firestore.FirebaseFirestoreException
import io.github.itsayyy.eventlottery.EventLotteryApp
import io.github.itsayyy.eventlottery.organizing.HandoverCheck
import java.time.Duration

/** Runs [HandoverCheck] and [AlertCheck] about every 15 minutes, also while the app is closed and after the phone restarts. */
class AlertCheckWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val dependencies = (applicationContext as EventLotteryApp).dependencies
        // This one can bring new alerts, so it goes first.
        val handovers = HandoverCheck(dependencies.database, dependencies.account)
        val alerts = AlertCheck(
            dependencies.database,
            dependencies.account,
            CheckMemory(applicationContext),
            PhoneNotifications(applicationContext),
            NudgeRepository(dependencies.database, dependencies.account, RemovedNudges(applicationContext)),
        )
        attempt { handovers.run() }
        attempt { alerts.run() }
        return Result.success()
    }

    private suspend fun attempt(check: suspend () -> Unit) {
        try {
            check()
        } catch (_: FirebaseFirestoreException) {
            // Most likely the connection dropped. Nothing was remembered, so the next check finds the same
            // things. Trying again sooner would only cost battery.
        }
    }

    companion object {
        internal const val NAME = "alert-check"

        /** Android doesn't allow anything more often, and makes it wait when the phone is saving battery. */
        internal val EVERY: Duration = Duration.ofMinutes(15)

        /** Safe to call every time the app opens. When the checks are already running, they just go on. */
        fun start(context: Context) {
            val request = PeriodicWorkRequestBuilder<AlertCheckWorker>(EVERY)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
