package pl.zadania.alarm

import android.app.Application
import pl.zadania.alarm.alarm.LiveUpdateNotifier
import pl.zadania.alarm.alarm.NotificationHelper
import pl.zadania.alarm.data.TaskRepository

class ZadaniaAlarmApp : Application() {

    lateinit var taskRepository: TaskRepository
        private set

    override fun onCreate() {
        super.onCreate()
        NotificationHelper.createAlarmChannel(this)
        LiveUpdateNotifier.createLiveUpdateChannel(this)
        taskRepository = TaskRepository.getInstance(this)
    }
}
