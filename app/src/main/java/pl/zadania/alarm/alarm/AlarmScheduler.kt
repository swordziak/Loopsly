package pl.zadania.alarm.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import pl.zadania.alarm.MainActivity
import pl.zadania.alarm.data.TaskItem

object AlarmScheduler {

    const val ACTION_TASK_ALARM = "pl.zadania.alarm.ACTION_TASK_ALARM"
    const val EXTRA_TASK_ID = "extra_task_id"
    const val EXTRA_IS_SNOOZE = "extra_is_snooze"
    const val DEFAULT_SNOOZE_MINUTES = 10

    fun canScheduleExactAlarms(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }
    }

    fun scheduleOrCancel(context: Context, task: TaskItem) {
        val triggerAt = task.alarmAtMillis
        if (task.id <= 0L || task.isCompleted || !task.alarmEnabled || triggerAt == null) {
            cancel(context, task.id)
            return
        }
        if (triggerAt <= System.currentTimeMillis()) {
            // Avoid firing immediately when editing an old/past task.
            cancel(context, task.id)
            return
        }
        scheduleAt(context, task.id, triggerAt, isSnooze = false)
    }

    fun scheduleSnooze(context: Context, taskId: Long, snoozeMinutes: Int = DEFAULT_SNOOZE_MINUTES) {
        if (taskId <= 0L) return
        val triggerAt = System.currentTimeMillis() + snoozeMinutes.toLong() * 60_000L
        scheduleAt(context, taskId, triggerAt, isSnooze = true)
    }

    fun rescheduleAll(context: Context, activeTasks: List<TaskItem>) {
        activeTasks.forEach { scheduleOrCancel(context, it) }
    }

    fun cancel(context: Context, taskId: Long) {
        if (taskId <= 0L) return
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pendingIntent = buildAlarmPendingIntent(context, taskId, isSnooze = false)
        alarmManager.cancel(pendingIntent)
        pendingIntent.cancel()
    }

    private fun scheduleAt(context: Context, taskId: Long, triggerAtMillis: Long, isSnooze: Boolean) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pendingIntent = buildAlarmPendingIntent(context, taskId, isSnooze)

        if (canScheduleExactAlarms(context)) {
            val showIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(MainActivity.EXTRA_EDIT_TASK_ID, taskId)
            }
            val showPendingIntent = PendingIntent.getActivity(
                context,
                taskId.toSafeRequestCode(),
                showIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val info = AlarmManager.AlarmClockInfo(triggerAtMillis, showPendingIntent)
            alarmManager.setAlarmClock(info, pendingIntent)
        } else {
            // Fallback when exact alarm permission is revoked on Android 12+.
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAtMillis,
                pendingIntent
            )
        }
    }

    private fun buildAlarmPendingIntent(context: Context, taskId: Long, isSnooze: Boolean): PendingIntent {
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = ACTION_TASK_ALARM
            data = Uri.parse("zadania://alarm/$taskId")
            putExtra(EXTRA_TASK_ID, taskId)
            putExtra(EXTRA_IS_SNOOZE, isSnooze)
        }
        return PendingIntent.getBroadcast(
            context,
            taskId.toSafeRequestCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun Long.toSafeRequestCode(): Int = (this and 0x7FFFFFFF).toInt()
}
