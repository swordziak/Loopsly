package pl.zadania.alarm.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.IconButton
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import pl.zadania.alarm.data.RecurrenceCalculator
import pl.zadania.alarm.data.RecurrenceType
import pl.zadania.alarm.data.ReminderPreset
import pl.zadania.alarm.data.TaskItem
import pl.zadania.alarm.data.TimeFormatting
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

private enum class OffsetUnit(val label: String, val multiplierMinutes: Int) {
    MINUTES("min", 1),
    HOURS("godz.", 60),
    DAYS("dni", 1440)
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TaskEditorSheet(
    initialTask: TaskItem?,
    onDismiss: () -> Unit,
    onSave: (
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
    val zoneId = remember { ZoneId.systemDefault() }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val defaultDueDateTime = remember {
        LocalDateTime.now(zoneId).plusHours(2).withMinute(0).withSecond(0).withNano(0)
    }

    var title by remember(initialTask) { mutableStateOf(initialTask?.title.orEmpty()) }
    var description by remember(initialTask) { mutableStateOf(initialTask?.description.orEmpty()) }
    var hasDeadline by remember(initialTask) {
        mutableStateOf(if (initialTask != null) initialTask.dueAtMillis != null else true)
    }

    val initialDue = remember(initialTask) {
        initialTask?.dueAtMillis?.let {
            Instant.ofEpochMilli(it).atZone(zoneId).toLocalDateTime()
        } ?: defaultDueDateTime
    }

    var selectedDate by remember(initialTask) { mutableStateOf(initialDue.toLocalDate()) }
    var selectedTime by remember(initialTask) { mutableStateOf(initialDue.toLocalTime()) }
    var alarmEnabled by remember(initialTask) {
        mutableStateOf(initialTask?.alarmEnabled ?: true)
    }
    var liveUpdateEnabled by remember(initialTask) {
        mutableStateOf(initialTask?.liveUpdateEnabled ?: false)
    }
    var recurrenceType by remember(initialTask) {
        mutableStateOf(initialTask?.recurrenceType ?: RecurrenceType.NONE)
    }
    var recurrenceInterval by remember(initialTask) {
        mutableIntStateOf((initialTask?.recurrenceInterval ?: 1).coerceAtLeast(1))
    }
    var recurrenceDaysMask by remember(initialTask) {
        mutableIntStateOf(initialTask?.recurrenceDaysMask ?: 0)
    }
    var customByWeekdays by remember(initialTask) {
        mutableStateOf(
            if (initialTask?.recurrenceType == RecurrenceType.CUSTOM) {
                initialTask.recurrenceDaysMask != 0
            } else {
                true
            }
        )
    }
    var reminderOffsetMinutes by remember(initialTask) {
        mutableIntStateOf(initialTask?.reminderOffsetMinutes ?: ReminderPreset.MIN_15.minutes)
    }

    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    var showCustomOffsetDialog by remember { mutableStateOf(false) }
    var titleError by remember { mutableStateOf(false) }

    val dueAtMillis = remember(hasDeadline, selectedDate, selectedTime) {
        if (hasDeadline) {
            LocalDateTime.of(selectedDate, selectedTime).atZone(zoneId).toInstant().toEpochMilli()
        } else {
            null
        }
    }

    val alarmAtMillis = remember(dueAtMillis, alarmEnabled, reminderOffsetMinutes) {
        if (alarmEnabled && dueAtMillis != null) {
            dueAtMillis - reminderOffsetMinutes.toLong() * 60_000L
        } else {
            null
        }
    }

    val isCustomOffset = ReminderPreset.findByMinutes(reminderOffsetMinutes) == null
    val isAlarmInPast = alarmAtMillis != null && alarmAtMillis <= System.currentTimeMillis()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = if (initialTask == null) "Nowe zadanie" else "Edytuj zadanie",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold
            )

            OutlinedTextField(
                value = title,
                onValueChange = {
                    title = it
                    if (titleError && it.isNotBlank()) titleError = false
                },
                label = { Text("Nazwa zadania") },
                placeholder = { Text("np. Wysłać raport, Wizyta u lekarza") },
                isError = titleError,
                supportingText = if (titleError) {
                    { Text("Wpisz nazwę zadania") }
                } else null,
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text("Notatka (opcjonalnie)") },
                placeholder = { Text("Dodatkowe szczegóły...") },
                minLines = 2,
                maxLines = 4,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth()
            )

