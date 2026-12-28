package pl.zadania.alarm.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import pl.zadania.alarm.alarm.AlarmScheduler
import pl.zadania.alarm.alarm.LiveUpdateNotifier
import pl.zadania.alarm.widget.TaskWidgetProvider

class TaskRepository private constructor(context: Context) {

    private val appContext = context.applicationContext
    private val dbHelper = TaskDatabaseHelper(appContext)
    private val lock = Any()

    private val _tasks = MutableStateFlow(dbHelper.getAllTasks())
    val tasks: StateFlow<List<TaskItem>> = _tasks.asStateFlow()

    fun getAllTasksSync(): List<TaskItem> = synchronized(lock) {
        dbHelper.getAllTasks()
    }

    fun getActiveTasksSync(): List<TaskItem> = synchronized(lock) {
        dbHelper.getActiveTasks()
    }

    fun getTaskByIdSync(taskId: Long): TaskItem? = synchronized(lock) {
        dbHelper.getTaskById(taskId)
    }

    fun addTask(task: TaskItem): TaskItem = synchronized(lock) {
        val normalized = task.copy(
            title = task.title.trim(),
            description = task.description.trim(),
            alarmEnabled = task.alarmEnabled && task.dueAtMillis != null,
            reminderOffsetMinutes = task.reminderOffsetMinutes.coerceAtLeast(0),
            liveUpdateEnabled = task.liveUpdateEnabled && !task.isCompleted,
            recurrenceType = if (task.dueAtMillis != null) task.recurrenceType else RecurrenceType.NONE,
            recurrenceInterval = task.recurrenceInterval.coerceAtLeast(1),
            recurrenceDaysMask = if (task.dueAtMillis != null) task.recurrenceDaysMask else 0,
            streakCount = if (task.dueAtMillis != null && task.isRecurring) task.streakCount.coerceAtLeast(0) else 0,
            createdAtMillis = System.currentTimeMillis()
        )
        val id = dbHelper.insertTask(normalized)
        val saved = normalized.copy(id = id)
        AlarmScheduler.scheduleOrCancel(appContext, saved)
        LiveUpdateNotifier.syncTask(appContext, saved)
        refreshObservers()
        saved
    }

    fun updateTask(task: TaskItem): TaskItem = synchronized(lock) {
        val normalized = task.copy(
            title = task.title.trim(),
            description = task.description.trim(),
            alarmEnabled = task.alarmEnabled && task.dueAtMillis != null,
            reminderOffsetMinutes = task.reminderOffsetMinutes.coerceAtLeast(0),
            liveUpdateEnabled = task.liveUpdateEnabled && !task.isCompleted,
            recurrenceType = if (task.dueAtMillis != null) task.recurrenceType else RecurrenceType.NONE,
            recurrenceInterval = task.recurrenceInterval.coerceAtLeast(1),
            recurrenceDaysMask = if (task.dueAtMillis != null) task.recurrenceDaysMask else 0,
            streakCount = if (task.dueAtMillis != null && task.isRecurring) task.streakCount.coerceAtLeast(0) else 0
        )
        dbHelper.updateTask(normalized)
        AlarmScheduler.scheduleOrCancel(appContext, normalized)
        LiveUpdateNotifier.syncTask(appContext, normalized)
        refreshObservers()
        normalized
    }

    fun restoreTask(task: TaskItem): TaskItem = synchronized(lock) {
        val existing = dbHelper.getTaskById(task.id)
        val saved = if (existing == null && task.id > 0L) {
            val id = dbHelper.insertTask(task)
            task.copy(id = id)
        } else {
            val id = dbHelper.insertTask(task.copy(id = 0L))
            task.copy(id = id)
        }
        AlarmScheduler.scheduleOrCancel(appContext, saved)
        LiveUpdateNotifier.syncTask(appContext, saved)
        refreshObservers()
        saved
    }

