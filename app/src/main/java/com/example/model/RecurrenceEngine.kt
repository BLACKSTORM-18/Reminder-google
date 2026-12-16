package com.example.model

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.max

object RecurrenceEngine {

    private const val MINUTE_MS = 60_000L
    private const val HOUR_MS = 3_600_000L
    private const val DAY_MS = 86_400_000L
    private const val WEEK_MS = 7 * DAY_MS
    private const val MONTH_MS = 30 * DAY_MS
    private const val YEAR_MS = 365 * DAY_MS

    fun recurrenceIntervalMillis(value: Int, unit: RecurrenceUnit): Long {
        val safeVal = max(1, value).toLong()
        return when (unit) {
            RecurrenceUnit.MINUTES -> safeVal * MINUTE_MS
            RecurrenceUnit.HOURS -> safeVal * HOUR_MS
            RecurrenceUnit.DAYS -> safeVal * DAY_MS
            RecurrenceUnit.WEEKS -> safeVal * WEEK_MS
            RecurrenceUnit.MONTHS -> safeVal * MONTH_MS
            RecurrenceUnit.YEARS -> safeVal * YEAR_MS
        }
    }

    fun snoozeDurationMillis(value: Int, unit: SnoozeUnit): Long {
        val safeVal = max(1, value).toLong()
        return when (unit) {
            SnoozeUnit.MINUTES -> safeVal * MINUTE_MS
            SnoozeUnit.HOURS -> safeVal * HOUR_MS
            SnoozeUnit.DAYS -> safeVal * DAY_MS
            SnoozeUnit.WEEKS -> safeVal * WEEK_MS
            SnoozeUnit.MONTHS -> safeVal * MONTH_MS
        }
    }

    /**
     * Restricts snooze units so that a recurring task can never snooze for longer than
     * (or equal to) its own recurrence cycle. For example, a daily task cannot snooze for days or months.
     */
    fun allowedSnoozeUnits(
        scheduleType: ScheduleType,
        recurrenceUnit: RecurrenceUnit,
        recurrenceValue: Int
    ): List<SnoozeUnit> {
        if (scheduleType == ScheduleType.ONE_TIME) {
            return SnoozeUnit.entries.toList()
        }
        val cycleMs = recurrenceIntervalMillis(recurrenceValue, recurrenceUnit)
        return SnoozeUnit.entries.filter { unit ->
            val minStepMs = snoozeDurationMillis(1, unit)
            minStepMs < cycleMs
        }.ifEmpty { listOf(SnoozeUnit.MINUTES) }
    }

    fun maxSnoozeValueForUnit(
        scheduleType: ScheduleType,
        recurrenceUnit: RecurrenceUnit,
        recurrenceValue: Int,
        snoozeUnit: SnoozeUnit
    ): Int {
        if (scheduleType == ScheduleType.ONE_TIME) {
            return when (snoozeUnit) {
                SnoozeUnit.MINUTES -> 240
                SnoozeUnit.HOURS -> 72
                SnoozeUnit.DAYS -> 90
                SnoozeUnit.WEEKS -> 26
                SnoozeUnit.MONTHS -> 12
            }
        }
        val cycleMs = recurrenceIntervalMillis(recurrenceValue, recurrenceUnit)
        val unitMs = snoozeDurationMillis(1, snoozeUnit)
        val strictlyLessMax = ((cycleMs - 1L) / unitMs).toInt()
        return strictlyLessMax.coerceIn(1, 360)
    }

    fun clampSnooze(
        scheduleType: ScheduleType,
        recurrenceValue: Int,
        recurrenceUnit: RecurrenceUnit,
        snoozeValue: Int,
        snoozeUnit: SnoozeUnit
    ): Pair<Int, SnoozeUnit> {
        val allowed = allowedSnoozeUnits(scheduleType, recurrenceUnit, recurrenceValue)
        val resolvedUnit = if (snoozeUnit in allowed) snoozeUnit else allowed.last()
        val maxVal = maxSnoozeValueForUnit(scheduleType, recurrenceUnit, recurrenceValue, resolvedUnit)
        return snoozeValue.coerceIn(1, maxVal) to resolvedUnit
    }

