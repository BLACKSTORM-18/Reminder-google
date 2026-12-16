package com.example.data

import android.content.Context
import android.net.Uri
import com.example.model.BackupEnvelope
import com.example.model.CompletionMode
import com.example.model.ImportPreview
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
import org.json.JSONArray
import org.json.JSONObject

object BackupJsonCodec {

    fun encode(envelope: BackupEnvelope): String {
        val root = JSONObject().apply {
            put("schemaVersion", envelope.schemaVersion)
            put("exportedAtMillis", envelope.exportedAtMillis)
            put("sourceMode", envelope.sourceMode)
            put("preferences", encodePreferences(envelope.preferences))
            put("tasks", JSONArray().apply {
                envelope.tasks.forEach { put(encodeTask(it)) }
            })
            put("streakLogs", JSONArray().apply {
                envelope.streakLogs.forEach { put(encodeStreakLog(it)) }
            })
        }
        return root.toString(2)
    }

    fun decodeAndValidate(context: Context, jsonText: String): Result<ImportPreview> {
        return try {
            val root = JSONObject(jsonText)
            val version = root.optInt("schemaVersion", -1)
            require(version == 1) { "Unsupported backup schema version ($version)." }

            var toneWarnings = 0
            val rawPrefs = root.optJSONObject("preferences")?.let { decodePreferences(it) } ?: UserPreferences()
            val sanitizedPrefs = if (rawPrefs.defaultToneSource == ToneSource.CUSTOM_AUDIO_URI &&
                !isUriReadable(context, rawPrefs.defaultCustomToneUri)
            ) {
                toneWarnings++
                rawPrefs.copy(
                    defaultToneSource = ToneSource.APP_CRISP_BELL,
                    defaultCustomToneUri = null,
                    defaultCustomToneLabel = null
                )
            } else {
                rawPrefs
            }

            val tasksArr = root.optJSONArray("tasks") ?: JSONArray()
            val tasks = buildList {
                for (i in 0 until tasksArr.length()) {
                    val obj = tasksArr.optJSONObject(i) ?: continue
                    val rawTask = decodeTask(obj)
                    if (rawTask.toneSource == ToneSource.CUSTOM_AUDIO_URI &&
                        !isUriReadable(context, rawTask.customToneUri)
                    ) {
                        toneWarnings++
                        add(
                            rawTask.copy(
                                toneSource = ToneSource.APP_CRISP_BELL,
                                customToneUri = null,
                                customToneLabel = null
                            )
                        )
                    } else {
                        add(rawTask)
                    }
                }
            }

            val logsArr = root.optJSONArray("streakLogs") ?: JSONArray()
            val logs = buildList {
                for (i in 0 until logsArr.length()) {
                    val obj = logsArr.optJSONObject(i) ?: continue
                    add(decodeStreakLog(obj))
                }
            }

            val envelope = BackupEnvelope(
                schemaVersion = 1,
                exportedAtMillis = root.optLong("exportedAtMillis", System.currentTimeMillis()),
                sourceMode = root.optString("sourceMode", "OFFLINE"),
                tasks = tasks,
                preferences = sanitizedPrefs,
                streakLogs = logs
            )
            Result.success(
                ImportPreview(
                    envelope = envelope,
                    taskCount = tasks.size,
                    streakLogCount = logs.size,
                    customToneUriWarnings = toneWarnings
                )
            )
        } catch (e: Exception) {
            Result.failure(IllegalArgumentException("Invalid backup file: ${e.message}"))
        }
    }

    private fun isUriReadable(context: Context, uriStr: String?): Boolean {
        if (uriStr.isNullOrBlank()) return false
        return runCatching {
            val uri = Uri.parse(uriStr)
            context.contentResolver.openInputStream(uri)?.use { true } ?: false
        }.getOrDefault(false)
    }

