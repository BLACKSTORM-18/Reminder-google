package com.example.data.cloud

import androidx.annotation.Keep
import com.example.model.CompletionMode
import com.example.model.PersistenceMode
import com.example.model.QuietBehavior
import com.example.model.RecurrenceUnit
import com.example.model.ReminderTask
import com.example.model.ScheduleType
import com.example.model.SnoozeUnit
import com.example.model.SoundProfile
import com.example.model.StreakLog
import com.example.model.StreakLogStatus
import com.example.model.ThemeMode
import com.example.model.ToneSource
import com.example.model.UserPreferences
import com.example.model.enumOrDefault
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class FirestoreTaskDto(
    @DocumentId val id: String = "",
    val title: String = "",
    val notes: String? = null,
    val checkInUrl: String? = null,
    val templateId: String? = null,
    val scheduleType: String = ScheduleType.RECURRING.name,
    val recurrenceValue: Long = 1L,
    val recurrenceUnit: String = RecurrenceUnit.DAYS.name,
    val dailyTimeMinutes: Long = 540L,
    val nextTriggerAtMillis: Long = 0L,
    val lastTriggeredAtMillis: Long? = null,
    val active: Boolean = true,
    val completed: Boolean = false,
    val completionMode: String = CompletionMode.NAG_UNTIL_DONE.name,
    val persistenceMode: String = PersistenceMode.RE_NOTIFY.name,
    val snoozeValue: Long = 15L,
    val snoozeUnit: String = SnoozeUnit.MINUTES.name,
    val snoozeCount: Long = 0L,
    val soundProfile: String = SoundProfile.FIRST_SILENT_SNOOZE_LOUD.name,
    val toneSource: String = ToneSource.APP_CRISP_BELL.name,
    val customToneUri: String? = null,
    val customToneLabel: String? = null,
    val trackStreak: Boolean = true,
    val currentStreak: Long = 0L,
    val bestStreak: Long = 0L,
    val lastCompletedDayKey: String? = null,
    val freezesUsedThisMonth: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toDomain(): ReminderTask = ReminderTask(
        id = id,
        title = title,
        notes = notes,
        checkInUrl = checkInUrl,
        templateId = templateId,
        scheduleType = enumOrDefault(scheduleType, ScheduleType.RECURRING),
        recurrenceValue = recurrenceValue.toInt().coerceIn(1, 1000),
        recurrenceUnit = enumOrDefault(recurrenceUnit, RecurrenceUnit.DAYS),
        dailyTimeMinutes = dailyTimeMinutes.toInt().coerceIn(0, 1439),
        nextTriggerAtMillis = nextTriggerAtMillis.coerceAtLeast(0L),
        lastTriggeredAtMillis = lastTriggeredAtMillis,
        active = active,
        completed = completed,
        completionMode = enumOrDefault(completionMode, CompletionMode.NAG_UNTIL_DONE),
        persistenceMode = enumOrDefault(persistenceMode, PersistenceMode.RE_NOTIFY),
        snoozeValue = snoozeValue.toInt().coerceIn(1, 1000),
        snoozeUnit = enumOrDefault(snoozeUnit, SnoozeUnit.MINUTES),
        snoozeCount = snoozeCount.toInt().coerceAtLeast(0),
        soundProfile = enumOrDefault(soundProfile, SoundProfile.FIRST_SILENT_SNOOZE_LOUD),
        toneSource = enumOrDefault(toneSource, ToneSource.APP_CRISP_BELL),
        customToneUri = customToneUri,
        customToneLabel = customToneLabel,
        trackStreak = trackStreak,
        currentStreak = currentStreak.toInt().coerceAtLeast(0),
        bestStreak = bestStreak.toInt().coerceAtLeast(0),
        lastCompletedDayKey = lastCompletedDayKey,
        freezesUsedThisMonth = freezesUsedThisMonth.toInt().coerceAtLeast(0),
        createdAtMillis = createdAt?.toDate()?.time ?: System.currentTimeMillis(),
        updatedAtMillis = updatedAt?.toDate()?.time ?: System.currentTimeMillis()
    )
}

@Keep
@IgnoreExtraProperties
data class FirestorePreferencesDto(
    @DocumentId val id: String = "settings",
    val quietHoursEnabled: Boolean = false,
    val quietStartMinutes: Long = 1380L,
    val quietEndMinutes: Long = 420L,
    val quietBehavior: String = QuietBehavior.DEFER_TO_WAKE.name,
    val defaultSoundProfile: String = SoundProfile.FIRST_SILENT_SNOOZE_LOUD.name,
    val defaultPersistenceMode: String = PersistenceMode.RE_NOTIFY.name,
    val defaultToneSource: String = ToneSource.APP_CRISP_BELL.name,
    val defaultCustomToneUri: String? = null,
    val defaultCustomToneLabel: String? = null,
    val streakFreezeBalance: Long = 3L,
    val themeMode: String = ThemeMode.SYSTEM.name,
    val useDynamicColor: Boolean = false,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toDomain(): UserPreferences = UserPreferences(
        quietHoursEnabled = quietHoursEnabled,
        quietStartMinutes = quietStartMinutes.toInt().coerceIn(0, 1439),
        quietEndMinutes = quietEndMinutes.toInt().coerceIn(0, 1439),
        quietBehavior = enumOrDefault(quietBehavior, QuietBehavior.DEFER_TO_WAKE),
        defaultSoundProfile = enumOrDefault(defaultSoundProfile, SoundProfile.FIRST_SILENT_SNOOZE_LOUD),
        defaultPersistenceMode = enumOrDefault(defaultPersistenceMode, PersistenceMode.RE_NOTIFY),
        defaultToneSource = enumOrDefault(defaultToneSource, ToneSource.APP_CRISP_BELL),
        defaultCustomToneUri = defaultCustomToneUri,
        defaultCustomToneLabel = defaultCustomToneLabel,
        streakFreezeBalance = streakFreezeBalance.toInt().coerceIn(0, 99),
        themeMode = enumOrDefault(themeMode, ThemeMode.SYSTEM),
        useDynamicColor = useDynamicColor,
        updatedAtMillis = updatedAt?.toDate()?.time ?: System.currentTimeMillis()
    )
}