            HorizontalDivider()

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Termin wykonania",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "Ustaw datę i godzinę końca zadania",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = hasDeadline,
                    onCheckedChange = { enabled ->
                        hasDeadline = enabled
                        if (!enabled) {
                            alarmEnabled = false
                            recurrenceType = RecurrenceType.NONE
                        }
                    }
                )
            }

            AnimatedVisibility(visible = hasDeadline) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    // Quick deadline shortcuts
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        AssistChip(
                            onClick = {
                                val target = LocalDateTime.now(zoneId).plusHours(1).withSecond(0).withNano(0)
                                selectedDate = target.toLocalDate()
                                selectedTime = target.toLocalTime()
                            },
                            label = { Text("Za 1 godz.") }
                        )
                        AssistChip(
                            onClick = {
                                selectedDate = LocalDate.now(zoneId)
                                selectedTime = LocalTime.of(18, 0)
                            },
                            label = { Text("Dziś 18:00") }
                        )
                        AssistChip(
                            onClick = {
                                selectedDate = LocalDate.now(zoneId).plusDays(1)
                                selectedTime = LocalTime.of(9, 0)
                            },
                            label = { Text("Jutro 09:00") }
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { showDatePicker = true },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CalendarMonth,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "%02d.%02d.%d".format(
                                    selectedDate.dayOfMonth,
                                    selectedDate.monthValue,
                                    selectedDate.year
                                )
                            )
                        }
                        OutlinedButton(
                            onClick = { showTimePicker = true },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Schedule,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "%02d:%02d".format(selectedTime.hour, selectedTime.minute)
                            )
                        }
                    }

                    HorizontalDivider()

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Repeat,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Powtarzanie zadania",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            RecurrenceType.entries.forEach { type ->
                                FilterChip(
                                    selected = recurrenceType == type,
                                    onClick = {
                                        recurrenceType = type
                                        when (type) {
                                            RecurrenceType.NONE, RecurrenceType.WEEKDAYS -> {
                                                recurrenceInterval = 1
                                                recurrenceDaysMask = 0
                                            }
                                            RecurrenceType.CUSTOM -> {
                                                if (customByWeekdays && recurrenceDaysMask == 0) {
                                                    recurrenceDaysMask = RecurrenceCalculator.dayBit(selectedDate.dayOfWeek)
                                                }
                                            }
                                            else -> {
                                                recurrenceDaysMask = 0
                                            }
                                        }
                                    },
                                    label = { Text(type.shortLabel) }
                                )
                            }
                        }

                        AnimatedVisibility(visible = recurrenceType == RecurrenceType.CUSTOM) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    FilterChip(
                                        selected = customByWeekdays,
                                        onClick = {
                                            customByWeekdays = true
                                            if (recurrenceDaysMask == 0) {
                                                recurrenceDaysMask = RecurrenceCalculator.dayBit(selectedDate.dayOfWeek)
                                            }
                                        },
                                        label = { Text("Wybrane dni tygodnia") }
                                    )
                                    FilterChip(
                                        selected = !customByWeekdays,
                                        onClick = {
                                            customByWeekdays = false
                                            recurrenceDaysMask = 0
                                            if (recurrenceInterval < 2) recurrenceInterval = 2
                                        },
                                        label = { Text("Co X dni") }
                                    )
                                }

                                if (customByWeekdays) {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        DayOfWeek.entries.forEach { day ->
                                            val selected = RecurrenceCalculator.isDaySelected(recurrenceDaysMask, day)
                                            FilterChip(
                                                selected = selected,
                                                onClick = {
                                                    val nextMask = RecurrenceCalculator.toggleDayInMask(recurrenceDaysMask, day)
                                                    // Keep at least one weekday selected.
                                                    if (nextMask != 0) {
                                                        recurrenceDaysMask = nextMask
                                                    }
                                                },
                                                label = { Text(RecurrenceCalculator.dayShortPolish(day)) }
                                            )
                                        }
                                    }

                                    // Offer one-tap alignment when the selected deadline falls on another weekday.
                                    if (recurrenceDaysMask != 0 && !RecurrenceCalculator.isDaySelected(recurrenceDaysMask, selectedDate.dayOfWeek)) {
                                        val nextMatchingMillis = RecurrenceCalculator.computeNextDueAtMillis(
                                            baseDueMillis = LocalDateTime.of(selectedDate, selectedTime)
                                                .atZone(zoneId).toInstant().toEpochMilli(),
                                            type = RecurrenceType.CUSTOM,
                                            interval = 1,
                                            daysMask = recurrenceDaysMask,
                                            nowMillis = LocalDateTime.of(selectedDate, selectedTime)
                                                .atZone(zoneId).toInstant().toEpochMilli()
                                        )
                                        val nextMatchingDate = Instant.ofEpochMilli(nextMatchingMillis)
                                            .atZone(zoneId).toLocalDate()
                                        AssistChip(
                                            onClick = { selectedDate = nextMatchingDate },
                                            label = {
                                                Text(
                                                    "Przesuń termin na najbliższy ${RecurrenceCalculator.dayAccusativePolish(nextMatchingDate.dayOfWeek)} (${"%02d.%02d".format(nextMatchingDate.dayOfMonth, nextMatchingDate.monthValue)})"
                                                )
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        val supportsInterval = recurrenceType == RecurrenceType.DAILY ||
                            recurrenceType == RecurrenceType.WEEKLY ||
                            recurrenceType == RecurrenceType.MONTHLY ||
                            recurrenceType == RecurrenceType.YEARLY ||
                            recurrenceType == RecurrenceType.CUSTOM
                        AnimatedVisibility(visible = supportsInterval) {
                            val unitWord = when (recurrenceType) {
                                RecurrenceType.DAILY -> if (recurrenceInterval == 1) "dzień" else "dni"
                                RecurrenceType.WEEKLY -> if (recurrenceInterval == 1) "tydzień" else "tyg."
                                RecurrenceType.MONTHLY -> if (recurrenceInterval == 1) "miesiąc" else "mies."
                                RecurrenceType.YEARLY -> if (recurrenceInterval == 1) "rok" else "lat"
                                RecurrenceType.CUSTOM -> if (customByWeekdays) {
                                    if (recurrenceInterval == 1) "tydzień" else "tyg."
                                } else {
                                    if (recurrenceInterval == 1) "dzień" else "dni"
                                }
                                else -> ""
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "Powtarzaj co:",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                IconButton(
                                    onClick = { if (recurrenceInterval > 1) recurrenceInterval-- },
                                    enabled = recurrenceInterval > 1
                                ) {
                                    Icon(Icons.Outlined.Remove, contentDescription = "Mniej")
                                }
                                Text(
                                    text = "$recurrenceInterval $unitWord",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                IconButton(
                                    onClick = { if (recurrenceInterval < 365) recurrenceInterval++ }
                                ) {
                                    Icon(Icons.Outlined.Add, contentDescription = "Więcej")
                                }
                            }
                        }

                        AnimatedVisibility(visible = recurrenceType != RecurrenceType.NONE && dueAtMillis != null) {
                            val activeDaysMask = if (recurrenceType == RecurrenceType.CUSTOM && customByWeekdays) {
                                recurrenceDaysMask
                            } else {
                                0
                            }
                            val nextDue = dueAtMillis?.let {
                                RecurrenceCalculator.computeNextDueAtMillis(
                                    baseDueMillis = it,
                                    type = recurrenceType,
                                    interval = recurrenceInterval,
                                    daysMask = activeDaysMask
                                )
                            }
                            if (nextDue != null) {
                                Text(
                                    text = "${RecurrenceCalculator.formatRecurrencePolish(recurrenceType, recurrenceInterval, activeDaysMask)} • Po wykonaniu przejdzie na: ${TimeFormatting.formatFullDateTime(nextDue, zoneId)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        if (initialTask != null && initialTask.visibleStreakCount >= 2 && recurrenceType != RecurrenceType.NONE) {
                            val streakAccent = Color(0xFFE65100)
                            Surface(
                                color = streakAccent.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.LocalFireDepartment,
                                        contentDescription = null,
                                        tint = streakAccent,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "Aktualna seria wykonań: ${initialTask.visibleStreakCount}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = streakAccent,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider()

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Alarm przypominający",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "Wybierz, ile czasu przed końcem zadzwoni",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = alarmEnabled,
                            onCheckedChange = { alarmEnabled = it }
                        )
                    }

                    AnimatedVisibility(visible = alarmEnabled) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = "Kiedy ma zadzwonić alarm?",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                ReminderPreset.entries.forEach { preset ->
                                    FilterChip(
                                        selected = reminderOffsetMinutes == preset.minutes,
                                        onClick = { reminderOffsetMinutes = preset.minutes },
                                        label = { Text(preset.shortLabel) }
                                    )
                                }
                                FilterChip(
                                    selected = isCustomOffset,
                                    onClick = { showCustomOffsetDialog = true },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Outlined.Tune,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    label = {
                                        Text(
                                            if (isCustomOffset) {
                                                TimeFormatting.formatOffsetPolish(reminderOffsetMinutes)
                                            } else {
                                                "Własny czas..."
                                            }
                                        )
                                    }
                                )
                            }

                            if (alarmAtMillis != null) {
                                Surface(
                                    color = if (isAlarmInPast) {
                                        MaterialTheme.colorScheme.tertiaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.primaryContainer
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (isAlarmInPast) {
                                                Icons.Outlined.WarningAmber
                                            } else {
                                                Icons.Outlined.Alarm
                                            },
                                            contentDescription = null,
                                            tint = if (isAlarmInPast) {
                                                MaterialTheme.colorScheme.onTertiaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onPrimaryContainer
                                            }
                                        )
                                        Column {
                                            Text(
                                                text = if (isAlarmInPast) {
                                                    "Uwaga: ten czas alarmu już minął"
                                                } else {
                                                    "Alarm zadzwoni: ${TimeFormatting.formatFullDateTime(alarmAtMillis, zoneId)}"
                                                },
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Medium,
                                                color = if (isAlarmInPast) {
                                                    MaterialTheme.colorScheme.onTertiaryContainer
                                                } else {
                                                    MaterialTheme.colorScheme.onPrimaryContainer
                                                }
                                            )
                                            Text(
                                                text = if (isAlarmInPast) {
                                                    "Ustaw późniejszy termin lub krótsze wyprzedzenie, aby alarm się uruchomił."
                                                } else {
                                                    TimeFormatting.formatOffsetPolish(reminderOffsetMinutes)
                                                },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = if (isAlarmInPast) {
                                                    MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.85f)
                                                } else {
                                                    MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider()

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Live Update (na żywo)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "Promowane powiadomienie z paskiem postępu i odliczaniem na ekranie blokady (Android 16+)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = liveUpdateEnabled,
                    onCheckedChange = { liveUpdateEnabled = it }
                )
            }

            Spacer(Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Anuluj")
                }
                Button(
                    onClick = {
                        if (title.isBlank()) {
                            titleError = true
                            return@Button
                        }
                        val savedDaysMask = if (hasDeadline && recurrenceType == RecurrenceType.CUSTOM && customByWeekdays) {
                            recurrenceDaysMask
                        } else {
                            0
                        }
                        onSave(
                            initialTask?.id,
                            title,
                            description,
                            dueAtMillis,
                            alarmEnabled && dueAtMillis != null,
                            reminderOffsetMinutes,
                            liveUpdateEnabled,
                            if (hasDeadline) recurrenceType else RecurrenceType.NONE,
                            recurrenceInterval,
                            savedDaysMask
                        )
                    },
                    modifier = Modifier.weight(1.4f)
                ) {
                    Text(if (initialTask == null) "Dodaj zadanie" else "Zapisz zmiany")
                }
            }
        }
    }

    if (showDatePicker) {
        val initialUtcMillis = selectedDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialUtcMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            selectedDate = Instant.ofEpochMilli(millis)
                                .atZone(ZoneOffset.UTC)
                                .toLocalDate()
                        }
                        showDatePicker = false
                    }
                ) {
                    Text("OK")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("Anuluj")
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    if (showTimePicker) {
        val timePickerState = rememberTimePickerState(
            initialHour = selectedTime.hour,
            initialMinute = selectedTime.minute,
            is24Hour = true
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text("Wybierz godzinę terminu") },
            text = {
                TimePicker(state = timePickerState)
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        selectedTime = LocalTime.of(timePickerState.hour, timePickerState.minute)
                        showTimePicker = false
                    }
                ) {
                    Text("OK")
                }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) {
                    Text("Anuluj")
                }
            }
        )
    }

    if (showCustomOffsetDialog) {
        CustomOffsetDialog(
            initialMinutes = reminderOffsetMinutes,
            onDismiss = { showCustomOffsetDialog = false },
            onConfirm = { totalMinutes ->
                reminderOffsetMinutes = totalMinutes
                showCustomOffsetDialog = false
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CustomOffsetDialog(
    initialMinutes: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit
) {
    val initialUnitAndValue = remember(initialMinutes) {
        when {
            initialMinutes > 0 && initialMinutes % 1440 == 0 -> OffsetUnit.DAYS to (initialMinutes / 1440).toString()
            initialMinutes > 0 && initialMinutes % 60 == 0 -> OffsetUnit.HOURS to (initialMinutes / 60).toString()
            else -> OffsetUnit.MINUTES to initialMinutes.coerceAtLeast(1).toString()
        }
    }

    var selectedUnit by remember { mutableStateOf(initialUnitAndValue.first) }
    var valueText by remember { mutableStateOf(initialUnitAndValue.second) }
    val parsedValue = valueText.toIntOrNull()
    val isValid = parsedValue != null && parsedValue in 1..10080

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Własny czas przed terminem") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Ustaw, ile czasu przed końcem zadania ma zadzwonić alarm:",
                    style = MaterialTheme.typography.bodyMedium
                )
                OutlinedTextField(
                    value = valueText,
                    onValueChange = { input ->
                        valueText = input.filter { it.isDigit() }.take(5)
                    },
                    label = { Text("Liczba") },
                    singleLine = true,
                    isError = !isValid && valueText.isNotEmpty(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OffsetUnit.entries.forEach { unit ->
                        FilterChip(
                            selected = selectedUnit == unit,
                            onClick = { selectedUnit = unit },
                            label = { Text(unit.label) }
                        )
                    }
                }
                if (isValid) {
                    val totalMinutes = (parsedValue.toLong() * selectedUnit.multiplierMinutes)
                        .coerceAtMost(365L * 1440L)
                        .toInt()
                    Text(
                        text = "Alarm zadzwoni: ${TimeFormatting.formatOffsetPolish(totalMinutes)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = isValid,
                onClick = {
                    val total = ((parsedValue ?: return@TextButton).toLong() * selectedUnit.multiplierMinutes)
                        .coerceAtMost(365L * 1440L)
                        .toInt()
                    onConfirm(total)
                }
            ) {
                Text("Ustaw")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Anuluj")
            }
        }
    )
}
