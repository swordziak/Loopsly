package pl.zadania.alarm.data

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class RecurrenceType(val shortLabel: String, val longLabel: String) {
    NONE("Brak", "Nie powtarzaj"),
    DAILY("Codziennie", "Codziennie"),
    WEEKDAYS("Pon–pt", "Dni robocze (pon–pt)"),
    WEEKLY("Co tydzień", "Co tydzień"),
    MONTHLY("Co miesiąc", "Co miesiąc"),
    YEARLY("Co rok", "Co rok"),
    CUSTOM("Niestandardowe", "Niestandardowy cykl");

    companion object {
        fun fromNameSafe(raw: String?): RecurrenceType =
            entries.firstOrNull { it.name == raw } ?: NONE
    }
}

data class TaskItem(
    val id: Long = 0L,
    val title: String,
    val description: String = "",
    val dueAtMillis: Long? = null,
    val alarmEnabled: Boolean = false,
    val reminderOffsetMinutes: Int = 15,
    val liveUpdateEnabled: Boolean = false,
    val recurrenceType: RecurrenceType = RecurrenceType.NONE,
    val recurrenceInterval: Int = 1,
    val recurrenceDaysMask: Int = 0,
    val streakCount: Int = 0,
    val isCompleted: Boolean = false,
    val createdAtMillis: Long = System.currentTimeMillis()
) {
    val isRecurring: Boolean
        get() = recurrenceType != RecurrenceType.NONE

    /**
     * Streak displayed to the user — active starting from the 2nd completion,
     * and only for recurring tasks.
     */
    val visibleStreakCount: Int
        get() = if (isRecurring && streakCount >= 2) streakCount else 0

    /**
     * Exact timestamp when the reminder alarm should ring, or null if alarm is disabled or no deadline exists.
     */
    val alarmAtMillis: Long?
        get() = if (alarmEnabled && dueAtMillis != null && !isCompleted) {
            dueAtMillis - reminderOffsetMinutes.toLong() * 60_000L
        } else {
            null
        }

    val isOverdue: Boolean
        get() = !isCompleted && dueAtMillis != null && dueAtMillis < System.currentTimeMillis()

    val hasActiveFutureAlarm: Boolean
        get() = alarmAtMillis?.let { it > System.currentTimeMillis() } == true
}

object RecurrenceCalculator {
    const val WEEKDAYS_MASK: Int = (1 shl 0) or (1 shl 1) or (1 shl 2) or (1 shl 3) or (1 shl 4)

    fun dayBit(day: DayOfWeek): Int = 1 shl (day.value - 1)

    fun toggleDayInMask(mask: Int, day: DayOfWeek): Int = mask xor dayBit(day)

    fun isDaySelected(mask: Int, day: DayOfWeek): Boolean = (mask and dayBit(day)) != 0

    fun daysFromMask(mask: Int): List<DayOfWeek> =
        DayOfWeek.entries.filter { isDaySelected(mask, it) }

    fun dayShortPolish(day: DayOfWeek): String = when (day) {
        DayOfWeek.MONDAY -> "Pn"
        DayOfWeek.TUESDAY -> "Wt"
        DayOfWeek.WEDNESDAY -> "Śr"
        DayOfWeek.THURSDAY -> "Cz"
        DayOfWeek.FRIDAY -> "Pt"
        DayOfWeek.SATURDAY -> "So"
        DayOfWeek.SUNDAY -> "Nd"
    }

    fun dayAccusativePolish(day: DayOfWeek): String = when (day) {
        DayOfWeek.MONDAY -> "poniedziałek"
        DayOfWeek.TUESDAY -> "wtorek"
        DayOfWeek.WEDNESDAY -> "środę"
        DayOfWeek.THURSDAY -> "czwartek"
        DayOfWeek.FRIDAY -> "piątek"
        DayOfWeek.SATURDAY -> "sobotę"
        DayOfWeek.SUNDAY -> "niedzielę"
    }

