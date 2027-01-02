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
import io.github.itsayyy.eventlottery.data.eventIdIn
import io.github.itsayyy.eventlottery.navigation.AppNavigation
import io.github.itsayyy.eventlottery.theme.EventLotteryTheme

/** The app's only Activity. Every screen is drawn inside it. An `eventLink` in its intent opens that event. */
class MainActivity : ComponentActivity() {
    /** Null again once the event's page is open. */
    private var eventToOpen by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        AlertCheckWorker.start(this)
        // Turning the phone and coming back from the recent apps bring the same intent again. By then the
        // person may have left that event.
        val isComingBack = savedInstanceState != null || intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0
        if (!isComingBack) eventToOpen = intent.eventId
        setContent {
            EventLotteryTheme {
                AppNavigation(eventToOpen = eventToOpen, onEventOpened = { eventToOpen = null }, isFirstOpenAsked = true)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        eventToOpen = intent.eventId
    }

    override fun onStart() {
        super.onStart()
        // Here instead of onCreate, so coming back tries again after a lost connection, and notices when
        // someone returns from confirming their email.
        (application as EventLotteryApp).dependencies.account.signIn()
    }

    private val Intent.eventId: String? get() = dataString?.let(::eventIdIn)
}
