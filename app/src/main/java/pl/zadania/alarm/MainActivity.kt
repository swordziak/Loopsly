package pl.zadania.alarm

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import pl.zadania.alarm.alarm.AlarmScheduler
import pl.zadania.alarm.alarm.LiveUpdateNotifier
import pl.zadania.alarm.data.TaskRepository
import pl.zadania.alarm.ui.TaskListScreen
import pl.zadania.alarm.ui.TaskListViewModel
import pl.zadania.alarm.ui.theme.ZadaniaAlarmTheme

class MainActivity : ComponentActivity() {

    private val viewModel: TaskListViewModel by viewModels()

    private var needsNotificationPermission by mutableStateOf(false)
    private var needsExactAlarmPermission by mutableStateOf(false)
    private var needsLiveUpdatePermission by mutableStateOf(false)

    private val requestNotificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {
            refreshPermissionStates()
            TaskRepository.getInstance(this).refreshLiveUpdates()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        refreshPermissionStates()
        handleLaunchIntent(intent)

        setContent {
            ZadaniaAlarmTheme {
                val uiState by viewModel.uiState.collectAsState()
                TaskListScreen(
                    uiState = uiState,
                    needsNotificationPermission = needsNotificationPermission,
                    needsExactAlarmPermission = needsExactAlarmPermission,
                    needsLiveUpdatePermission = needsLiveUpdatePermission && uiState.liveUpdateCount > 0,
                    onRequestNotificationPermission = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            requestNotificationPermissionLauncher.launch(
                                Manifest.permission.POST_NOTIFICATIONS
                            )
                        }
                    },
                    onOpenExactAlarmSettings = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            val settingsIntent = Intent(
                                Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                                Uri.parse("package:$packageName")
                            )
                            startActivity(settingsIntent)
                        }
                    },
                    onOpenLiveUpdateSettings = {
                        startActivity(LiveUpdateNotifier.buildPromotionSettingsIntent(this))
                    },
                    onSelectFilter = viewModel::selectFilter,
                    onAddTaskClick = viewModel::openNewTaskEditor,
                    onEditTaskClick = viewModel::openEditTaskEditor,
                    onToggleComplete = viewModel::toggleCompleted,
                    onUndoComplete = viewModel::undoComplete,
                    onToggleLiveUpdate = viewModel::toggleLiveUpdate,
                    onDeleteTask = viewModel::deleteTask,
                    onRestoreTask = viewModel::restoreTask,
                    onDismissEditor = viewModel::closeEditor,
                    onSaveTask = viewModel::saveTask
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshPermissionStates()
        TaskRepository.getInstance(this).refreshLiveUpdates()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleLaunchIntent(intent)
    }

    private fun handleLaunchIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.getBooleanExtra(EXTRA_OPEN_NEW_TASK, false)) {
            intent.removeExtra(EXTRA_OPEN_NEW_TASK)
            viewModel.openNewTaskEditor()
            return
        }
        val editTaskId = intent.getLongExtra(EXTRA_EDIT_TASK_ID, -1L)
        if (editTaskId > 0L) {
            intent.removeExtra(EXTRA_EDIT_TASK_ID)
            viewModel.openEditTaskById(editTaskId)
        }
    }

    private fun refreshPermissionStates() {
        needsNotificationPermission = !LiveUpdateNotifier.hasNotificationPermission(this)
        needsExactAlarmPermission = !AlarmScheduler.canScheduleExactAlarms(this)
        needsLiveUpdatePermission = LiveUpdateNotifier.supportsLiveUpdates() &&
            !LiveUpdateNotifier.canPostPromotedNotifications(this)
    }

    companion object {
        const val EXTRA_OPEN_NEW_TASK = "extra_open_new_task"
        const val EXTRA_EDIT_TASK_ID = "extra_edit_task_id"
    }
}
