package io.github.itsayyy.eventlottery.alerts

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.annotation.RequiresPermission
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import io.github.itsayyy.eventlottery.MainActivity
import io.github.itsayyy.eventlottery.R
import io.github.itsayyy.eventlottery.data.Alert
import io.github.itsayyy.eventlottery.data.AlertKind
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.data.eventLink
import io.github.itsayyy.eventlottery.finding.dayText
import io.github.itsayyy.eventlottery.finding.timeText
import java.time.Instant

/** Shows alerts outside the app, in the phone's own list of notifications. Tapping one opens its event. */
class PhoneNotifications(private val context: Context) {
    private val phone = NotificationManagerCompat.from(context)

    /** False until the person allows them, or after they turned them off in the phone's settings. */
    val areAllowed: Boolean get() = phone.areNotificationsEnabled()

    @RequiresPermission(Manifest.permission.POST_NOTIFICATIONS)
    fun show(alert: Alert) = when (alert.kind) {
        // Never the organizer's words here. They could give the result away before the card is turned.
        AlertKind.CHOSEN, AlertKind.NOT_CHOSEN -> show(
            alert.id,
            alert.eventId,
            title = context.getString(R.string.notification_drawn),
            text = context.getString(R.string.notification_drawn_details, alert.eventName),
        )
        AlertKind.WAITING_LIST_INVITE ->
            show(alert.id, alert.eventId, context.getString(R.string.notification_invited, alert.eventName), alert.text)
        AlertKind.CO_ORGANIZER_INVITE ->
            show(alert.id, alert.eventId, context.getString(R.string.notification_help, alert.eventName), alert.text)
        AlertKind.MESSAGE -> show(alert.id, alert.eventId, title = alert.eventName, text = alert.text)
    }

    /**
     * Says that the time to accept a spot is running out. Someone who hasn't turned their card yet doesn't
     * know that they were picked, so for them it only says that the card is still waiting.
     */
    @RequiresPermission(Manifest.permission.POST_NOTIFICATIONS)
    fun remind(event: Event, deadline: Instant, hasSeenResult: Boolean) {
        val until = context.getString(R.string.day_at_time, deadline.dayText(), deadline.timeText())
        show(
            id = "answer ${event.id}",
            eventId = event.id,
            title = context.getString(if (hasSeenResult) R.string.reminder_accept else R.string.reminder_turn),
            text = context.getString(
                if (hasSeenResult) R.string.reminder_accept_details else R.string.reminder_turn_details,
                event.name,
                until,
            ),
        )
    }

    /** Showing the same [id] again replaces the first one, so nobody sees anything twice. */
    @RequiresPermission(Manifest.permission.POST_NOTIFICATIONS)
    private fun show(id: String, eventId: String, title: String, text: String) {
        phone.createNotificationChannel(
            NotificationChannelCompat.Builder(CHANNEL, NotificationManagerCompat.IMPORTANCE_HIGH)
                .setName(context.getString(R.string.notifications_name))
                .build(),
        )
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_spade)
            .setColor(context.getColor(R.color.notification))
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(opening(eventId))
            .setAutoCancel(true)
            .build()
        phone.notify(id, 0, notification)
    }

    private fun opening(eventId: String): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .setData(Uri.parse(eventLink(eventId)))
            // Goes to the app that's already open, instead of opening a second one on top.
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        return PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_IMMUTABLE)
    }

    private companion object {
        const val CHANNEL = "alerts"
    }
}
