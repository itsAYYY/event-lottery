package io.github.itsayyy.eventlottery

import android.app.Application
import androidx.work.Configuration

open class EventLotteryApp : Application(), Configuration.Provider {
    open val dependencies: AppDependencies by lazy { FirebaseDependencies(this) }

    /** WorkManager asks for this the first time something uses it. */
    override val workManagerConfiguration: Configuration get() = Configuration.Builder().build()
}
