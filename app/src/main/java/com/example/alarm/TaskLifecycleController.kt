package com.example.alarm

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.ReminderRepository
import com.example.model.CompletionMode
import com.example.model.PersistenceMode
import com.example.model.QuietBehavior
import com.example.model.RecurrenceEngine
import com.example.model.ReminderTask
import com.example.model.ScheduleType
import com.example.model.StreakLog
import com.example.model.StreakLogStatus
import com.example.model.UserPreferences
import java.util.UUID

object TaskLifecycleController {

    const val ACTION_DONE = "com.example.action.TASK_DONE"
    const val ACTION_SNOOZE = "com.example.action.TASK_SNOOZE"
    const val ACTION_DISMISSED = "com.example.action.TASK_DISMISSED"

    suspend fun handleAlarmFired(
        context: Context,
        repository: ReminderRepository,
        toneManager: NotificationToneManager,
        taskId: String
    ) {
        val task = repository.getTaskById(taskId).getOrNull() ?: return
        if (!task.active || task.completed) return
        val prefs = repository.getPreferencesOnce().getOrDefault(UserPreferences())
        val now = System.currentTimeMillis()
        val inQuiet = RecurrenceEngine.isWithinQuietHours(now, prefs)

        if (inQuiet && prefs.quietBehavior == QuietBehavior.DEFER_TO_WAKE) {
            val deferredAt = RecurrenceEngine.adjustForQuietHours(now, prefs)
            val updated = task.copy(
                nextTriggerAtMillis = deferredAt,
                updatedAtMillis = now
            )
            repository.upsertTask(updated)
            ReminderAlarmScheduler.scheduleTaskAlarm(context, updated)
            return
        }

        val updated = task.copy(
            lastTriggeredAtMillis = now,
            updatedAtMillis = now
        )
        repository.upsertTask(updated)
        postReminderNotification(context, toneManager, updated, prefs, inQuiet)
    }

    suspend fun markTaskDone(
        context: Context,
        repository: ReminderRepository,
        taskId: String
    ): Result<ReminderTask?> {
        val task = repository.getTaskById(taskId).getOrNull()
            ?: return Result.success(null)
        val now = System.currentTimeMillis()
        val todayKey = RecurrenceEngine.dayKeyForMillis(now)
        val prefs = repository.getPreferencesOnce().getOrDefault(UserPreferences())

        val (newStreak, newBest) = if (task.trackStreak) {
            val yesterdayKey = RecurrenceEngine.previousDayKey(todayKey)
            val streak = when (task.lastCompletedDayKey) {
                todayKey -> task.currentStreak.coerceAtLeast(1)
                yesterdayKey -> task.currentStreak + 1
                else -> 1
            }
            streak to maxOf(task.bestStreak, streak)
        } else {
            task.currentStreak to task.bestStreak
        }

        val updated = if (task.scheduleType == ScheduleType.ONE_TIME) {
            task.copy(
                completed = true,
                active = false,
                snoozeCount = 0,
                currentStreak = newStreak,
                bestStreak = newBest,
                lastCompletedDayKey = if (task.trackStreak) todayKey else task.lastCompletedDayKey,
                updatedAtMillis = now
            )
        } else {
            val rawNext = RecurrenceEngine.computeNextOccurrenceMillis(task, now)
            val nextTrigger = RecurrenceEngine.adjustForQuietHours(rawNext, prefs)
            task.copy(
                completed = false,
                active = true,
                snoozeCount = 0,
                nextTriggerAtMillis = nextTrigger,
                currentStreak = newStreak,
                bestStreak = newBest,
                lastCompletedDayKey = if (task.trackStreak) todayKey else task.lastCompletedDayKey,
                updatedAtMillis = now
            )
        }

        val saveRes = repository.upsertTask(updated)
        if (saveRes.isFailure) return Result.failure(saveRes.exceptionOrNull()!!)

        if (task.trackStreak) {
            repository.addStreakLog(
                StreakLog(
                    id = "${task.id.take(40)}_$todayKey",
                    taskId = task.id,
                    dayKey = todayKey,
                    status = StreakLogStatus.COMPLETED,
                    note = "Completed ${task.title}",
                    timestampMillis = now
                )
            )
        }

        ReminderAlarmScheduler.cancelNotification(context, task.id)
        if (updated.active && !updated.completed) {
            ReminderAlarmScheduler.scheduleTaskAlarm(context, updated)
        } else {
            ReminderAlarmScheduler.cancelTaskAlarm(context, task.id)
        }
        return Result.success(updated)
    }