    fun setLiveUpdateEnabled(taskId: Long, enabled: Boolean): TaskItem? = synchronized(lock) {
        val current = dbHelper.getTaskById(taskId) ?: return null
        val updated = current.copy(liveUpdateEnabled = enabled && !current.isCompleted)
        dbHelper.updateTask(updated)
        LiveUpdateNotifier.syncTask(appContext, updated)
        refreshObservers()
        updated
    }

    fun toggleLiveUpdate(taskId: Long): TaskItem? = synchronized(lock) {
        val current = dbHelper.getTaskById(taskId) ?: return null
        if (current.isCompleted) return current
        val updated = current.copy(liveUpdateEnabled = !current.liveUpdateEnabled)
        dbHelper.updateTask(updated)
        LiveUpdateNotifier.syncTask(appContext, updated)
        refreshObservers()
        updated
    }

    fun toggleCompleted(taskId: Long): TaskItem? = synchronized(lock) {
        val current = dbHelper.getTaskById(taskId) ?: return null
        val updated = if (!current.isCompleted && current.isRecurring && current.dueAtMillis != null) {
            advanceRecurringOccurrence(current)
        } else {
            val completed = !current.isCompleted
            current.copy(
                isCompleted = completed,
                liveUpdateEnabled = if (completed) false else current.liveUpdateEnabled
            )
        }
        dbHelper.updateTask(updated)
        AlarmScheduler.scheduleOrCancel(appContext, updated)
        LiveUpdateNotifier.syncTask(appContext, updated)
        refreshObservers()
        updated
    }

    fun markCompleted(taskId: Long): TaskItem? = synchronized(lock) {
        val current = dbHelper.getTaskById(taskId) ?: return null
        if (current.isCompleted) return current
        val updated = if (current.isRecurring && current.dueAtMillis != null) {
            advanceRecurringOccurrence(current)
        } else {
            current.copy(isCompleted = true, liveUpdateEnabled = false)
        }
        dbHelper.updateTask(updated)
        AlarmScheduler.scheduleOrCancel(appContext, updated)
        LiveUpdateNotifier.syncTask(appContext, updated)
        refreshObservers()
        updated
    }

    private fun advanceRecurringOccurrence(task: TaskItem): TaskItem {
        val now = System.currentTimeMillis()
        val nextDue = RecurrenceCalculator.computeNextDueAtMillis(
            baseDueMillis = task.dueAtMillis ?: now,
            type = task.recurrenceType,
            interval = task.recurrenceInterval,
            daysMask = task.recurrenceDaysMask,
            nowMillis = now
        )
        return task.copy(
            dueAtMillis = nextDue,
            streakCount = task.streakCount.coerceAtLeast(0) + 1,
            isCompleted = false,
            createdAtMillis = now
        )
    }

    fun deleteTask(taskId: Long) = synchronized(lock) {
        AlarmScheduler.cancel(appContext, taskId)
        LiveUpdateNotifier.cancel(appContext, taskId)
        dbHelper.deleteTask(taskId)
        refreshObservers()
    }

    fun rescheduleAllAlarms() = synchronized(lock) {
        val tasks = dbHelper.getActiveTasks()
        AlarmScheduler.rescheduleAll(appContext, tasks)
        LiveUpdateNotifier.syncAll(appContext, tasks)
    }

    fun refreshLiveUpdates() = synchronized(lock) {
        LiveUpdateNotifier.syncAll(appContext, dbHelper.getActiveTasks())
    }

    private fun refreshObservers() {
        _tasks.value = dbHelper.getAllTasks()
        TaskWidgetProvider.notifyDataChanged(appContext)
    }

    companion object {
        @Volatile
        private var instance: TaskRepository? = null

        fun getInstance(context: Context): TaskRepository {
            return instance ?: synchronized(this) {
                instance ?: TaskRepository(context).also { instance = it }
            }
        }
    }
}
