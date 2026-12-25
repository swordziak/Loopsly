package pl.zadania.alarm.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Snooze
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import pl.zadania.alarm.alarm.AlarmReceiver
import pl.zadania.alarm.alarm.AlarmScheduler
import pl.zadania.alarm.alarm.AlarmService
import pl.zadania.alarm.data.TaskItem
import pl.zadania.alarm.data.TaskRepository
import pl.zadania.alarm.data.TimeFormatting
import pl.zadania.alarm.ui.theme.ZadaniaAlarmTheme

class AlarmActivity : ComponentActivity() {

    private var currentTaskId: Long = -1L

    private val alarmHandledReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val handledTaskId = intent.getLongExtra(AlarmScheduler.EXTRA_TASK_ID, -1L)
            if (handledTaskId == currentTaskId) {
                finish()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableShowOnLockScreen()

        currentTaskId = intent.getLongExtra(AlarmScheduler.EXTRA_TASK_ID, -1L)
        val isSnooze = intent.getBooleanExtra(AlarmScheduler.EXTRA_IS_SNOOZE, false)
        val task = TaskRepository.getInstance(this).getTaskByIdSync(currentTaskId)

        if (task == null) {
            AlarmService.stop(this, currentTaskId)
            finish()
            return
        }

        ContextCompat.registerReceiver(
            this,
            alarmHandledReceiver,
            IntentFilter(AlarmReceiver.ACTION_ALARM_HANDLED),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )

        setContent {
            ZadaniaAlarmTheme {
                AlarmRingingScreen(
                    task = task,
                    isSnooze = isSnooze,
                    onDismiss = {
                        AlarmService.stop(this, task.id)
                        finish()
                    },
                    onSnooze = {
                        AlarmService.stop(this, task.id)
                        AlarmScheduler.scheduleSnooze(this, task.id, AlarmScheduler.DEFAULT_SNOOZE_MINUTES)
                        finish()
                    },
                    onMarkDone = {
                        AlarmService.stop(this, task.id)
                        TaskRepository.getInstance(this).markCompleted(task.id)
                        finish()
                    }
                )
            }
        }
    }

    override fun onDestroy() {
        try {
            unregisterReceiver(alarmHandledReceiver)
        } catch (_: IllegalArgumentException) {
            // Receiver was not registered (early finish)
        }
        super.onDestroy()
    }

    private fun enableShowOnLockScreen() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }
}

@Composable
private fun AlarmRingingScreen(
    task: TaskItem,
    isSnooze: Boolean,
    onDismiss: () -> Unit,
    onSnooze: () -> Unit,
    onMarkDone: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 28.dp, vertical = 48.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(96.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.Alarm,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(50.dp)
                        )
                    }
                }
                Spacer(Modifier.height(20.dp))
                Text(
                    text = if (isSnooze) "Odłożone przypomnienie" else "Przypomnienie o zadaniu",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Medium
                )
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = task.title,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                if (task.description.isNotBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = task.description,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
                task.dueAtMillis?.let { due ->
                    Spacer(Modifier.height(18.dp))
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = CircleShape
                    ) {
                        Text(
                            text = "Termin: ${TimeFormatting.formatDueDate(due)} • ${TimeFormatting.formatRelativeRemaining(due)}",
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Button(
                    onClick = onDismiss,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text(
                        text = "Wyłącz alarm",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                OutlinedButton(
                    onClick = onSnooze,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                ) {
                    Icon(Icons.Outlined.Snooze, contentDescription = null)
                    Spacer(Modifier.padding(horizontal = 4.dp))
                    Text("Odłóż o 10 min")
                }

                OutlinedButton(
                    onClick = onMarkDone,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                ) {
                    Icon(Icons.Outlined.CheckCircle, contentDescription = null)
                    Spacer(Modifier.padding(horizontal = 4.dp))
                    Text("Oznacz jako zrobione")
                }
            }
        }
    }
}
