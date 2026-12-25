package io.github.itsayyy.eventlottery

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import io.github.itsayyy.eventlottery.navigation.AppNavigation
import io.github.itsayyy.eventlottery.theme.EventLotteryTheme

/** The app's only Activity. Every screen is drawn inside it. */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            EventLotteryTheme { AppNavigation() }
        }
    }

    override fun onStart() {
        super.onStart()
        // Here instead of onCreate, so coming back tries again after a lost connection, and notices when
        // someone returns from confirming their email.
        (application as EventLotteryApp).dependencies.account.signIn()
    }
}
