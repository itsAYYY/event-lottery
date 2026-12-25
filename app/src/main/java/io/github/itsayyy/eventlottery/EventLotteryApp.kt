package io.github.itsayyy.eventlottery

import android.app.Application

open class EventLotteryApp : Application() {
    open val dependencies: AppDependencies by lazy { FirebaseDependencies(this) }
}
