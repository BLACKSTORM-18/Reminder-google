package com.example

import com.example.model.QuietBehavior
import com.example.model.RecurrenceEngine
import com.example.model.RecurrenceUnit
import com.example.model.ScheduleType
import com.example.model.SnoozeUnit
import com.example.model.UserPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class RecurrenceEngineTest {

    @Test
    fun dailyTaskDisallowsDaysAndMonthsSnooze() {
        val allowed = RecurrenceEngine.allowedSnoozeUnits(
            scheduleType = ScheduleType.RECURRING,
            recurrenceUnit = RecurrenceUnit.DAYS,
            recurrenceValue = 1
        )
        assertTrue(SnoozeUnit.MINUTES in allowed)
        assertTrue(SnoozeUnit.HOURS in allowed)
        assertFalse(SnoozeUnit.DAYS in allowed)
        assertFalse(SnoozeUnit.MONTHS in allowed)

        val (clampedVal, clampedUnit) = RecurrenceEngine.clampSnooze(
            scheduleType = ScheduleType.RECURRING,
            recurrenceValue = 1,
            recurrenceUnit = RecurrenceUnit.DAYS,
            snoozeValue = 2,
            snoozeUnit = SnoozeUnit.MONTHS
        )
        assertEquals(SnoozeUnit.HOURS, clampedUnit)
        assertEquals(2, clampedVal)
    }

    @Test
    fun fiveMinuteTaskClampsSnoozeStrictlyBelowFiveMinutes() {
        val (clampedVal, clampedUnit) = RecurrenceEngine.clampSnooze(
            scheduleType = ScheduleType.RECURRING,
            recurrenceValue = 5,
            recurrenceUnit = RecurrenceUnit.MINUTES,
            snoozeValue = 10,
            snoozeUnit = SnoozeUnit.MINUTES
        )
        assertEquals(SnoozeUnit.MINUTES, clampedUnit)
        assertEquals(4, clampedVal)
    }

    @Test
    fun quietHoursWrapAroundDefersToWakeTime() {
        val prefs = UserPreferences(
            quietHoursEnabled = true,
            quietStartMinutes = 23 * 60,
            quietEndMinutes = 7 * 60,
            quietBehavior = QuietBehavior.DEFER_TO_WAKE
        )
        val cal = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 16, 1, 30, 0)
            set(Calendar.MILLISECOND, 0)
        }
        assertTrue(RecurrenceEngine.isWithinQuietHours(cal.timeInMillis, prefs))
        val deferred = RecurrenceEngine.adjustForQuietHours(cal.timeInMillis, prefs)
        val outCal = Calendar.getInstance().apply { timeInMillis = deferred }
        assertEquals(7, outCal.get(Calendar.HOUR_OF_DAY))
        assertEquals(0, outCal.get(Calendar.MINUTE))
    }
}
