package com.example.data.sync

import android.content.Context
import android.util.Log
import com.example.R
import com.example.data.local.AppDao
import com.example.data.model.Appointment
import com.example.data.model.AppointmentServiceEntry
import com.example.data.model.AppSettings
import com.example.data.model.BlockedTime
import com.example.data.model.Client
import com.example.data.model.FullBackupData
import com.example.data.model.Product
import com.example.data.model.ServiceItem
import com.example.data.model.SyncTombstone
import com.example.data.model.Transaction
import com.example.notifications.NotificationHelper
import com.example.util.ClientVisitUtils
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentChange
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

class FirestoreSyncManager(
    private val context: Context,
    private val dao: AppDao,
    private val authParam: FirebaseAuth? = null
) {
    private val TAG = "FirestoreSyncManager"

    private var sessionJob: Job? = null
    private var scope: CoroutineScope? = null

    private val db: FirebaseFirestore? by lazy {
        try {
            val dbId = context.getString(R.string.firestore_database_id)
            if (dbId.isNotEmpty() && dbId != "default") {
                FirebaseFirestore.getInstance(dbId)
            } else {
                FirebaseFirestore.getInstance()
            }
        } catch (e: Throwable) {
            Log.e(TAG, "Error initializing FirebaseFirestore with database ID", e)
            try {
                FirebaseFirestore.getInstance()
            } catch (t: Throwable) {
                Log.w(TAG, "FirebaseFirestore unavailable", t)
                null
            }
        }
    }

    private val auth: FirebaseAuth? by lazy {
        authParam ?: try {
            FirebaseAuth.getInstance()
        } catch (_: Throwable) {
            null
        }
    }

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _lastSyncError = MutableStateFlow<String?>(null)
    val lastSyncError: StateFlow<String?> = _lastSyncError.asStateFlow()
    val syncError: StateFlow<String?> = _lastSyncError.asStateFlow()

    private val _lastSyncTime = MutableStateFlow<Long>(0L)
    val lastSyncTime: StateFlow<Long> = _lastSyncTime.asStateFlow()

    @Volatile
    private var activeUserId: String? = null
    private val activeListeners = mutableListOf<ListenerRegistration>()

    private fun isSessionActive(userId: String): Boolean {
        if (userId.isBlank()) return false
        if (activeUserId != userId) return false
        val currentAuthUid = try {
            auth?.currentUser?.uid
        } catch (_: Throwable) {
            null
        }
        return currentAuthUid == null || currentAuthUid == userId
    }

    @Synchronized
    fun startSync(userId: String) {
        if (userId.isBlank()) return
        if (activeUserId == userId && activeListeners.isNotEmpty()) {
            Log.d(TAG, "Sync already active for user $userId, doing refresh instead")
            refreshSync()
            return
        }

        stopSync()
        val job = SupervisorJob()
        sessionJob = job
        val exceptionHandler = CoroutineExceptionHandler { _, throwable ->
            Log.e(TAG, "Uncaught exception in sync coroutine", throwable)
            _lastSyncError.value = throwable.localizedMessage ?: "Erro na sincronização"
            _isSyncing.value = false
        }
        val newScope = CoroutineScope(job + Dispatchers.IO + exceptionHandler)
        scope = newScope
        activeUserId = userId
        Log.d(TAG, "Starting isolated real-time sync for user: $userId")

        attachRealtimeListeners(userId, newScope)
        newScope.launch {
            fullReconcile(userId)
        }
    }

    @Synchronized
    fun stopSync() {
        Log.d(TAG, "Stopping sync and clearing ${activeListeners.size} listeners for user=$activeUserId")
        activeUserId = null
        activeListeners.forEach {
            try {
                it.remove()
            } catch (_: Exception) {
            }
        }
        activeListeners.clear()
        sessionJob?.cancel()
        sessionJob = null
        scope = null
        _isSyncing.value = false
        _lastSyncError.value = null
        _lastSyncTime.value = 0L
    }

    @Synchronized
    fun refreshSync() {
        val uid = activeUserId ?: auth?.currentUser?.uid ?: return
        if (uid.isBlank() || activeUserId != uid) return
        val currentScope = scope ?: return
        if (activeListeners.isEmpty()) {
            attachRealtimeListeners(uid, currentScope)
        }
        currentScope.launch {
            fullReconcile(uid)
        }
    }

    private fun attachRealtimeListeners(userId: String, sessionScope: CoroutineScope) {
        val firestore = db ?: return
        try {
            val userDoc = firestore.collection("users").document(userId)

        // 1. Clients listener
        val clientsReg = userDoc.collection("clients")
            .addSnapshotListener { snapshot, error ->
                if (!isSessionActive(userId)) return@addSnapshotListener
                if (error != null) {
                    Log.w(TAG, "Clients listener error", error)
                    _lastSyncError.value = error.localizedMessage
                    return@addSnapshotListener
                }
                if (snapshot == null) return@addSnapshotListener

                sessionScope.launch {
                    if (!isSessionActive(userId)) return@launch
                    try {
                        for (dc in snapshot.documentChanges) {
                            if (!isSessionActive(userId)) break
                            val doc = dc.document
                            val id = doc.id
                            when (dc.type) {
                                DocumentChange.Type.ADDED, DocumentChange.Type.MODIFIED -> {
                                    if (dao.isDeleted(id, userId)) {
                                        try { doc.reference.delete() } catch (_: Throwable) {}
                                        continue
                                    }
                                    val name = doc.getString("name") ?: ""
                                    val phone = doc.getString("phone") ?: ""
                                    val type = doc.getString("type") ?: "novo"
                                    val notes = doc.getString("notes") ?: ""
                                    val customSince = doc.getString("customSince")
                                    val customLastVisit = doc.getString("customLastVisit")
                                    val birthday = doc.getString("birthday")
                                    val createdAt = doc.getLong("createdAt") ?: System.currentTimeMillis()
                                    val archived = doc.getBoolean("archived") ?: false
                                    val archivedAt = doc.getLong("archivedAt")
                                    val updatedAt = doc.getLong("updatedAt") ?: archivedAt ?: createdAt

                                    val local = dao.getClientById(id, userId)
                                    if (local == null || updatedAt >= local.updatedAt) {
                                        val clientAppts = dao.getAppointmentsByClientSync(id, userId)
                                        val effectiveType = if (clientAppts.isNotEmpty()) {
                                            ClientVisitUtils.resolveClientClassificationType(id, clientAppts)
                                        } else {
                                            type
                                        }
                                        val effectiveLastVisit = if (clientAppts.isNotEmpty()) {
                                            ClientVisitUtils.calculateLastVisitDate(id, clientAppts)
                                        } else {
                                            customLastVisit
                                        }
                                        dao.insertClient(
                                            Client(
                                                id = id,
                                                name = name,
                                                phone = phone,
                                                type = effectiveType,
                                                notes = notes,
                                                customSince = customSince,
                                                customLastVisit = effectiveLastVisit,
                                                birthday = birthday,
                                                createdAt = createdAt,
                                                ownerUid = userId,
                                                archived = archived,
                                                archivedAt = archivedAt,
                                                updatedAt = updatedAt
                                            )
                                        )
                                    }
                                }
                                DocumentChange.Type.REMOVED -> {
                                    dao.deleteClientById(id, userId)
                                }
                            }
                        }
                    } catch (e: Exception) {
                        Log.e(TAG, "Error applying client changes", e)
                    }
                }
            }
        activeListeners.add(clientsReg)

        // 2. Services listener
        val servicesReg = userDoc.collection("services")
            .addSnapshotListener { snapshot, error ->
                if (!isSessionActive(userId)) return@addSnapshotListener
                if (error != null) {
                    Log.w(TAG, "Services listener error", error)
                    return@addSnapshotListener
                }
                if (snapshot == null) return@addSnapshotListener

                sessionScope.launch {
                    if (!isSessionActive(userId)) return@launch
                    try {
                        for (dc in snapshot.documentChanges) {
                            if (!isSessionActive(userId)) break
                            val doc = dc.document
                            val id = doc.id
                            when (dc.type) {
                                DocumentChange.Type.ADDED, DocumentChange.Type.MODIFIED -> {
                                    if (dao.isDeleted(id, userId)) {
                                        try { doc.reference.delete() } catch (_: Throwable) {}
                                        continue
                                    }
                                    val name = doc.getString("name") ?: ""
                                    val duration = doc.getLong("durationMinutes")?.toInt() ?: 30
                                    val price = doc.getDouble("price") ?: 0.0
                                    val updatedAt = doc.getLong("updatedAt") ?: 0L

                                    val local = dao.getServiceById(id, userId)
                                    if (local == null || updatedAt >= local.updatedAt) {
                                        dao.insertService(
                                            ServiceItem(
                                                id = id,
                                                name = name,
                                                durationMinutes = duration,
                                                price = price,
                                                ownerUid = userId
                                            )
                                        )
                                    }
                                }
                                DocumentChange.Type.REMOVED -> {
                                    dao.deleteServiceById(id, userId)
                                }
                            }
                        }
                    } catch (e: Exception) {
                        Log.e(TAG, "Error applying service changes", e)
                    }
                }
            }
        activeListeners.add(servicesReg)

        // 3. Appointments listener
        val appointmentsReg = userDoc.collection("appointments")
            .addSnapshotListener { snapshot, error ->
                if (!isSessionActive(userId)) return@addSnapshotListener
                if (error != null) {
                    Log.w(TAG, "Appointments listener error", error)
                    return@addSnapshotListener
                }
                if (snapshot == null) return@addSnapshotListener

                sessionScope.launch {
                    if (!isSessionActive(userId)) return@launch
                    try {
                        val affectedClientIds = mutableSetOf<String>()
                        for (dc in snapshot.documentChanges) {
                            if (!isSessionActive(userId)) break
                            val doc = dc.document
                            val id = doc.id
                            when (dc.type) {
                                DocumentChange.Type.ADDED, DocumentChange.Type.MODIFIED -> {
                                    if (dao.isDeleted(id, userId)) {
                                        try { doc.reference.delete() } catch (_: Throwable) {}
                                        continue
                                    }
                                    val clientId = doc.getString("clientId") ?: ""
                                    val serviceName = doc.getString("serviceName") ?: ""
                                    val date = doc.getString("date") ?: ""
                                    val time = doc.getString("time") ?: ""
                                    val duration = doc.getLong("duration")?.toInt()
                                        ?: doc.getLong("durationMinutes")?.toInt()
                                        ?: 30
                                    val price = doc.getDouble("value") ?: doc.getDouble("price") ?: 0.0
                                    val paidValue = doc.getDouble("paidValue") ?: 0.0
                                    val status = doc.getString("status") ?: Appointment.STATUS_SCHEDULED
                                    val paymentStatus = doc.getString("paymentStatus") ?: "pendente"
                                    val notes = doc.getString("notes") ?: ""
                                    val transId = doc.getString("transId")
                                    val paidAt = doc.getLong("paidAt")
                                    val recurringFrom = doc.getString("recurringFrom")
                                    val createdAt = doc.getLong("createdAt") ?: System.currentTimeMillis()
                                    val updatedAt = doc.getLong("updatedAt") ?: createdAt

                                    val servicesJson = extractServicesJson(doc)
                                    val clientNameSnapshot = doc.getString("clientNameSnapshot") ?: ""

                                    val local = dao.getAppointmentById(id, userId)
                                    if (local == null || updatedAt >= local.updatedAt) {
                                        if (local != null && local.clientId.isNotBlank()) {
                                            affectedClientIds.add(local.clientId)
                                        }
                                        if (clientId.isNotBlank()) {
                                            affectedClientIds.add(clientId)
                                        }
                                        dao.insertAppointment(
                                            Appointment(
                                                id = id,
                                                clientId = clientId,
                                                service = doc.getString("service") ?: serviceName,
                                                date = date,
                                                time = time,
                                                duration = duration,
                                                value = price,
                                                paidValue = paidValue,
                                                status = status,
                                                paymentStatus = paymentStatus,
                                                notes = notes,
                                                transId = transId,
                                                paidAt = paidAt,
                                                recurringFrom = recurringFrom,
                                                createdAt = createdAt,
                                                ownerUid = userId,
                                                servicesJson = servicesJson,
                                                clientNameSnapshot = clientNameSnapshot,
                                                updatedAt = updatedAt
                                            )
                                        )
                                    }
                                }
                                DocumentChange.Type.REMOVED -> {
                                    val local = dao.getAppointmentById(id, userId)
                                    if (local != null && local.clientId.isNotBlank()) {
                                        affectedClientIds.add(local.clientId)
                                    }
                                    dao.deleteAppointmentById(id, userId)
                                }
                            }
                        }
                        if (affectedClientIds.isNotEmpty() && isSessionActive(userId)) {
                            reconcileClientDerivedFields(
                                userId = userId,
                                targetClientIds = affectedClientIds,
                                pushToRemote = true
                            )
                        }
                        if (isSessionActive(userId)) {
                            NotificationHelper.syncRemindersForUser(context, dao, userId)
                        }
                    } catch (e: Exception) {
                        Log.e(TAG, "Error applying appointment changes", e)
                    }
                }
            }
        activeListeners.add(appointmentsReg)

        // 4. Blocked Times listener
        val blockedTimesReg = userDoc.collection("blocked_times")
            .addSnapshotListener { snapshot, error ->
                if (!isSessionActive(userId)) return@addSnapshotListener
                if (error != null) {
                    Log.w(TAG, "Blocked times listener error", error)
                    return@addSnapshotListener
                }
                if (snapshot == null) return@addSnapshotListener

                sessionScope.launch {
                    if (!isSessionActive(userId)) return@launch
                    try {
                        for (dc in snapshot.documentChanges) {
                            if (!isSessionActive(userId)) break
                            val doc = dc.document
                            val id = doc.id
                            when (dc.type) {
                                DocumentChange.Type.ADDED, DocumentChange.Type.MODIFIED -> {
                                    if (dao.isDeleted(id, userId)) {
                                        try { doc.reference.delete() } catch (_: Throwable) {}
                                        continue
                                    }
                                    val date = doc.getString("date") ?: ""
                                    val startTime = doc.getString("startTime") ?: ""
                                    val endTime = doc.getString("endTime") ?: ""
                                    val reason = doc.getString("reason") ?: ""
                                    val createdAt = doc.getLong("createdAt") ?: System.currentTimeMillis()
                                    val updatedAt = doc.getLong("updatedAt") ?: System.currentTimeMillis()

                                    dao.insertBlockedTime(
                                        BlockedTime(
                                            id = id,
                                            date = date,
                                            startTime = startTime,
                                            endTime = endTime,
                                            reason = reason,
                                            createdAt = createdAt,
                                            updatedAt = updatedAt,
                                            ownerUid = userId
                                        )
                                    )
                                }
                                DocumentChange.Type.REMOVED -> {
                                    dao.deleteBlockedTimeById(id, userId)
                                }
                            }
                        }
                    } catch (e: Exception) {
                        Log.e(TAG, "Error applying blocked time changes", e)
                    }
                }
            }
        activeListeners.add(blockedTimesReg)

        // 5. Settings listener
        val settingsReg = userDoc.collection("settings").document(AppSettings.DEFAULT_ID.toString())
            .addSnapshotListener { snapshot, error ->
                if (!isSessionActive(userId)) return@addSnapshotListener
                if (error != null) {
                    Log.w(TAG, "Settings listener error", error)
                    return@addSnapshotListener
                }
                if (snapshot == null || !snapshot.exists()) return@addSnapshotListener

                sessionScope.launch {
                    if (!isSessionActive(userId)) return@launch
                    try {
                        val companyName = snapshot.getString("businessName") ?: snapshot.getString("companyName")
                        val subtitle = snapshot.getString("businessSubtitle") ?: snapshot.getString("subtitle")
                        val logoBase64 = snapshot.getString("businessLogoBase64")
                        val updatedAt = snapshot.getLong("updatedAt") ?: 0L

                        if (!companyName.isNullOrBlank() || logoBase64 != null) {
                            val local = dao.getSettingsSync(userId)
                            val localCustom = local != null && hasCustomSettings(local)
                            if (local == null || !localCustom || updatedAt >= local.updatedAt) {
                                dao.insertSettings(
                                    (local ?: AppSettings(ownerUid = userId)).copy(
                                        id = AppSettings.DEFAULT_ID,
                                        businessName = companyName?.takeIf { it.isNotBlank() }
                                            ?: (local?.businessName ?: "Meu Negócio"),
                                        businessSubtitle = subtitle
                                            ?: (local?.businessSubtitle ?: "Você está no seu painel de clientes"),
                                        businessLogoBase64 = logoBase64 ?: (local?.businessLogoBase64 ?: ""),
                                        updatedAt = updatedAt,
                                        ownerUid = userId
                                    )
                                )
                            }
                        }
                    } catch (e: Exception) {
                        Log.e(TAG, "Error applying settings change", e)
                    }
                }
            }
        activeListeners.add(settingsReg)

        // 6. Transactions listener
        val transactionsReg = userDoc.collection("transactions")
            .addSnapshotListener { snapshot, error ->
                if (!isSessionActive(userId)) return@addSnapshotListener
                if (error != null) {
                    Log.w(TAG, "Transactions listener error", error)
                    return@addSnapshotListener
                }
                if (snapshot == null) return@addSnapshotListener

                sessionScope.launch {
                    if (!isSessionActive(userId)) return@launch
                    try {
                        for (dc in snapshot.documentChanges) {
                            if (!isSessionActive(userId)) break
                            val doc = dc.document
                            val id = doc.id
                            when (dc.type) {
                                DocumentChange.Type.ADDED, DocumentChange.Type.MODIFIED -> {
                                    if (dao.isDeleted(id, userId)) {
                                        try { doc.reference.delete() } catch (_: Throwable) {}
                                        continue
                                    }
                                    val type = doc.getString("type") ?: "entrada"
                                    val desc = doc.getString("desc") ?: ""
                                    val value = doc.getDouble("value") ?: 0.0
                                    val date = doc.getString("date") ?: ""
                                    val clientId = doc.getString("clientId")
                                    val paymentMethod = doc.getString("paymentMethod")
                                    val appointmentId = doc.getString("appointmentId")
                                    val auto = doc.getBoolean("auto") ?: false
                                    val createdAt = doc.getLong("createdAt") ?: System.currentTimeMillis()
                                    val clientNameSnapshot = doc.getString("clientNameSnapshot") ?: ""

                                    dao.insertTransaction(
                                        Transaction(
                                            id = id,
                                            type = type,
                                            desc = desc,
                                            value = value,
                                            date = date,
                                            clientId = clientId,
                                            paymentMethod = paymentMethod,
                                            appointmentId = appointmentId,
                                            auto = auto,
                                            createdAt = createdAt,
                                            ownerUid = userId,
                                            clientNameSnapshot = clientNameSnapshot
                                        )
                                    )
                                }
                                DocumentChange.Type.REMOVED -> {
                                    dao.deleteTransactionById(id, userId)
                                }
                            }
                        }
                    } catch (e: Exception) {
                        Log.e(TAG, "Error applying transaction changes", e)
                    }
                }
            }
        activeListeners.add(transactionsReg)

        // 7. Products listener
        val productsReg = userDoc.collection("products")
            .addSnapshotListener { snapshot, error ->
                if (!isSessionActive(userId)) return@addSnapshotListener
                if (error != null) {
                    Log.w(TAG, "Products listener error", error)
                    return@addSnapshotListener
                }
                if (snapshot == null) return@addSnapshotListener

                sessionScope.launch {
                    if (!isSessionActive(userId)) return@launch
                    try {
                        for (dc in snapshot.documentChanges) {
                            if (!isSessionActive(userId)) break
                            val doc = dc.document
                            val id = doc.id
                            when (dc.type) {
                                DocumentChange.Type.ADDED, DocumentChange.Type.MODIFIED -> {
                                    if (dao.isDeleted(id, userId)) {
                                        try { doc.reference.delete() } catch (_: Throwable) {}
                                        continue
                                    }
                                    val name = doc.getString("name") ?: ""
                                    val qty = (doc.getLong("qty") ?: 0L).toInt()
                                    val minQty = (doc.getLong("minQty") ?: 1L).toInt()
                                    val cost = doc.getDouble("cost") ?: 0.0
                                    val price = doc.getDouble("price") ?: 0.0

                                    dao.insertProduct(
                                        Product(
                                            id = id,
                                            name = name,
                                            qty = qty,
                                            minQty = minQty,
                                            cost = cost,
                                            price = price,
                                            ownerUid = userId
                                        )
                                    )
                                }
                                DocumentChange.Type.REMOVED -> {
                                    dao.deleteProductById(id, userId)
                                }
                            }
                        }
                    } catch (e: Exception) {
                        Log.e(TAG, "Error applying product changes", e)
                    }
                }
            }
        activeListeners.add(productsReg)

        // 8. Tombstones listener (deletions across devices)
        val tombstonesReg = userDoc.collection("tombstones")
            .addSnapshotListener { snapshot, error ->
                if (!isSessionActive(userId)) return@addSnapshotListener
                if (error != null) return@addSnapshotListener
                if (snapshot == null) return@addSnapshotListener

                sessionScope.launch {
                    if (!isSessionActive(userId)) return@launch
                    try {
                        for (doc in snapshot.documents) {
                            if (!isSessionActive(userId)) break
                            val entityId = doc.id
                            val entityType = doc.getString("entityType") ?: ""
                            val deletedAt = doc.getLong("deletedAt") ?: System.currentTimeMillis()

                            dao.insertTombstone(SyncTombstone(entityId, entityType, deletedAt, ownerUid = userId))
                            when (entityType) {
                                "client" -> dao.deleteClientById(entityId, userId)
                                "service" -> dao.deleteServiceById(entityId, userId)
                                "appointment" -> dao.deleteAppointmentById(entityId, userId)
                                "blocked_time" -> dao.deleteBlockedTimeById(entityId, userId)
                                "transaction" -> dao.deleteTransactionById(entityId, userId)
                                "product" -> dao.deleteProductById(entityId, userId)
                            }
                        }
                    } catch (e: Exception) {
                        Log.e(TAG, "Error applying tombstones", e)
                    }
                }
            }
        activeListeners.add(tombstonesReg)
        } catch (t: Throwable) {
            Log.e(TAG, "Error attaching realtime listeners", t)
        }
    }

    suspend fun fullReconcile(userId: String) {
        if (!isSessionActive(userId)) return
        val firestore = db ?: return
        try {
            _isSyncing.value = true
            _lastSyncError.value = null
            Log.d(TAG, "Starting isolated bidirectional reconciliation for $userId")

            val userDoc = firestore.collection("users").document(userId)

            // 1. Sync Settings strictly for userId
            val settingsSnap = userDoc.collection("settings").document(AppSettings.DEFAULT_ID.toString()).get().await()
            if (!isSessionActive(userId)) return
            val localSettings = dao.getSettingsSync(userId)

            if (settingsSnap.exists()) {
                val remoteName = settingsSnap.getString("businessName") ?: settingsSnap.getString("companyName")
                val remoteSub = settingsSnap.getString("businessSubtitle") ?: settingsSnap.getString("subtitle")
                val remoteLogo = settingsSnap.getString("businessLogoBase64")
                val remoteUpdatedAt = settingsSnap.getLong("updatedAt") ?: 0L

                if (!remoteName.isNullOrBlank() || remoteLogo != null) {
                    val localCustom = localSettings != null && hasCustomSettings(localSettings)
                    if (localSettings == null || !localCustom || remoteUpdatedAt >= localSettings.updatedAt) {
                        dao.insertSettings(
                            (localSettings ?: AppSettings(ownerUid = userId)).copy(
                                id = AppSettings.DEFAULT_ID,
                                businessName = remoteName?.takeIf { it.isNotBlank() }
                                    ?: (localSettings?.businessName ?: "Meu Negócio"),
                                businessSubtitle = remoteSub
                                    ?: (localSettings?.businessSubtitle ?: "Você está no seu painel de clientes"),
                                businessLogoBase64 = remoteLogo ?: (localSettings?.businessLogoBase64 ?: ""),
                                updatedAt = remoteUpdatedAt,
                                ownerUid = userId
                            )
                        )
                    } else if (localSettings.updatedAt > remoteUpdatedAt && localCustom) {
                        pushSettings(localSettings, userId)
                    }
                } else if (localSettings != null && hasCustomSettings(localSettings)) {
                    pushSettings(localSettings, userId)
                }
            } else if (localSettings != null && hasCustomSettings(localSettings)) {
                pushSettings(localSettings, userId)
            }

            // 2. Sync Tombstones strictly for userId
            val tombstonesSnap = userDoc.collection("tombstones").get().await()
            if (!isSessionActive(userId)) return
            val remoteTombstoneIds = mutableSetOf<String>()
            for (doc in tombstonesSnap.documents) {
                if (!isSessionActive(userId)) return
                val entityId = doc.id
                remoteTombstoneIds.add(entityId)
                val entityType = doc.getString("entityType") ?: ""
                val deletedAt = doc.getLong("deletedAt") ?: System.currentTimeMillis()
                dao.insertTombstone(SyncTombstone(entityId, entityType, deletedAt, ownerUid = userId))
                when (entityType) {
                    "client" -> dao.deleteClientById(entityId, userId)
                    "service" -> dao.deleteServiceById(entityId, userId)
                    "appointment" -> dao.deleteAppointmentById(entityId, userId)
                    "blocked_time" -> dao.deleteBlockedTimeById(entityId, userId)
                    "transaction" -> dao.deleteTransactionById(entityId, userId)
                    "product" -> dao.deleteProductById(entityId, userId)
                }
            }

            val localTombstones = dao.getAllTombstones(userId)
            for (ts in localTombstones) {
                if (!isSessionActive(userId)) return
                if (!remoteTombstoneIds.contains(ts.entityId)) {
                    try {
                        userDoc.collection("tombstones").document(ts.entityId).set(
                            mapOf(
                                "entityType" to ts.entityType,
                                "deletedAt" to ts.deletedAt
                            )
                        ).await()
                    } catch (_: Throwable) {}
                }
            }

            // 3. Sync Clients strictly for userId
            val clientsSnap = userDoc.collection("clients").get().await()
            if (!isSessionActive(userId)) return
            val remoteClientMap = mutableMapOf<String, Client>()
            for (doc in clientsSnap.documents) {
                val id = doc.id
                if (dao.isDeleted(id, userId)) {
                    try { doc.reference.delete().await() } catch (_: Throwable) {}
                    continue
                }
                val createdAt = doc.getLong("createdAt") ?: System.currentTimeMillis()
                val archived = doc.getBoolean("archived") ?: false
                val archivedAt = doc.getLong("archivedAt")
                val updatedAt = doc.getLong("updatedAt") ?: archivedAt ?: createdAt
                val c = Client(
                    id = id,
                    name = doc.getString("name") ?: "",
                    phone = doc.getString("phone") ?: "",
                    type = doc.getString("type") ?: "novo",
                    notes = doc.getString("notes") ?: "",
                    customSince = doc.getString("customSince"),
                    customLastVisit = doc.getString("customLastVisit"),
                    birthday = doc.getString("birthday"),
                    createdAt = createdAt,
                    ownerUid = userId,
                    archived = archived,
                    archivedAt = archivedAt,
                    updatedAt = updatedAt
                )
                remoteClientMap[id] = c
            }

            val localClients = dao.getAllClientsSync(userId)
            val localClientMap = localClients.associateBy { it.id }

            for ((id, remote) in remoteClientMap) {
                if (!isSessionActive(userId)) return
                val local = localClientMap[id]
                if (local == null || remote.updatedAt > local.updatedAt) {
                    dao.insertClient(remote)
                }
            }
            for (local in localClients) {
                if (!isSessionActive(userId)) return
                if (dao.isDeleted(local.id, userId)) continue
                val remote = remoteClientMap[local.id]
                if (remote == null || local.updatedAt > remote.updatedAt) {
                    pushClient(local, userId)
                }
            }

            // 4. Sync Services strictly for userId
            val servicesSnap = userDoc.collection("services").get().await()
            if (!isSessionActive(userId)) return
            val remoteServiceMap = mutableMapOf<String, ServiceItem>()
            for (doc in servicesSnap.documents) {
                val id = doc.id
                if (dao.isDeleted(id, userId)) {
                    try { doc.reference.delete().await() } catch (_: Throwable) {}
                    continue
                }
                val s = ServiceItem(
                    id = id,
                    name = doc.getString("name") ?: "",
                    durationMinutes = doc.getLong("durationMinutes")?.toInt() ?: 30,
                    price = doc.getDouble("price") ?: 0.0,
                    ownerUid = userId
                )
                remoteServiceMap[id] = s
            }

            val localServices = dao.getAllServicesSync(userId)
            val localServiceMap = localServices.associateBy { it.id }

            for ((id, remote) in remoteServiceMap) {
                if (!isSessionActive(userId)) return
                val local = localServiceMap[id]
                if (local == null || remote.updatedAt > local.updatedAt) {
                    dao.insertService(remote)
                }
            }
            for (local in localServices) {
                if (!isSessionActive(userId)) return
                if (dao.isDeleted(local.id, userId)) continue
                val remote = remoteServiceMap[local.id]
                if (remote == null || local.updatedAt > remote.updatedAt) {
                    pushService(local, userId)
                }
            }

            // 5. Sync Appointments strictly for userId
            val appointmentsSnap = userDoc.collection("appointments").get().await()
            if (!isSessionActive(userId)) return
            val remoteApptMap = mutableMapOf<String, Appointment>()
            for (doc in appointmentsSnap.documents) {
                val id = doc.id
                if (dao.isDeleted(id, userId)) {
                    try { doc.reference.delete().await() } catch (_: Throwable) {}
                    continue
                }
                val createdAt = doc.getLong("createdAt") ?: System.currentTimeMillis()
                val updatedAt = doc.getLong("updatedAt") ?: createdAt
                val a = Appointment(
                    id = id,
                    clientId = doc.getString("clientId") ?: "",
                    service = doc.getString("service") ?: doc.getString("serviceName") ?: "",
                    date = doc.getString("date") ?: "",
                    time = doc.getString("time") ?: "",
                    duration = doc.getLong("duration")?.toInt()
                        ?: doc.getLong("durationMinutes")?.toInt()
                        ?: 30,
                    value = doc.getDouble("value") ?: doc.getDouble("price") ?: 0.0,
                    paidValue = doc.getDouble("paidValue") ?: 0.0,
                    status = doc.getString("status") ?: Appointment.STATUS_SCHEDULED,
                    paymentStatus = doc.getString("paymentStatus") ?: "pendente",
                    notes = doc.getString("notes") ?: "",
                    transId = doc.getString("transId"),
                    paidAt = doc.getLong("paidAt"),
                    recurringFrom = doc.getString("recurringFrom"),
                    createdAt = createdAt,
                    ownerUid = userId,
                    servicesJson = extractServicesJson(doc),
                    clientNameSnapshot = doc.getString("clientNameSnapshot") ?: "",
                    updatedAt = updatedAt
                )
                remoteApptMap[id] = a
            }

            val localAppts = dao.getAllAppointmentsSync(userId)
            val localApptMap = localAppts.associateBy { it.id }

            for ((id, remote) in remoteApptMap) {
                if (!isSessionActive(userId)) return
                val local = localApptMap[id]
                if (local == null || remote.updatedAt > local.updatedAt) {
                    dao.insertAppointment(remote)
                }
            }
            for (local in localAppts) {
                if (!isSessionActive(userId)) return
                if (dao.isDeleted(local.id, userId)) continue
                val remote = remoteApptMap[local.id]
                if (remote == null || local.updatedAt > remote.updatedAt) {
                    pushAppointment(local, userId)
                }
            }

            // Reconcile each client's customLastVisit and classification type from reconciled appointment history
            if (isSessionActive(userId)) {
                reconcileClientDerivedFields(
                    userId = userId,
                    targetClientIds = null,
                    remoteClientMap = remoteClientMap,
                    pushToRemote = true
                )
                NotificationHelper.syncRemindersForUser(context, dao, userId)
            }

            // 6. Sync Blocked Times strictly for userId
            val blockedSnap = userDoc.collection("blocked_times").get().await()
            if (!isSessionActive(userId)) return
            val remoteBlockedMap = mutableMapOf<String, BlockedTime>()
            for (doc in blockedSnap.documents) {
                val id = doc.id
                if (dao.isDeleted(id, userId)) {
                    try { doc.reference.delete().await() } catch (_: Throwable) {}
                    continue
                }
                val bt = BlockedTime(
                    id = id,
                    date = doc.getString("date") ?: "",
                    startTime = doc.getString("startTime") ?: "",
                    endTime = doc.getString("endTime") ?: "",
                    reason = doc.getString("reason") ?: "",
                    createdAt = doc.getLong("createdAt") ?: System.currentTimeMillis(),
                    updatedAt = doc.getLong("updatedAt") ?: System.currentTimeMillis(),
                    ownerUid = userId
                )
                remoteBlockedMap[id] = bt
            }

            val localBlocked = dao.getAllBlockedTimesSync(userId)
            val localBlockedMap = localBlocked.associateBy { it.id }

            for ((id, remote) in remoteBlockedMap) {
                if (!isSessionActive(userId)) return
                val local = localBlockedMap[id]
                if (local == null || remote.updatedAt > local.updatedAt) {
                    dao.insertBlockedTime(remote)
                }
            }
            for (local in localBlocked) {
                if (!isSessionActive(userId)) return
                if (dao.isDeleted(local.id, userId)) continue
                val remote = remoteBlockedMap[local.id]
                if (remote == null || local.updatedAt > remote.updatedAt) {
                    pushBlockedTime(local, userId)
                }
            }

            // 7. Sync Transactions strictly for userId
            val transSnap = userDoc.collection("transactions").get().await()
            if (!isSessionActive(userId)) return
            val remoteTransMap = mutableMapOf<String, Transaction>()
            for (doc in transSnap.documents) {
                val id = doc.id
                if (dao.isDeleted(id, userId)) {
                    try { doc.reference.delete().await() } catch (_: Throwable) {}
                    continue
                }
                val t = Transaction(
                    id = id,
                    type = doc.getString("type") ?: "entrada",
                    desc = doc.getString("desc") ?: "",
                    value = doc.getDouble("value") ?: 0.0,
                    date = doc.getString("date") ?: "",
                    clientId = doc.getString("clientId"),
                    paymentMethod = doc.getString("paymentMethod"),
                    appointmentId = doc.getString("appointmentId"),
                    auto = doc.getBoolean("auto") ?: false,
                    createdAt = doc.getLong("createdAt") ?: System.currentTimeMillis(),
                    ownerUid = userId,
                    clientNameSnapshot = doc.getString("clientNameSnapshot") ?: ""
                )
                remoteTransMap[id] = t
            }

            val localTrans = dao.getAllTransactionsSync(userId)
            val localTransMap = localTrans.associateBy { it.id }

            for ((id, remote) in remoteTransMap) {
                if (!isSessionActive(userId)) return
                val local = localTransMap[id]
                if (local == null) {
                    dao.insertTransaction(remote)
                }
            }
            for (local in localTrans) {
                if (!isSessionActive(userId)) return
                if (dao.isDeleted(local.id, userId)) continue
                val remote = remoteTransMap[local.id]
                if (remote == null) {
                    pushTransaction(local, userId)
                }
            }

            // 8. Sync Products strictly for userId
            val prodSnap = userDoc.collection("products").get().await()
            if (!isSessionActive(userId)) return
            val remoteProdMap = mutableMapOf<String, Product>()
            for (doc in prodSnap.documents) {
                val id = doc.id
                if (dao.isDeleted(id, userId)) {
                    try { doc.reference.delete().await() } catch (_: Throwable) {}
                    continue
                }
                val p = Product(
                    id = id,
                    name = doc.getString("name") ?: "",
                    qty = (doc.getLong("qty") ?: 0L).toInt(),
                    minQty = (doc.getLong("minQty") ?: 1L).toInt(),
                    cost = doc.getDouble("cost") ?: 0.0,
                    price = doc.getDouble("price") ?: 0.0,
                    ownerUid = userId
                )
                remoteProdMap[id] = p
            }

            val localProds = dao.getAllProductsSync(userId)
            val localProdMap = localProds.associateBy { it.id }

            for ((id, remote) in remoteProdMap) {
                if (!isSessionActive(userId)) return
                val local = localProdMap[id]
                if (local == null) {
                    dao.insertProduct(remote)
                }
            }
            for (local in localProds) {
                if (!isSessionActive(userId)) return
                if (dao.isDeleted(local.id, userId)) continue
                val remote = remoteProdMap[local.id]
                if (remote == null) {
                    pushProduct(local, userId)
                }
            }

            if (isSessionActive(userId)) {
                Log.d(TAG, "Full isolated reconcile complete for $userId")
                _lastSyncTime.value = System.currentTimeMillis()
                _lastSyncError.value = null
            }
        } catch (ce: kotlinx.coroutines.CancellationException) {
            throw ce
        } catch (e: Throwable) {
            if (isSessionActive(userId)) {
                Log.e(TAG, "Error in fullReconcile", e)
                _lastSyncError.value = e.localizedMessage
            }
        } finally {
            if (activeUserId == userId || activeUserId == null) {
                _isSyncing.value = false
            }
        }
    }

    internal suspend fun reconcileClientDerivedFields(
        userId: String,
        targetClientIds: Collection<String>? = null,
        remoteClientMap: Map<String, Client> = emptyMap(),
        pushToRemote: Boolean = true
    ) {
        val reconciledAppts = dao.getAllAppointmentsSync(userId)
        val apptsByClient = reconciledAppts.groupBy { it.clientId }
        val clientsToCheck = if (targetClientIds != null) {
            targetClientIds.distinct().mapNotNull { cid -> dao.getClientById(cid, userId) }
        } else {
            dao.getAllClientsSync(userId)
        }
        for (client in clientsToCheck) {
            if (dao.isDeleted(client.id, userId)) continue
            val clientAppts = apptsByClient[client.id].orEmpty()
            val calculatedLastVisit = ClientVisitUtils.calculateLastVisitDate(client.id, clientAppts)
            val calculatedType = ClientVisitUtils.resolveClientClassificationType(client.id, clientAppts)
            val needsLocalUpdate = client.customLastVisit != calculatedLastVisit || client.type != calculatedType
            val updated = if (needsLocalUpdate) {
                val now = System.currentTimeMillis()
                client.copy(
                    customLastVisit = calculatedLastVisit,
                    type = calculatedType,
                    updatedAt = maxOf(now, client.updatedAt + 1L),
                    ownerUid = userId
                ).also {
                    dao.insertClient(it)
                }
            } else {
                client.copy(ownerUid = userId)
            }
            val remoteClient = remoteClientMap[client.id]
            val remoteOutOfSync = remoteClient != null &&
                (remoteClient.customLastVisit != calculatedLastVisit || remoteClient.type != calculatedType)
            if (pushToRemote && (needsLocalUpdate || remoteOutOfSync)) {
                pushClient(updated, userId)
            }
        }
    }

    // Direct Pushes for Immediate Sync (strictly guarded by activeUserId & entity.ownerUid)
    fun pushClient(client: Client, userId: String? = activeUserId ?: auth?.currentUser?.uid) {
        val uid = userId?.takeIf { it.isNotBlank() } ?: return
        if (!isSessionActive(uid)) return
        if (client.ownerUid.isNotBlank() && client.ownerUid != uid) return
        val firestore = db ?: return
        val stamped = client.copy(ownerUid = uid)
        scope?.launch {
            if (!isSessionActive(uid)) return@launch
            try {
                if (dao.isDeleted(stamped.id, uid)) return@launch
                firestore.collection("users").document(uid)
                    .collection("clients").document(stamped.id)
                    .set(stamped, SetOptions.merge())
                    .await()
                firestore.collection("users").document(uid)
                    .collection("tombstones").document(stamped.id)
                    .delete()
                    .await()
            } catch (e: Throwable) {
                Log.e(TAG, "Error pushing client ${stamped.id}", e)
            }
        }
    }

    fun pushService(service: ServiceItem, userId: String? = activeUserId ?: auth?.currentUser?.uid) {
        val uid = userId?.takeIf { it.isNotBlank() } ?: return
        if (!isSessionActive(uid)) return
        if (service.ownerUid.isNotBlank() && service.ownerUid != uid) return
        val firestore = db ?: return
        val stamped = service.copy(ownerUid = uid)
        scope?.launch {
            if (!isSessionActive(uid)) return@launch
            try {
                if (dao.isDeleted(stamped.id, uid)) return@launch
                firestore.collection("users").document(uid)
                    .collection("services").document(stamped.id)
                    .set(stamped, SetOptions.merge())
                    .await()
                firestore.collection("users").document(uid)
                    .collection("tombstones").document(stamped.id)
                    .delete()
                    .await()
            } catch (e: Throwable) {
                Log.e(TAG, "Error pushing service ${stamped.id}", e)
            }
        }
    }

    fun pushAppointment(appointment: Appointment, userId: String? = activeUserId ?: auth?.currentUser?.uid) {
        val uid = userId?.takeIf { it.isNotBlank() } ?: return
        if (!isSessionActive(uid)) return
        if (appointment.ownerUid.isNotBlank() && appointment.ownerUid != uid) return
        val firestore = db ?: return
        val stamped = appointment.copy(ownerUid = uid)
        scope?.launch {
            if (!isSessionActive(uid)) return@launch
            try {
                if (dao.isDeleted(stamped.id, uid)) return@launch
                firestore.collection("users").document(uid)
                    .collection("appointments").document(stamped.id)
                    .set(stamped, SetOptions.merge())
                    .await()
                firestore.collection("users").document(uid)
                    .collection("tombstones").document(stamped.id)
                    .delete()
                    .await()
            } catch (e: Throwable) {
                Log.e(TAG, "Error pushing appointment ${stamped.id}", e)
            }
        }
    }

    fun pushBlockedTime(blockedTime: BlockedTime, userId: String? = activeUserId ?: auth?.currentUser?.uid) {
        val uid = userId?.takeIf { it.isNotBlank() } ?: return
        if (!isSessionActive(uid)) return
        if (blockedTime.ownerUid.isNotBlank() && blockedTime.ownerUid != uid) return
        val firestore = db ?: return
        val stamped = blockedTime.copy(ownerUid = uid)
        scope?.launch {
            if (!isSessionActive(uid)) return@launch
            try {
                if (dao.isDeleted(stamped.id, uid)) return@launch
                firestore.collection("users").document(uid)
                    .collection("blocked_times").document(stamped.id)
                    .set(stamped, SetOptions.merge())
                    .await()
                firestore.collection("users").document(uid)
                    .collection("tombstones").document(stamped.id)
                    .delete()
                    .await()
            } catch (e: Throwable) {
                Log.e(TAG, "Error pushing blocked time ${stamped.id}", e)
            }
        }
    }

    fun pushTransaction(transaction: Transaction, userId: String? = activeUserId ?: auth?.currentUser?.uid) {
        val uid = userId?.takeIf { it.isNotBlank() } ?: return
        if (!isSessionActive(uid)) return
        if (transaction.ownerUid.isNotBlank() && transaction.ownerUid != uid) return
        val firestore = db ?: return
        val stamped = transaction.copy(ownerUid = uid)
        scope?.launch {
            if (!isSessionActive(uid)) return@launch
            try {
                if (dao.isDeleted(stamped.id, uid)) return@launch
                firestore.collection("users").document(uid)
                    .collection("transactions").document(stamped.id)
                    .set(stamped, SetOptions.merge())
                    .await()
                firestore.collection("users").document(uid)
                    .collection("tombstones").document(stamped.id)
                    .delete()
                    .await()
            } catch (e: Throwable) {
                Log.e(TAG, "Error pushing transaction ${stamped.id}", e)
            }
        }
    }

    fun pushProduct(product: Product, userId: String? = activeUserId ?: auth?.currentUser?.uid) {
        val uid = userId?.takeIf { it.isNotBlank() } ?: return
        if (!isSessionActive(uid)) return
        if (product.ownerUid.isNotBlank() && product.ownerUid != uid) return
        val firestore = db ?: return
        val stamped = product.copy(ownerUid = uid)
        scope?.launch {
            if (!isSessionActive(uid)) return@launch
            try {
                if (dao.isDeleted(stamped.id, uid)) return@launch
                firestore.collection("users").document(uid)
                    .collection("products").document(stamped.id)
                    .set(stamped, SetOptions.merge())
                    .await()
                firestore.collection("users").document(uid)
                    .collection("tombstones").document(stamped.id)
                    .delete()
                    .await()
            } catch (e: Throwable) {
                Log.e(TAG, "Error pushing product ${stamped.id}", e)
            }
        }
    }

    private fun extractServicesJson(doc: com.google.firebase.firestore.DocumentSnapshot): String {
        val direct = doc.getString("servicesJson")
        if (!direct.isNullOrBlank()) return direct
        val rawList = doc.get("services") as? List<*> ?: return ""
        val parsed = rawList.mapNotNull { item ->
            val map = item as? Map<*, *> ?: return@mapNotNull null
            val name = (map["name"] as? String)?.trim().orEmpty()
            if (name.isEmpty()) return@mapNotNull null
            val serviceId = (map["serviceId"] as? String) ?: (map["id"] as? String) ?: ""
            val price = (map["price"] as? Number)?.toDouble() ?: 0.0
            val durationMinutes = (map["durationMinutes"] as? Number)?.toInt()
                ?: (map["duration"] as? Number)?.toInt()
                ?: 30
            AppointmentServiceEntry(
                serviceId = serviceId,
                name = name,
                price = price,
                durationMinutes = durationMinutes.coerceAtLeast(5)
            )
        }
        return Appointment.encodeServices(parsed)
    }

    private fun hasCustomSettings(settings: AppSettings): Boolean {
        return settings.businessName != "Meu Negócio" ||
            settings.businessSubtitle != "Você está no seu painel de clientes" ||
            settings.businessLogoBase64.isNotBlank() ||
            settings.updatedAt > 0L
    }

    fun pushSettings(settings: AppSettings, userId: String? = activeUserId ?: auth?.currentUser?.uid) {
        val uid = userId?.takeIf { it.isNotBlank() } ?: return
        if (!isSessionActive(uid)) return
        if (settings.ownerUid.isNotBlank() && settings.ownerUid != uid) return
        val firestore = db ?: return
        val stamped = settings.copy(ownerUid = uid)
        scope?.launch {
            if (!isSessionActive(uid)) return@launch
            try {
                firestore.collection("users").document(uid)
                    .collection("settings").document(AppSettings.DEFAULT_ID.toString())
                    .set(stamped, SetOptions.merge())
                    .await()
            } catch (e: Throwable) {
                Log.e(TAG, "Error pushing settings", e)
            }
        }
    }

    fun pushDeletion(entityId: String, entityType: String, userId: String? = activeUserId ?: auth?.currentUser?.uid) {
        val uid = userId?.takeIf { it.isNotBlank() } ?: return
        if (!isSessionActive(uid)) return
        val firestore = db ?: return
        scope?.launch {
            if (!isSessionActive(uid)) return@launch
            try {
                val tombstone = SyncTombstone(entityId, entityType, System.currentTimeMillis(), ownerUid = uid)
                dao.insertTombstone(tombstone)

                val userDoc = firestore.collection("users").document(uid)
                val collectionName = when (entityType) {
                    "client" -> "clients"
                    "service" -> "services"
                    "appointment" -> "appointments"
                    "blocked_time" -> "blocked_times"
                    "transaction" -> "transactions"
                    "product" -> "products"
                    else -> null
                }
                if (collectionName != null) {
                    userDoc.collection(collectionName).document(entityId).delete().await()
                }
                userDoc.collection("tombstones").document(entityId).set(
                    mapOf(
                        "entityType" to entityType,
                        "deletedAt" to tombstone.deletedAt
                    )
                ).await()
            } catch (e: Throwable) {
                Log.e(TAG, "Error pushing deletion for $entityId", e)
            }
        }
    }

    suspend fun wipeCloudData(userId: String) {
        if (userId.isBlank() || !isSessionActive(userId)) return
        val firestore = db ?: return
        try {
            _isSyncing.value = true
            val userDoc = firestore.collection("users").document(userId)

            val collections = listOf("clients", "services", "appointments", "blocked_times", "settings", "tombstones", "transactions", "products")
            for (col in collections) {
                val docs = userDoc.collection(col).get().await()
                for (d in docs.documents) {
                    d.reference.delete().await()
                }
            }
            Log.d(TAG, "All cloud data wiped strictly for user: $userId")
        } catch (ce: kotlinx.coroutines.CancellationException) {
            throw ce
        } catch (e: Throwable) {
            Log.e(TAG, "Error wiping cloud data", e)
            _lastSyncError.value = e.localizedMessage
        } finally {
            _isSyncing.value = false
        }
    }
}
