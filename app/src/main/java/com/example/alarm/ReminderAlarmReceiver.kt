package com.example.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.NudgeLoopApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class ReminderAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val taskId = intent.getStringExtra(ReminderAlarmScheduler.EXTRA_TASK_ID) ?: return
        val app = context.applicationContext as NudgeLoopApplication
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                TaskLifecycleController.handleAlarmFired(
                    context = app,
                    repository = app.repositoryForActiveSession(),
                    toneManager = app.toneManager,
                    taskId = taskId
                )
            } finally {
                pendingResult.finish()
            }
        }
    }
}