    fun computeNextDueAtMillis(
        baseDueMillis: Long,
        type: RecurrenceType,
        interval: Int = 1,
        daysMask: Int = 0,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long {
        val safeInterval = interval.coerceAtLeast(1).toLong()
        var candidate = Instant.ofEpochMilli(baseDueMillis).atZone(zoneId)
        val nowZoned = Instant.ofEpochMilli(nowMillis).atZone(zoneId)

        if (type == RecurrenceType.CUSTOM && daysMask != 0) {
            return advanceToNextMatchingWeekday(candidate, nowZoned, daysMask, safeInterval)
        }
        if (type == RecurrenceType.WEEKLY && daysMask != 0) {
            return advanceToNextMatchingWeekday(candidate, nowZoned, daysMask, safeInterval)
        }

        var safety = 0
        do {
            candidate = when (type) {
                RecurrenceType.NONE -> return baseDueMillis
                RecurrenceType.DAILY -> candidate.plusDays(safeInterval)
                RecurrenceType.WEEKDAYS -> {
                    var next = candidate.plusDays(1)
                    while (next.dayOfWeek == DayOfWeek.SATURDAY || next.dayOfWeek == DayOfWeek.SUNDAY) {
                        next = next.plusDays(1)
                    }
                    next
                }
                RecurrenceType.WEEKLY -> candidate.plusWeeks(safeInterval)
                RecurrenceType.MONTHLY -> candidate.plusMonths(safeInterval)
                RecurrenceType.YEARLY -> candidate.plusYears(safeInterval)
                RecurrenceType.CUSTOM -> candidate.plusDays(safeInterval)
            }
            safety++
        } while (!candidate.isAfter(nowZoned) && safety < 500)

        return candidate.toInstant().toEpochMilli()
    }

    /**
     * Finds the next timestamp on or after (base + 1 day) that falls on a weekday in [daysMask],
     * skipping (weekInterval - 1) full weeks each time a Sunday -> Monday boundary is crossed.
     */
    private fun advanceToNextMatchingWeekday(
        base: java.time.ZonedDateTime,
        now: java.time.ZonedDateTime,
        daysMask: Int,
        weekInterval: Long
    ): Long {
        var candidate = base
        var safety = 0
        do {
            val prevDay = candidate.dayOfWeek
            candidate = candidate.plusDays(1)
            if (prevDay == DayOfWeek.SUNDAY && weekInterval > 1L) {
                candidate = candidate.plusWeeks(weekInterval - 1L)
            }
            safety++
        } while (
            (!isDaySelected(daysMask, candidate.dayOfWeek) || !candidate.isAfter(now)) &&
            safety < 2000
        )
        return candidate.toInstant().toEpochMilli()
    }

    fun formatRecurrencePolish(
        type: RecurrenceType,
        interval: Int,
        daysMask: Int = 0
    ): String {
        val safe = interval.coerceAtLeast(1)
        return when (type) {
            RecurrenceType.NONE -> "Nie powtarzaj"
            RecurrenceType.DAILY -> if (safe == 1) "Codziennie" else "Co $safe dni"
            RecurrenceType.WEEKDAYS -> "Dni robocze (pon–pt)"
            RecurrenceType.WEEKLY -> if (daysMask != 0) {
                formatCustomDaysPolish(safe, daysMask)
            } else if (safe == 1) {
                "Co tydzień"
            } else {
                "Co $safe tyg."
            }
            RecurrenceType.MONTHLY -> if (safe == 1) "Co miesiąc" else "Co $safe mies."
            RecurrenceType.YEARLY -> if (safe == 1) "Co rok" else "Co $safe lat"
            RecurrenceType.CUSTOM -> if (daysMask != 0) {
                formatCustomDaysPolish(safe, daysMask)
            } else if (safe == 1) {
                "Codziennie"
            } else {
                "Co $safe dni"
            }
        }
    }

    private fun formatCustomDaysPolish(interval: Int, daysMask: Int): String {
        val days = daysFromMask(daysMask)
        if (days.isEmpty()) return "Co tydzień"
        if (interval == 1 && daysMask == WEEKDAYS_MASK) return "Dni robocze (pon–pt)"
        if (interval == 1 && days.size == 1) {
            return "Co ${dayAccusativePolish(days.first())}"
        }
        val list = days.joinToString(", ") { dayShortPolish(it) }
        return if (interval == 1) "Co tydzień: $list" else "Co $interval tyg.: $list"
    }

    fun formatRecurrenceShort(
        type: RecurrenceType,
        interval: Int,
        daysMask: Int = 0
    ): String {
        val safe = interval.coerceAtLeast(1)
        return when (type) {
            RecurrenceType.NONE -> ""
            RecurrenceType.DAILY -> if (safe == 1) "Codziennie" else "Co ${safe}d"
            RecurrenceType.WEEKDAYS -> "Pon–pt"
            RecurrenceType.WEEKLY -> if (daysMask != 0) {
                formatCustomDaysShort(safe, daysMask)
            } else if (safe == 1) {
                "Co tydz."
            } else {
                "Co ${safe}t"
            }
            RecurrenceType.MONTHLY -> if (safe == 1) "Co mies." else "Co ${safe}m"
            RecurrenceType.YEARLY -> if (safe == 1) "Co rok" else "Co ${safe}l"
            RecurrenceType.CUSTOM -> if (daysMask != 0) {
                formatCustomDaysShort(safe, daysMask)
            } else if (safe == 1) {
                "Codziennie"
            } else {
                "Co ${safe}d"
            }
        }
    }

    private fun formatCustomDaysShort(interval: Int, daysMask: Int): String {
        val days = daysFromMask(daysMask)
        if (days.isEmpty()) return "Co tydz."
        if (interval == 1 && daysMask == WEEKDAYS_MASK) return "Pon–pt"
        if (interval == 1 && days.size == 1) {
            return "Co ${dayShortPolish(days.first())}"
        }
        val list = days.joinToString(",") { dayShortPolish(it) }
        return if (interval == 1) list else "Co ${interval}t: $list"
    }
}

enum class ReminderPreset(val minutes: Int, val shortLabel: String, val longLabel: String) {
    AT_TIME(0, "Na czas", "W momencie terminu"),
    MIN_5(5, "5 min", "5 min przed"),
    MIN_15(15, "15 min", "15 min przed"),
    MIN_30(30, "30 min", "30 min przed"),
    HOUR_1(60, "1 godz.", "1 godz. przed"),
    HOUR_2(120, "2 godz.", "2 godz. przed"),
    DAY_1(1440, "1 dzień", "1 dzień przed");