    suspend fun snoozeOrHandleDismiss(
        context: Context,
        repository: ReminderRepository,
        taskId: String,
        fromSwipeDismiss: Boolean
    ): Result<ReminderTask?> {
        val task = repository.getTaskById(taskId).getOrNull()
            ?: return Result.success(null)
        if (!task.active || task.completed) return Result.success(task)

        // Single-dismiss tasks treat swipe dismissal as completing this occurrence
        if (fromSwipeDismiss && task.completionMode == CompletionMode.SINGLE_DISMISS) {
            return markTaskDone(context, repository, taskId)
        }

        val now = System.currentTimeMillis()
        val prefs = repository.getPreferencesOnce().getOrDefault(UserPreferences())
        val (clampedVal, clampedUnit) = RecurrenceEngine.clampSnooze(
            task.scheduleType,
            task.recurrenceValue,
            task.recurrenceUnit,
            task.snoozeValue,
            task.snoozeUnit
        )
        val rawSnoozeAt = now + RecurrenceEngine.snoozeDurationMillis(clampedVal, clampedUnit)
        val nextAt = RecurrenceEngine.adjustForQuietHours(rawSnoozeAt, prefs)

        val updated = task.copy(
            snoozeCount = task.snoozeCount + 1,
            nextTriggerAtMillis = nextAt,
            updatedAtMillis = now
        )
        val saveRes = repository.upsertTask(updated)
        if (saveRes.isFailure) return Result.failure(saveRes.exceptionOrNull()!!)

        ReminderAlarmScheduler.cancelNotification(context, task.id)
        ReminderAlarmScheduler.scheduleTaskAlarm(context, updated)
        return Result.success(updated)
    }

    suspend fun recoverMissedDayWithFreeze(
        context: Context,
        repository: ReminderRepository,
        taskId: String
    ): Result<Unit> {
        val task = repository.getTaskById(taskId).getOrNull()
            ?: return Result.failure(IllegalArgumentException("Task not found"))
        val prefs = repository.getPreferencesOnce().getOrDefault(UserPreferences())
        if (prefs.streakFreezeBalance <= 0) {
            return Result.failure(IllegalStateException("No streak freezes available"))
        }
        val todayKey = RecurrenceEngine.dayKeyForMillis(System.currentTimeMillis())
        val yesterdayKey = RecurrenceEngine.previousDayKey(todayKey)
        val gapDays = RecurrenceEngine.daysBetweenDayKeys(task.lastCompletedDayKey, todayKey)
        if (gapDays != 2) {
            return Result.failure(IllegalStateException("Recovery applies when 1 day was missed."))
        }

        val recoveredStreak = task.currentStreak + 1
        val updatedTask = task.copy(
            currentStreak = recoveredStreak,
            bestStreak = maxOf(task.bestStreak, recoveredStreak),
            lastCompletedDayKey = yesterdayKey,
            freezesUsedThisMonth = task.freezesUsedThisMonth + 1,
            updatedAtMillis = System.currentTimeMillis()
        )
        val updatedPrefs = prefs.copy(
            streakFreezeBalance = (prefs.streakFreezeBalance - 1).coerceAtLeast(0),
            updatedAtMillis = System.currentTimeMillis()
        )

        repository.upsertTask(updatedTask).getOrThrow()
        repository.savePreferences(updatedPrefs).getOrThrow()
        repository.addStreakLog(
            StreakLog(
                id = "freeze_${UUID.randomUUID().toString().take(16)}",
                taskId = task.id,
                dayKey = yesterdayKey,
                status = StreakLogStatus.RECOVERED_FREEZE,
                note = "Recovered missed day for ${task.title}",
                timestampMillis = System.currentTimeMillis()
            )
        )
        return Result.success(Unit)
    }

