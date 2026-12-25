package pl.zadania.alarm.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import pl.zadania.alarm.data.TaskRepository

class LiveUpdateReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val taskId = intent.getLongExtra(AlarmScheduler.EXTRA_TASK_ID, -1L)
        if (taskId <= 0L) return

        val repository = TaskRepository.getInstance(context)
        when (intent.action) {
            ACTION_LIVE_UPDATE_DISMISSED,
            ACTION_DISABLE_LIVE_UPDATE -> {
                // Respect user dismissal: do not repost a dismissed Live Update.
                repository.setLiveUpdateEnabled(taskId, false)
            }

            ACTION_COMPLETE_FROM_LIVE_UPDATE -> {
                repository.markCompleted(taskId)
            }
        }
    }

    companion object {
        const val ACTION_LIVE_UPDATE_DISMISSED = "pl.zadania.alarm.ACTION_LIVE_UPDATE_DISMISSED"
        const val ACTION_DISABLE_LIVE_UPDATE = "pl.zadania.alarm.ACTION_DISABLE_LIVE_UPDATE"
        const val ACTION_COMPLETE_FROM_LIVE_UPDATE = "pl.zadania.alarm.ACTION_COMPLETE_FROM_LIVE_UPDATE"
    }
}