    private fun encodeTask(task: ReminderTask): JSONObject = JSONObject().apply {
        put("id", task.id)
        put("title", task.title)
        task.notes?.let { put("notes", it) }
        task.checkInUrl?.let { put("checkInUrl", it) }
        task.templateId?.let { put("templateId", it) }
        put("scheduleType", task.scheduleType.name)
        put("recurrenceValue", task.recurrenceValue)
        put("recurrenceUnit", task.recurrenceUnit.name)
        put("dailyTimeMinutes", task.dailyTimeMinutes)
        put("nextTriggerAtMillis", task.nextTriggerAtMillis)
        task.lastTriggeredAtMillis?.let { put("lastTriggeredAtMillis", it) }
        put("active", task.active)
        put("completed", task.completed)
        put("completionMode", task.completionMode.name)
        put("persistenceMode", task.persistenceMode.name)
        put("snoozeValue", task.snoozeValue)
        put("snoozeUnit", task.snoozeUnit.name)
        put("snoozeCount", task.snoozeCount)
        put("soundProfile", task.soundProfile.name)
        put("toneSource", task.toneSource.name)
        task.customToneUri?.let { put("customToneUri", it) }
        task.customToneLabel?.let { put("customToneLabel", it) }
        put("trackStreak", task.trackStreak)
        put("currentStreak", task.currentStreak)
        put("bestStreak", task.bestStreak)
        task.lastCompletedDayKey?.let { put("lastCompletedDayKey", it) }
        put("freezesUsedThisMonth", task.freezesUsedThisMonth)
        put("createdAtMillis", task.createdAtMillis)
        put("updatedAtMillis", task.updatedAtMillis)
    }

    private fun decodeTask(obj: JSONObject): ReminderTask = ReminderTask(
        id = obj.optString("id").takeIf { it.isNotBlank() } ?: java.util.UUID.randomUUID().toString(),
        title = obj.optString("title").take(120).ifBlank { "Imported Reminder" },
        notes = obj.optString("notes").takeIf { obj.has("notes") && it.isNotBlank() }?.take(500),
        checkInUrl = obj.optString("checkInUrl").takeIf { obj.has("checkInUrl") && it.isNotBlank() }?.take(500),
        templateId = obj.optString("templateId").takeIf { obj.has("templateId") && it.isNotBlank() }?.take(64),
        scheduleType = enumOrDefault(obj.optString("scheduleType"), ScheduleType.RECURRING),
        recurrenceValue = obj.optInt("recurrenceValue", 1).coerceIn(1, 1000),
        recurrenceUnit = enumOrDefault(obj.optString("recurrenceUnit"), RecurrenceUnit.DAYS),
        dailyTimeMinutes = obj.optInt("dailyTimeMinutes", 540).coerceIn(0, 1439),
        nextTriggerAtMillis = obj.optLong("nextTriggerAtMillis", System.currentTimeMillis() + 60_000L).coerceAtLeast(0L),
        lastTriggeredAtMillis = if (obj.has("lastTriggeredAtMillis") && !obj.isNull("lastTriggeredAtMillis")) obj.optLong("lastTriggeredAtMillis") else null,
        active = obj.optBoolean("active", true),
        completed = obj.optBoolean("completed", false),
        completionMode = enumOrDefault(obj.optString("completionMode"), CompletionMode.NAG_UNTIL_DONE),
        persistenceMode = enumOrDefault(obj.optString("persistenceMode"), PersistenceMode.RE_NOTIFY),
        snoozeValue = obj.optInt("snoozeValue", 15).coerceIn(1, 1000),
        snoozeUnit = enumOrDefault(obj.optString("snoozeUnit"), SnoozeUnit.MINUTES),
        snoozeCount = obj.optInt("snoozeCount", 0).coerceAtLeast(0),
        soundProfile = enumOrDefault(obj.optString("soundProfile"), SoundProfile.FIRST_SILENT_SNOOZE_LOUD),
        toneSource = enumOrDefault(obj.optString("toneSource"), ToneSource.APP_CRISP_BELL),
        customToneUri = obj.optString("customToneUri").takeIf { obj.has("customToneUri") && it.isNotBlank() },
        customToneLabel = obj.optString("customToneLabel").takeIf { obj.has("customToneLabel") && it.isNotBlank() },
        trackStreak = obj.optBoolean("trackStreak", true),
        currentStreak = obj.optInt("currentStreak", 0).coerceAtLeast(0),
        bestStreak = obj.optInt("bestStreak", 0).coerceAtLeast(0),
        lastCompletedDayKey = obj.optString("lastCompletedDayKey").takeIf { obj.has("lastCompletedDayKey") && it.isNotBlank() },
        freezesUsedThisMonth = obj.optInt("freezesUsedThisMonth", 0).coerceIn(0, 100),
        createdAtMillis = obj.optLong("createdAtMillis", System.currentTimeMillis()),
        updatedAtMillis = obj.optLong("updatedAtMillis", System.currentTimeMillis())
    )

