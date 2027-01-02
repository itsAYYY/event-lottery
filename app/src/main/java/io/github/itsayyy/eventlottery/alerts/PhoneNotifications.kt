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
import io.github.itsayyy.eventlottery.data.ALERTS_LINK
import io.github.itsayyy.eventlottery.data.Alert
import io.github.itsayyy.eventlottery.data.AlertKind
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.data.eventLink
import io.github.itsayyy.eventlottery.finding.dayText
import io.github.itsayyy.eventlottery.finding.numberText
import io.github.itsayyy.eventlottery.finding.timeLeft
import io.github.itsayyy.eventlottery.finding.timeText
import java.time.Instant

/** Shows alerts outside the app, in the phone's own list of notifications. Tapping one opens its event, or the alerts when that's where the answer goes. */
class PhoneNotifications(private val context: Context) {
    private val phone = NotificationManagerCompat.from(context)

    /** False until the person allows them, or after they turned them off in the phone's settings. */
    val areAllowed: Boolean get() = phone.areNotificationsEnabled()

    @RequiresPermission(Manifest.permission.POST_NOTIFICATIONS)
    fun show(alert: Alert) = when (alert.kind) {
        // Never the organizer's words here. They could give the result away before the card is turned.
        AlertKind.CHOSEN, AlertKind.NOT_CHOSEN -> show(
            resultOf(alert.eventId),
            eventLink(alert.eventId),
            title = context.getString(R.string.notification_drawn),
            text = context.getString(R.string.notification_drawn_details, alert.eventName),
        )
        AlertKind.WAITING_LIST_INVITE ->
            show(alert.id, ALERTS_LINK, context.getString(R.string.notification_invited, alert.eventName), alert.text)
        AlertKind.CO_ORGANIZER_INVITE ->
            show(alert.id, ALERTS_LINK, context.getString(R.string.notification_help, alert.eventName), alert.text)
        AlertKind.HANDOVER ->
            show(alert.id, ALERTS_LINK, context.getString(R.string.notification_handover, alert.eventName), alert.text)
        AlertKind.EVENT_REMOVED ->
            show(alert.id, eventLink(alert.eventId), context.getString(R.string.notification_removed, alert.eventName), alert.text)
        AlertKind.MESSAGE, AlertKind.HANDOVER_REFUSED ->
            show(alert.id, eventLink(alert.eventId), title = alert.eventName, text = alert.text)
    }

    /** For an organizer. */
    @RequiresPermission(Manifest.permission.POST_NOTIFICATIONS)
    fun show(nudge: Nudge, now: Instant) =
        show(nudge.id, ALERTS_LINK, nudge.title(context.resources), nudge.details(context.resources, now))

    /** For someone who saw that they were picked, and hasn't answered. */
    @RequiresPermission(Manifest.permission.POST_NOTIFICATIONS)
    fun remindToAccept(event: Event, now: Instant, deadline: Instant) {
        val left = timeLeft(now, deadline)
        val leftText = context.resources.getQuantityString(left.unit, left.amount, numberText(left.amount))
        val title = context.getString(R.string.reminder_accept, leftText)
        remind(event, title, context.getString(R.string.reminder_accept_details, event.name, deadline.text()))
    }

    /** For everyone who hasn't turned their card yet, picked or not. So it says nothing about the result. */
    @RequiresPermission(Manifest.permission.POST_NOTIFICATIONS)
    fun remindToTurn(event: Event, deadline: Instant) {
        val title = context.getString(R.string.reminder_turn)
        remind(event, title, context.getString(R.string.reminder_turn_details, event.name, deadline.text()))
    }

    @RequiresPermission(Manifest.permission.POST_NOTIFICATIONS)
    private fun remind(event: Event, title: String, text: String) = show(resultOf(event.id), eventLink(event.id), title, text)

    /** For someone who was picked and never answered. */
    @RequiresPermission(Manifest.permission.POST_NOTIFICATIONS)
    fun spotIsGone(event: Event, loss: Loss) {
        val (title, text) = when (loss) {
            Loss.TimeRanOut -> R.string.event_late to R.string.notification_late_details
            Loss.TakenBack -> R.string.event_cancelled to R.string.notification_taken_back_details
        }
        show(resultOf(event.id), eventLink(event.id), context.getString(title), context.getString(text, event.name))
    }

    /** Everything about one result has this ID, so "Your card is waiting" goes away once it isn't true any more. */
    private fun resultOf(eventId: String) = "result $eventId"

    private fun Instant.text() = context.getString(R.string.day_at_time, dayText(), timeText())

    /** Showing the same [id] again replaces the first one, so nobody sees anything twice. */
    @RequiresPermission(Manifest.permission.POST_NOTIFICATIONS)
    private fun show(id: String, link: String, title: String, text: String) {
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
            .setContentIntent(opening(link))
            .setAutoCancel(true)
            .build()
        phone.notify(id, 0, notification)
    }

    private fun opening(link: String): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .setData(Uri.parse(link))
            // Goes to the app that's already open, instead of opening a second one on top.
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        return PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_IMMUTABLE)
    }

    private companion object {
        const val CHANNEL = "alerts"
    }
}
