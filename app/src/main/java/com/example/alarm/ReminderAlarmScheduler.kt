package com.example.alarm

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.example.model.ReminderTask
import kotlin.math.max

object ReminderAlarmScheduler {

    const val EXTRA_TASK_ID = "extra_task_id"

    fun canScheduleExactAlarms(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        return am.canScheduleExactAlarms()
    }

    fun scheduleTaskAlarm(context: Context, task: ReminderTask) {
        if (!task.active || task.completed) {
            cancelTaskAlarm(context, task.id)
            return
        }
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pendingIntent = alarmPendingIntent(context, task.id)
        val triggerAt = max(System.currentTimeMillis() + 1_500L, task.nextTriggerAtMillis)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (am.canScheduleExactAlarms()) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
            }
        } else {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
        }
    }

    fun cancelTaskAlarm(context: Context, taskId: String) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.cancel(alarmPendingIntent(context, taskId))
    }

    fun cancelNotification(context: Context, taskId: String) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.cancel(notificationIdFor(taskId))
    }

    fun syncAllAlarms(context: Context, tasks: List<ReminderTask>) {
        tasks.forEach { task ->
            if (task.active && !task.completed) {
                scheduleTaskAlarm(context, task)
            } else {
                cancelTaskAlarm(context, task.id)
            }
        }
    }

    fun notificationIdFor(taskId: String): Int =
        (taskId.hashCode() and 0x7FFFFFFF).coerceAtLeast(1)

    private fun alarmPendingIntent(context: Context, taskId: String): PendingIntent {
        val intent = Intent(context, ReminderAlarmReceiver::class.java).apply {
            action = "com.example.action.TRIGGER_REMINDER"
            putExtra(EXTRA_TASK_ID, taskId)
        }
        return PendingIntent.getBroadcast(
            context,
            notificationIdFor(taskId),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
