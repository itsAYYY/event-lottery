package io.github.itsayyy.eventlottery

import io.github.itsayyy.eventlottery.data.Database
import io.github.itsayyy.eventlottery.profile.GoogleAccountPicker
import io.github.itsayyy.eventlottery.profile.PhoneAccount
import io.github.itsayyy.eventlottery.profile.PretendSignIn
import kotlinx.coroutines.MainScope

/** Robolectric uses this in place of [EventLotteryApp] because of its name, so tests never reach Firebase. */
class TestEventLotteryApp : EventLotteryApp() {
    override val dependencies = object : AppDependencies {
        override val database: Database get() = error("Give the test a pretend repository instead of the database")
        override val account = PhoneAccount(PretendSignIn(), MainScope())
        override val googleAccounts = GoogleAccountPicker(this@TestEventLotteryApp)
    }
}
