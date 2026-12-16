package com.example.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.NudgeLoopApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class NotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val taskId = intent.getStringExtra(ReminderAlarmScheduler.EXTRA_TASK_ID) ?: return
        val action = intent.action ?: return
        val app = context.applicationContext as NudgeLoopApplication
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val repo = app.repositoryForActiveSession()
                when (action) {
                    TaskLifecycleController.ACTION_DONE -> {
                        TaskLifecycleController.markTaskDone(app, repo, taskId)
                    }
                    TaskLifecycleController.ACTION_SNOOZE -> {
                        TaskLifecycleController.snoozeOrHandleDismiss(
                            context = app,
                            repository = repo,
                            taskId = taskId,
                            fromSwipeDismiss = false
                        )
                    }
                    TaskLifecycleController.ACTION_DISMISSED -> {
                        TaskLifecycleController.snoozeOrHandleDismiss(
                            context = app,
                            repository = repo,
                            taskId = taskId,
                            fromSwipeDismiss = true
                        )
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
