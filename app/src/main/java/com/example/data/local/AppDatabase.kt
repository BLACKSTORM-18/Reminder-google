package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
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
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "tasks")
data class TaskEntity(
    @PrimaryKey val id: String,
    val title: String,
    val notes: String?,
    val checkInUrl: String?,
    val templateId: String?,
    val scheduleType: String,
    val recurrenceValue: Int,
    val recurrenceUnit: String,
    val dailyTimeMinutes: Int,
    val nextTriggerAtMillis: Long,
    val lastTriggeredAtMillis: Long?,
    val active: Boolean,
    val completed: Boolean,
    val completionMode: String,
    val persistenceMode: String,
    val snoozeValue: Int,
    val snoozeUnit: String,
    val snoozeCount: Int,
    val soundProfile: String,
    val toneSource: String,
    val customToneUri: String?,
    val customToneLabel: String?,
    val trackStreak: Boolean,
    val currentStreak: Int,
    val bestStreak: Int,
    val lastCompletedDayKey: String?,
    val freezesUsedThisMonth: Int,
    val createdAtMillis: Long,
    val updatedAtMillis: Long
) {
    fun toDomain(): ReminderTask = ReminderTask(
        id = id,
        title = title,
        notes = notes,
        checkInUrl = checkInUrl,
        templateId = templateId,
        scheduleType = enumOrDefault(scheduleType, ScheduleType.RECURRING),
        recurrenceValue = recurrenceValue,
        recurrenceUnit = enumOrDefault(recurrenceUnit, RecurrenceUnit.DAYS),
        dailyTimeMinutes = dailyTimeMinutes,
        nextTriggerAtMillis = nextTriggerAtMillis,
        lastTriggeredAtMillis = lastTriggeredAtMillis,
        active = active,
        completed = completed,
        completionMode = enumOrDefault(completionMode, CompletionMode.NAG_UNTIL_DONE),
        persistenceMode = enumOrDefault(persistenceMode, PersistenceMode.RE_NOTIFY),
        snoozeValue = snoozeValue,
        snoozeUnit = enumOrDefault(snoozeUnit, SnoozeUnit.MINUTES),
        snoozeCount = snoozeCount,
        soundProfile = enumOrDefault(soundProfile, SoundProfile.FIRST_SILENT_SNOOZE_LOUD),
        toneSource = enumOrDefault(toneSource, ToneSource.APP_CRISP_BELL),
        customToneUri = customToneUri,
        customToneLabel = customToneLabel,
        trackStreak = trackStreak,
        currentStreak = currentStreak,
        bestStreak = bestStreak,
        lastCompletedDayKey = lastCompletedDayKey,
        freezesUsedThisMonth = freezesUsedThisMonth,
        createdAtMillis = createdAtMillis,
        updatedAtMillis = updatedAtMillis
    )

    companion object {
        fun fromDomain(task: ReminderTask): TaskEntity = TaskEntity(
            id = task.id,
            title = task.title,
            notes = task.notes,
            checkInUrl = task.checkInUrl,
            templateId = task.templateId,
            scheduleType = task.scheduleType.name,
            recurrenceValue = task.recurrenceValue,
            recurrenceUnit = task.recurrenceUnit.name,
            dailyTimeMinutes = task.dailyTimeMinutes,
            nextTriggerAtMillis = task.nextTriggerAtMillis,
            lastTriggeredAtMillis = task.lastTriggeredAtMillis,
            active = task.active,
            completed = task.completed,
            completionMode = task.completionMode.name,
            persistenceMode = task.persistenceMode.name,
            snoozeValue = task.snoozeValue,
            snoozeUnit = task.snoozeUnit.name,
            snoozeCount = task.snoozeCount,
            soundProfile = task.soundProfile.name,
            toneSource = task.toneSource.name,
            customToneUri = task.customToneUri,
            customToneLabel = task.customToneLabel,
            trackStreak = task.trackStreak,
            currentStreak = task.currentStreak,
            bestStreak = task.bestStreak,
            lastCompletedDayKey = task.lastCompletedDayKey,
            freezesUsedThisMonth = task.freezesUsedThisMonth,
            createdAtMillis = task.createdAtMillis,
            updatedAtMillis = task.updatedAtMillis
        )
    }
}

