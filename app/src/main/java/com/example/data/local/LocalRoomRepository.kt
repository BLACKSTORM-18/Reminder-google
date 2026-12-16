package com.example.data.local

import com.example.model.ImportMode
import com.example.model.ReminderTask
import com.example.model.StreakLog
import com.example.model.UserPreferences
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class LocalRoomRepository(private val db: NudgeDatabase) {

    fun observeTasks(): Flow<List<ReminderTask>> =
        db.taskDao().observeAll().map { list -> list.map { it.toDomain() } }

    fun observePreferences(): Flow<UserPreferences> =
        db.preferencesDao().observe().map { it?.toDomain() ?: UserPreferences() }

    fun observeStreakLogs(): Flow<List<StreakLog>> =
        db.streakLogDao().observeAll().map { list -> list.map { it.toDomain() } }

    suspend fun getAllTasksOnce(): List<ReminderTask> =
        db.taskDao().getAllOnce().map { it.toDomain() }

    suspend fun getTaskById(id: String): ReminderTask? =
        db.taskDao().getById(id)?.toDomain()

    suspend fun getPreferencesOnce(): UserPreferences =
        db.preferencesDao().getOnce()?.toDomain() ?: UserPreferences()

    suspend fun getStreakLogsOnce(): List<StreakLog> =
        db.streakLogDao().getAllOnce().map { it.toDomain() }

    suspend fun upsertTask(task: ReminderTask): Result<Unit> = try {
        db.taskDao().upsert(TaskEntity.fromDomain(task))
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun deleteTask(taskId: String): Result<Unit> = try {
        db.taskDao().deleteById(taskId)
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun savePreferences(prefs: UserPreferences): Result<Unit> = try {
        db.preferencesDao().upsert(PreferencesEntity.fromDomain(prefs))
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun addStreakLog(log: StreakLog): Result<Unit> = try {
        db.streakLogDao().upsert(StreakLogEntity.fromDomain(log))
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun importAll(
        tasks: List<ReminderTask>,
        prefs: UserPreferences,
        logs: List<StreakLog>,
        mode: ImportMode
    ): Result<Unit> = try {
        if (mode == ImportMode.REPLACE) {
            db.taskDao().deleteAll()
            db.streakLogDao().deleteAll()
        }
        db.taskDao().upsertAll(tasks.map { TaskEntity.fromDomain(it) })
        db.preferencesDao().upsert(PreferencesEntity.fromDomain(prefs))
        db.streakLogDao().upsertAll(logs.map { StreakLogEntity.fromDomain(it) })
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }
}
