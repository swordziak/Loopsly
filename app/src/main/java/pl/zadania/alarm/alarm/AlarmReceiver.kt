package pl.zadania.alarm.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import pl.zadania.alarm.data.TaskRepository

class AlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val taskId = intent.getLongExtra(AlarmScheduler.EXTRA_TASK_ID, -1L)
        if (taskId <= 0L) return

        when (intent.action) {
            AlarmScheduler.ACTION_TASK_ALARM -> {
                val isSnooze = intent.getBooleanExtra(AlarmScheduler.EXTRA_IS_SNOOZE, false)
                TaskRepository.getInstance(context).getTaskByIdSync(taskId)?.let { task ->
                    if (task.liveUpdateEnabled && !task.isCompleted) {
                        LiveUpdateNotifier.showOrUpdate(context, task)
                    }
                }
                val serviceIntent = Intent(context, AlarmService::class.java).apply {
                    action = AlarmService.ACTION_START
                    putExtra(AlarmScheduler.EXTRA_TASK_ID, taskId)
                    putExtra(AlarmScheduler.EXTRA_IS_SNOOZE, isSnooze)
                }
                ContextCompat.startForegroundService(context, serviceIntent)
            }

            ACTION_DISMISS -> {
                AlarmService.stop(context, taskId)
                sendAlarmFinishedBroadcast(context, taskId)
            }

            ACTION_SNOOZE -> {
                AlarmService.stop(context, taskId)
                AlarmScheduler.scheduleSnooze(context, taskId, AlarmScheduler.DEFAULT_SNOOZE_MINUTES)
                sendAlarmFinishedBroadcast(context, taskId)
            }

            ACTION_COMPLETE -> {
                AlarmService.stop(context, taskId)
                TaskRepository.getInstance(context).markCompleted(taskId)
                sendAlarmFinishedBroadcast(context, taskId)
            }
        }
    }

    private fun sendAlarmFinishedBroadcast(context: Context, taskId: Long) {
        val finishedIntent = Intent(ACTION_ALARM_HANDLED).apply {
            setPackage(context.packageName)
            putExtra(AlarmScheduler.EXTRA_TASK_ID, taskId)
        }
        context.sendBroadcast(finishedIntent)
    }

    companion object {
        const val ACTION_DISMISS = "pl.zadania.alarm.ACTION_DISMISS_ALARM"
        const val ACTION_SNOOZE = "pl.zadania.alarm.ACTION_SNOOZE_ALARM"
        const val ACTION_COMPLETE = "pl.zadania.alarm.ACTION_COMPLETE_FROM_ALARM"
        const val ACTION_ALARM_HANDLED = "pl.zadania.alarm.ACTION_ALARM_HANDLED"
    }
}
