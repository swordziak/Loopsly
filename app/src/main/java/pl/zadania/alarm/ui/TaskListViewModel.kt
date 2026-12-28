package pl.zadania.alarm.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import pl.zadania.alarm.data.RecurrenceType
import pl.zadania.alarm.data.TaskItem
import pl.zadania.alarm.data.TaskRepository

enum class TaskFilter(val label: String) {
    ALL("Wszystkie"),
    ACTIVE("Aktywne"),
    RECURRING("Powtarzalne"),
    WITH_ALARM("Z alarmem"),
    LIVE("Live"),
    COMPLETED("Zakończone")
}

data class TaskListUiState(
    val tasks: List<TaskItem> = emptyList(),
    val selectedFilter: TaskFilter = TaskFilter.ALL,
    val activeCount: Int = 0,
    val recurringCount: Int = 0,
    val activeAlarmCount: Int = 0,
    val liveUpdateCount: Int = 0,
    val totalCount: Int = 0,
    val editingTask: TaskItem? = null,
    val isEditorOpen: Boolean = false
)

class TaskListViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = TaskRepository.getInstance(application)

    private val _selectedFilter = MutableStateFlow(TaskFilter.ALL)
    private val _editingTask = MutableStateFlow<TaskItem?>(null)
    private val _isEditorOpen = MutableStateFlow(false)

    val uiState: StateFlow<TaskListUiState> = combine(
        repository.tasks,
        _selectedFilter,
        _editingTask,
        _isEditorOpen
    ) { allTasks, filter, editing, editorOpen ->
        val filtered = when (filter) {
            TaskFilter.ALL -> allTasks
            TaskFilter.ACTIVE -> allTasks.filter { !it.isCompleted }
            TaskFilter.RECURRING -> allTasks.filter { !it.isCompleted && it.isRecurring }
            TaskFilter.WITH_ALARM -> allTasks.filter { !it.isCompleted && it.alarmEnabled && it.dueAtMillis != null }
            TaskFilter.LIVE -> allTasks.filter { !it.isCompleted && it.liveUpdateEnabled }
            TaskFilter.COMPLETED -> allTasks.filter { it.isCompleted }
        }
        TaskListUiState(
            tasks = filtered,
            selectedFilter = filter,
            activeCount = allTasks.count { !it.isCompleted },
            recurringCount = allTasks.count { !it.isCompleted && it.isRecurring },
            activeAlarmCount = allTasks.count { it.hasActiveFutureAlarm },
            liveUpdateCount = allTasks.count { !it.isCompleted && it.liveUpdateEnabled },
            totalCount = allTasks.size,
            editingTask = editing,
            isEditorOpen = editorOpen
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = TaskListUiState()
    )

    fun selectFilter(filter: TaskFilter) {
        _selectedFilter.value = filter
    }

    fun openNewTaskEditor() {
        _editingTask.value = null
        _isEditorOpen.value = true
    }

    fun openEditTaskEditor(task: TaskItem) {
        _editingTask.value = task
        _isEditorOpen.value = true
    }

    fun openEditTaskById(taskId: Long) {
        val task = repository.getTaskByIdSync(taskId)
        if (task != null) {
            openEditTaskEditor(task)
        }
    }

    fun closeEditor() {
        _isEditorOpen.value = false
        _editingTask.value = null
    }

    fun saveTask(
        existingId: Long?,
        title: String,
        description: String,
        dueAtMillis: Long?,
        alarmEnabled: Boolean,
        reminderOffsetMinutes: Int,
        liveUpdateEnabled: Boolean,
        recurrenceType: RecurrenceType,
        recurrenceInterval: Int,
        recurrenceDaysMask: Int
    ) {
        if (title.isBlank()) return
        val normalizedRecurrence = if (dueAtMillis != null) recurrenceType else RecurrenceType.NONE
        val normalizedInterval = recurrenceInterval.coerceAtLeast(1)
        val normalizedDaysMask = if (
            dueAtMillis != null &&
            (normalizedRecurrence == RecurrenceType.CUSTOM || normalizedRecurrence == RecurrenceType.WEEKLY)
        ) {
            recurrenceDaysMask
        } else {
            0
        }
        if (existingId != null && existingId > 0L) {
            val current = repository.getTaskByIdSync(existingId)
            val updated = (current ?: TaskItem(id = existingId, title = title)).copy(
                title = title,
                description = description,
                dueAtMillis = dueAtMillis,
                alarmEnabled = alarmEnabled && dueAtMillis != null,
                reminderOffsetMinutes = reminderOffsetMinutes.coerceAtLeast(0),
                liveUpdateEnabled = liveUpdateEnabled && (current?.isCompleted != true),
                recurrenceType = normalizedRecurrence,
                recurrenceInterval = normalizedInterval,
                recurrenceDaysMask = normalizedDaysMask,
                streakCount = if (normalizedRecurrence != RecurrenceType.NONE) {
                    (current?.streakCount ?: 0).coerceAtLeast(0)
                } else {
                    0
                }
            )
            repository.updateTask(updated)
        } else {
            repository.addTask(
                TaskItem(
                    title = title,
                    description = description,
                    dueAtMillis = dueAtMillis,
                    alarmEnabled = alarmEnabled && dueAtMillis != null,
                    reminderOffsetMinutes = reminderOffsetMinutes.coerceAtLeast(0),
                    liveUpdateEnabled = liveUpdateEnabled,
                    recurrenceType = normalizedRecurrence,
                    recurrenceInterval = normalizedInterval,
                    recurrenceDaysMask = normalizedDaysMask
                )
            )
        }
        closeEditor()
    }

    fun toggleLiveUpdate(task: TaskItem): TaskItem? {
        return repository.toggleLiveUpdate(task.id)
    }

    fun toggleCompleted(task: TaskItem): TaskItem? {
        return repository.toggleCompleted(task.id)
    }

    fun undoComplete(previousTask: TaskItem) {
        repository.updateTask(previousTask)
    }

    fun deleteTask(task: TaskItem) {
        repository.deleteTask(task.id)
    }

    fun restoreTask(task: TaskItem) {
        repository.restoreTask(task)
    }
}
