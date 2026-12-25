package pl.zadania.alarm.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.RemoteViews
import pl.zadania.alarm.MainActivity
import pl.zadania.alarm.R
import pl.zadania.alarm.data.TaskRepository

class TaskWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        appWidgetIds.forEach { appWidgetId ->
            updateAppWidget(context, appWidgetManager, appWidgetId)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_WIDGET_REFRESH -> {
                notifyDataChanged(context)
            }

            ACTION_WIDGET_ITEM_CLICK -> {
                val taskId = intent.getLongExtra(EXTRA_TASK_ID, -1L)
                if (taskId <= 0L) return
                when (intent.getStringExtra(EXTRA_ITEM_ACTION)) {
                    ACTION_TYPE_TOGGLE -> {
                        TaskRepository.getInstance(context).toggleCompleted(taskId)
                    }

                    ACTION_TYPE_OPEN -> {
                        val openIntent = Intent(context, MainActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                            putExtra(MainActivity.EXTRA_EDIT_TASK_ID, taskId)
                        }
                        context.startActivity(openIntent)
                    }
                }
            }
        }
    }

    companion object {
        const val ACTION_WIDGET_ITEM_CLICK = "pl.zadania.alarm.ACTION_WIDGET_ITEM_CLICK"
        const val ACTION_WIDGET_REFRESH = "pl.zadania.alarm.ACTION_WIDGET_REFRESH"
        const val EXTRA_TASK_ID = "extra_widget_task_id"
        const val EXTRA_ITEM_ACTION = "extra_widget_item_action"
        const val ACTION_TYPE_TOGGLE = "toggle"
        const val ACTION_TYPE_OPEN = "open"

        fun notifyDataChanged(context: Context) {
            val appWidgetManager = AppWidgetManager.getInstance(context)
            val component = ComponentName(context, TaskWidgetProvider::class.java)
            val widgetIds = appWidgetManager.getAppWidgetIds(component)
            if (widgetIds.isEmpty()) return

            @Suppress("DEPRECATION")
            appWidgetManager.notifyAppWidgetViewDataChanged(widgetIds, R.id.widget_task_list)
            widgetIds.forEach { appWidgetId ->
                updateAppWidget(context, appWidgetManager, appWidgetId)
            }
        }

        private fun updateAppWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int
        ) {
            val views = RemoteViews(context.packageName, R.layout.widget_task_list)

            // Open new task editor when tapping the floating + button
            val addTaskIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(MainActivity.EXTRA_OPEN_NEW_TASK, true)
            }
            val addTaskPending = PendingIntent.getActivity(
                context,
                appWidgetId * 10 + 2,
                addTaskIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_btn_add, addTaskPending)

            // Bind RemoteViewsService adapter for task list
            val serviceIntent = Intent(context, TaskWidgetService::class.java).apply {
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                data = Uri.parse(toUri(Intent.URI_INTENT_SCHEME))
            }
            @Suppress("DEPRECATION")
            views.setRemoteAdapter(R.id.widget_task_list, serviceIntent)
            views.setEmptyView(R.id.widget_task_list, R.id.widget_empty_view)

            // Explicit broadcast template (safe for Android 14+ with FLAG_MUTABLE)
            val itemClickTemplate = Intent(context, TaskWidgetProvider::class.java).apply {
                action = ACTION_WIDGET_ITEM_CLICK
                setPackage(context.packageName)
            }
            val itemClickPending = PendingIntent.getBroadcast(
                context,
                appWidgetId * 10 + 4,
                itemClickTemplate,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            )
            views.setPendingIntentTemplate(R.id.widget_task_list, itemClickPending)

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }
}
