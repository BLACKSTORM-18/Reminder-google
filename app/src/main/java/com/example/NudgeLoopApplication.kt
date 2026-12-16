package com.example

import android.app.Application
import com.example.alarm.NotificationToneManager
import com.example.data.ReminderRepository
import com.example.data.cloud.FirestoreRepository
import com.example.data.local.AppModeDataStore
import com.example.data.local.LocalRoomRepository
import com.example.data.local.NudgeDatabase
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class NudgeLoopApplication : Application() {

    val database: NudgeDatabase by lazy { NudgeDatabase.getInstance(this) }
    val modeDataStore: AppModeDataStore by lazy { AppModeDataStore(this) }
    val localRepo: LocalRoomRepository by lazy { LocalRoomRepository(database) }

    val firestore: FirebaseFirestore by lazy {
        FirebaseFirestore.getInstance(getString(R.string.firestore_database_id))
    }

    val cloudRepo: FirestoreRepository by lazy { FirestoreRepository(firestore) }
    val toneManager: NotificationToneManager by lazy { NotificationToneManager(this) }

    override fun onCreate() {
        super.onCreate()
        toneManager.ensureBaseChannels()
    }

    fun repositoryForActiveSession(): ReminderRepository {
        val uid = Firebase.auth.currentUser?.uid
        return ReminderRepository(
            userId = uid,
            localRepo = localRepo,
            cloudRepo = cloudRepo
        )
    }

    fun repositoryForUser(userId: String?): ReminderRepository {
        return ReminderRepository(
            userId = userId,
            localRepo = localRepo,
            cloudRepo = cloudRepo
        )
    }
}
