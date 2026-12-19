package io.github.harshaggarwal18.nomi.reminders

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import io.github.harshaggarwal18.nomi.NomiEvent
import io.github.harshaggarwal18.nomi.R
import io.github.harshaggarwal18.nomi.bubble.BubbleService
import io.github.harshaggarwal18.nomi.graph
import io.github.harshaggarwal18.nomi.panel.PanelActivity
import io.github.harshaggarwal18.nomi.ui.NomiArt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Sets one system alarm per reminder. Nothing polls: Android wakes the app at the right time.
 * Exact alarms need the user's OK on Android 12+; without it we fall back to an alarm that
 * may arrive a few minutes late.
 */
class ReminderScheduler(private val context: Context) {
    private val alarms = context.getSystemService(AlarmManager::class.java)

    fun canScheduleExact(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms()

    fun schedule(id: Long, atMillis: Long) {
        val pi = pending(id)
        if (canScheduleExact()) {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pi)
        } else {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pi)
        }
    }

    fun cancel(id: Long) {
        alarms.cancel(pending(id))
    }

    private fun pending(id: Long): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            requestCode(id),
            Intent(context, ReminderReceiver::class.java).setAction(ReminderReceiver.ACTION_DUE).putExtra(EXTRA_ID, id),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    companion object {
        const val EXTRA_ID = "thought_id"
        fun requestCode(id: Long): Int = (id % Int.MAX_VALUE).toInt()
    }
}

object Notifications {
    const val CHANNEL_BUBBLE = "bubble"
    const val CHANNEL_REMINDERS = "reminders"
    const val BUBBLE_ID = 1

    fun createChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_BUBBLE, context.getString(R.string.channel_bubble), NotificationManager.IMPORTANCE_MIN).apply {
                description = context.getString(R.string.channel_bubble_desc)
                setShowBadge(false)
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_REMINDERS, context.getString(R.string.channel_reminders), NotificationManager.IMPORTANCE_HIGH).apply {
                description = context.getString(R.string.channel_reminders_desc)
            }
        )
    }

    fun reminderId(thoughtId: Long): Int = 1000 + ReminderScheduler.requestCode(thoughtId) % 1_000_000

    /** False when the permission is missing (Android 13+) or the person turned Nomi's notifications off. */
    fun canPost(context: Context): Boolean =
        NotificationManagerCompat.from(context).areNotificationsEnabled()
}

/** Shows the reminder, and handles its Done and Snooze buttons. */
class ReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getLongExtra(ReminderScheduler.EXTRA_ID, -1L)
        if (id < 0) return
        val graph = context.graph
        val pending = goAsync()
        graph.scope.launch(Dispatchers.IO) {
            try {
                when (intent.action) {
                    ACTION_DUE -> {
                        val thought = graph.repo.get(id) ?: return@launch
                        if (thought.isDone || thought.isDeleted) return@launch
                        graph.events.emit(NomiEvent.ReminderDue(id))
                        if (thought.isPrivate) {
                            // Never show a private thought's words outside the unlocked list.
                            show(context, id, context.getString(R.string.reminder_private_text), R.drawable.nomi_face_wink, private = true)
                        } else {
                            show(context, id, thought.text, thought.flavour?.let { NomiArt.flavour(it) } ?: NomiArt.faceSurprised)
                        }
                    }
                    ACTION_DONE -> {
                        graph.repo.setDone(id, true)
                        NotificationManagerCompat.from(context).cancel(Notifications.reminderId(id))
                    }
                    ACTION_SNOOZE -> {
                        graph.repo.snooze(id)
                        NotificationManagerCompat.from(context).cancel(Notifications.reminderId(id))
                    }
                }
            } finally {
                pending.finish()
            }
        }
    }

    private fun show(context: Context, id: Long, text: String, iconRes: Int, private: Boolean = false) {
        if (!Notifications.canPost(context)) return
        val open = PendingIntent.getActivity(
            context,
            ReminderScheduler.requestCode(id),
            PanelActivity.listIntent(context),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(context, Notifications.CHANNEL_REMINDERS)
            .setSmallIcon(R.drawable.ic_stat_nomi)
            .setLargeIcon(BitmapFactory.decodeResource(context.resources, iconRes))
            .setContentTitle(context.getString(if (private) R.string.reminder_private_title else R.string.reminder_title))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(open)
            .setVisibility(if (private) NotificationCompat.VISIBILITY_SECRET else NotificationCompat.VISIBILITY_PRIVATE)
            .apply {
                // Ticking off something you can't see would be odd: private ones only snooze.
                if (!private) addAction(0, context.getString(R.string.action_done), action(context, id, ACTION_DONE))
            }
            .addAction(0, context.getString(R.string.action_snooze), action(context, id, ACTION_SNOOZE))
            .build()
        try {
            NotificationManagerCompat.from(context).notify(Notifications.reminderId(id), notification)
        } catch (_: SecurityException) {
            // Notifications were switched off after the check; the bubble's badge still shows it.
        }
    }

    private fun action(context: Context, id: Long, action: String): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            ReminderScheduler.requestCode(id) + action.hashCode(),
            Intent(context, ReminderReceiver::class.java).setAction(action).putExtra(ReminderScheduler.EXTRA_ID, id),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    companion object {
        const val ACTION_DUE = "io.github.harshaggarwal18.nomi.REMINDER_DUE"
        const val ACTION_DONE = "io.github.harshaggarwal18.nomi.REMINDER_DONE"
        const val ACTION_SNOOZE = "io.github.harshaggarwal18.nomi.REMINDER_SNOOZE"
    }
}

/** After a restart or an app update, alarms are gone: set them again, and bring Nomi back. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val graph = context.graph
        val pending = goAsync()
        graph.scope.launch(Dispatchers.IO) {
            try {
                graph.repo.rescheduleAll()
            } finally {
                pending.finish()
            }
        }
        if (intent.action != "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED" && graph.settings.current.bubbleOn) {
            BubbleService.start(context)
        }
    }
}
