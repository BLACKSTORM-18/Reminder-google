package com.example.model

import java.util.UUID

enum class ScheduleType(val label: String) {
    ONE_TIME("One-Time"),
    RECURRING("Recurring")
}

enum class RecurrenceUnit(val label: String, val shortLabel: String) {
    MINUTES("Minutes", "m"),
    HOURS("Hours", "h"),
    DAYS("Days", "d"),
    WEEKS("Weeks", "w"),
    MONTHS("Months", "mo"),
    YEARS("Years", "y")
}

enum class CompletionMode(val label: String, val description: String) {
    SINGLE_DISMISS("Single Dismiss", "Swiping away or tapping Done completes this occurrence"),
    NAG_UNTIL_DONE("Nag Until Done", "Keeps snoozing forever until you explicitly tap Done")
}

enum class PersistenceMode(val label: String, val description: String) {
    RE_NOTIFY("Re-notify at interval", "Swiping or snoozing queues the next ping at your snooze interval"),
    ESCALATE_ALARM("Escalate soft → loud", "Starts gentle, then upgrades to high-priority alarm sound on snoozes"),
    STICKY_ONGOING("Sticky ongoing", "Pins the alert in your shade until you tap Done")
}

enum class SnoozeUnit(val label: String, val shortLabel: String) {
    MINUTES("Minutes", "m"),
    HOURS("Hours", "h"),
    DAYS("Days", "d"),
    WEEKS("Weeks", "w"),
    MONTHS("Months", "mo")
}

enum class SoundProfile(
    val label: String,
    val firstLoud: Boolean,
    val snoozeLoud: Boolean
) {
    BOTH_SILENT("Both Silent", false, false),
    FIRST_SILENT_SNOOZE_LOUD("First Silent, Snooze Loud", false, true),
    FIRST_LOUD_SNOOZE_SILENT("First Loud, Snooze Silent", true, false),
    BOTH_LOUD("Both Loud", true, true)
}

enum class ToneSource(val label: String) {
    SYSTEM_DEFAULT("System Notification"),
    SYSTEM_ALARM("System Alarm"),
    APP_SOFT_CHIME("Soft Chime"),
    APP_CRISP_BELL("Crisp Bell"),
    APP_URGENT_PULSE("Urgent Pulse"),
    CUSTOM_AUDIO_URI("Custom Device Audio")
}

enum class QuietBehavior(val label: String, val description: String) {
    DEFER_TO_WAKE("Defer until wake-up", "Pings during quiet hours wait until your wake-up time"),
    SILENT_ONLY("Deliver silently", "Post quietly without sound during quiet hours")
}

enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark")
}

enum class StreakLogStatus {
    COMPLETED,
    RECOVERED_FREEZE
}

enum class AccountMode {
    UNSET,
    OFFLINE,
    SIGNED_IN
}

enum class ImportMode {
    MERGE,
    REPLACE
}

inline fun <reified T : Enum<T>> enumOrDefault(raw: String?, default: T): T {
    if (raw.isNullOrBlank()) return default
    return enumValues<T>().firstOrNull { it.name == raw } ?: default
}

data class ReminderTask(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "",
    val notes: String? = null,
    val checkInUrl: String? = null,
    val templateId: String? = null,
    val scheduleType: ScheduleType = ScheduleType.RECURRING,
    val recurrenceValue: Int = 1,
    val recurrenceUnit: RecurrenceUnit = RecurrenceUnit.DAYS,
    val dailyTimeMinutes: Int = 9 * 60,
    val nextTriggerAtMillis: Long = System.currentTimeMillis() + 60_000L,
    val lastTriggeredAtMillis: Long? = null,
    val active: Boolean = true,
    val completed: Boolean = false,
    val completionMode: CompletionMode = CompletionMode.NAG_UNTIL_DONE,
    val persistenceMode: PersistenceMode = PersistenceMode.RE_NOTIFY,
    val snoozeValue: Int = 15,
    val snoozeUnit: SnoozeUnit = SnoozeUnit.MINUTES,
    val snoozeCount: Int = 0,
    val soundProfile: SoundProfile = SoundProfile.FIRST_SILENT_SNOOZE_LOUD,
    val toneSource: ToneSource = ToneSource.APP_CRISP_BELL,
    val customToneUri: String? = null,
    val customToneLabel: String? = null,
    val trackStreak: Boolean = true,
    val currentStreak: Int = 0,
    val bestStreak: Int = 0,
    val lastCompletedDayKey: String? = null,
    val freezesUsedThisMonth: Int = 0,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)

data class UserPreferences(
    val quietHoursEnabled: Boolean = false,
    val quietStartMinutes: Int = 23 * 60,
    val quietEndMinutes: Int = 7 * 60,
    val quietBehavior: QuietBehavior = QuietBehavior.DEFER_TO_WAKE,
    val defaultSoundProfile: SoundProfile = SoundProfile.FIRST_SILENT_SNOOZE_LOUD,
    val defaultPersistenceMode: PersistenceMode = PersistenceMode.RE_NOTIFY,
    val defaultToneSource: ToneSource = ToneSource.APP_CRISP_BELL,
    val defaultCustomToneUri: String? = null,
    val defaultCustomToneLabel: String? = null,
    val streakFreezeBalance: Int = 3,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val useDynamicColor: Boolean = false,
    val updatedAtMillis: Long = System.currentTimeMillis()
)