    fun computeInitialTriggerMillis(
        scheduleType: ScheduleType,
        recurrenceValue: Int,
        recurrenceUnit: RecurrenceUnit,
        dailyTimeMinutes: Int,
        nowMillis: Long = System.currentTimeMillis()
    ): Long {
        if (scheduleType == ScheduleType.ONE_TIME) {
            val cal = Calendar.getInstance().apply {
                timeInMillis = nowMillis
                set(Calendar.HOUR_OF_DAY, (dailyTimeMinutes / 60).coerceIn(0, 23))
                set(Calendar.MINUTE, (dailyTimeMinutes % 60).coerceIn(0, 59))
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
                if (timeInMillis <= nowMillis) {
                    add(Calendar.DAY_OF_YEAR, 1)
                }
            }
            return cal.timeInMillis
        }

        return when (recurrenceUnit) {
            RecurrenceUnit.MINUTES -> nowMillis + max(1, recurrenceValue) * MINUTE_MS
            RecurrenceUnit.HOURS -> nowMillis + max(1, recurrenceValue) * HOUR_MS
            RecurrenceUnit.DAYS,
            RecurrenceUnit.WEEKS,
            RecurrenceUnit.MONTHS,
            RecurrenceUnit.YEARS -> {
                val cal = Calendar.getInstance().apply {
                    timeInMillis = nowMillis
                    set(Calendar.HOUR_OF_DAY, (dailyTimeMinutes / 60).coerceIn(0, 23))
                    set(Calendar.MINUTE, (dailyTimeMinutes % 60).coerceIn(0, 59))
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                    if (timeInMillis <= nowMillis) {
                        addCalendarCycle(this, recurrenceValue, recurrenceUnit)
                    }
                }
                cal.timeInMillis
            }
        }
    }

    fun computeNextOccurrenceMillis(
        task: ReminderTask,
        fromMillis: Long = System.currentTimeMillis()
    ): Long {
        val safeVal = max(1, task.recurrenceValue)
        return when (task.recurrenceUnit) {
            RecurrenceUnit.MINUTES -> fromMillis + safeVal * MINUTE_MS
            RecurrenceUnit.HOURS -> fromMillis + safeVal * HOUR_MS
            RecurrenceUnit.DAYS,
            RecurrenceUnit.WEEKS,
            RecurrenceUnit.MONTHS,
            RecurrenceUnit.YEARS -> {
                val cal = Calendar.getInstance().apply {
                    timeInMillis = max(fromMillis, task.nextTriggerAtMillis)
                    set(Calendar.HOUR_OF_DAY, (task.dailyTimeMinutes / 60).coerceIn(0, 23))
                    set(Calendar.MINUTE, (task.dailyTimeMinutes % 60).coerceIn(0, 59))
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                    while (timeInMillis <= fromMillis) {
                        addCalendarCycle(this, safeVal, task.recurrenceUnit)
                    }
                }
                cal.timeInMillis
            }
        }
    }

    private fun addCalendarCycle(cal: Calendar, value: Int, unit: RecurrenceUnit) {
        when (unit) {
            RecurrenceUnit.DAYS -> cal.add(Calendar.DAY_OF_YEAR, value)
            RecurrenceUnit.WEEKS -> cal.add(Calendar.WEEK_OF_YEAR, value)
            RecurrenceUnit.MONTHS -> cal.add(Calendar.MONTH, value)
            RecurrenceUnit.YEARS -> cal.add(Calendar.YEAR, value)
            else -> cal.add(Calendar.DAY_OF_YEAR, value)
        }
    }