@Keep
@IgnoreExtraProperties
data class FirestoreStreakLogDto(
    @DocumentId val id: String = "",
    val taskId: String = "",
    val dayKey: String = "",
    val status: String = StreakLogStatus.COMPLETED.name,
    val note: String? = null,
    val timestampMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun toDomain(): StreakLog = StreakLog(
        id = id,
        taskId = taskId,
        dayKey = dayKey,
        status = enumOrDefault(status, StreakLogStatus.COMPLETED),
        note = note,
        timestampMillis = timestampMillis
    )
}

fun ReminderTask.toFirestoreMutableMap(): Map<String, Any> {
    val raw = mapOf(
        "title" to title.trim().take(120).ifEmpty { "Reminder" },
        "notes" to notes?.take(500),
        "checkInUrl" to checkInUrl?.take(500),
        "templateId" to templateId?.take(64),
        "scheduleType" to scheduleType.name,
        "recurrenceValue" to recurrenceValue.coerceIn(1, 1000).toLong(),
        "recurrenceUnit" to recurrenceUnit.name,
        "dailyTimeMinutes" to dailyTimeMinutes.coerceIn(0, 1439).toLong(),
        "nextTriggerAtMillis" to nextTriggerAtMillis.coerceAtLeast(0L),
        "lastTriggeredAtMillis" to lastTriggeredAtMillis?.coerceAtLeast(0L),
        "active" to active,
        "completed" to completed,
        "completionMode" to completionMode.name,
        "persistenceMode" to persistenceMode.name,
        "snoozeValue" to snoozeValue.coerceIn(1, 1000).toLong(),
        "snoozeUnit" to snoozeUnit.name,
        "snoozeCount" to snoozeCount.coerceIn(0, 100000).toLong(),
        "soundProfile" to soundProfile.name,
        "toneSource" to toneSource.name,
        "customToneUri" to customToneUri?.take(800),
        "customToneLabel" to customToneLabel?.take(150),
        "trackStreak" to trackStreak,
        "currentStreak" to currentStreak.coerceAtLeast(0).toLong(),
        "bestStreak" to bestStreak.coerceAtLeast(0).toLong(),
        "lastCompletedDayKey" to lastCompletedDayKey?.take(20),
        "freezesUsedThisMonth" to freezesUsedThisMonth.coerceIn(0, 100).toLong(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
    @Suppress("UNCHECKED_CAST")
    return raw.filterValues { it != null } as Map<String, Any>
}

fun ReminderTask.toFirestoreCreateMap(): Map<String, Any> =
    toFirestoreMutableMap() + ("createdAt" to FieldValue.serverTimestamp())

fun UserPreferences.toFirestoreMap(): Map<String, Any> {
    val raw = mapOf(
        "quietHoursEnabled" to quietHoursEnabled,
        "quietStartMinutes" to quietStartMinutes.coerceIn(0, 1439).toLong(),
        "quietEndMinutes" to quietEndMinutes.coerceIn(0, 1439).toLong(),
        "quietBehavior" to quietBehavior.name,
        "defaultSoundProfile" to defaultSoundProfile.name,
        "defaultPersistenceMode" to defaultPersistenceMode.name,
        "defaultToneSource" to defaultToneSource.name,
        "defaultCustomToneUri" to defaultCustomToneUri?.take(800),
        "defaultCustomToneLabel" to defaultCustomToneLabel?.take(150),
        "streakFreezeBalance" to streakFreezeBalance.coerceIn(0, 99).toLong(),
        "themeMode" to themeMode.name,
        "useDynamicColor" to useDynamicColor,
        "updatedAt" to FieldValue.serverTimestamp()
    )
    @Suppress("UNCHECKED_CAST")
    return raw.filterValues { it != null } as Map<String, Any>
}

fun StreakLog.toFirestoreCreateMap(): Map<String, Any> {
    val raw = mapOf(
        "taskId" to sanitizeDocId(taskId),
        "dayKey" to dayKey.take(20),
        "status" to status.name,
        "note" to note?.take(250),
        "timestampMillis" to timestampMillis.coerceAtLeast(0L),
        "createdAt" to FieldValue.serverTimestamp()
    )
    @Suppress("UNCHECKED_CAST")
    return raw.filterValues { it != null } as Map<String, Any>
}

fun sanitizeDocId(raw: String): String {
    val cleaned = raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(128)
    return cleaned.ifEmpty { "item_${System.currentTimeMillis()}" }
}
