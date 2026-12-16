package com.example.ui

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.alarm.NotificationToneManager
import com.example.alarm.ReminderAlarmScheduler
import com.example.alarm.TaskLifecycleController
import com.example.data.BackupJsonCodec
import com.example.data.ReminderRepository
import com.example.data.local.AppModeDataStore
import com.example.model.CompletionMode
import com.example.model.ImportMode
import com.example.model.ImportPreview
import com.example.model.RecurrenceEngine
import com.example.model.ReminderTask
import com.example.model.StreakLog
import com.example.model.ToneSource
import com.example.model.UserPreferences
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class TaskFilter(val label: String) {
    ALL("All"),
    NAGGING("Nagging"),
    CHECK_INS("Check-Ins"),
    ONE_TIME("One-Time"),
    COMPLETED("Done")
}

class NudgeViewModel(
    private val appContext: Context,
    private val repository: ReminderRepository,
    private val modeDataStore: AppModeDataStore,
    private val toneManager: NotificationToneManager,
    private val sessionKey: String
) : ViewModel() {

    private val _selectedFilter = MutableStateFlow(TaskFilter.ALL)
    val selectedFilter: StateFlow<TaskFilter> = _selectedFilter.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages = _messages.asSharedFlow()

    private val _importPreview = MutableStateFlow<ImportPreview?>(null)
    val importPreview: StateFlow<ImportPreview?> = _importPreview.asStateFlow()

    private val _hasLocalMigrationOffer = MutableStateFlow(false)
    val hasLocalMigrationOffer: StateFlow<Boolean> = _hasLocalMigrationOffer.asStateFlow()

    val tasksState: StateFlow<UiState<List<ReminderTask>>> = repository.observeTasks()
        .onEach { tasks ->
            ReminderAlarmScheduler.syncAllAlarms(appContext, tasks)
        }
        .map<List<ReminderTask>, UiState<List<ReminderTask>>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w("NudgeVM", "Error observing tasks ($sessionKey)", rootError)
            emit(UiState.Error(rootError.message ?: "Failed to load reminders"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    val preferencesState: StateFlow<UserPreferences> = repository.observePreferences()
        .onEach { prefs ->
            modeDataStore.setThemeSettings(prefs.themeMode, prefs.useDynamicColor)
        }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            Log.w("NudgeVM", "Error observing preferences", error)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UserPreferences()
        )

    val streakLogsState: StateFlow<List<StreakLog>> = repository.observeStreakLogs()
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            Log.w("NudgeVM", "Error observing streak logs", error)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    init {
        if (repository.isCloudMode) {
            viewModelScope.launch {
                val hasLocal = repository.hasLocalDataToMigrate()
                _hasLocalMigrationOffer.value = hasLocal
            }
        }
    }

    fun setFilter(filter: TaskFilter) {
        _selectedFilter.value = filter
    }

    fun saveTask(draft: ReminderTask, isNew: Boolean) {
        viewModelScope.launch {
            val prefs = preferencesState.value
            val (clampedVal, clampedUnit) = RecurrenceEngine.clampSnooze(
                draft.scheduleType,
                draft.recurrenceValue,
                draft.recurrenceUnit,
                draft.snoozeValue,
                draft.snoozeUnit
            )
            val now = System.currentTimeMillis()
            val rawTrigger = if (isNew || draft.nextTriggerAtMillis <= now) {
                RecurrenceEngine.computeInitialTriggerMillis(
                    scheduleType = draft.scheduleType,
                    recurrenceValue = draft.recurrenceValue,
                    recurrenceUnit = draft.recurrenceUnit,
                    dailyTimeMinutes = draft.dailyTimeMinutes,
                    nowMillis = now
                )
            } else {
                draft.nextTriggerAtMillis
            }
            val adjustedTrigger = RecurrenceEngine.adjustForQuietHours(rawTrigger, prefs)
            val normalizedUrl = TaskLifecycleController.normalizeCheckInUrl(draft.checkInUrl)

            val finalTask = draft.copy(
                title = draft.title.trim().take(120),
                notes = draft.notes?.trim()?.takeIf { it.isNotEmpty() }?.take(500),
                checkInUrl = normalizedUrl,
                snoozeValue = clampedVal,
                snoozeUnit = clampedUnit,
                nextTriggerAtMillis = adjustedTrigger,
                updatedAtMillis = now
            )

            repository.upsertTask(finalTask)
                .onSuccess {
                    ReminderAlarmScheduler.scheduleTaskAlarm(appContext, finalTask)
                    _messages.emit(if (isNew) "Reminder loop scheduled" else "Reminder updated")
                }
                .onFailure {
                    _messages.emit(it.message ?: "Failed to save reminder")
                }
        }
    }

    fun markDone(taskId: String) {
        viewModelScope.launch {
            TaskLifecycleController.markTaskDone(appContext, repository, taskId)
                .onSuccess { updated ->
                    val streakMsg = if (updated != null && updated.trackStreak) {
                        "Done! Streak: ${updated.currentStreak}d"
                    } else {
                        "Marked as Done"
                    }
                    _messages.emit(streakMsg)
                }
                .onFailure {
                    _messages.emit(it.message ?: "Could not complete task")
                }
        }
    }

    fun snoozeTask(taskId: String) {
        viewModelScope.launch {
            TaskLifecycleController.snoozeOrHandleDismiss(
                context = appContext,
                repository = repository,
                taskId = taskId,
                fromSwipeDismiss = false
            ).onSuccess { updated ->
                if (updated != null) {
                    _messages.emit("Snoozed for ${updated.snoozeValue}${updated.snoozeUnit.shortLabel}")
                }
            }.onFailure {
                _messages.emit(it.message ?: "Could not snooze task")
            }
        }
    }

    fun toggleTaskActive(task: ReminderTask) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val prefs = preferencesState.value
            val newActive = !task.active
            val nextTrigger = if (newActive && task.nextTriggerAtMillis <= now) {
                val raw = RecurrenceEngine.computeInitialTriggerMillis(
                    task.scheduleType,
                    task.recurrenceValue,
                    task.recurrenceUnit,
                    task.dailyTimeMinutes,
                    now
                )
                RecurrenceEngine.adjustForQuietHours(raw, prefs)
            } else {
                task.nextTriggerAtMillis
            }
            val updated = task.copy(
                active = newActive,
                completed = if (newActive) false else task.completed,
                nextTriggerAtMillis = nextTrigger,
                updatedAtMillis = now
            )
            repository.upsertTask(updated)
                .onSuccess {
                    ReminderAlarmScheduler.scheduleTaskAlarm(appContext, updated)
                }
                .onFailure {
                    _messages.emit(it.message ?: "Failed to update task state")
                }
        }
    }

    fun deleteTask(taskId: String) {
        viewModelScope.launch {
            repository.deleteTask(taskId)
                .onSuccess {
                    ReminderAlarmScheduler.cancelTaskAlarm(appContext, taskId)
                    ReminderAlarmScheduler.cancelNotification(appContext, taskId)
                    _messages.emit("Reminder deleted")
                }
                .onFailure {
                    _messages.emit(it.message ?: "Failed to delete reminder")
                }
        }
    }

    fun testAlertNow(task: ReminderTask) {
        viewModelScope.launch {
            val prefs = preferencesState.value
            val now = System.currentTimeMillis()
            val inQuiet = RecurrenceEngine.isWithinQuietHours(now, prefs)
            TaskLifecycleController.postReminderNotification(
                context = appContext,
                toneManager = toneManager,
                task = task,
                prefs = prefs,
                isQuietHoursNow = inQuiet
            )
            _messages.emit(
                if (task.completionMode == CompletionMode.NAG_UNTIL_DONE) {
                    "Test alert posted — swiping it away triggers snooze!"
                } else {
                    "Test alert posted"
                }
            )
        }
    }

    fun recoverMissedDay(taskId: String) {
        viewModelScope.launch {
            TaskLifecycleController.recoverMissedDayWithFreeze(appContext, repository, taskId)
                .onSuccess { _messages.emit("Streak recovered with 1 freeze!") }
                .onFailure { _messages.emit(it.message ?: "Unable to recover streak") }
        }
    }

    fun savePreferences(prefs: UserPreferences) {
        viewModelScope.launch {
            val updated = prefs.copy(updatedAtMillis = System.currentTimeMillis())
            repository.savePreferences(updated)
                .onSuccess {
                    modeDataStore.setThemeSettings(updated.themeMode, updated.useDynamicColor)
                    _messages.emit("Settings saved")
                }
                .onFailure {
                    _messages.emit(it.message ?: "Failed to save settings")
                }
        }
    }

    fun previewTone(toneSource: ToneSource, customToneUri: String?) {
        toneManager.playPreview(toneSource, customToneUri)
    }

    fun stopTonePreview() {
        toneManager.stopPreview()
    }

    suspend fun buildExportBackupJson(): Result<String> {
        return repository.exportBackup().map { envelope ->
            BackupJsonCodec.encode(envelope)
        }
    }

    fun parseImportJson(jsonText: String) {
        BackupJsonCodec.decodeAndValidate(appContext, jsonText)
            .onSuccess { preview ->
                _importPreview.value = preview
            }
            .onFailure { err ->
                viewModelScope.launch {
                    _messages.emit(err.message ?: "Failed to read backup file")
                }
            }
    }

    fun dismissImportPreview() {
        _importPreview.value = null
    }

    fun applyImport(mode: ImportMode) {
        val preview = _importPreview.value ?: return
        _importPreview.value = null
        viewModelScope.launch {
            repository.importBackup(preview.envelope, mode)
                .onSuccess {
                    ReminderAlarmScheduler.syncAllAlarms(appContext, preview.envelope.tasks)
                    val warnText = if (preview.customToneUriWarnings > 0) {
                        " (${preview.customToneUriWarnings} custom audio links fell back to Crisp Bell)"
                    } else ""
                    _messages.emit("Imported ${preview.taskCount} tasks$warnText")
                }
                .onFailure {
                    _messages.emit(it.message ?: "Backup import failed")
                }
        }
    }

    fun migrateLocalToCloud() {
        _hasLocalMigrationOffer.value = false
        viewModelScope.launch {
            repository.migrateLocalToCloud()
                .onSuccess { count ->
                    _messages.emit("Synced $count offline tasks to your Google account")
                }
                .onFailure {
                    _messages.emit(it.message ?: "Failed to sync offline tasks")
                }
        }
    }

    fun dismissLocalMigration() {
        _hasLocalMigrationOffer.value = false
    }

    override fun onCleared() {
        super.onCleared()
        toneManager.stopPreview()
    }
}
