package pl.zadania.alarm.widget

import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import pl.zadania.alarm.R
import pl.zadania.alarm.data.RecurrenceCalculator
import pl.zadania.alarm.data.TaskItem
import pl.zadania.alarm.data.TaskRepository
import pl.zadania.alarm.data.TimeFormatting

class TaskWidgetService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory {
        return TaskRemoteViewsFactory(applicationContext)
    }
}

private class TaskRemoteViewsFactory(
    private val context: Context
) : RemoteViewsService.RemoteViewsFactory {

    private var tasks: List<TaskItem> = emptyList()

    override fun onCreate() {
        tasks = loadTasks()
    }

    override fun onDataSetChanged() {
        tasks = loadTasks()
    }

    override fun onDestroy() {
        tasks = emptyList()
    }

    override fun getCount(): Int = tasks.size

    override fun getViewAt(position: Int): RemoteViews? {
        if (position !in tasks.indices) return null
        val task = tasks[position]
        val views = RemoteViews(context.packageName, R.layout.widget_task_item)

        views.setTextViewText(R.id.widget_item_title, task.title)

        val due = task.dueAtMillis
        if (due != null) {
            val metaText = buildString {
                append(TimeFormatting.formatDueDate(due))
                if (task.alarmEnabled) {
                    val alarmTime = due - task.reminderOffsetMinutes.toLong() * 60_000L
                    append("  •  ")
                    append(TimeFormatting.formatTimeOnly(alarmTime))
                    append(" (")
                    append(TimeFormatting.formatOffsetShort(task.reminderOffsetMinutes))
                    append(")")
                }
                if (task.isRecurring) {
                    append("  •  ↻ ")
                    append(
                        RecurrenceCalculator.formatRecurrenceShort(
                            task.recurrenceType,
                            task.recurrenceInterval,
                            task.recurrenceDaysMask
                        )
                    )
                }
                if (task.visibleStreakCount >= 2) {
                    append("  •  🔥 ")
                    append(task.visibleStreakCount)
                }
            }
            views.setViewVisibility(R.id.widget_item_meta, View.VISIBLE)
            views.setTextViewText(R.id.widget_item_meta, metaText)
            views.setTextColor(
                R.id.widget_item_meta,
                context.getColor(
                    if (task.isOverdue) R.color.widget_overdue else R.color.widget_text_secondary
                )
            )
            views.setViewVisibility(
                R.id.widget_item_alarm_icon,
                if (task.alarmEnabled) View.VISIBLE else View.GONE
            )
        } else {
            views.setViewVisibility(R.id.widget_item_meta, View.GONE)
            views.setViewVisibility(R.id.widget_item_alarm_icon, View.GONE)
        }

        // Fill-in intent for toggling completion
        val toggleFillIn = Intent().apply {
            putExtra(TaskWidgetProvider.EXTRA_TASK_ID, task.id)
            putExtra(TaskWidgetProvider.EXTRA_ITEM_ACTION, TaskWidgetProvider.ACTION_TYPE_TOGGLE)
        }
        views.setOnClickFillInIntent(R.id.widget_item_check, toggleFillIn)

        // Fill-in intent for opening the task in the app
        val openFillIn = Intent().apply {
            putExtra(TaskWidgetProvider.EXTRA_TASK_ID, task.id)
            putExtra(TaskWidgetProvider.EXTRA_ITEM_ACTION, TaskWidgetProvider.ACTION_TYPE_OPEN)
        }
        views.setOnClickFillInIntent(R.id.widget_item_content, openFillIn)

        return views
    }

    override fun getLoadingView(): RemoteViews? = null

    override fun getViewTypeCount(): Int = 1

    override fun getItemId(position: Int): Long = tasks.getOrNull(position)?.id ?: position.toLong()

    override fun hasStableIds(): Boolean = true

    private fun loadTasks(): List<TaskItem> {
        return TaskRepository.getInstance(context).getActiveTasksSync()
    }
}