    private fun encodePreferences(prefs: UserPreferences): JSONObject = JSONObject().apply {
        put("quietHoursEnabled", prefs.quietHoursEnabled)
        put("quietStartMinutes", prefs.quietStartMinutes)
        put("quietEndMinutes", prefs.quietEndMinutes)
        put("quietBehavior", prefs.quietBehavior.name)
        put("defaultSoundProfile", prefs.defaultSoundProfile.name)
        put("defaultPersistenceMode", prefs.defaultPersistenceMode.name)
        put("defaultToneSource", prefs.defaultToneSource.name)
        prefs.defaultCustomToneUri?.let { put("defaultCustomToneUri", it) }
        prefs.defaultCustomToneLabel?.let { put("defaultCustomToneLabel", it) }
        put("streakFreezeBalance", prefs.streakFreezeBalance)
        put("themeMode", prefs.themeMode.name)
        put("useDynamicColor", prefs.useDynamicColor)
        put("updatedAtMillis", prefs.updatedAtMillis)
    }

    private fun decodePreferences(obj: JSONObject): UserPreferences = UserPreferences(
        quietHoursEnabled = obj.optBoolean("quietHoursEnabled", false),
        quietStartMinutes = obj.optInt("quietStartMinutes", 1380).coerceIn(0, 1439),
        quietEndMinutes = obj.optInt("quietEndMinutes", 420).coerceIn(0, 1439),
        quietBehavior = enumOrDefault(obj.optString("quietBehavior"), QuietBehavior.DEFER_TO_WAKE),
        defaultSoundProfile = enumOrDefault(obj.optString("defaultSoundProfile"), SoundProfile.FIRST_SILENT_SNOOZE_LOUD),
        defaultPersistenceMode = enumOrDefault(obj.optString("defaultPersistenceMode"), PersistenceMode.RE_NOTIFY),
        defaultToneSource = enumOrDefault(obj.optString("defaultToneSource"), ToneSource.APP_CRISP_BELL),
        defaultCustomToneUri = obj.optString("defaultCustomToneUri").takeIf { obj.has("defaultCustomToneUri") && it.isNotBlank() },
        defaultCustomToneLabel = obj.optString("defaultCustomToneLabel").takeIf { obj.has("defaultCustomToneLabel") && it.isNotBlank() },
        streakFreezeBalance = obj.optInt("streakFreezeBalance", 3).coerceIn(0, 99),
        themeMode = enumOrDefault(obj.optString("themeMode"), ThemeMode.SYSTEM),
        useDynamicColor = obj.optBoolean("useDynamicColor", false),
        updatedAtMillis = obj.optLong("updatedAtMillis", System.currentTimeMillis())
    )

    private fun encodeStreakLog(log: StreakLog): JSONObject = JSONObject().apply {
        put("id", log.id)
        put("taskId", log.taskId)
        put("dayKey", log.dayKey)
        put("status", log.status.name)
        log.note?.let { put("note", it) }
        put("timestampMillis", log.timestampMillis)
    }

    private fun decodeStreakLog(obj: JSONObject): StreakLog = StreakLog(
        id = obj.optString("id").takeIf { it.isNotBlank() } ?: java.util.UUID.randomUUID().toString(),
        taskId = obj.optString("taskId"),
        dayKey = obj.optString("dayKey"),
        status = enumOrDefault(obj.optString("status"), StreakLogStatus.COMPLETED),
        note = obj.optString("note").takeIf { obj.has("note") && it.isNotBlank() }?.take(250),
        timestampMillis = obj.optLong("timestampMillis", System.currentTimeMillis())
    )
}
