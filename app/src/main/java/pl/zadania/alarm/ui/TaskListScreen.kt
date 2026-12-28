package pl.zadania.alarm.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.AlarmOff
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Sensors
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import pl.zadania.alarm.data.RecurrenceCalculator
import pl.zadania.alarm.data.RecurrenceType
import pl.zadania.alarm.data.TaskItem
import pl.zadania.alarm.data.TimeFormatting

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskListScreen(
    uiState: TaskListUiState,
    needsNotificationPermission: Boolean,
    needsExactAlarmPermission: Boolean,
    needsLiveUpdatePermission: Boolean,
    onRequestNotificationPermission: () -> Unit,
    onOpenExactAlarmSettings: () -> Unit,
    onOpenLiveUpdateSettings: () -> Unit,
    onSelectFilter: (TaskFilter) -> Unit,
    onAddTaskClick: () -> Unit,
    onEditTaskClick: (TaskItem) -> Unit,
    onToggleComplete: (TaskItem) -> TaskItem?,
    onUndoComplete: (TaskItem) -> Unit,
    onToggleLiveUpdate: (TaskItem) -> TaskItem?,
    onDeleteTask: (TaskItem) -> Unit,
    onRestoreTask: (TaskItem) -> Unit,
    onDismissEditor: () -> Unit,
    onSaveTask: (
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
    ) -> Unit
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Loopsly",
                            fontWeight = FontWeight.Bold
                        )
                        val summary = when {
                            uiState.totalCount == 0 -> "Brak zapisanych zadań"
                            uiState.activeCount == 0 -> "Wszystkie zadania ukończone"
                            else -> buildList {
                                add("${uiState.activeCount} aktywnych")
                                if (uiState.recurringCount > 0) {
                                    add("${uiState.recurringCount} powtarz.")
                                }
                                if (uiState.activeAlarmCount > 0) {
                                    add("${uiState.activeAlarmCount} alarmów")
                                }
                                if (uiState.liveUpdateCount > 0) {
                                    add("${uiState.liveUpdateCount} Live")
                                }
                            }.joinToString(" • ")
                        }
                        Text(
                            text = summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                scrollBehavior = scrollBehavior
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onAddTaskClick,
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text("Nowe zadanie") }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (needsNotificationPermission) {
                PermissionBanner(
                    title = "Włącz powiadomienia",
                    description = "Potrzebne, aby wyświetlać alarmy i Live Updates zadań.",
                    actionLabel = "Zezwól",
                    onClick = onRequestNotificationPermission
                )
            } else if (needsLiveUpdatePermission) {
                PermissionBanner(
                    title = "Zezwól na Live Updates",
                    description = "Włącz promowane powiadomienia na ekranie blokady i pasku stanu.",
                    actionLabel = "Ustawienia",
                    onClick = onOpenLiveUpdateSettings
                )
            } else if (needsExactAlarmPermission) {
                PermissionBanner(
                    title = "Zezwól na dokładne alarmy",
                    description = "Dzięki temu alarm zadzwoni dokładnie o wybranej godzinie.",
                    actionLabel = "Ustawienia",
                    onClick = onOpenExactAlarmSettings
                )
            }

            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(TaskFilter.entries) { filter ->
                    FilterChip(
                        selected = uiState.selectedFilter == filter,
                        onClick = { onSelectFilter(filter) },
                        label = { Text(filter.label) }
                    )
                }
            }

            if (uiState.tasks.isEmpty()) {
                EmptyTasksState(
                    filter = uiState.selectedFilter,
                    onAddTaskClick = onAddTaskClick
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 4.dp,
                        bottom = 96.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(uiState.tasks, key = { it.id }) { task ->
                        val triggerDelete: () -> Unit = {
                            onDeleteTask(task)
                            scope.launch {
                                val result = snackbarHostState.showSnackbar(
                                    message = "Usunięto: ${task.title}",
                                    actionLabel = "Cofnij",
                                    duration = SnackbarDuration.Short
                                )
                                if (result == SnackbarResult.ActionPerformed) {
                                    onRestoreTask(task)
                                }
                            }
                        }

                        val dismissState = rememberSwipeToDismissBoxState(
                            confirmValueChange = { value ->
                                if (value == SwipeToDismissBoxValue.EndToStart) {
                                    triggerDelete()
                                    true
                                } else {
                                    false
                                }
                            }
                        )

                        SwipeToDismissBox(
                            state = dismissState,
                            modifier = Modifier.animateItem(),
                            enableDismissFromStartToEnd = false,
                            enableDismissFromEndToStart = true,
                            backgroundContent = {
                                val bgColor by animateColorAsState(
                                    targetValue = if (dismissState.targetValue == SwipeToDismissBoxValue.EndToStart) {
                                        MaterialTheme.colorScheme.errorContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                    },
                                    label = "swipeDeleteBg"
                                )
                                val fgColor = if (dismissState.targetValue == SwipeToDismissBoxValue.EndToStart) {
                                    MaterialTheme.colorScheme.onErrorContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                                Surface(
                                    color = bgColor,
                                    shape = RoundedCornerShape(18.dp),
                                    modifier = Modifier.fillMaxSize()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(horizontal = 20.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.End
                                    ) {
                                        Text(
                                            text = "Usuń",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            color = fgColor
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Icon(
                                            imageVector = Icons.Outlined.DeleteOutline,
                                            contentDescription = "Usuń zadanie",
                                            tint = fgColor
                                        )
                                    }
                                }
                            }
                        ) {
                            TaskCard(
                                task = task,
                                onClick = { onEditTaskClick(task) },
                                onToggleComplete = {
                                    val updated = onToggleComplete(task)
                                    if (updated != null && !task.isCompleted && updated.isRecurring && !updated.isCompleted && updated.dueAtMillis != null) {
                                        scope.launch {
                                            val nextLabel = TimeFormatting.formatDueDate(updated.dueAtMillis)
                                            val message = if (updated.visibleStreakCount >= 2) {
                                                "Seria: ${updated.visibleStreakCount} • Następne powtórzenie: $nextLabel"
                                            } else {
                                                "Następne powtórzenie: $nextLabel"
                                            }
                                            val result = snackbarHostState.showSnackbar(
                                                message = message,
                                                actionLabel = "Cofnij",
                                                duration = SnackbarDuration.Short
                                            )
                                            if (result == SnackbarResult.ActionPerformed) {
                                                onUndoComplete(task)
                                            }
                                        }
                                    }
                                },
                                onToggleLiveUpdate = {
                                    val updated = onToggleLiveUpdate(task)
                                    scope.launch {
                                        val msg = when {
                                            updated?.liveUpdateEnabled == true && needsNotificationPermission ->
                                                "Włączono Live Update — nadaj uprawnienie powiadomień"
                                            updated?.liveUpdateEnabled == true ->
                                                "Włączono Live Update dla: ${task.title}"
                                            else ->
                                                "Wyłączono Live Update dla: ${task.title}"
                                        }
                                        snackbarHostState.showSnackbar(
                                            message = msg,
                                            duration = SnackbarDuration.Short
                                        )
                                    }
                                },
                                onDelete = triggerDelete
                            )
                        }
                    }
                }
            }
        }
    }

    if (uiState.isEditorOpen) {
        TaskEditorSheet(
            initialTask = uiState.editingTask,
            onDismiss = onDismissEditor,
            onSave = onSaveTask
        )
    }
}

