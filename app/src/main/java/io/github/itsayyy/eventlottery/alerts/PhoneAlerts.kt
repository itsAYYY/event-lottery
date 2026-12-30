package io.github.itsayyy.eventlottery.alerts

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.edit
import androidx.lifecycle.compose.LifecycleResumeEffect

/** Whether the phone lets the app show notifications, and a way to ask for it. */
data class PhoneAlerts(val areAllowed: Boolean, val ask: () -> Unit, val openSettings: () -> Unit)

/**
 * [onAnswer] gets what someone told the phone. After two noes the phone stops asking, and then
 * [PhoneAlerts.ask] opens the app's page in the phone's settings.
 */
@Composable
fun rememberPhoneAlerts(onAnswer: (isAllowed: Boolean) -> Unit): PhoneAlerts {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val answered by rememberUpdatedState(onAnswer)
    var areAllowed by remember { mutableStateOf(context.allowsNotifications()) }
    val refusals = remember { Refusals(context) }

    // They can also change it in the phone's settings and come back.
    LifecycleResumeEffect(Unit) {
        areAllowed = context.allowsNotifications()
        onPauseOrDispose {}
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { isAllowed ->
        areAllowed = isAllowed
        // The phone only wants a reason after a no. Closing its question without an answer doesn't count as one.
        if (!isAllowed && activity?.wantsReason() == true) refusals.remember()
        answered(isAllowed)
    }
    val openSettings = { context.startActivity(notificationSettings(context)) }
    return PhoneAlerts(
        areAllowed = areAllowed,
        ask = {
            val stoppedAsking = refusals.happened && activity?.wantsReason() == false
            when {
                areAllowed -> answered(true)
                Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || stoppedAsking -> openSettings()
                else -> launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        },
        openSettings = openSettings,
    )
}

private fun Context.allowsNotifications() = NotificationManagerCompat.from(this).areNotificationsEnabled()

private fun Activity.wantsReason() =
    ActivityCompat.shouldShowRequestPermissionRationale(this, Manifest.permission.POST_NOTIFICATIONS)

private fun notificationSettings(context: Context) =
    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)

/**
 * Remembers on this phone that someone said no. Android doesn't tell "never asked" and "stopped asking" apart
 * without it.
 */
private class Refusals(context: Context) {
    private val notes = context.getSharedPreferences("asking-for-alerts", Context.MODE_PRIVATE)

    val happened: Boolean get() = notes.getBoolean(KEY, false)

    fun remember() = notes.edit { putBoolean(KEY, true) }

    private companion object {
        const val KEY = "refused"
    }
}