@Entity(tableName = "preferences")
data class PreferencesEntity(
    @PrimaryKey val id: String = "settings",
    val quietHoursEnabled: Boolean,
    val quietStartMinutes: Int,
    val quietEndMinutes: Int,
    val quietBehavior: String,
    val defaultSoundProfile: String,
    val defaultPersistenceMode: String,
    val defaultToneSource: String,
    val defaultCustomToneUri: String?,
    val defaultCustomToneLabel: String?,
    val streakFreezeBalance: Int,
    val themeMode: String,
    val useDynamicColor: Boolean,
    val updatedAtMillis: Long
) {
    fun toDomain(): UserPreferences = UserPreferences(
        quietHoursEnabled = quietHoursEnabled,
        quietStartMinutes = quietStartMinutes,
        quietEndMinutes = quietEndMinutes,
        quietBehavior = enumOrDefault(quietBehavior, QuietBehavior.DEFER_TO_WAKE),
        defaultSoundProfile = enumOrDefault(defaultSoundProfile, SoundProfile.FIRST_SILENT_SNOOZE_LOUD),
        defaultPersistenceMode = enumOrDefault(defaultPersistenceMode, PersistenceMode.RE_NOTIFY),
        defaultToneSource = enumOrDefault(defaultToneSource, ToneSource.APP_CRISP_BELL),
        defaultCustomToneUri = defaultCustomToneUri,
        defaultCustomToneLabel = defaultCustomToneLabel,
        streakFreezeBalance = streakFreezeBalance,
        themeMode = enumOrDefault(themeMode, ThemeMode.SYSTEM),
        useDynamicColor = useDynamicColor,
        updatedAtMillis = updatedAtMillis
    )

    companion object {
        fun fromDomain(prefs: UserPreferences): PreferencesEntity = PreferencesEntity(
            id = "settings",
            quietHoursEnabled = prefs.quietHoursEnabled,
            quietStartMinutes = prefs.quietStartMinutes,
            quietEndMinutes = prefs.quietEndMinutes,
            quietBehavior = prefs.quietBehavior.name,
            defaultSoundProfile = prefs.defaultSoundProfile.name,
            defaultPersistenceMode = prefs.defaultPersistenceMode.name,
            defaultToneSource = prefs.defaultToneSource.name,
            defaultCustomToneUri = prefs.defaultCustomToneUri,
            defaultCustomToneLabel = prefs.defaultCustomToneLabel,
            streakFreezeBalance = prefs.streakFreezeBalance,
            themeMode = prefs.themeMode.name,
            useDynamicColor = prefs.useDynamicColor,
            updatedAtMillis = prefs.updatedAtMillis
        )
    }
}

@Entity(tableName = "streak_logs")
data class StreakLogEntity(
    @PrimaryKey val id: String,
    val taskId: String,
    val dayKey: String,
    val status: String,
    val note: String?,
    val timestampMillis: Long
) {
    fun toDomain(): StreakLog = StreakLog(
        id = id,
        taskId = taskId,
        dayKey = dayKey,
        status = enumOrDefault(status, StreakLogStatus.COMPLETED),
        note = note,
        timestampMillis = timestampMillis
    )

    companion object {
        fun fromDomain(log: StreakLog): StreakLogEntity = StreakLogEntity(
            id = log.id,
            taskId = log.taskId,
            dayKey = log.dayKey,
            status = log.status.name,
            note = log.note,
            timestampMillis = log.timestampMillis
        )
    }
}

@Dao
interface TaskDao {
    @Query("SELECT * FROM tasks ORDER BY completed ASC, nextTriggerAtMillis ASC")
    fun observeAll(): Flow<List<TaskEntity>>

    @Query("SELECT * FROM tasks")
    suspend fun getAllOnce(): List<TaskEntity>

    @Query("SELECT * FROM tasks WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): TaskEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: TaskEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<TaskEntity>)

    @Query("DELETE FROM tasks WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM tasks")
    suspend fun deleteAll()
}

@Dao
interface PreferencesDao {
    @Query("SELECT * FROM preferences WHERE id = 'settings' LIMIT 1")
    fun observe(): Flow<PreferencesEntity?>

    @Query("SELECT * FROM preferences WHERE id = 'settings' LIMIT 1")
    suspend fun getOnce(): PreferencesEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: PreferencesEntity)
}

@Dao
interface StreakLogDao {
    @Query("SELECT * FROM streak_logs ORDER BY timestampMillis DESC")
    fun observeAll(): Flow<List<StreakLogEntity>>

    @Query("SELECT * FROM streak_logs ORDER BY timestampMillis DESC")
    suspend fun getAllOnce(): List<StreakLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: StreakLogEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<StreakLogEntity>)

    @Query("DELETE FROM streak_logs")
    suspend fun deleteAll()
}

@Database(
    entities = [TaskEntity::class, PreferencesEntity::class, StreakLogEntity::class],
    version = 1,
    exportSchema = false
)
abstract class NudgeDatabase : RoomDatabase() {
    abstract fun taskDao(): TaskDao
    abstract fun preferencesDao(): PreferencesDao
    abstract fun streakLogDao(): StreakLogDao

    companion object {
        @Volatile
        private var INSTANCE: NudgeDatabase? = null

        fun getInstance(context: Context): NudgeDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    NudgeDatabase::class.java,
                    "nudgeloop_local.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