    companion object {
        fun findByMinutes(minutes: Int): ReminderPreset? =
            entries.firstOrNull { it.minutes == minutes }
    }
}

object TimeFormatting {
    private val polishLocale = Locale.forLanguageTag("pl-PL")
    private val timeFormatter = DateTimeFormatter.ofPattern("HH:mm", polishLocale)
    private val dayMonthTimeFormatter = DateTimeFormatter.ofPattern("d MMM, HH:mm", polishLocale)
    private val fullDateTimeFormatter = DateTimeFormatter.ofPattern("EEE, d MMM yyyy, HH:mm", polishLocale)
    private val shortWeekdayTimeFormatter = DateTimeFormatter.ofPattern("EEE, d MMM, HH:mm", polishLocale)

    fun formatOffsetPolish(minutes: Int): String {
        if (minutes <= 0) return "W momencie terminu"
        val days = minutes / 1440
        val remainingAfterDays = minutes % 1440
        val hours = remainingAfterDays / 60
        val mins = remainingAfterDays % 60

        val parts = buildList {
            if (days > 0) {
                add(if (days == 1) "1 dzień" else "$days dni")
            }
            if (hours > 0) {
                add("$hours godz.")
            }
            if (mins > 0) {
                add("$mins min")
            }
        }
        return "${parts.joinToString(" ")} przed"
    }

    fun formatOffsetShort(minutes: Int): String {
        if (minutes <= 0) return "na czas"
        val days = minutes / 1440
        val remainingAfterDays = minutes % 1440
        val hours = remainingAfterDays / 60
        val mins = remainingAfterDays % 60

        val parts = buildList {
            if (days > 0) add("${days}d")
            if (hours > 0) add("${hours}h")
            if (mins > 0) add("${mins}m")
        }
        return "-${parts.joinToString(" ")}"
    }

    fun formatDueDate(epochMillis: Long, zoneId: ZoneId = ZoneId.systemDefault()): String {
        val dateTime = Instant.ofEpochMilli(epochMillis).atZone(zoneId).toLocalDateTime()
        val today = LocalDate.now(zoneId)
        return when (dateTime.toLocalDate()) {
            today -> "Dziś, ${dateTime.format(timeFormatter)}"
            today.plusDays(1) -> "Jutro, ${dateTime.format(timeFormatter)}"
            today.minusDays(1) -> "Wczoraj, ${dateTime.format(timeFormatter)}"
            else -> dateTime.format(dayMonthTimeFormatter)
        }
    }

    fun formatFullDateTime(epochMillis: Long, zoneId: ZoneId = ZoneId.systemDefault()): String {
        val dateTime = Instant.ofEpochMilli(epochMillis).atZone(zoneId).toLocalDateTime()
        val currentYear = LocalDate.now(zoneId).year
        return if (dateTime.year == currentYear) {
            dateTime.format(shortWeekdayTimeFormatter)
        } else {
            dateTime.format(fullDateTimeFormatter)
        }
    }

    fun formatTimeOnly(epochMillis: Long, zoneId: ZoneId = ZoneId.systemDefault()): String {
        return Instant.ofEpochMilli(epochMillis).atZone(zoneId).toLocalTime().format(timeFormatter)
    }

    fun formatRelativeRemaining(targetMillis: Long, nowMillis: Long = System.currentTimeMillis()): String {
        val diffMinutes = ((targetMillis - nowMillis) / 60_000L).toInt()
        return when {
            diffMinutes < -1 -> "Po terminie (${formatDurationCompact(-diffMinutes)} temu)"
            diffMinutes in -1..0 -> "Termin właśnie teraz!"
            else -> "Za ${formatDurationCompact(diffMinutes)}"
        }
    }

    private fun formatDurationCompact(totalMinutes: Int): String {
        val days = totalMinutes / 1440
        val hours = (totalMinutes % 1440) / 60
        val mins = totalMinutes % 60
        return buildList {
            if (days > 0) add(if (days == 1) "1 dzień" else "$days dni")
            if (hours > 0) add("$hours godz.")
            if (mins > 0 || isEmpty()) add("$mins min")
        }.joinToString(" ")
    }
}