data class StreakLog(
    val id: String = UUID.randomUUID().toString(),
    val taskId: String = "",
    val dayKey: String = "",
    val status: StreakLogStatus = StreakLogStatus.COMPLETED,
    val note: String? = null,
    val timestampMillis: Long = System.currentTimeMillis()
)

data class SmartTemplate(
    val id: String,
    val title: String,
    val subtitle: String,
    val defaultUrl: String?,
    val scheduleType: ScheduleType,
    val recurrenceValue: Int,
    val recurrenceUnit: RecurrenceUnit,
    val dailyTimeMinutes: Int,
    val completionMode: CompletionMode,
    val persistenceMode: PersistenceMode,
    val snoozeValue: Int,
    val snoozeUnit: SnoozeUnit,
    val soundProfile: SoundProfile,
    val toneSource: ToneSource,
    val trackStreak: Boolean
)

data class BackupEnvelope(
    val schemaVersion: Int = 1,
    val exportedAtMillis: Long = System.currentTimeMillis(),
    val sourceMode: String = "OFFLINE",
    val tasks: List<ReminderTask> = emptyList(),
    val preferences: UserPreferences = UserPreferences(),
    val streakLogs: List<StreakLog> = emptyList()
)

data class ImportPreview(
    val envelope: BackupEnvelope,
    val taskCount: Int,
    val streakLogCount: Int,
    val customToneUriWarnings: Int
)

object SmartTemplates {
    val all: List<SmartTemplate> = listOf(
        SmartTemplate(
            id = "daily_checkin",
            title = "Daily Site Check-In",
            subtitle = "Every day • Nag until Done • Direct link",
            defaultUrl = "https://",
            scheduleType = ScheduleType.RECURRING,
            recurrenceValue = 1,
            recurrenceUnit = RecurrenceUnit.DAYS,
            dailyTimeMinutes = 9 * 60,
            completionMode = CompletionMode.NAG_UNTIL_DONE,
            persistenceMode = PersistenceMode.ESCALATE_ALARM,
            snoozeValue = 15,
            snoozeUnit = SnoozeUnit.MINUTES,
            soundProfile = SoundProfile.FIRST_SILENT_SNOOZE_LOUD,
            toneSource = ToneSource.APP_CRISP_BELL,
            trackStreak = true
        ),
        SmartTemplate(
            id = "five_min_loop",
            title = "5-Min Focus Reset",
            subtitle = "Every 5 mins • 2m snooze • Gentle chime",
            defaultUrl = null,
            scheduleType = ScheduleType.RECURRING,
            recurrenceValue = 5,
            recurrenceUnit = RecurrenceUnit.MINUTES,
            dailyTimeMinutes = 9 * 60,
            completionMode = CompletionMode.NAG_UNTIL_DONE,
            persistenceMode = PersistenceMode.RE_NOTIFY,
            snoozeValue = 2,
            snoozeUnit = SnoozeUnit.MINUTES,
            soundProfile = SoundProfile.BOTH_LOUD,
            toneSource = ToneSource.APP_SOFT_CHIME,
            trackStreak = false
        ),
        SmartTemplate(
            id = "hourly_hydration",
            title = "Hourly Hydration",
            subtitle = "Every 1 hour • 10m snooze • Sticky badge",
            defaultUrl = null,
            scheduleType = ScheduleType.RECURRING,
            recurrenceValue = 1,
            recurrenceUnit = RecurrenceUnit.HOURS,
            dailyTimeMinutes = 9 * 60,
            completionMode = CompletionMode.NAG_UNTIL_DONE,
            persistenceMode = PersistenceMode.STICKY_ONGOING,
            snoozeValue = 10,
            snoozeUnit = SnoozeUnit.MINUTES,
            soundProfile = SoundProfile.FIRST_SILENT_SNOOZE_LOUD,
            toneSource = ToneSource.APP_SOFT_CHIME,
            trackStreak = true
        ),
        SmartTemplate(
            id = "monthly_bill",
            title = "Monthly Bill / Subscription",
            subtitle = "Every month • 1d snooze • Urgent pulse",
            defaultUrl = "https://",
            scheduleType = ScheduleType.RECURRING,
            recurrenceValue = 1,
            recurrenceUnit = RecurrenceUnit.MONTHS,
            dailyTimeMinutes = 10 * 60,
            completionMode = CompletionMode.NAG_UNTIL_DONE,
            persistenceMode = PersistenceMode.ESCALATE_ALARM,
            snoozeValue = 1,
            snoozeUnit = SnoozeUnit.DAYS,
            soundProfile = SoundProfile.BOTH_LOUD,
            toneSource = ToneSource.APP_URGENT_PULSE,
            trackStreak = true
        )
    )
}