    fun isWithinQuietHours(timeMillis: Long, prefs: UserPreferences): Boolean {
        if (!prefs.quietHoursEnabled) return false
        val cal = Calendar.getInstance().apply { timeInMillis = timeMillis }
        val minuteOfDay = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        val start = prefs.quietStartMinutes
        val end = prefs.quietEndMinutes
        if (start == end) return false
        return if (start < end) {
            minuteOfDay in start until end
        } else {
            minuteOfDay >= start || minuteOfDay < end
        }
    }

    fun adjustForQuietHours(triggerAtMillis: Long, prefs: UserPreferences): Long {
        if (!prefs.quietHoursEnabled || prefs.quietBehavior != QuietBehavior.DEFER_TO_WAKE) {
            return triggerAtMillis
        }
        if (!isWithinQuietHours(triggerAtMillis, prefs)) {
            return triggerAtMillis
        }
        val cal = Calendar.getInstance().apply {
            timeInMillis = triggerAtMillis
            val currentMin = get(Calendar.HOUR_OF_DAY) * 60 + get(Calendar.MINUTE)
            val endHour = (prefs.quietEndMinutes / 60).coerceIn(0, 23)
            val endMin = (prefs.quietEndMinutes % 60).coerceIn(0, 59)
            if (prefs.quietStartMinutes > prefs.quietEndMinutes && currentMin >= prefs.quietStartMinutes) {
                add(Calendar.DAY_OF_YEAR, 1)
            }
            set(Calendar.HOUR_OF_DAY, endHour)
            set(Calendar.MINUTE, endMin)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    fun dayKeyForMillis(millis: Long): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        return fmt.format(Date(millis))
    }

    fun previousDayKey(dayKey: String): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val date = runCatching { fmt.parse(dayKey) }.getOrNull() ?: return dayKey
        val cal = Calendar.getInstance().apply {
            time = date
            add(Calendar.DAY_OF_YEAR, -1)
        }
        return fmt.format(cal.time)
    }

    fun daysBetweenDayKeys(olderKey: String?, newerKey: String): Int {
        if (olderKey.isNullOrBlank()) return Int.MAX_VALUE
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val older = runCatching { fmt.parse(olderKey) }.getOrNull() ?: return Int.MAX_VALUE
        val newer = runCatching { fmt.parse(newerKey) }.getOrNull() ?: return Int.MAX_VALUE
        val diff = newer.time - older.time
        return TimeUnit.MILLISECONDS.toDays(diff).toInt()
    }

    fun lastNDaysKeys(days: Int, nowMillis: Long = System.currentTimeMillis()): List<String> {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val result = mutableListOf<String>()
        cal.add(Calendar.DAY_OF_YEAR, -(days - 1))
        repeat(days) {
            result += fmt.format(cal.time)
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        return result
    }

    fun formatMinutesOfDay(minutes: Int): String {
        val h24 = (minutes / 60).coerceIn(0, 23)
        val m = (minutes % 60).coerceIn(0, 59)
        val amPm = if (h24 < 12) "AM" else "PM"
        val h12 = when {
            h24 == 0 -> 12
            h24 > 12 -> h24 - 12
            else -> h24
        }
        return String.format(Locale.US, "%d:%02d %s", h12, m, amPm)
    }

    fun formatRecurrenceSummary(task: ReminderTask): String {
        return if (task.scheduleType == ScheduleType.ONE_TIME) {
            "One-Time"
        } else {
            val unitText = if (task.recurrenceValue == 1) {
                when (task.recurrenceUnit) {
                    RecurrenceUnit.MINUTES -> "Every min"
                    RecurrenceUnit.HOURS -> "Hourly"
                    RecurrenceUnit.DAYS -> "Daily ${formatMinutesOfDay(task.dailyTimeMinutes)}"
                    RecurrenceUnit.WEEKS -> "Weekly"
                    RecurrenceUnit.MONTHS -> "Monthly"
                    RecurrenceUnit.YEARS -> "Yearly"
                }
            } else {
                "Every ${task.recurrenceValue}${task.recurrenceUnit.shortLabel}"
            }
            unitText
        }
    }
}
