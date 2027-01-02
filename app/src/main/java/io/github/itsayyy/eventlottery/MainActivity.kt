package io.github.itsayyy.eventlottery

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.itsayyy.eventlottery.alerts.AlertCheckWorker
import io.github.itsayyy.eventlottery.data.ALERTS_LINK
import io.github.itsayyy.eventlottery.data.eventIdIn
import io.github.itsayyy.eventlottery.navigation.Alerts
import io.github.itsayyy.eventlottery.navigation.AppNavigation
import io.github.itsayyy.eventlottery.navigation.EventPage
import io.github.itsayyy.eventlottery.theme.EventLotteryTheme

/**
 * The app's only Activity. Every screen is drawn inside it. An `eventLink` in its intent opens that event, and
 * [ALERTS_LINK] opens the alerts.
 */
class MainActivity : ComponentActivity() {
    /** The route of a screen. Null again once it's open. */
    private var screenToOpen by mutableStateOf<Any?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        AlertCheckWorker.start(this)
        // Turning the phone and coming back from the recent apps bring the same intent again. By then the
        // person may have left that screen.
        val isComingBack = savedInstanceState != null || intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0
        if (!isComingBack) screenToOpen = intent.screen
        setContent {
            EventLotteryTheme {
                AppNavigation(screenToOpen = screenToOpen, onOpened = { screenToOpen = null }, isFirstOpenAsked = true)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        screenToOpen = intent.screen
    }

    override fun onStart() {
        super.onStart()
        // Here instead of onCreate, so coming back tries again after a lost connection, and notices when
        // someone returns from confirming their email.
        (application as EventLotteryApp).dependencies.account.signIn()
    }

    private val Intent.screen: Any?
        get() = if (dataString == ALERTS_LINK) Alerts else dataString?.let(::eventIdIn)?.let(::EventPage)
}
