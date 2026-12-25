package pl.zadania.alarm.alarm

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import androidx.core.app.NotificationCompat
import pl.zadania.alarm.R
import pl.zadania.alarm.data.TaskItem
import pl.zadania.alarm.data.TimeFormatting
import pl.zadania.alarm.ui.AlarmActivity

object NotificationHelper {

    const val ALARM_CHANNEL_ID = "task_alarms_channel"
    private const val NOTIFICATION_ID_BASE = 10_000

    fun notificationIdForTask(taskId: Long): Int =
        NOTIFICATION_ID_BASE + (taskId and 0x0FFF).toInt()

    fun createAlarmChannel(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val existing = manager.getNotificationChannel(ALARM_CHANNEL_ID)
        if (existing != null) return

        val alarmSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val channel = NotificationChannel(
            ALARM_CHANNEL_ID,
            context.getString(R.string.notification_channel_alarms_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.notification_channel_alarms_desc)
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 600, 300, 600, 300, 600)
            // Sound is handled by AlarmService so it loops cleanly until stopped.
            setSound(null, audioAttributes)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setBypassDnd(true)
        }
        // Keep reference unused warning away if needed
        @Suppress("UNUSED_VARIABLE")
        val unused = alarmSound
        manager.createNotificationChannel(channel)
    }

    fun buildAlarmNotification(
        context: Context,
        task: TaskItem,
        isSnooze: Boolean
    ): Notification {
        createAlarmChannel(context)

        val fullScreenIntent = Intent(context, AlarmActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(AlarmScheduler.EXTRA_TASK_ID, task.id)
            putExtra(AlarmScheduler.EXTRA_IS_SNOOZE, isSnooze)
        }
        val fullScreenPendingIntent = PendingIntent.getActivity(
            context,
            notificationIdForTask(task.id),
            fullScreenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val dismissIntent = actionPendingIntent(context, task.id, AlarmReceiver.ACTION_DISMISS, 1)
        val snoozeIntent = actionPendingIntent(context, task.id, AlarmReceiver.ACTION_SNOOZE, 2)
        val completeIntent = actionPendingIntent(context, task.id, AlarmReceiver.ACTION_COMPLETE, 3)

        val subtitle = buildString {
            val due = task.dueAtMillis
            if (due != null) {
                append("Termin: ${TimeFormatting.formatDueDate(due)}")
                if (!isSnooze && task.reminderOffsetMinutes > 0) {
                    append(" (${TimeFormatting.formatOffsetPolish(task.reminderOffsetMinutes)})")
                } else if (isSnooze) {
                    append(" • Odłożony alarm")
                }
            } else {
                append("Przypomnienie o zadaniu")
            }
        }

        return NotificationCompat.Builder(context, ALARM_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_alarm_notification)
            .setContentTitle(task.title)
            .setContentText(subtitle)
            .setStyle(NotificationCompat.BigTextStyle().bigText(
                if (task.description.isNotBlank()) "$subtitle\n${task.description}" else subtitle
            ))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setContentIntent(fullScreenPendingIntent)
            .setFullScreenIntent(fullScreenPendingIntent, true)
            .setDeleteIntent(dismissIntent)
            .addAction(0, context.getString(R.string.action_dismiss), dismissIntent)
            .addAction(0, context.getString(R.string.action_snooze_10), snoozeIntent)
            .addAction(0, context.getString(R.string.action_mark_done), completeIntent)
            .build()
    }

    private fun actionPendingIntent(
        context: Context,
        taskId: Long,
        action: String,
        salt: Int
    ): PendingIntent {
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            this.action = action
            putExtra(AlarmScheduler.EXTRA_TASK_ID, taskId)
        }
        val requestCode = notificationIdForTask(taskId) * 10 + salt
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