    fun postReminderNotification(
        context: Context,
        toneManager: NotificationToneManager,
        task: ReminderTask,
        prefs: UserPreferences,
        isQuietHoursNow: Boolean
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val channelId = toneManager.resolveChannelIdForTask(task, prefs, isQuietHoursNow)
        val notifId = ReminderAlarmScheduler.notificationIdFor(task.id)

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(ReminderAlarmScheduler.EXTRA_TASK_ID, task.id)
        }
        val contentPending = PendingIntent.getActivity(
            context,
            notifId,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val doneIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = ACTION_DONE
            putExtra(ReminderAlarmScheduler.EXTRA_TASK_ID, task.id)
        }
        val donePending = PendingIntent.getBroadcast(
            context,
            notifId + 100_000,
            doneIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val snoozeIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = ACTION_SNOOZE
            putExtra(ReminderAlarmScheduler.EXTRA_TASK_ID, task.id)
        }
        val snoozePending = PendingIntent.getBroadcast(
            context,
            notifId + 200_000,
            snoozeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val dismissIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = ACTION_DISMISSED
            putExtra(ReminderAlarmScheduler.EXTRA_TASK_ID, task.id)
        }
        val dismissPending = PendingIntent.getBroadcast(
            context,
            notifId + 300_000,
            dismissIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val nagStatus = if (task.completionMode == CompletionMode.NAG_UNTIL_DONE) {
            if (task.snoozeCount > 0) "Snooze #${task.snoozeCount} • Tap Done to stop loop"
            else "Persistent loop • Dismissing snoozes in ${task.snoozeValue}${task.snoozeUnit.shortLabel}"
        } else {
            RecurrenceEngine.formatRecurrenceSummary(task)
        }

        val bodyText = buildString {
            if (!task.notes.isNullOrBlank()) {
                append(task.notes)
                append("\n")
            }
            append(nagStatus)
            if (task.trackStreak && task.currentStreak > 0) {
                append(" • ${task.currentStreak}d streak")
            }
        }

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_launcher_fg_art)
            .setContentTitle(task.title)
            .setContentText(nagStatus)
            .setStyle(NotificationCompat.BigTextStyle().bigText(bodyText))
            .setContentIntent(contentPending)
            .setDeleteIntent(dismissPending)
            .setAutoCancel(false)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(
                if (task.persistenceMode == PersistenceMode.ESCALATE_ALARM && task.snoozeCount >= 1) {
                    NotificationCompat.CATEGORY_ALARM
                } else {
                    NotificationCompat.CATEGORY_REMINDER
                }
            )
            .setOngoing(
                task.persistenceMode == PersistenceMode.STICKY_ONGOING &&
                    task.completionMode == CompletionMode.NAG_UNTIL_DONE
            )
            .addAction(0, context.getString(R.string.action_done), donePending)
            .addAction(
                0,
                "${context.getString(R.string.action_snooze)} ${task.snoozeValue}${task.snoozeUnit.shortLabel}",
                snoozePending
            )

        val validUrl = normalizeCheckInUrl(task.checkInUrl)
        if (validUrl != null) {
            val openUrlIntent = Intent(Intent.ACTION_VIEW, Uri.parse(validUrl)).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            val openUrlPending = PendingIntent.getActivity(
                context,
                notifId + 400_000,
                openUrlIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(0, context.getString(R.string.action_open_site), openUrlPending)
        }

        NotificationManagerCompat.from(context).notify(notifId, builder.build())
    }

    fun normalizeCheckInUrl(raw: String?): String? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isBlank() || trimmed == "https://" || trimmed == "http://") return null
        val withScheme = if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            trimmed
        } else {
            "https://$trimmed"
        }
        return runCatching {
            val uri = Uri.parse(withScheme)
            if (!uri.host.isNullOrBlank()) withScheme else null
        }.getOrNull()
    }
}
