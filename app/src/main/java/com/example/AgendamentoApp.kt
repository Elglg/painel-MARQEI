package com.example

import android.app.Application
import com.example.data.local.AppDatabase
import com.example.data.repository.AppRepository
import com.example.data.sync.FirestoreSyncManager
import com.example.notifications.NotificationHelper
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class AgendamentoApp : Application() {

    lateinit var database: AppDatabase
        private set

    lateinit var syncManager: FirestoreSyncManager
        private set

    lateinit var repository: AppRepository
        private set

    lateinit var subscriptionRepository: com.example.data.repository.SubscriptionRepository
        private set

    lateinit var staffWorkspaceRepository: com.example.data.repository.StaffWorkspaceRepository
        private set

    var firebaseAuth: FirebaseAuth? = null
        private set

    override fun onCreate() {
        super.onCreate()
        database = AppDatabase.getDatabase(this)
        firebaseAuth = try {
            com.google.firebase.FirebaseApp.initializeApp(this)
            FirebaseAuth.getInstance()
        } catch (_: Throwable) {
            null
        }
        val initialUid = firebaseAuth?.currentUser?.uid
        subscriptionRepository = com.example.data.repository.SubscriptionRepository(this)
        staffWorkspaceRepository = com.example.data.repository.StaffWorkspaceRepository(this)
        syncManager = FirestoreSyncManager(this, database.appDao(), firebaseAuth)
        repository = AppRepository(database.appDao(), syncManager, initialUid)

        if (!initialUid.isNullOrBlank()) {
            syncManager.startSync(initialUid)
        }

        try {
            NotificationHelper.createNotificationChannel(this)
        } catch (_: Throwable) {
        }
    }
}
