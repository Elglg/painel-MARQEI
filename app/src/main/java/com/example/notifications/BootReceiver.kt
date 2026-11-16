package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.local.AppDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action == Intent.ACTION_BOOT_COMPLETED ||
            intent?.action == Intent.ACTION_MY_PACKAGE_REPLACED
        ) {
            val pendingResult = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    try {
                        com.google.firebase.FirebaseApp.initializeApp(context.applicationContext)
                    } catch (_: Throwable) {
                    }
                    val uid = try {
                        com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid
                    } catch (_: Throwable) {
                        null
                    }
                    if (uid.isNullOrBlank()) return@launch
                    val db = AppDatabase.getDatabase(context)
                    NotificationHelper.syncRemindersForUser(
                        context = context,
                        dao = db.appDao(),
                        userId = uid
                    )
                } catch (_: Throwable) {
                } finally {
                    try {
                        pendingResult.finish()
                    } catch (_: Throwable) {
                    }
                }
            }
        }
    }
}
