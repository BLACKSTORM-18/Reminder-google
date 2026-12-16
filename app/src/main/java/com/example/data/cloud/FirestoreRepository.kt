package com.example.data.cloud

import android.content.Context
import com.example.R
import com.example.model.ImportMode
import com.example.model.ReminderTask
import com.example.model.StreakLog
import com.example.model.UserPreferences
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class FirestoreRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    fun observeTasks(userId: String): Flow<List<ReminderTask>> = flow {
        require(userId.isNotBlank()) { "User ID cannot be blank" }
        val path = "users/$userId/tasks"
        emitAll(
            db.collection("users").document(userId).collection("tasks")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        FirestoreTaskDto::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).map { it.toDomain() }
                        .sortedWith(compareBy<ReminderTask> { it.completed }.thenBy { it.nextTriggerAtMillis })
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observePreferences(userId: String): Flow<UserPreferences> = flow {
        require(userId.isNotBlank()) { "User ID cannot be blank" }
        val path = "users/$userId/preferences/settings"
        emitAll(
            db.collection("users").document(userId).collection("preferences").document("settings")
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            FirestorePreferencesDto::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )?.toDomain() ?: UserPreferences()
                    } else {
                        UserPreferences()
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeStreakLogs(userId: String): Flow<List<StreakLog>> = flow {
        require(userId.isNotBlank()) { "User ID cannot be blank" }
        val path = "users/$userId/streakLogs"
        emitAll(
            db.collection("users").document(userId).collection("streakLogs")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        FirestoreStreakLogDto::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).map { it.toDomain() }
                        .sortedByDescending { it.timestampMillis }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun getAllTasksOnce(): Result<List<ReminderTask>> {
        var path = "users/unknown/tasks"
        return try {
            val uid = requireUserId()
            path = "users/$uid/tasks"
            val snap = db.collection("users").document(uid).collection("tasks").get().await()
            Result.success(
                snap.toObjects(
                    FirestoreTaskDto::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).map { it.toDomain() }
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    suspend fun getTaskById(taskId: String): Result<ReminderTask?> {
        val safeId = sanitizeDocId(taskId)
        var path = "users/unknown/tasks/$safeId"
        return try {
            val uid = requireUserId()
            path = "users/$uid/tasks/$safeId"
            val snap = db.collection("users").document(uid).collection("tasks").document(safeId).get().await()
            val task = if (snap.exists()) {
                snap.toObject(
                    FirestoreTaskDto::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )?.toDomain()
            } else null
            Result.success(task)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    suspend fun getPreferencesOnce(): Result<UserPreferences> {
        var path = "users/unknown/preferences/settings"
        return try {
            val uid = requireUserId()
            path = "users/$uid/preferences/settings"
            val snap = db.collection("users").document(uid)
                .collection("preferences").document("settings").get().await()
            val prefs = if (snap.exists()) {
                snap.toObject(
                    FirestorePreferencesDto::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )?.toDomain() ?: UserPreferences()
            } else {
                UserPreferences()
            }
            Result.success(prefs)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    suspend fun getStreakLogsOnce(): Result<List<StreakLog>> {
        var path = "users/unknown/streakLogs"
        return try {
            val uid = requireUserId()
            path = "users/$uid/streakLogs"
            val snap = db.collection("users").document(uid).collection("streakLogs").get().await()
            Result.success(
                snap.toObjects(
                    FirestoreStreakLogDto::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).map { it.toDomain() }
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    suspend fun upsertTask(task: ReminderTask): Result<Unit> {
        val safeId = sanitizeDocId(task.id)
        var docPath = "users/unknown/tasks/$safeId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("tasks").document(safeId)
            docPath = docRef.path
            val existing = docRef.get().await()
            if (existing.exists()) {
                docRef.update(task.toFirestoreMutableMap()).await()
            } else {
                docRef.set(task.toFirestoreCreateMap()).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteTask(taskId: String): Result<Unit> {
        val safeId = sanitizeDocId(taskId)
        var docPath = "users/unknown/tasks/$safeId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("tasks").document(safeId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun savePreferences(prefs: UserPreferences): Result<Unit> {
        var docPath = "users/unknown/preferences/settings"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("preferences").document("settings")
            docPath = docRef.path
            val existing = docRef.get().await()
            if (existing.exists()) {
                docRef.update(prefs.toFirestoreMap()).await()
            } else {
                docRef.set(prefs.toFirestoreMap()).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun addStreakLog(log: StreakLog): Result<Unit> {
        val safeId = sanitizeDocId(log.id)
        var docPath = "users/unknown/streakLogs/$safeId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("streakLogs").document(safeId)
            docPath = docRef.path
            docRef.set(log.toFirestoreCreateMap()).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun importAll(
        tasks: List<ReminderTask>,
        prefs: UserPreferences,
        logs: List<StreakLog>,
        mode: ImportMode
    ): Result<Unit> {
        var path = "users/unknown"
        return try {
            val uid = requireUserId()
            path = "users/$uid"
            if (mode == ImportMode.REPLACE) {
                val existingTasks = db.collection("users").document(uid).collection("tasks").get().await()
                for (doc in existingTasks.documents) {
                    doc.reference.delete().await()
                }
                val existingLogs = db.collection("users").document(uid).collection("streakLogs").get().await()
                for (doc in existingLogs.documents) {
                    doc.reference.delete().await()
                }
            }
            for (task in tasks) {
                upsertTask(task).getOrThrow()
            }
            savePreferences(prefs).getOrThrow()
            for (log in logs) {
                val safeId = sanitizeDocId(log.id)
                val logRef = db.collection("users").document(uid).collection("streakLogs").document(safeId)
                if (!logRef.get().await().exists()) {
                    logRef.set(log.toFirestoreCreateMap()).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }
}
