package pl.zadania.alarm.alarm

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import pl.zadania.alarm.MainActivity
import pl.zadania.alarm.R
import pl.zadania.alarm.data.RecurrenceCalculator
import pl.zadania.alarm.data.TaskItem
import pl.zadania.alarm.data.TimeFormatting

object LiveUpdateNotifier {

    const val LIVE_UPDATE_CHANNEL_ID = "task_live_updates_channel"
    private const val EXTRA_REQUEST_PROMOTED_ONGOING = "android.requestPromotedOngoing"
    private const val NOTIFICATION_ID_BASE = 20_000

    fun notificationIdForTask(taskId: Long): Int =
        NOTIFICATION_ID_BASE + (taskId and 0x0FFF).toInt()

    fun supportsLiveUpdates(): Boolean = Build.VERSION.SDK_INT >= 36

    fun canPostPromotedNotifications(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= 36) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.canPostPromotedNotifications()
        } else {
            false
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun buildPromotionSettingsIntent(context: Context): Intent {
        return if (Build.VERSION.SDK_INT >= 36) {
            Intent(Settings.ACTION_APP_NOTIFICATION_PROMOTION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            }
        } else {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            }
        }
    }

    fun createLiveUpdateChannel(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (manager.getNotificationChannel(LIVE_UPDATE_CHANNEL_ID) != null) return

        // Must NOT be IMPORTANCE_MIN to qualify for Live Update promotion on Android 16+.
        val channel = NotificationChannel(
            LIVE_UPDATE_CHANNEL_ID,
            context.getString(R.string.notification_channel_live_updates_name),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = context.getString(R.string.notification_channel_live_updates_desc)
            setSound(null, null)
            enableVibration(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    fun syncTask(context: Context, task: TaskItem) {
        if (task.id <= 0L || task.isCompleted || !task.liveUpdateEnabled) {
            cancel(context, task.id)
            return
        }
        showOrUpdate(context, task)
    }

    fun syncAll(context: Context, activeTasks: List<TaskItem>) {
        activeTasks.forEach { task ->
            if (task.liveUpdateEnabled && !task.isCompleted) {
                showOrUpdate(context, task)
            } else {
                cancel(context, task.id)
            }
        }
    }

    fun showOrUpdate(context: Context, task: TaskItem) {
        if (task.id <= 0L || task.isCompleted || !task.liveUpdateEnabled) return
        if (!hasNotificationPermission(context)) return

        createLiveUpdateChannel(context)
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val notification = if (Build.VERSION.SDK_INT >= 36) {
            buildApi36LiveUpdateNotification(context, task)
        } else {
            buildCompatLiveUpdateNotification(context, task)
        }

        try {
            manager.notify(notificationIdForTask(task.id), notification)
        } catch (_: SecurityException) {
            // Notification permission was revoked before notify().
        }
    }

    fun cancel(context: Context, taskId: Long) {
        if (taskId <= 0L) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.cancel(notificationIdForTask(taskId))
    }

    @androidx.annotation.RequiresApi(36)
    private fun buildApi36LiveUpdateNotification(context: Context, task: TaskItem): Notification {
        val now = System.currentTimeMillis()
        val due = task.dueAtMillis
        val openPending = openTaskPendingIntent(context, task.id)
        val dismissPending = receiverPendingIntent(
            context, task.id, LiveUpdateReceiver.ACTION_LIVE_UPDATE_DISMISSED, 1
        )
        val completePending = receiverPendingIntent(
            context, task.id, LiveUpdateReceiver.ACTION_COMPLETE_FROM_LIVE_UPDATE, 3
        )

        val contentText = buildContentText(task, now)
        val bigText = if (task.description.isNotBlank() && due != null) {
            "$contentText\n${task.description}"
        } else {
            contentText
        }

        val builder = Notification.Builder(context, LIVE_UPDATE_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_live_update_notification)
            .setContentTitle(task.title)
            .setContentText(contentText)
            .setSubText(buildSubText(task))
            .setStyle(Notification.BigTextStyle().bigText(bigText))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setAutoCancel(false)
            .setColorized(false)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setCategory(Notification.CATEGORY_EVENT)
            .addExtras(Bundle().apply { putBoolean(EXTRA_REQUEST_PROMOTED_ONGOING, true) })
            .setContentIntent(openPending)
            .setDeleteIntent(dismissPending)
            .addAction(
                Notification.Action.Builder(
                    null,
                    context.getString(R.string.action_mark_done),
                    completePending
                ).build()
            )
            .addAction(
                Notification.Action.Builder(
                    null,
                    context.getString(R.string.action_edit_task),
                    openPending
                ).build()
            )

        if (due != null) {
            builder.setShowWhen(true)
            builder.setWhen(due)
            if (due > now) {
                // Live ticking countdown in the Android 16/17 status bar chip.
                builder.setUsesChronometer(true)
                builder.setChronometerCountDown(true)
            } else {
                builder.setUsesChronometer(false)
                builder.setShortCriticalText("Po!")
            }
        } else {
            builder.setShowWhen(false)
            builder.setShortCriticalText("Live")
        }

        return builder.build()
    }

    private fun buildCompatLiveUpdateNotification(context: Context, task: TaskItem): Notification {
        val now = System.currentTimeMillis()
        val due = task.dueAtMillis
        val openPending = openTaskPendingIntent(context, task.id)
        val dismissPending = receiverPendingIntent(
            context, task.id, LiveUpdateReceiver.ACTION_LIVE_UPDATE_DISMISSED, 1
        )
        val completePending = receiverPendingIntent(
            context, task.id, LiveUpdateReceiver.ACTION_COMPLETE_FROM_LIVE_UPDATE, 3
        )

        val contentText = buildContentText(task, now)
        val bigText = if (task.description.isNotBlank() && due != null) {
            "$contentText\n${task.description}"
        } else {
            contentText
        }

        val builder = NotificationCompat.Builder(context, LIVE_UPDATE_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_live_update_notification)
            .setContentTitle(task.title)
            .setContentText(contentText)
            .setSubText(buildSubText(task))
            .setStyle(NotificationCompat.BigTextStyle().bigText(bigText))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setAutoCancel(false)
            .setColorized(false)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setCategory(NotificationCompat.CATEGORY_EVENT)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .addExtras(Bundle().apply { putBoolean(EXTRA_REQUEST_PROMOTED_ONGOING, true) })
            .setContentIntent(openPending)
            .setDeleteIntent(dismissPending)
            .addAction(0, context.getString(R.string.action_mark_done), completePending)
            .addAction(0, context.getString(R.string.action_edit_task), openPending)

        if (due != null) {
            builder.setShowWhen(true)
            builder.setWhen(due)
            if (due > now) {
                builder.setUsesChronometer(true)
                builder.setChronometerCountDown(true)
            }
        } else {
            builder.setShowWhen(false)
        }

        return builder.build()
    }

    private fun buildContentText(task: TaskItem, now: Long): String {
        val due = task.dueAtMillis
        return if (due != null) {
            val remaining = TimeFormatting.formatRelativeRemaining(due, now)
            "Termin: ${TimeFormatting.formatDueDate(due)} • $remaining"
        } else if (task.description.isNotBlank()) {
            task.description
        } else {
            "Aktywne zadanie • Dotknij, aby otworzyć"
        }
    }

    private fun buildSubText(task: TaskItem): String {
        val due = task.dueAtMillis
        val parts = buildList {
            if (task.alarmEnabled && due != null) {
                val alarmTime = due - task.reminderOffsetMinutes.toLong() * 60_000L
                add("Alarm ${TimeFormatting.formatTimeOnly(alarmTime)}")
            } else {
                add("Loopsly Live")
            }
            if (task.isRecurring) {
                add(
                    RecurrenceCalculator.formatRecurrenceShort(
                        task.recurrenceType,
                        task.recurrenceInterval,
                        task.recurrenceDaysMask
                    )
                )
            }
            if (task.visibleStreakCount >= 2) {
                add("🔥 ${task.visibleStreakCount}")
            }
        }
        return parts.joinToString(" • ")
    }

    private fun openTaskPendingIntent(context: Context, taskId: Long): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_EDIT_TASK_ID, taskId)
        }
        return PendingIntent.getActivity(
            context,
            notificationIdForTask(taskId) * 10,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun receiverPendingIntent(
        context: Context,
        taskId: Long,
        action: String,
        salt: Int
    ): PendingIntent {
        val intent = Intent(context, LiveUpdateReceiver::class.java).apply {
            this.action = action
            putExtra(AlarmScheduler.EXTRA_TASK_ID, taskId)
        }
        return PendingIntent.getBroadcast(
            context,
            notificationIdForTask(taskId) * 10 + salt,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