@Composable
private fun PermissionBanner(
    title: String,
    description: String,
    actionLabel: String,
    onClick: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.NotificationsActive,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                )
            }
            TextButton(onClick = onClick) {
                Text(actionLabel, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TaskCard(
    task: TaskItem,
    onClick: () -> Unit,
    onToggleComplete: () -> Unit,
    onToggleLiveUpdate: () -> Unit,
    onDelete: () -> Unit
) {
    val contentAlpha = if (task.isCompleted) 0.58f else 1f
    val checkColor by animateColorAsState(
        targetValue = if (task.isCompleted) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.surface
        },
        label = "checkColor"
    )
    val checkBorder = if (task.isCompleted) {
        MaterialTheme.colorScheme.primary
    } else if (task.isOverdue) {
        MaterialTheme.colorScheme.error
    } else {
        MaterialTheme.colorScheme.outline
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (task.isCompleted) 0.dp else 1.5.dp),
        border = if (task.isOverdue) {
            BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f))
        } else {
            BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
        }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Surface(
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(26.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onToggleComplete),
                shape = CircleShape,
                color = checkColor,
                border = BorderStroke(2.dp, checkBorder)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (task.isCompleted) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = "Ukończono",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.width(12.dp))

            Column(
                modifier = Modifier
                    .weight(1f)
                    .alpha(contentAlpha),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = task.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    textDecoration = if (task.isCompleted) TextDecoration.LineThrough else TextDecoration.None,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                if (task.description.isNotBlank()) {
                    Text(
                        text = task.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (task.dueAtMillis != null) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val dueBg = when {
                            task.isCompleted -> MaterialTheme.colorScheme.surfaceVariant
                            task.isOverdue -> MaterialTheme.colorScheme.errorContainer
                            else -> MaterialTheme.colorScheme.surfaceVariant
                        }
                        val dueFg = when {
                            task.isCompleted -> MaterialTheme.colorScheme.onSurfaceVariant
                            task.isOverdue -> MaterialTheme.colorScheme.onErrorContainer
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }

                        Surface(
                            color = dueBg,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Schedule,
                                    contentDescription = null,
                                    tint = dueFg,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = TimeFormatting.formatDueDate(task.dueAtMillis),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = dueFg,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }

                        if (task.alarmEnabled) {
                            val alarmTime = task.dueAtMillis - task.reminderOffsetMinutes.toLong() * 60_000L
                            val isPast = alarmTime <= System.currentTimeMillis()
                            val alarmBg = if (!task.isCompleted && !isPast) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            }
                            val alarmFg = if (!task.isCompleted && !isPast) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }

                            Surface(
                                color = alarmBg,
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isPast && !task.isCompleted) {
                                            Icons.Outlined.AlarmOff
                                        } else {
                                            Icons.Outlined.Alarm
                                        },
                                        contentDescription = null,
                                        tint = alarmFg,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = "${TimeFormatting.formatTimeOnly(alarmTime)} (${TimeFormatting.formatOffsetShort(task.reminderOffsetMinutes)})",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = alarmFg,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }

                        if (task.isRecurring) {
                            Surface(
                                color = MaterialTheme.colorScheme.tertiaryContainer,
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Repeat,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = RecurrenceCalculator.formatRecurrenceShort(
                                            task.recurrenceType,
                                            task.recurrenceInterval,
                                            task.recurrenceDaysMask
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }

                        if (task.visibleStreakCount >= 2) {
                            val streakAccent = Color(0xFFE65100)
                            Surface(
                                color = streakAccent.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.LocalFireDepartment,
                                        contentDescription = "Seria powtórzeń",
                                        tint = streakAccent,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = "${task.visibleStreakCount}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = streakAccent,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
                if (!task.isCompleted) {
                    Spacer(Modifier.height(2.dp))
                    val liveBg by animateColorAsState(
                        targetValue = if (task.liveUpdateEnabled) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                        },
                        label = "liveBg"
                    )
                    val liveFg = if (task.liveUpdateEnabled) {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    Surface(
                        color = liveBg,
                        shape = RoundedCornerShape(10.dp),
                        border = if (task.liveUpdateEnabled) {
                            BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f))
                        } else null,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onToggleLiveUpdate)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Sensors,
                                contentDescription = null,
                                tint = liveFg,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = if (task.liveUpdateEnabled) {
                                    "Live Update włączony"
                                } else {
                                    "Ustaw jako Live Update"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (task.liveUpdateEnabled) FontWeight.SemiBold else FontWeight.Medium,
                                color = liveFg
                            )
                        }
                    }
                }
            }

            IconButton(
                onClick = onDelete,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = "Usuń zadanie",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun EmptyTasksState(
    filter: TaskFilter,
    onAddTaskClick: () -> Unit
) {
    val (title, subtitle) = when (filter) {
        TaskFilter.ALL -> "Twoja lista jest pusta" to "Dodaj pierwsze zadanie i ustaw alarm przypominający."
        TaskFilter.ACTIVE -> "Brak aktywnych zadań" to "Świetna robota! Wszystkie zadania zostały zakończone."
        TaskFilter.RECURRING -> "Brak zadań powtarzalnych" to "Ustaw powtarzanie (np. codziennie lub co tydzień) podczas tworzenia lub edycji zadania."
        TaskFilter.WITH_ALARM -> "Brak zadań z alarmem" to "Włącz alarm w zadaniu, aby dostać przypomnienie przed terminem."
        TaskFilter.LIVE -> "Brak zadań Live Update" to "Dotknij „Ustaw jako Live Update” przy zadaniu, aby pokazać je na pasku stanu i ekranie blokady."
        TaskFilter.COMPLETED -> "Brak ukończonych zadań" to "Zaznacz kółko przy zadaniu, gdy je wykonasz."
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Surface(
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
            shape = CircleShape,
            modifier = Modifier.size(76.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Outlined.TaskAlt,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(38.dp)
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (filter == TaskFilter.ALL || filter == TaskFilter.WITH_ALARM) {
            Spacer(Modifier.height(18.dp))
            TextButton(onClick = onAddTaskClick) {
                Icon(Icons.Filled.Add, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Dodaj zadanie")
            }
        }
    }
}
