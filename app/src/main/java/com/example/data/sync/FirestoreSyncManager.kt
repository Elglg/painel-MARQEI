package com.example.data.sync

import android.content.Context
import android.util.Log
import com.example.R
import com.example.data.local.AppDao
import com.example.data.model.Appointment
import com.example.data.model.AppointmentProductEntry
import com.example.data.model.AppointmentServiceEntry
import com.example.data.model.AppSettings
import com.example.data.model.BlockedTime
import com.example.data.model.Client
import com.example.data.model.FullBackupData
import com.example.data.model.OnlineBookingRequest
import com.example.data.model.Product
import com.example.data.model.Professional
import com.example.data.model.ServiceItem
import com.example.data.model.SyncTombstone
import com.example.data.model.Transaction
import com.example.notifications.NotificationHelper
import com.example.util.BookingLinkUtils
import com.example.util.BusinessLogoUtils
import com.example.util.ClientVisitUtils
import com.example.util.PublicBookingPublishLayer
import com.example.util.PublicBookingSyncOutcome
import com.example.data.model.UserSubscription
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentChange
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import java.util.Locale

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

    private val _lastPublishOutcome = MutableStateFlow<PublicBookingSyncOutcome?>(null)
    val lastPublishOutcome: StateFlow<PublicBookingSyncOutcome?> = _lastPublishOutcome.asStateFlow()

    @Volatile
    private var activeUserId: String? = null
    private val activeListeners = mutableListOf<ListenerRegistration>()
    @Volatile
    private var bookingRequestsListener: ListenerRegistration? = null
    @Volatile
    private var listenedBookingSlug: String? = null
    @Volatile
    private var confirmedBusinessPlanAccess: Boolean? = null
    @Volatile
    private var pendingMirrorSyncUserId: String? = null
    private val pendingRequestDecisionIds = java.util.Collections.synchronizedSet(mutableSetOf<String>())
    private val writeTokenGen = java.util.concurrent.atomic.AtomicLong(0L)
    private val inFlightServiceWriteTokens = java.util.concurrent.ConcurrentHashMap<String, Long>()
    private val inFlightProductWriteTokens = java.util.concurrent.ConcurrentHashMap<String, Long>()
    private val mirrorSyncMutex = Mutex()

    private fun readDoubleField(doc: com.google.firebase.firestore.DocumentSnapshot, field: String): Double {
        return when (val raw = doc.get(field)) {
            is Number -> raw.toDouble().takeIf { it.isFinite() } ?: 0.0
            is String -> raw.replace(",", ".").trim().toDoubleOrNull()?.takeIf { it.isFinite() } ?: 0.0
            else -> 0.0
        }
    }

    fun setBusinessPlanAccess(userId: String, allowed: Boolean) {
        if (userId.isBlank() || activeUserId != userId || !isSessionActive(userId)) return
        val previous = confirmedBusinessPlanAccess
        val hadPendingMirror = pendingMirrorSyncUserId == userId
        val queuedRequestIds = if (allowed) {
            synchronized(pendingRequestDecisionIds) { pendingRequestDecisionIds.toList() }
        } else {
            emptyList()
        }
        confirmedBusinessPlanAccess = allowed
        if (allowed) {
            pendingMirrorSyncUserId = null
        } else {
            pendingMirrorSyncUserId = null
            synchronized(pendingRequestDecisionIds) { pendingRequestDecisionIds.clear() }
        }
        if (previous != allowed || (allowed && (hadPendingMirror || queuedRequestIds.isNotEmpty()))) {
            scope?.launch {
                if (!isSessionActive(userId)) return@launch
                if (allowed) {
                    if (queuedRequestIds.isNotEmpty()) {
                        for (reqId in queuedRequestIds) {
                            val req = dao.getOnlineBookingRequestById(reqId, userId)
                            if (req != null && !req.isPending) {
                                pushBookingRequestDecision(req, userId)
                            }
                        }
                        synchronized(pendingRequestDecisionIds) {
                            pendingRequestDecisionIds.removeAll(queuedRequestIds.toSet())
                        }
                    }
                    val localSettings = dao.getSettingsSync(userId)
                    if (localSettings != null &&
                        (localSettings.onlineBookingEnabled || hadPendingMirror) &&
                        BookingLinkUtils.isValidSlug(localSettings.bookingSlug)
                    ) {
                        syncPublicBookingMirror(userId)
                    }
                    syncAllStaffAccessForOwner(userId)
                } else {
                    syncAllStaffAccessForOwner(userId)
                }
            }
        }
    }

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
            val localSlug = dao.getSettingsSync(userId)?.bookingSlug.orEmpty()
            if (BookingLinkUtils.isValidSlug(localSlug)) {
                ensureBookingRequestsListener(userId, localSlug, newScope)
            }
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
        try {
            bookingRequestsListener?.remove()
        } catch (_: Exception) {
        }
        bookingRequestsListener = null
        listenedBookingSlug = null
        confirmedBusinessPlanAccess = null
        pendingMirrorSyncUserId = null
        synchronized(pendingRequestDecisionIds) { pendingRequestDecisionIds.clear() }
        sessionJob?.cancel()
        sessionJob = null
        scope = null
        _isSyncing.value = false
        _lastSyncError.value = null
        _lastSyncTime.value = 0L
        _lastPublishOutcome.value = null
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
                                    val writeKey = "$userId:$id"
                                    val local = dao.getServiceById(id, userId)
                                    if (inFlightServiceWriteTokens.containsKey(writeKey)) {
                                        continue
                                    }
                                    if (local != null && doc.metadata.isFromCache && !doc.metadata.hasPendingWrites()) {
                                        continue
                                    }
                                    val name = doc.getString("name") ?: ""
                                    val duration = (doc.get("durationMinutes") as? Number)?.toInt() ?: 30
                                    val price = readDoubleField(doc, "price")
                                    val description = doc.getString("description") ?: ""
                                    val category = doc.getString("category") ?: ""
                                    val photoBase64 = doc.getString("photoBase64") ?: ""
                                    val promoEnabled = doc.getBoolean("promoEnabled") ?: false
                                    val promoPrice = readDoubleField(doc, "promoPrice")
                                    val advanceEnabled = doc.getBoolean("advanceEnabled") ?: false
                                    val advanceType = doc.getString("advanceType") ?: ServiceItem.ADVANCE_TYPE_FIXED
                                    val advanceValue = readDoubleField(doc, "advanceValue")
                                    val updatedAt = (doc.get("updatedAt") as? Number)?.toLong() ?: 0L

                                    if (local == null || updatedAt >= local.updatedAt) {
                                        dao.insertService(
                                            ServiceItem(
                                                id = id,
                                                name = name,
                                                durationMinutes = duration,
                                                price = price,
                                                ownerUid = userId,
                                                description = description,
                                                category = category,
                                                photoBase64 = photoBase64,
                                                promoEnabled = promoEnabled,
                                                promoPrice = promoPrice,
                                                advanceEnabled = advanceEnabled,
                                                advanceType = advanceType,
                                                advanceValue = advanceValue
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
                                    val productsJson = extractProductsJson(doc)
                                    val productsTotal = doc.getDouble("productsTotal")
                                        ?: Appointment.decodeProducts(productsJson).sumOf { it.lineTotal }
                                    val stockDeducted = doc.getBoolean("stockDeducted") ?: false
                                    val clientNameSnapshot = doc.getString("clientNameSnapshot") ?: ""
                                    val professionalId = doc.getString("professionalId")
                                    val professionalNameSnapshot = doc.getString("professionalNameSnapshot") ?: ""
                                    val commissionPercent = doc.getDouble("commissionPercent")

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
                                                updatedAt = updatedAt,
                                                professionalId = professionalId,
                                                professionalNameSnapshot = professionalNameSnapshot,
                                                commissionPercent = commissionPercent,
                                                productsJson = productsJson,
                                                productsTotal = productsTotal,
                                                stockDeducted = stockDeducted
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
                        if (snapshot.documentChanges.isNotEmpty() && isSessionActive(userId)) {
                            NotificationHelper.syncRemindersForUser(context, dao, userId)
                            syncPublicBookingMirror(userId)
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
                        if (snapshot.documentChanges.isNotEmpty() && isSessionActive(userId)) {
                            syncPublicBookingMirror(userId)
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
                        val updatedAt = snapshot.getLong("updatedAt") ?: 0L

                        if (hasRemoteCustomSettings(snapshot)) {
                            val local = dao.getSettingsSync(userId)
                            val localCustom = local != null && hasCustomSettings(local)
                            if (local == null || !localCustom || updatedAt >= local.updatedAt) {
                                val merged = mergeSettingsFromSnapshot(snapshot, local, userId)
                                dao.insertSettings(merged)
                                if (BookingLinkUtils.isValidSlug(merged.bookingSlug)) {
                                    ensureBookingRequestsListener(userId, merged.bookingSlug, sessionScope)
                                }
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
                                    val writeKey = "$userId:$id"
                                    val local = dao.getProductById(id, userId)
                                    if (inFlightProductWriteTokens.containsKey(writeKey)) {
                                        continue
                                    }
                                    if (local != null && doc.metadata.isFromCache && !doc.metadata.hasPendingWrites()) {
                                        continue
                                    }
                                    val name = doc.getString("name") ?: ""
                                    val qty = (doc.get("qty") as? Number)?.toInt() ?: 0
                                    val minQty = (doc.get("minQty") as? Number)?.toInt() ?: 1
                                    val cost = readDoubleField(doc, "cost")
                                    val price = readDoubleField(doc, "price")
                                    val forSale = doc.getBoolean("forSale") ?: false
                                    val category = doc.getString("category") ?: ""
                                    val description = doc.getString("description") ?: ""
                                    val showInBooking = doc.getBoolean("showInBooking") ?: true
                                    val photoBase64 = doc.getString("photoBase64") ?: ""
                                    val updatedAt = (doc.get("updatedAt") as? Number)?.toLong() ?: 0L
                                    val promoEnabled = doc.getBoolean("promoEnabled") ?: false
                                    val promoPrice = readDoubleField(doc, "promoPrice")
                                    val advanceEnabled = doc.getBoolean("advanceEnabled") ?: false
                                    val advanceType = doc.getString("advanceType") ?: Product.ADVANCE_TYPE_FIXED
                                    val advanceValue = readDoubleField(doc, "advanceValue")

                                    if (local == null || updatedAt >= local.updatedAt) {
                                        dao.insertProduct(
                                            Product(
                                                id = id,
                                                name = name,
                                                qty = qty,
                                                minQty = minQty,
                                                cost = cost,
                                                price = price,
                                                ownerUid = userId,
                                                forSale = forSale,
                                                category = category,
                                                description = description,
                                                showInBooking = showInBooking,
                                                photoBase64 = photoBase64,
                                                updatedAt = updatedAt,
                                                promoEnabled = promoEnabled,
                                                promoPrice = promoPrice,
                                                advanceEnabled = advanceEnabled,
                                                advanceType = advanceType,
                                                advanceValue = advanceValue
                                            )
                                        )
                                    }
                                }
                                DocumentChange.Type.REMOVED -> {
                                    dao.deleteProductById(id, userId)
                                }
                            }
                        }
                        if (snapshot.documentChanges.isNotEmpty() && isSessionActive(userId)) {
                            syncPublicBookingMirror(userId)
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
                                "professional" -> dao.deleteProfessionalById(entityId, userId)
                            }
                        }
                    } catch (e: Exception) {
                        Log.e(TAG, "Error applying tombstones", e)
                    }
                }
            }
        activeListeners.add(tombstonesReg)

        // 9. Professionals listener
        val professionalsReg = userDoc.collection("professionals")
            .addSnapshotListener { snapshot, error ->
                if (!isSessionActive(userId)) return@addSnapshotListener
                if (error != null) {
                    Log.w(TAG, "Professionals listener error", error)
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
                                    val createdAt = doc.getLong("createdAt") ?: System.currentTimeMillis()
                                    val updatedAt = doc.getLong("updatedAt") ?: createdAt
                                    val local = dao.getProfessionalById(id, userId)
                                    if (local == null || updatedAt >= local.updatedAt) {
                                        dao.insertProfessional(
                                            Professional(
                                                id = id,
                                                name = doc.getString("name") ?: "",
                                                specialty = doc.getString("specialty") ?: "",
                                                phone = doc.getString("phone") ?: "",
                                                email = doc.getString("email")?.trim()?.lowercase(Locale.ROOT) ?: "",
                                                colorHex = doc.getString("colorHex") ?: "#FF6B00",
                                                commissionPercent = doc.getDouble("commissionPercent") ?: 0.0,
                                                active = doc.getBoolean("active") ?: true,
                                                availableOnline = doc.getBoolean("availableOnline") ?: true,
                                                createdAt = createdAt,
                                                updatedAt = updatedAt,
                                                ownerUid = userId,
                                                photoBase64 = doc.getString("photoBase64") ?: ""
                                            )
                                        )
                                    }
                                }
                                DocumentChange.Type.REMOVED -> {
                                    dao.deleteProfessionalById(id, userId)
                                }
                            }
                        }
                    } catch (e: Exception) {
                        Log.e(TAG, "Error applying professional changes", e)
                    }
                }
            }
        activeListeners.add(professionalsReg)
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
                val remoteUpdatedAt = settingsSnap.getLong("updatedAt") ?: 0L

                if (hasRemoteCustomSettings(settingsSnap)) {
                    val localCustom = localSettings != null && hasCustomSettings(localSettings)
                    if (localSettings == null || !localCustom || remoteUpdatedAt >= localSettings.updatedAt) {
                        val merged = mergeSettingsFromSnapshot(settingsSnap, localSettings, userId)
                        dao.insertSettings(merged)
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
                    "professional" -> dao.deleteProfessionalById(entityId, userId)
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
                if (inFlightServiceWriteTokens.containsKey("$userId:$id")) {
                    continue
                }
                val s = ServiceItem(
                    id = id,
                    name = doc.getString("name") ?: "",
                    durationMinutes = (doc.get("durationMinutes") as? Number)?.toInt() ?: 30,
                    price = readDoubleField(doc, "price"),
                    ownerUid = userId,
                    description = doc.getString("description") ?: "",
                    category = doc.getString("category") ?: "",
                    photoBase64 = doc.getString("photoBase64") ?: "",
                    promoEnabled = doc.getBoolean("promoEnabled") ?: false,
                    promoPrice = readDoubleField(doc, "promoPrice"),
                    advanceEnabled = doc.getBoolean("advanceEnabled") ?: false,
                    advanceType = doc.getString("advanceType") ?: ServiceItem.ADVANCE_TYPE_FIXED,
                    advanceValue = readDoubleField(doc, "advanceValue")
                )
                remoteServiceMap[id] = s
            }

            val localServices = dao.getAllServicesSync(userId)
            val localServiceMap = localServices.associateBy { it.id }

            for ((id, remote) in remoteServiceMap) {
                if (!isSessionActive(userId)) return
                if (inFlightServiceWriteTokens.containsKey("$userId:$id")) continue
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
                val productsJson = extractProductsJson(doc)
                val productsTotal = doc.getDouble("productsTotal")
                    ?: Appointment.decodeProducts(productsJson).sumOf { it.lineTotal }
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
                    updatedAt = updatedAt,
                    professionalId = doc.getString("professionalId"),
                    professionalNameSnapshot = doc.getString("professionalNameSnapshot") ?: "",
                    commissionPercent = doc.getDouble("commissionPercent"),
                    productsJson = productsJson,
                    productsTotal = productsTotal,
                    stockDeducted = doc.getBoolean("stockDeducted") ?: false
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
                if (inFlightProductWriteTokens.containsKey("$userId:$id")) {
                    continue
                }
                val p = Product(
                    id = id,
                    name = doc.getString("name") ?: "",
                    qty = (doc.get("qty") as? Number)?.toInt() ?: 0,
                    minQty = (doc.get("minQty") as? Number)?.toInt() ?: 1,
                    cost = readDoubleField(doc, "cost"),
                    price = readDoubleField(doc, "price"),
                    ownerUid = userId,
                    forSale = doc.getBoolean("forSale") ?: false,
                    category = doc.getString("category") ?: "",
                    description = doc.getString("description") ?: "",
                    showInBooking = doc.getBoolean("showInBooking") ?: true,
                    photoBase64 = doc.getString("photoBase64") ?: "",
                    updatedAt = (doc.get("updatedAt") as? Number)?.toLong() ?: 0L,
                    promoEnabled = doc.getBoolean("promoEnabled") ?: false,
                    promoPrice = readDoubleField(doc, "promoPrice"),
                    advanceEnabled = doc.getBoolean("advanceEnabled") ?: false,
                    advanceType = doc.getString("advanceType") ?: Product.ADVANCE_TYPE_FIXED,
                    advanceValue = readDoubleField(doc, "advanceValue")
                )
                remoteProdMap[id] = p
            }

            val localProds = dao.getAllProductsSync(userId)
            val localProdMap = localProds.associateBy { it.id }

            for ((id, remote) in remoteProdMap) {
                if (!isSessionActive(userId)) return
                if (inFlightProductWriteTokens.containsKey("$userId:$id")) continue
                val local = localProdMap[id]
                if (local == null || remote.updatedAt > local.updatedAt) {
                    dao.insertProduct(remote)
                }
            }
            for (local in localProds) {
                if (!isSessionActive(userId)) return
                if (dao.isDeleted(local.id, userId)) continue
                val remote = remoteProdMap[local.id]
                if (remote == null || local.updatedAt > remote.updatedAt) {
                    pushProduct(local, userId)
                }
            }

            // 9. Sync Professionals strictly for userId
            val profSnap = userDoc.collection("professionals").get().await()
            if (!isSessionActive(userId)) return
            val remoteProfMap = mutableMapOf<String, Professional>()
            for (doc in profSnap.documents) {
                val id = doc.id
                if (dao.isDeleted(id, userId)) {
                    try { doc.reference.delete().await() } catch (_: Throwable) {}
                    continue
                }
                val createdAt = doc.getLong("createdAt") ?: System.currentTimeMillis()
                val updatedAt = doc.getLong("updatedAt") ?: createdAt
                val prof = Professional(
                    id = id,
                    name = doc.getString("name") ?: "",
                    specialty = doc.getString("specialty") ?: "",
                    phone = doc.getString("phone") ?: "",
                    email = doc.getString("email")?.trim()?.lowercase(Locale.ROOT) ?: "",
                    colorHex = doc.getString("colorHex") ?: "#FF6B00",
                    commissionPercent = doc.getDouble("commissionPercent") ?: 0.0,
                    active = doc.getBoolean("active") ?: true,
                    availableOnline = doc.getBoolean("availableOnline") ?: true,
                    createdAt = createdAt,
                    updatedAt = updatedAt,
                    ownerUid = userId,
                    photoBase64 = doc.getString("photoBase64") ?: ""
                )
                remoteProfMap[id] = prof
            }

            val localProfs = dao.getAllProfessionalsSync(userId)
            val localProfMap = localProfs.associateBy { it.id }

            for ((id, remote) in remoteProfMap) {
                if (!isSessionActive(userId)) return
                val local = localProfMap[id]
                if (local == null || remote.updatedAt > local.updatedAt) {
                    dao.insertProfessional(remote)
                }
            }
            for (local in localProfs) {
                if (!isSessionActive(userId)) return
                if (dao.isDeleted(local.id, userId)) continue
                val remote = remoteProfMap[local.id]
                if (remote == null || local.updatedAt > remote.updatedAt) {
                    pushProfessional(local, userId)
                }
            }

            if (isSessionActive(userId)) {
                val activeSettings = dao.getSettingsSync(userId)
                val activeSlug = activeSettings?.bookingSlug.orEmpty()
                if (BookingLinkUtils.isValidSlug(activeSlug)) {
                    scope?.let { ensureBookingRequestsListener(userId, activeSlug, it) }
                    reconcileBookingRequests(userId, activeSlug)
                    if (activeSettings?.onlineBookingEnabled == true) {
                        syncPublicBookingMirror(userId)
                    }
                }
                if (confirmedBusinessPlanAccess != null) {
                    syncAllStaffAccessForOwner(userId)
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
        val writeKey = "$uid:${stamped.id}"
        val token = writeTokenGen.incrementAndGet()
        inFlightServiceWriteTokens[writeKey] = token
        val safeAdvanceType = if (stamped.advanceType.equals(ServiceItem.ADVANCE_TYPE_PERCENT, ignoreCase = true)) {
            ServiceItem.ADVANCE_TYPE_PERCENT
        } else {
            ServiceItem.ADVANCE_TYPE_FIXED
        }
        val payload = hashMapOf<String, Any>(
            "id" to stamped.id,
            "name" to stamped.name,
            "price" to stamped.price,
            "durationMinutes" to stamped.durationMinutes,
            "ownerUid" to uid,
            "description" to stamped.description,
            "category" to stamped.category,
            "photoBase64" to stamped.photoBase64,
            "promoEnabled" to stamped.promoEnabled,
            "promoPrice" to if (stamped.promoEnabled) stamped.promoPrice else 0.0,
            "advanceEnabled" to stamped.advanceEnabled,
            "advanceType" to safeAdvanceType,
            "advanceValue" to if (stamped.advanceEnabled) stamped.advanceValue else 0.0,
            "updatedAt" to System.currentTimeMillis()
        )
        scope?.launch {
            try {
                if (!isSessionActive(uid)) return@launch
                if (dao.isDeleted(stamped.id, uid)) return@launch
                firestore.collection("users").document(uid)
                    .collection("services").document(stamped.id)
                    .set(payload, SetOptions.merge())
                    .await()
                firestore.collection("users").document(uid)
                    .collection("tombstones").document(stamped.id)
                    .delete()
                    .await()
                inFlightServiceWriteTokens.remove(writeKey, token)
                syncPublicBookingMirror(uid)
            } catch (e: Throwable) {
                Log.e(TAG, "Error pushing service ${stamped.id}", e)
            } finally {
                inFlightServiceWriteTokens.remove(writeKey, token)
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
                syncPublicBookingMirror(uid)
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
                syncPublicBookingMirror(uid)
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
        val writeKey = "$uid:${stamped.id}"
        val token = writeTokenGen.incrementAndGet()
        inFlightProductWriteTokens[writeKey] = token
        val safeAdvanceType = if (stamped.advanceType.equals(Product.ADVANCE_TYPE_PERCENT, ignoreCase = true)) {
            Product.ADVANCE_TYPE_PERCENT
        } else {
            Product.ADVANCE_TYPE_FIXED
        }
        val payload = hashMapOf<String, Any>(
            "id" to stamped.id,
            "name" to stamped.name,
            "qty" to stamped.qty,
            "minQty" to stamped.minQty,
            "cost" to stamped.cost,
            "price" to stamped.price,
            "ownerUid" to uid,
            "forSale" to stamped.forSale,
            "category" to stamped.category,
            "description" to stamped.description,
            "showInBooking" to stamped.showInBooking,
            "photoBase64" to stamped.photoBase64,
            "updatedAt" to stamped.updatedAt,
            "promoEnabled" to stamped.promoEnabled,
            "promoPrice" to if (stamped.promoEnabled) stamped.promoPrice else 0.0,
            "advanceEnabled" to stamped.advanceEnabled,
            "advanceType" to safeAdvanceType,
            "advanceValue" to if (stamped.advanceEnabled) stamped.advanceValue else 0.0
        )
        scope?.launch {
            try {
                if (!isSessionActive(uid)) return@launch
                if (dao.isDeleted(stamped.id, uid)) return@launch
                firestore.collection("users").document(uid)
                    .collection("products").document(stamped.id)
                    .set(payload, SetOptions.merge())
                    .await()
                firestore.collection("users").document(uid)
                    .collection("tombstones").document(stamped.id)
                    .delete()
                    .await()
                inFlightProductWriteTokens.remove(writeKey, token)
                syncPublicBookingMirror(uid)
            } catch (e: Throwable) {
                Log.e(TAG, "Error pushing product ${stamped.id}", e)
            } finally {
                inFlightProductWriteTokens.remove(writeKey, token)
            }
        }
    }

    fun pushProfessional(
        professional: Professional,
        userId: String? = activeUserId ?: auth?.currentUser?.uid,
        previousEmail: String? = null
    ) {
        val uid = userId?.takeIf { it.isNotBlank() } ?: return
        if (!isSessionActive(uid)) return
        if (professional.ownerUid.isNotBlank() && professional.ownerUid != uid) return
        val firestore = db ?: return
        val cleanEmail = professional.email.trim().lowercase(Locale.ROOT)
        val stamped = professional.copy(ownerUid = uid, email = cleanEmail)
        scope?.launch {
            if (!isSessionActive(uid)) return@launch
            try {
                if (dao.isDeleted(stamped.id, uid)) return@launch
                firestore.collection("users").document(uid)
                    .collection("professionals").document(stamped.id)
                    .set(stamped, SetOptions.merge())
                    .await()
                firestore.collection("users").document(uid)
                    .collection("tombstones").document(stamped.id)
                    .delete()
                    .await()
                syncStaffAccessForProfessional(uid, stamped, previousEmail)
                syncPublicBookingMirror(uid)
            } catch (e: Throwable) {
                Log.e(TAG, "Error pushing professional ${stamped.id}", e)
            }
        }
    }

    private suspend fun syncStaffAccessForProfessional(
        userId: String,
        prof: Professional,
        previousEmail: String? = null
    ) {
        if (!isSessionActive(userId)) return
        val firestore = db ?: return
        val cleanNewEmail = prof.email.trim().lowercase(Locale.ROOT)
        val cleanOldEmail = previousEmail?.trim()?.lowercase(Locale.ROOT).orEmpty()
        val userDoc = firestore.collection("users").document(userId)
        val accessDocId = "${userId}__${prof.id}"

        try {
            val existingAccess = try {
                firestore.collection("staff_access").document(accessDocId).get().await()
            } catch (_: Throwable) {
                null
            }
            val remoteOldEmail = existingAccess?.getString("staffEmail")?.trim()?.lowercase(Locale.ROOT).orEmpty()

            if (cleanOldEmail.isNotBlank() && cleanOldEmail != cleanNewEmail) {
                try {
                    userDoc.collection("staff_members").document(cleanOldEmail).delete().await()
                } catch (_: Throwable) {}
            }
            if (remoteOldEmail.isNotBlank() && remoteOldEmail != cleanNewEmail) {
                try {
                    userDoc.collection("staff_members").document(remoteOldEmail).delete().await()
                } catch (_: Throwable) {}
            }

            if (cleanNewEmail.isBlank()) {
                if (existingAccess == null || existingAccess.exists()) {
                    try {
                        firestore.collection("staff_access").document(accessDocId).delete().await()
                    } catch (_: Throwable) {}
                }
                return
            }

            val ownerHasBusiness = confirmedBusinessPlanAccess == true
            if (!ownerHasBusiness) {
                if (existingAccess != null && existingAccess.exists()) {
                    try {
                        firestore.collection("staff_access").document(accessDocId).delete().await()
                    } catch (_: Throwable) {}
                }
                if (remoteOldEmail.isNotBlank()) {
                    try {
                        userDoc.collection("staff_members").document(remoteOldEmail).delete().await()
                    } catch (_: Throwable) {}
                }
                if (cleanNewEmail.isNotBlank() && cleanNewEmail != remoteOldEmail) {
                    try {
                        userDoc.collection("staff_members").document(cleanNewEmail).delete().await()
                    } catch (_: Throwable) {}
                }
                return
            }
            val isLinkActive = prof.active
            val businessName = dao.getSettingsSync(userId)?.businessName?.trim()
                ?.ifBlank { "Meu Negócio" } ?: "Meu Negócio"
            val now = System.currentTimeMillis()

            val accessPayload = hashMapOf<String, Any>(
                "ownerUid" to userId,
                "professionalId" to prof.id,
                "professionalName" to prof.name.trim().take(100),
                "businessName" to businessName.take(100),
                "staffEmail" to cleanNewEmail.take(160),
                "colorHex" to prof.colorHex.trim().ifBlank { "#FF6B00" }.take(20),
                "commissionPercent" to prof.commissionPercent.coerceIn(0.0, 100.0),
                "active" to isLinkActive,
                "updatedAt" to now
            )
            firestore.collection("staff_access").document(accessDocId).set(accessPayload).await()

            val memberPayload = hashMapOf<String, Any>(
                "professionalId" to prof.id,
                "staffEmail" to cleanNewEmail.take(160),
                "active" to isLinkActive,
                "updatedAt" to now
            )
            userDoc.collection("staff_members").document(cleanNewEmail).set(memberPayload).await()
        } catch (e: Throwable) {
            Log.w(TAG, "Error syncing staff access for prof=${prof.id}", e)
        }
    }

    suspend fun syncAllStaffAccessForOwner(userId: String) {
        if (!isSessionActive(userId)) return
        val firestore = db ?: return
        try {
            val localProfs = dao.getAllProfessionalsSync(userId)
            val validEmails = localProfs.mapNotNull { prof ->
                prof.email.trim().lowercase(Locale.ROOT).takeIf { it.isNotBlank() }
            }.toSet()
            val validProfIdsWithEmail = localProfs.filter { it.email.isNotBlank() }.map { it.id }.toSet()

            for (prof in localProfs) {
                if (!isSessionActive(userId)) return
                syncStaffAccessForProfessional(userId, prof)
            }

            val userDoc = firestore.collection("users").document(userId)
            val existingMembers = userDoc.collection("staff_members").get().await()
            for (doc in existingMembers.documents) {
                if (doc.id !in validEmails) {
                    try { doc.reference.delete().await() } catch (_: Throwable) {}
                }
            }

            val existingAccessDocs = firestore.collection("staff_access")
                .whereEqualTo("ownerUid", userId)
                .get()
                .await()
            for (doc in existingAccessDocs.documents) {
                val profId = doc.getString("professionalId").orEmpty()
                if (profId !in validProfIdsWithEmail) {
                    try { doc.reference.delete().await() } catch (_: Throwable) {}
                }
            }
        } catch (e: Throwable) {
            Log.w(TAG, "Error syncing all staff access for user=$userId", e)
        }
    }

    private suspend fun cleanupStaffAccessForProfessional(
        userId: String,
        professionalId: String,
        knownEmail: String? = null
    ) {
        val firestore = db ?: return
        val accessDocId = "${userId}__${professionalId}"
        val userDoc = firestore.collection("users").document(userId)
        try {
            val existingAccess = try {
                firestore.collection("staff_access").document(accessDocId).get().await()
            } catch (_: Throwable) {
                null
            }
            val remoteEmail = existingAccess?.getString("staffEmail")?.trim()?.lowercase(Locale.ROOT).orEmpty()
            val cleanKnown = knownEmail?.trim()?.lowercase(Locale.ROOT).orEmpty()

            if (existingAccess == null || existingAccess.exists()) {
                try {
                    firestore.collection("staff_access").document(accessDocId).delete().await()
                } catch (_: Throwable) {}
            }
            if (remoteEmail.isNotBlank()) {
                try { userDoc.collection("staff_members").document(remoteEmail).delete().await() } catch (_: Throwable) {}
            }
            if (cleanKnown.isNotBlank() && cleanKnown != remoteEmail) {
                try { userDoc.collection("staff_members").document(cleanKnown).delete().await() } catch (_: Throwable) {}
            }
        } catch (e: Throwable) {
            Log.w(TAG, "Error cleaning up staff access for prof=$professionalId", e)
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

    private fun extractProductsJson(doc: com.google.firebase.firestore.DocumentSnapshot): String {
        val direct = doc.getString("productsJson")
        if (!direct.isNullOrBlank()) return direct
        val rawList = doc.get("products") as? List<*> ?: return ""
        val parsed = rawList.mapNotNull { item ->
            val map = item as? Map<*, *> ?: return@mapNotNull null
            val name = (map["name"] as? String)?.trim().orEmpty()
            if (name.isEmpty()) return@mapNotNull null
            val productId = (map["productId"] as? String) ?: (map["id"] as? String) ?: ""
            val unitPrice = (map["unitPrice"] as? Number)?.toDouble()
                ?: (map["price"] as? Number)?.toDouble()
                ?: 0.0
            val qty = (map["qty"] as? Number)?.toInt()?.coerceAtLeast(1) ?: 1
            AppointmentProductEntry(
                productId = productId,
                name = name,
                unitPrice = unitPrice,
                qty = qty
            )
        }
        return Appointment.encodeProducts(parsed)
    }

    private fun hasRemoteCustomSettings(snapshot: com.google.firebase.firestore.DocumentSnapshot): Boolean {
        val remoteName = snapshot.getString("businessName") ?: snapshot.getString("companyName")
        val remoteLogo = snapshot.getString("businessLogoBase64")
        return !remoteName.isNullOrBlank() ||
            remoteLogo != null ||
            snapshot.contains("bookingSlug") ||
            snapshot.contains("bookingDayHoursJson") ||
            snapshot.contains("onlineBookingEnabled") ||
            snapshot.contains("onboardingWelcomeSeen") ||
            snapshot.contains("onboardingStatus") ||
            snapshot.contains("onboardingStep") ||
            snapshot.contains("bookingLinkShared") ||
            snapshot.contains("tourStatus") ||
            snapshot.contains("tourStepIndex") ||
            snapshot.contains("checklistDismissed") ||
            snapshot.contains("primaryColorHex") ||
            snapshot.contains("secondaryColorHex") ||
            snapshot.contains("backgroundColorHex") ||
            snapshot.contains("coverPhotoBase64") ||
            snapshot.contains("businessAddress") ||
            snapshot.contains("businessWhatsapp") ||
            snapshot.contains("businessInstagram") ||
            snapshot.contains("galleryPhotosJson") ||
            snapshot.contains("autoConfirmOnlineBooking") ||
            snapshot.contains("pixEnabled") ||
            snapshot.contains("pixMode") ||
            snapshot.contains("pixKey") ||
            snapshot.contains("pixAutoConfigured")
    }

    private fun mergeSettingsFromSnapshot(
        snapshot: com.google.firebase.firestore.DocumentSnapshot,
        local: AppSettings?,
        userId: String
    ): AppSettings {
        val base = local ?: AppSettings(ownerUid = userId)
        val companyName = snapshot.getString("businessName") ?: snapshot.getString("companyName")
        val subtitle = snapshot.getString("businessSubtitle") ?: snapshot.getString("subtitle")
        val logoBase64 = snapshot.getString("businessLogoBase64")
        val updatedAt = snapshot.getLong("updatedAt") ?: base.updatedAt

        return base.copy(
            id = AppSettings.DEFAULT_ID,
            businessName = companyName?.takeIf { it.isNotBlank() } ?: base.businessName,
            businessSubtitle = subtitle ?: base.businessSubtitle,
            businessLogoBase64 = logoBase64 ?: base.businessLogoBase64,
            notificationsEnabled = snapshot.getBoolean("notificationsEnabled") ?: base.notificationsEnabled,
            reminderMinutesBefore = snapshot.getLong("reminderMinutesBefore")?.toInt() ?: base.reminderMinutesBefore,
            notifyCancelledAppointments = snapshot.getBoolean("notifyCancelledAppointments") ?: base.notifyCancelledAppointments,
            notifyClientBirthday = snapshot.getBoolean("notifyClientBirthday") ?: base.notifyClientBirthday,
            notifyClientArrived = snapshot.getBoolean("notifyClientArrived") ?: base.notifyClientArrived,
            notifyNewClient = snapshot.getBoolean("notifyNewClient") ?: base.notifyNewClient,
            notifyOnlineBookingRequest = snapshot.getBoolean("notifyOnlineBookingRequest") ?: base.notifyOnlineBookingRequest,
            notifyUpcomingReminder = snapshot.getBoolean("notifyUpcomingReminder") ?: base.notifyUpcomingReminder,
            onlineBookingEnabled = snapshot.getBoolean("onlineBookingEnabled") ?: base.onlineBookingEnabled,
            bookingSlug = snapshot.getString("bookingSlug") ?: base.bookingSlug,
            bookingWorkingDays = snapshot.getString("bookingWorkingDays") ?: base.bookingWorkingDays,
            bookingStartHour = snapshot.getString("bookingStartHour") ?: base.bookingStartHour,
            bookingEndHour = snapshot.getString("bookingEndHour") ?: base.bookingEndHour,
            bookingDayHoursJson = snapshot.getString("bookingDayHoursJson") ?: base.bookingDayHoursJson,
            bookingSlotStepMinutes = snapshot.getLong("bookingSlotStepMinutes")?.toInt() ?: base.bookingSlotStepMinutes,
            bookingMinAdvanceHours = snapshot.getLong("bookingMinAdvanceHours")?.toInt() ?: base.bookingMinAdvanceHours,
            bookingMaxDaysAhead = snapshot.getLong("bookingMaxDaysAhead")?.toInt() ?: base.bookingMaxDaysAhead,
            bookingBaseUrl = snapshot.getString("bookingBaseUrl") ?: base.bookingBaseUrl,
            onboardingWelcomeSeen = snapshot.getBoolean("onboardingWelcomeSeen") ?: base.onboardingWelcomeSeen,
            onboardingStatus = snapshot.getString("onboardingStatus")?.takeIf { it.isNotBlank() } ?: base.onboardingStatus,
            onboardingStep = snapshot.getLong("onboardingStep")?.toInt() ?: base.onboardingStep,
            bookingLinkShared = snapshot.getBoolean("bookingLinkShared") ?: base.bookingLinkShared,
            tourStatus = snapshot.getString("tourStatus")?.takeIf { it.isNotBlank() } ?: base.tourStatus,
            tourStepIndex = snapshot.getLong("tourStepIndex")?.toInt() ?: base.tourStepIndex,
            checklistDismissed = snapshot.getBoolean("checklistDismissed") ?: base.checklistDismissed,
            primaryColorHex = snapshot.getString("primaryColorHex") ?: base.primaryColorHex,
            secondaryColorHex = snapshot.getString("secondaryColorHex") ?: base.secondaryColorHex,
            backgroundColorHex = snapshot.getString("backgroundColorHex") ?: base.backgroundColorHex,
            coverPhotoBase64 = snapshot.getString("coverPhotoBase64") ?: base.coverPhotoBase64,
            businessAddress = snapshot.getString("businessAddress") ?: base.businessAddress,
            businessWhatsapp = snapshot.getString("businessWhatsapp") ?: base.businessWhatsapp,
            businessInstagram = snapshot.getString("businessInstagram") ?: base.businessInstagram,
            galleryPhotosJson = snapshot.getString("galleryPhotosJson") ?: base.galleryPhotosJson,
            autoConfirmOnlineBooking = snapshot.getBoolean("autoConfirmOnlineBooking") ?: base.autoConfirmOnlineBooking,
            pixEnabled = snapshot.getBoolean("pixEnabled") ?: base.pixEnabled,
            pixMode = snapshot.getString("pixMode")?.takeIf { it.isNotBlank() } ?: base.pixMode,
            pixKeyType = snapshot.getString("pixKeyType")?.takeIf { it.isNotBlank() } ?: base.pixKeyType,
            pixKey = snapshot.getString("pixKey") ?: base.pixKey,
            pixRecipientName = snapshot.getString("pixRecipientName") ?: base.pixRecipientName,
            pixCity = snapshot.getString("pixCity") ?: base.pixCity,
            pixAutoConfigured = snapshot.getBoolean("pixAutoConfigured") ?: base.pixAutoConfigured,
            updatedAt = updatedAt,
            ownerUid = userId
        )
    }

    private fun hasCustomSettings(settings: AppSettings): Boolean {
        return settings.businessName != "Meu Negócio" ||
            settings.businessSubtitle != "Você está no seu painel de clientes" ||
            settings.businessLogoBase64.isNotBlank() ||
            settings.primaryColorHex.isNotBlank() ||
            settings.secondaryColorHex.isNotBlank() ||
            settings.backgroundColorHex.isNotBlank() ||
            settings.coverPhotoBase64.isNotBlank() ||
            settings.businessAddress.isNotBlank() ||
            settings.businessWhatsapp.isNotBlank() ||
            settings.businessInstagram.isNotBlank() ||
            settings.galleryPhotosJson.isNotBlank() ||
            settings.onlineBookingEnabled ||
            settings.autoConfirmOnlineBooking ||
            settings.pixEnabled ||
            settings.pixKey.isNotBlank() ||
            settings.pixAutoConfigured ||
            settings.bookingSlug.isNotBlank() ||
            settings.bookingDayHoursJson.isNotBlank() ||
            settings.bookingBaseUrl.isNotBlank() ||
            settings.onboardingWelcomeSeen ||
            settings.onboardingStatus != AppSettings.ONBOARDING_NOT_STARTED ||
            settings.onboardingStep > 0 ||
            settings.bookingLinkShared ||
            settings.tourStatus != AppSettings.TOUR_NOT_STARTED ||
            settings.tourStepIndex > 0 ||
            settings.checklistDismissed ||
            settings.updatedAt > 0L
    }

    private suspend fun ensureBusinessPlanAccessResolved(userId: String): Boolean {
        confirmedBusinessPlanAccess?.let { return it }
        if (!isSessionActive(userId)) return false
        val currentEmail = try {
            auth?.currentUser?.takeIf { it.uid == userId }?.email
        } catch (_: Throwable) {
            null
        }
        if (currentEmail.equals("becca2julia@gmail.com", ignoreCase = true)) {
            confirmedBusinessPlanAccess = true
            return true
        }
        val firestore = db ?: return false
        return try {
            val snap = withTimeout(8_000L) {
                firestore.collection("subscriptions").document(userId).get().await()
            }
            if (!snap.exists()) {
                confirmedBusinessPlanAccess = false
                false
            } else {
                val sub = UserSubscription(
                    userId = userId,
                    userEmail = snap.getString("userEmail") ?: currentEmail.orEmpty(),
                    userName = snap.getString("userName") ?: "",
                    status = snap.getString("status") ?: "trial",
                    trialStartDate = snap.getLong("trialStartDate") ?: 0L,
                    trialEndDate = snap.getLong("trialEndDate") ?: 0L,
                    validUntil = snap.getLong("validUntil") ?: 0L,
                    planType = snap.getString("planType") ?: "trial"
                )
                val allowed = sub.hasBusinessAccess(isAdmin = false)
                confirmedBusinessPlanAccess = allowed
                allowed
            }
        } catch (te: TimeoutCancellationException) {
            Log.w(TAG, "Timeout resolving business plan access for $userId", te)
            false
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Throwable) {
            Log.w(TAG, "Could not resolve business plan access for $userId", e)
            false
        }
    }

    private fun friendlyFirestorePublishError(error: Throwable): String {
        return when (error) {
            is TimeoutCancellationException ->
                "O servidor demorou para responder (verifique sua internet). Toque em 'Salvar e publicar link' novamente quando conectar."
            is FirebaseFirestoreException -> when (error.code) {
                FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                    "Permissão negada ao publicar o link. Verifique se o Plano Business está ativo e tente novamente."
                FirebaseFirestoreException.Code.UNAVAILABLE,
                FirebaseFirestoreException.Code.DEADLINE_EXCEEDED ->
                    "Sem resposta do servidor (verifique sua internet) e tente publicar novamente."
                FirebaseFirestoreException.Code.INVALID_ARGUMENT ->
                    "Algum dado ou imagem excedeu o limite permitido para publicação. Revise e tente novamente."
                else -> error.localizedMessage ?: "Não foi possível sincronizar o link com o servidor."
            }
            else -> error.localizedMessage ?: "Não foi possível sincronizar o link com o servidor."
        }
    }

    fun pushSettings(settings: AppSettings, userId: String? = activeUserId ?: auth?.currentUser?.uid) {
        val uid = userId?.takeIf { it.isNotBlank() } ?: return
        if (!isSessionActive(uid)) return
        if (settings.ownerUid.isNotBlank() && settings.ownerUid != uid) return
        val firestore = db ?: return
        val safeOnlineEnabled = if (confirmedBusinessPlanAccess == false) false else settings.onlineBookingEnabled
        val stamped = settings.copy(ownerUid = uid, onlineBookingEnabled = safeOnlineEnabled)
        if (confirmedBusinessPlanAccess == true && BookingLinkUtils.isValidSlug(stamped.bookingSlug)) {
            scope?.let { ensureBookingRequestsListener(uid, stamped.bookingSlug, it) }
        }
        scope?.launch {
            if (!isSessionActive(uid)) return@launch
            try {
                firestore.collection("users").document(uid)
                    .collection("settings").document(AppSettings.DEFAULT_ID.toString())
                    .set(stamped, SetOptions.merge())
                    .await()
                if (ensureBusinessPlanAccessResolved(uid)) {
                    syncAllStaffAccessForOwner(uid)
                    syncPublicBookingMirror(uid)
                } else if (confirmedBusinessPlanAccess == null) {
                    pendingMirrorSyncUserId = uid
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Throwable) {
                if (stamped.onlineBookingEnabled) {
                    pendingMirrorSyncUserId = uid
                }
                Log.e(TAG, "Error pushing settings", e)
            }
        }
    }

    suspend fun pushSettingsAndWait(
        settings: AppSettings,
        userId: String? = activeUserId ?: auth?.currentUser?.uid,
        waitForPublicMirror: Boolean = false
    ): Result<Unit> {
        val uid = userId?.takeIf { it.isNotBlank() }
            ?: return Result.failure(IllegalStateException("Sessão expirada. Faça login novamente."))
        if (!isSessionActive(uid)) {
            return Result.failure(IllegalStateException("Sessão inativa. Faça login novamente."))
        }
        if (settings.ownerUid.isNotBlank() && settings.ownerUid != uid) {
            return Result.failure(IllegalStateException("Configurações pertencem a outra conta."))
        }
        val firestore = db
            ?: return Result.failure(IllegalStateException("Serviço de nuvem indisponível no momento."))

        val hasBusiness = ensureBusinessPlanAccessResolved(uid)
        if (waitForPublicMirror && settings.onlineBookingEnabled && !hasBusiness) {
            return Result.failure(
                IllegalStateException("Seu Plano Business ainda não foi confirmado no servidor. Tente novamente em instantes.")
            )
        }

        val safeOnlineEnabled = if (!hasBusiness && confirmedBusinessPlanAccess == false) false else settings.onlineBookingEnabled
        val stamped = settings.copy(ownerUid = uid, onlineBookingEnabled = safeOnlineEnabled)
        if (hasBusiness && BookingLinkUtils.isValidSlug(stamped.bookingSlug)) {
            scope?.let { ensureBookingRequestsListener(uid, stamped.bookingSlug, it) }
        }

        return try {
            withTimeout(15_000L) {
                firestore.collection("users").document(uid)
                    .collection("settings").document(AppSettings.DEFAULT_ID.toString())
                    .set(stamped, SetOptions.merge())
                    .await()
            }
            if (hasBusiness) {
                scope?.launch { syncAllStaffAccessForOwner(uid) }
                if (waitForPublicMirror) {
                    val mirrorRes = syncPublicBookingMirrorResult(uid)
                    if (mirrorRes.isFailure) return mirrorRes
                } else {
                    syncPublicBookingMirror(uid)
                }
            }
            Result.success(Unit)
        } catch (te: TimeoutCancellationException) {
            pendingMirrorSyncUserId = uid
            val msg = friendlyFirestorePublishError(te)
            Log.e(TAG, "Timeout pushing settings", te)
            _lastSyncError.value = msg
            Result.failure(IllegalStateException(msg, te))
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Throwable) {
            pendingMirrorSyncUserId = uid
            val msg = friendlyFirestorePublishError(e)
            Log.e(TAG, "Error pushing settings", e)
            _lastSyncError.value = msg
            Result.failure(IllegalStateException(msg, e))
        }
    }

    @Synchronized
    private fun ensureBookingRequestsListener(userId: String, slug: String, sessionScope: CoroutineScope) {
        if (!isSessionActive(userId) || !BookingLinkUtils.isValidSlug(slug)) return
        if (listenedBookingSlug == slug && bookingRequestsListener != null) return
        val firestore = db ?: return
        try {
            bookingRequestsListener?.remove()
        } catch (_: Exception) {
        }
        listenedBookingSlug = slug
        bookingRequestsListener = firestore.collection("public_booking")
            .document(slug)
            .collection("requests")
            .whereEqualTo("ownerUid", userId)
            .addSnapshotListener { snapshot, error ->
                if (!isSessionActive(userId)) return@addSnapshotListener
                if (error != null) {
                    Log.w(TAG, "Booking requests listener error", error)
                    return@addSnapshotListener
                }
                if (snapshot == null) return@addSnapshotListener

                sessionScope.launch {
                    if (!isSessionActive(userId)) return@launch
                    try {
                        val settings = dao.getSettingsSync(userId)
                        val shouldNotify = (settings?.notificationsEnabled != false) &&
                            (settings?.notifyOnlineBookingRequest != false)

                        var hasChanges = false
                        for (dc in snapshot.documentChanges) {
                            if (!isSessionActive(userId)) break
                            val doc = dc.document
                            when (dc.type) {
                                DocumentChange.Type.ADDED, DocumentChange.Type.MODIFIED -> {
                                    val req = parseBookingRequestDocument(doc, slug, userId)
                                    val local = dao.getOnlineBookingRequestById(req.id, userId)
                                    if (local != null && !local.isPending && req.isPending) {
                                        // Local owner already approved/rejected; push decision instead of reverting to stale pending
                                        pushBookingRequestDecision(local, userId)
                                    } else if (local == null || req.updatedAt >= local.updatedAt) {
                                        dao.insertOnlineBookingRequest(req)
                                        hasChanges = true
                                    }
                                    if (shouldNotify) {
                                        val prodSummary = Appointment.joinProductLabels(req.resolvedProducts())
                                        if (req.isApproved && req.autoConfirmed) {
                                            NotificationHelper.showAutoConfirmedBookingNotification(
                                                context = context,
                                                requestId = req.id,
                                                appointmentId = req.appointmentId,
                                                clientName = req.clientName,
                                                serviceName = req.serviceName,
                                                date = req.date,
                                                time = req.time,
                                                targetUserUid = userId,
                                                isProductOrder = req.isProductOrder,
                                                productsSummary = prodSummary
                                            )
                                        } else if (req.isPending && (local == null || local.isPending)) {
                                            if (settings?.autoConfirmOnlineBooking == true) {
                                                sessionScope.launch {
                                                    delay(4_500L)
                                                    if (!isSessionActive(userId)) return@launch
                                                    val fresh = dao.getOnlineBookingRequestById(req.id, userId)
                                                    if (fresh != null && fresh.isPending) {
                                                        NotificationHelper.showOnlineBookingRequestNotification(
                                                            context = context,
                                                            requestId = fresh.id,
                                                            clientName = fresh.clientName,
                                                            serviceName = fresh.serviceName,
                                                            date = fresh.date,
                                                            time = fresh.time,
                                                            targetUserUid = userId,
                                                            isProductOrder = fresh.isProductOrder,
                                                            productsSummary = Appointment.joinProductLabels(fresh.resolvedProducts())
                                                        )
                                                    }
                                                }
                                            } else {
                                                NotificationHelper.showOnlineBookingRequestNotification(
                                                    context = context,
                                                    requestId = req.id,
                                                    clientName = req.clientName,
                                                    serviceName = req.serviceName,
                                                    date = req.date,
                                                    time = req.time,
                                                    targetUserUid = userId,
                                                    isProductOrder = req.isProductOrder,
                                                    productsSummary = prodSummary
                                                )
                                            }
                                        }
                                    }
                                }
                                DocumentChange.Type.REMOVED -> {
                                    dao.deleteOnlineBookingRequestById(doc.id, userId)
                                    hasChanges = true
                                }
                            }
                        }
                        if (hasChanges) {
                            syncPublicBookingMirror(userId)
                        }
                    } catch (e: Exception) {
                        Log.e(TAG, "Error applying online booking requests", e)
                    }
                }
            }
    }

    private suspend fun reconcileBookingRequests(userId: String, slug: String) {
        if (!isSessionActive(userId) || !BookingLinkUtils.isValidSlug(slug)) return
        val firestore = db ?: return
        try {
            val snap = firestore.collection("public_booking")
                .document(slug)
                .collection("requests")
                .whereEqualTo("ownerUid", userId)
                .get()
                .await()
            if (!isSessionActive(userId)) return
            val settings = dao.getSettingsSync(userId)
            val shouldNotify = (settings?.notificationsEnabled != false) &&
                (settings?.notifyOnlineBookingRequest != false)
            for (doc in snap.documents) {
                val req = parseBookingRequestDocument(doc, slug, userId)
                val local = dao.getOnlineBookingRequestById(req.id, userId)
                if (local != null && !local.isPending && req.isPending) {
                    pushBookingRequestDecision(local, userId)
                } else if (local == null || req.updatedAt >= local.updatedAt) {
                    dao.insertOnlineBookingRequest(req)
                }
                if (shouldNotify) {
                    val prodSummary = Appointment.joinProductLabels(req.resolvedProducts())
                    if (req.isApproved && req.autoConfirmed) {
                        NotificationHelper.showAutoConfirmedBookingNotification(
                            context = context,
                            requestId = req.id,
                            appointmentId = req.appointmentId,
                            clientName = req.clientName,
                            serviceName = req.serviceName,
                            date = req.date,
                            time = req.time,
                            targetUserUid = userId,
                            isProductOrder = req.isProductOrder,
                            productsSummary = prodSummary
                        )
                    } else if (req.isPending && local == null && settings?.autoConfirmOnlineBooking != true) {
                        NotificationHelper.showOnlineBookingRequestNotification(
                            context = context,
                            requestId = req.id,
                            clientName = req.clientName,
                            serviceName = req.serviceName,
                            date = req.date,
                            time = req.time,
                            targetUserUid = userId,
                            isProductOrder = req.isProductOrder,
                            productsSummary = prodSummary
                        )
                    }
                }
            }
        } catch (e: Throwable) {
            Log.w(TAG, "Error reconciling online booking requests for slug=$slug", e)
        }
    }

    private fun parseBookingRequestDocument(
        doc: com.google.firebase.firestore.DocumentSnapshot,
        fallbackSlug: String,
        userId: String
    ): OnlineBookingRequest {
        val createdAt = doc.getTimestamp("createdAt")?.toDate()?.time
            ?: doc.getLong("createdAt")
            ?: System.currentTimeMillis()
        val updatedAt = doc.getTimestamp("updatedAt")?.toDate()?.time
            ?: doc.getLong("updatedAt")
            ?: createdAt
        val rawServicesList = doc.get("services") as? List<*>
        val parsedServices = rawServicesList.orEmpty().mapNotNull { rawItem ->
            val map = rawItem as? Map<*, *> ?: return@mapNotNull null
            val name = (map["name"] as? String)?.trim().orEmpty()
            if (name.isBlank()) return@mapNotNull null
            val sId = ((map["serviceId"] as? String) ?: (map["id"] as? String)).orEmpty().trim()
            val price = (map["price"] as? Number)?.toDouble()?.takeIf { it.isFinite() }?.coerceAtLeast(0.0) ?: 0.0
            val dur = (map["durationMinutes"] as? Number)?.toInt()?.coerceIn(5, 720) ?: 30
            com.example.data.model.AppointmentServiceEntry(
                serviceId = sId,
                name = name,
                price = price,
                durationMinutes = dur
            )
        }
        val requestType = doc.getString("requestType")?.takeIf { it.isNotBlank() }
            ?: OnlineBookingRequest.TYPE_SERVICE_BOOKING
        val resolvedServicesJson = if (parsedServices.isNotEmpty()) {
            Appointment.encodeServices(parsedServices)
        } else {
            doc.getString("servicesJson").orEmpty()
        }
        val rawProductsList = doc.get("products") as? List<*>
        val parsedProducts = rawProductsList.orEmpty().mapNotNull { rawItem ->
            val map = rawItem as? Map<*, *> ?: return@mapNotNull null
            val name = (map["name"] as? String)?.trim().orEmpty()
            if (name.isBlank()) return@mapNotNull null
            val pId = ((map["productId"] as? String) ?: (map["id"] as? String)).orEmpty().trim()
            val unitPrice = ((map["unitPrice"] as? Number) ?: (map["price"] as? Number))
                ?.toDouble()?.takeIf { it.isFinite() }?.coerceAtLeast(0.0) ?: 0.0
            val qty = (map["qty"] as? Number)?.toInt()?.coerceAtLeast(1) ?: 1
            AppointmentProductEntry(
                productId = pId,
                name = name,
                unitPrice = unitPrice,
                qty = qty
            )
        }
        val resolvedProductsJson = if (parsedProducts.isNotEmpty()) {
            Appointment.encodeProducts(parsedProducts)
        } else {
            doc.getString("productsJson").orEmpty()
        }
        val productsTotal = doc.getDouble("productsTotal")
            ?: parsedProducts.sumOf { it.lineTotal }
        val stockDeducted = doc.getBoolean("stockDeducted") ?: false
        val serviceName = doc.getString("serviceName")?.takeIf { it.isNotBlank() }
            ?: Appointment.joinServiceNames(parsedServices)
        val servicePrice = doc.getDouble("servicePrice")
            ?: if (parsedServices.isNotEmpty()) parsedServices.sumOf { it.price } else 0.0
        val durationMinutes = doc.getLong("durationMinutes")?.toInt()
            ?: if (parsedServices.isNotEmpty()) {
                parsedServices.sumOf { it.durationMinutes }.coerceIn(5, 720)
            } else if (requestType.equals(OnlineBookingRequest.TYPE_PRODUCT_ORDER, ignoreCase = true)) {
                0
            } else {
                30
            }

        return OnlineBookingRequest(
            id = doc.id,
            slug = doc.getString("slug") ?: fallbackSlug,
            ownerUid = userId,
            clientName = doc.getString("clientName") ?: "",
            clientPhone = doc.getString("clientPhone") ?: "",
            serviceId = doc.getString("serviceId") ?: parsedServices.firstOrNull()?.serviceId.orEmpty(),
            serviceName = serviceName,
            servicePrice = servicePrice,
            durationMinutes = durationMinutes,
            date = doc.getString("date") ?: "",
            time = doc.getString("time") ?: "",
            notes = doc.getString("notes") ?: "",
            status = doc.getString("status") ?: OnlineBookingRequest.STATUS_PENDING,
            appointmentId = doc.getString("appointmentId"),
            clientId = doc.getString("clientId"),
            rejectionReason = doc.getString("rejectionReason"),
            source = doc.getString("source") ?: OnlineBookingRequest.SOURCE_WEB_LINK,
            createdAt = createdAt,
            updatedAt = updatedAt,
            professionalId = doc.getString("professionalId"),
            professionalName = doc.getString("professionalName") ?: "",
            servicesJson = resolvedServicesJson,
            autoConfirmed = doc.getBoolean("autoConfirmed")
                ?: (doc.getString("appointmentId")?.startsWith("auto_") == true),
            requestType = requestType,
            productsJson = resolvedProductsJson,
            productsTotal = productsTotal,
            stockDeducted = stockDeducted,
            advanceAmount = doc.getDouble("advanceAmount") ?: 0.0,
            pixMode = doc.getString("pixMode") ?: "",
            pixStatus = doc.getString("pixStatus") ?: "",
            pixPaidAmount = doc.getDouble("pixPaidAmount") ?: 0.0,
            mpPaymentId = doc.getString("mpPaymentId"),
            pixPaidAt = doc.getLong("pixPaidAt")
        )
    }

    suspend fun syncPublicBookingMirror(userId: String) {
        syncPublicBookingMirrorResult(userId)
    }

    suspend fun syncPublicBookingMirrorResult(userId: String): Result<Unit> {
        return syncPublicBookingMirrorOutcomeResult(userId).map { }
    }

    suspend fun syncPublicBookingMirrorOutcomeResult(userId: String): Result<PublicBookingSyncOutcome> {
        if (!isSessionActive(userId)) {
            return Result.failure(IllegalStateException("Sessão inativa. Faça login novamente."))
        }
        val hasBusiness = ensureBusinessPlanAccessResolved(userId)
        if (!hasBusiness) {
            if (confirmedBusinessPlanAccess == null) {
                pendingMirrorSyncUserId = userId
            }
            return Result.failure(
                IllegalStateException("Seu Plano Business ainda não foi confirmado para publicar o link.")
            )
        }
        val firestore = db
            ?: return Result.failure(IllegalStateException("Serviço de nuvem indisponível no momento."))

        return mirrorSyncMutex.withLock {
            if (!isSessionActive(userId) || confirmedBusinessPlanAccess != true) {
                return@withLock Result.failure(IllegalStateException("Sessão ou assinatura Business inativa."))
            }
            val settings = dao.getSettingsSync(userId)
                ?: return@withLock Result.failure(IllegalStateException("Configurações não encontradas."))
            val slug = BookingLinkUtils.sanitizeSlug(settings.bookingSlug)
            if (!BookingLinkUtils.isValidSlug(slug)) {
                return@withLock Result.failure(IllegalArgumentException("Identificador do link inválido."))
            }

            try {
                val enabled = settings.onlineBookingEnabled && (confirmedBusinessPlanAccess == true)
                val activeProfessionals = dao.getAllProfessionalsSync(userId).filter { it.active }
                val servicesPayload = if (enabled) {
                    dao.getAllServicesSync(userId).take(50).map { service ->
                        val effectivePrice = service.effectivePrice()
                        val hasPromo = service.hasActivePromo()
                        val advanceDeposit = service.computeAdvanceDeposit(effectivePrice)
                        buildMap<String, Any> {
                            put("id", service.id)
                            put("name", service.name.trim().take(80))
                            put("price", effectivePrice)
                            put("durationMinutes", service.durationMinutes.coerceIn(5, 720))
                            if (hasPromo) {
                                put("promoEnabled", true)
                                put("promoPrice", service.promoPrice)
                                put("originalPrice", service.price)
                            }
                            if (advanceDeposit > 0.0) {
                                put("advanceEnabled", true)
                                put(
                                    "advanceType",
                                    if (service.advanceType.equals(ServiceItem.ADVANCE_TYPE_PERCENT, ignoreCase = true)) {
                                        ServiceItem.ADVANCE_TYPE_PERCENT
                                    } else {
                                        ServiceItem.ADVANCE_TYPE_FIXED
                                    }
                                )
                                put("advanceValue", service.advanceValue)
                            }
                            val desc = service.description.trim().take(240)
                            if (desc.isNotEmpty()) put("description", desc)
                            val cat = service.category.trim().take(40)
                            if (cat.isNotEmpty()) put("category", cat)
                            val photoUrl = BusinessLogoUtils.optimizeImageToJpegDataUrl(
                                rawOrDataUrl = service.photoBase64,
                                maxDimension = BusinessLogoUtils.THUMBNAIL_MAX_DIMENSION,
                                maxEncodedBytes = BusinessLogoUtils.THUMBNAIL_MAX_BYTES
                            )
                            if (photoUrl.isNotEmpty()) put("photoDataUrl", photoUrl)
                        }
                    }
                } else {
                    emptyList()
                }
                val busySlotsPayload = if (enabled) {
                    val appts = dao.getAllAppointmentsSync(userId)
                    val blocks = dao.getAllBlockedTimesSync(userId)
                    val pendingReqs = dao.getAllOnlineBookingRequestsSync(userId).filter { it.isPending }
                    BookingLinkUtils.computeFutureBusySlots(
                        appointments = appts,
                        blockedTimes = blocks,
                        maxDaysAhead = settings.bookingMaxDaysAhead,
                        pendingRequests = pendingReqs,
                        activeProfessionals = activeProfessionals
                    ).map { slot ->
                        mapOf(
                            "date" to slot.date,
                            "startTime" to slot.startTime,
                            "durationMinutes" to slot.durationMinutes,
                            "professionalId" to slot.professionalId
                        )
                    }
                } else {
                    emptyList()
                }
                val professionalsPayload = if (enabled) {
                    activeProfessionals
                        .filter { it.availableOnline }
                        .take(50)
                        .map { prof ->
                            buildMap<String, Any> {
                                put("id", prof.id)
                                put("name", prof.name.trim().take(80))
                                put("specialty", prof.specialty.trim().take(80))
                                put("colorHex", prof.colorHex.trim().ifBlank { "#FF6B00" }.take(16))
                                val photoUrl = BusinessLogoUtils.optimizeImageToJpegDataUrl(
                                    rawOrDataUrl = prof.photoBase64,
                                    maxDimension = BusinessLogoUtils.THUMBNAIL_MAX_DIMENSION,
                                    maxEncodedBytes = BusinessLogoUtils.THUMBNAIL_MAX_BYTES
                                )
                                if (photoUrl.isNotEmpty()) put("photoDataUrl", photoUrl)
                            }
                        }
                } else {
                    emptyList()
                }

                var startHour = settings.bookingStartHour.trim().takeIf { BookingLinkUtils.isValidHourMinute(it) } ?: "08:00"
                var endHour = settings.bookingEndHour.trim().takeIf {
                    BookingLinkUtils.isValidHourMinute(it) && BookingLinkUtils.timeToMinutes(it) > BookingLinkUtils.timeToMinutes(startHour)
                } ?: "19:00"
                if (BookingLinkUtils.timeToMinutes(endHour) <= BookingLinkUtils.timeToMinutes(startHour)) {
                    startHour = "08:00"
                    endHour = "19:00"
                }
                val workingDays = BookingLinkUtils.parseWorkingDays(settings.bookingWorkingDays)
                val dayHoursPayload = BookingLinkUtils.buildPublicDayHoursPayload(
                    workingDays = workingDays,
                    defaultStartHour = startHour,
                    defaultEndHour = endHour,
                    rawDayHoursJson = settings.bookingDayHoursJson
                )

                val logoDataUrl = if (enabled) {
                    BusinessLogoUtils.optimizeImageToJpegDataUrl(
                        rawOrDataUrl = settings.businessLogoBase64,
                        maxDimension = BusinessLogoUtils.LOGO_MAX_DIMENSION,
                        maxEncodedBytes = BusinessLogoUtils.LOGO_MAX_BYTES
                    )
                } else {
                    ""
                }
                val compactLogoDataUrl = if (enabled) {
                    BusinessLogoUtils.optimizeImageToJpegDataUrl(
                        rawOrDataUrl = settings.businessLogoBase64,
                        maxDimension = BusinessLogoUtils.COMPACT_LOGO_MAX_DIMENSION,
                        maxEncodedBytes = BusinessLogoUtils.COMPACT_LOGO_MAX_BYTES
                    )
                } else {
                    ""
                }
                val coverPhotoDataUrl = if (enabled) {
                    BusinessLogoUtils.optimizeImageToJpegDataUrl(
                        rawOrDataUrl = settings.coverPhotoBase64,
                        maxDimension = BusinessLogoUtils.COVER_MAX_DIMENSION,
                        maxEncodedBytes = BusinessLogoUtils.COVER_MAX_BYTES
                    )
                } else {
                    ""
                }
                val galleryDataUrls = if (enabled) {
                    BusinessLogoUtils.decodeGalleryJson(settings.galleryPhotosJson)
                        .mapNotNull { raw ->
                            BusinessLogoUtils.optimizeImageToJpegDataUrl(
                                rawOrDataUrl = raw,
                                maxDimension = BusinessLogoUtils.GALLERY_MAX_DIMENSION,
                                maxEncodedBytes = BusinessLogoUtils.GALLERY_MAX_BYTES
                            ).takeIf { it.isNotEmpty() }
                        }
                        .take(BusinessLogoUtils.MAX_GALLERY_PHOTOS)
                } else {
                    emptyList()
                }

                val productsPayload = if (enabled) {
                    dao.getAllProductsSync(userId)
                        .filter { it.forSale && it.showInBooking && it.effectivePrice() > 0.0 && it.qty > 0 }
                        .take(80)
                        .map { prod ->
                            val effectivePrice = prod.effectivePrice()
                            val hasPromo = prod.hasActivePromo()
                            val advanceDeposit = prod.computeAdvanceDeposit(effectivePrice)
                            buildMap<String, Any> {
                                put("id", prod.id)
                                put("name", prod.name.trim().take(80))
                                put("price", effectivePrice)
                                put("qty", prod.qty)
                                if (hasPromo) {
                                    put("promoEnabled", true)
                                    put("promoPrice", prod.promoPrice)
                                    put("originalPrice", prod.price)
                                }
                                if (advanceDeposit > 0.0) {
                                    put("advanceEnabled", true)
                                    put(
                                        "advanceType",
                                        if (prod.advanceType.equals(Product.ADVANCE_TYPE_PERCENT, ignoreCase = true)) {
                                            Product.ADVANCE_TYPE_PERCENT
                                        } else {
                                            Product.ADVANCE_TYPE_FIXED
                                        }
                                    )
                                    put("advanceValue", prod.advanceValue)
                                }
                                val desc = prod.description.trim().take(240)
                                if (desc.isNotEmpty()) put("description", desc)
                                val cat = prod.category.trim().take(40)
                                if (cat.isNotEmpty()) put("category", cat)
                                val photoUrl = BusinessLogoUtils.optimizeImageToJpegDataUrl(
                                    rawOrDataUrl = prod.photoBase64,
                                    maxDimension = BusinessLogoUtils.THUMBNAIL_MAX_DIMENSION,
                                    maxEncodedBytes = BusinessLogoUtils.THUMBNAIL_MAX_BYTES
                                )
                                if (photoUrl.isNotEmpty()) put("photoDataUrl", photoUrl)
                            }
                        }
                } else {
                    emptyList()
                }

                val candidates = BookingLinkUtils.buildPublicBookingLayerCandidates(
                    slug = slug,
                    ownerUid = userId,
                    enabled = enabled,
                    businessName = settings.businessName.trim().ifBlank { "Meu Negócio" }.take(80),
                    businessSubtitle = settings.businessSubtitle.trim().take(500),
                    workingDays = workingDays,
                    startHour = startHour,
                    endHour = endHour,
                    dayHours = dayHoursPayload,
                    slotStepMinutes = settings.bookingSlotStepMinutes.coerceIn(15, 120),
                    minAdvanceHours = settings.bookingMinAdvanceHours.coerceIn(0, 168),
                    maxDaysAhead = settings.bookingMaxDaysAhead.coerceIn(1, 90),
                    services = servicesPayload,
                    busySlots = busySlotsPayload,
                    professionals = professionalsPayload,
                    primaryColorHex = BookingLinkUtils.normalizeOptionalHexColor(settings.primaryColorHex),
                    secondaryColorHex = BookingLinkUtils.normalizeOptionalHexColor(settings.secondaryColorHex),
                    backgroundColorHex = BookingLinkUtils.normalizeOptionalHexColor(settings.backgroundColorHex),
                    logoDataUrl = logoDataUrl,
                    compactLogoDataUrl = compactLogoDataUrl,
                    coverPhotoDataUrl = coverPhotoDataUrl,
                    address = if (enabled) settings.businessAddress.trim().take(160) else "",
                    whatsapp = if (enabled) settings.businessWhatsapp.trim().take(32) else "",
                    instagram = if (enabled) BookingLinkUtils.normalizeInstagramHandleOrUrl(settings.businessInstagram) else "",
                    galleryPhotos = galleryDataUrls,
                    updatedAtValue = FieldValue.serverTimestamp(),
                    autoConfirmOnlineBooking = settings.autoConfirmOnlineBooking,
                    products = productsPayload,
                    pixEnabled = settings.pixEnabled,
                    pixMode = settings.pixMode,
                    pixAutoEnabled = settings.pixAutoConfigured,
                    pixKeyType = settings.pixKeyType,
                    pixKey = settings.pixKey,
                    pixRecipientName = settings.pixRecipientName.ifBlank { settings.businessName },
                    pixCity = settings.pixCity
                )

                val hasStorefrontCustomizations = settings.primaryColorHex.isNotBlank() ||
                    settings.secondaryColorHex.isNotBlank() ||
                    settings.backgroundColorHex.isNotBlank() ||
                    logoDataUrl.isNotEmpty() ||
                    coverPhotoDataUrl.isNotEmpty() ||
                    galleryDataUrls.isNotEmpty() ||
                    productsPayload.isNotEmpty() ||
                    servicesPayload.any { it.containsKey("promoEnabled") || it.containsKey("advanceEnabled") } ||
                    settings.pixEnabled ||
                    settings.businessAddress.isNotBlank() ||
                    settings.businessWhatsapp.isNotBlank() ||
                    settings.businessInstagram.isNotBlank()

                var lastFallbackError: Throwable? = null
                for ((index, candidate) in candidates.withIndex()) {
                    if (candidate.layer == PublicBookingPublishLayer.MINIMAL_LEGACY && hasStorefrontCustomizations) {
                        val existingLiveDoc = runCatching {
                            withTimeout(5_000L) {
                                firestore.collection("public_booking").document(slug).get().await().exists()
                            }
                        }.getOrDefault(false)
                        if (existingLiveDoc) {
                            Log.w(
                                TAG,
                                "Skipping MINIMAL_LEGACY overwrite for customized storefront $slug to preserve existing theme/media"
                            )
                            break
                        }
                    }
                    try {
                        withTimeout(15_000L) {
                            firestore.collection("public_booking").document(slug).set(candidate.payload).await()
                        }
                        val warning = BookingLinkUtils.buildFallbackWarningMessage(candidate.layer)
                        val outcome = PublicBookingSyncOutcome(
                            layer = candidate.layer,
                            warningMessage = warning
                        )
                        _lastPublishOutcome.value = outcome
                        pendingMirrorSyncUserId = null
                        _lastSyncError.value = null
                        if (warning != null) {
                            Log.w(TAG, "public_booking/$slug published via fallback layer ${candidate.layer}: $warning")
                        }
                        return@withLock Result.success(outcome)
                    } catch (te: TimeoutCancellationException) {
                        throw te
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (e: Throwable) {
                        if (isFallbackEligibleFirestoreError(e) && index < candidates.lastIndex) {
                            lastFallbackError = e
                            Log.w(
                                TAG,
                                "public_booking/$slug rejected on layer ${candidate.layer}, trying next fallback",
                                e
                            )
                            continue
                        }
                        throw e
                    }
                }
                throw (lastFallbackError ?: IllegalStateException("Não foi possível publicar o link online."))
            } catch (te: TimeoutCancellationException) {
                _lastPublishOutcome.value = null
                pendingMirrorSyncUserId = userId
                val msg = friendlyFirestorePublishError(te)
                Log.e(TAG, "Timeout syncing public_booking mirror for slug=$slug", te)
                _lastSyncError.value = msg
                Result.failure(IllegalStateException(msg, te))
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Throwable) {
                _lastPublishOutcome.value = null
                pendingMirrorSyncUserId = userId
                val msg = friendlyFirestorePublishError(e)
                Log.e(TAG, "Error syncing public_booking mirror for slug=$slug", e)
                _lastSyncError.value = msg
                Result.failure(IllegalStateException(msg, e))
            }
        }
    }

    private fun isFallbackEligibleFirestoreError(error: Throwable): Boolean {
        val firestoreEx = error as? FirebaseFirestoreException
            ?: error.cause as? FirebaseFirestoreException
            ?: return false
        return firestoreEx.code == FirebaseFirestoreException.Code.PERMISSION_DENIED ||
            firestoreEx.code == FirebaseFirestoreException.Code.INVALID_ARGUMENT
    }

    suspend fun rotatePublicBookingSlug(userId: String, oldSlug: String, newSlug: String) {
        rotatePublicBookingSlugResult(userId, oldSlug, newSlug)
    }

    suspend fun rotatePublicBookingSlugResult(userId: String, oldSlug: String, newSlug: String): Result<Unit> {
        if (!isSessionActive(userId)) {
            return Result.failure(IllegalStateException("Sessão inativa. Faça login novamente."))
        }
        if (!ensureBusinessPlanAccessResolved(userId)) {
            return Result.failure(
                IllegalStateException("Seu Plano Business ainda não foi confirmado para publicar o link.")
            )
        }
        val firestore = db
            ?: return Result.failure(IllegalStateException("Serviço de nuvem indisponível no momento."))
        val cleanNew = BookingLinkUtils.sanitizeSlug(newSlug)
        val cleanOld = BookingLinkUtils.sanitizeSlug(oldSlug)
        if (!BookingLinkUtils.isValidSlug(cleanNew)) {
            return Result.failure(IllegalArgumentException("Identificador do novo link inválido."))
        }

        val syncResult = syncPublicBookingMirrorResult(userId)
        if (syncResult.isFailure) return syncResult
        scope?.let { ensureBookingRequestsListener(userId, cleanNew, it) }

        if (cleanOld.isNotBlank() && cleanOld != cleanNew && BookingLinkUtils.isValidSlug(cleanOld)) {
            try {
                firestore.collection("public_booking").document(cleanOld).delete().await()
            } catch (e: Throwable) {
                Log.w(TAG, "Could not remove previous public_booking slug=$cleanOld", e)
            }
        }
        return Result.success(Unit)
    }

    fun pushBookingRequestDecision(
        request: OnlineBookingRequest,
        userId: String? = activeUserId ?: auth?.currentUser?.uid
    ) {
        val uid = userId?.takeIf { it.isNotBlank() } ?: return
        if (!isSessionActive(uid)) return
        if (confirmedBusinessPlanAccess == false) return
        if (!BookingLinkUtils.isValidSlug(request.slug) || request.id.isBlank()) return
        if (confirmedBusinessPlanAccess == null) {
            synchronized(pendingRequestDecisionIds) { pendingRequestDecisionIds.add(request.id) }
            pendingMirrorSyncUserId = uid
            return
        }
        val firestore = db ?: return
        scope?.launch {
            if (!isSessionActive(uid)) return@launch
            try {
                val updates = mutableMapOf<String, Any>(
                    "status" to request.status,
                    "stockDeducted" to request.stockDeducted,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                request.appointmentId?.takeIf { it.isNotBlank() }?.let { updates["appointmentId"] = it }
                request.clientId?.takeIf { it.isNotBlank() }?.let { updates["clientId"] = it }
                request.rejectionReason?.takeIf { it.isNotBlank() }?.let {
                    updates["rejectionReason"] = it.take(240)
                }
                if (request.pixStatus.isNotBlank()) {
                    updates["pixStatus"] = request.pixStatus
                }
                if (request.pixPaidAmount > 0.0) {
                    updates["pixPaidAmount"] = request.pixPaidAmount
                }
                request.pixPaidAt?.let { updates["pixPaidAt"] = it }

                firestore.collection("public_booking")
                    .document(request.slug)
                    .collection("requests")
                    .document(request.id)
                    .update(updates)
                    .await()
            } catch (e: Throwable) {
                Log.w(TAG, "Error pushing booking request decision ${request.id}", e)
            } finally {
                if (isSessionActive(uid)) {
                    syncPublicBookingMirror(uid)
                }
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
                    "professional" -> "professionals"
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
                if (entityType == "professional") {
                    cleanupStaffAccessForProfessional(uid, entityId)
                }
                if (entityType in listOf("appointment", "blocked_time", "service", "professional", "product")) {
                    syncPublicBookingMirror(uid)
                }
            } catch (e: Throwable) {
                Log.e(TAG, "Error pushing deletion for $entityId", e)
            }
        }
    }

    suspend fun saveMercadoPagoAccessToken(userId: String, accessToken: String): Result<Unit> {
        if (!isSessionActive(userId)) {
            return Result.failure(IllegalStateException("Sessão inativa. Faça login novamente."))
        }
        var cleanToken = accessToken.trim()
        if ((cleanToken.startsWith("\"") && cleanToken.endsWith("\"")) || (cleanToken.startsWith("'") && cleanToken.endsWith("'"))) {
            cleanToken = cleanToken.substring(1, cleanToken.length - 1).trim()
        }
        cleanToken = cleanToken.replaceFirst(Regex("^bearer\\s+", RegexOption.IGNORE_CASE), "").trim()
        if (cleanToken.startsWith("TEST-", ignoreCase = true)) {
            return Result.failure(
                IllegalArgumentException("Use o Access Token de produção (começa com APP_USR-). O token de teste (TEST-) não gera PIX real.")
            )
        }
        if (cleanToken.length < 16 || cleanToken.length > 512) {
            return Result.failure(IllegalArgumentException("Informe um Access Token válido do Mercado Pago."))
        }
        val firestore = db
            ?: return Result.failure(IllegalStateException("Serviço de nuvem indisponível no momento."))
        return try {
            withTimeout(12_000L) {
                firestore.collection("users").document(userId)
                    .collection("integrations").document("mercadopago")
                    .set(
                        mapOf(
                            "accessToken" to cleanToken,
                            "configured" to true,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    .await()
            }
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Throwable) {
            Result.failure(IllegalStateException(friendlyFirestorePublishError(e), e))
        }
    }

    suspend fun clearMercadoPagoAccessToken(userId: String): Result<Unit> {
        if (!isSessionActive(userId)) {
            return Result.failure(IllegalStateException("Sessão inativa. Faça login novamente."))
        }
        val firestore = db
            ?: return Result.failure(IllegalStateException("Serviço de nuvem indisponível no momento."))
        return try {
            withTimeout(10_000L) {
                firestore.collection("users").document(userId)
                    .collection("integrations").document("mercadopago")
                    .delete()
                    .await()
            }
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Throwable) {
            Result.failure(IllegalStateException(friendlyFirestorePublishError(e), e))
        }
    }

    suspend fun hasMercadoPagoAccessToken(userId: String): Boolean {
        if (!isSessionActive(userId)) return false
        val firestore = db ?: return false
        return try {
            val doc = withTimeout(8_000L) {
                firestore.collection("users").document(userId)
                    .collection("integrations").document("mercadopago")
                    .get()
                    .await()
            }
            doc.exists() && !doc.getString("accessToken").isNullOrBlank()
        } catch (_: Throwable) {
            false
        }
    }

    suspend fun wipeCloudData(userId: String) {
        if (userId.isBlank() || !isSessionActive(userId)) return
        val firestore = db ?: return
        try {
            _isSyncing.value = true
            val userDoc = firestore.collection("users").document(userId)

            val collections = listOf("clients", "services", "appointments", "blocked_times", "settings", "tombstones", "transactions", "products", "professionals", "staff_members", "integrations")
            for (col in collections) {
                val docs = userDoc.collection(col).get().await()
                for (d in docs.documents) {
                    d.reference.delete().await()
                }
            }

            try {
                val staffAccessDocs = firestore.collection("staff_access")
                    .whereEqualTo("ownerUid", userId)
                    .get()
                    .await()
                for (accessDoc in staffAccessDocs.documents) {
                    accessDoc.reference.delete().await()
                }
            } catch (e: Throwable) {
                Log.w(TAG, "Error wiping staff_access documents for $userId", e)
            }

            try {
                val publicProfiles = firestore.collection("public_booking")
                    .whereEqualTo("ownerUid", userId)
                    .get()
                    .await()
                for (profileDoc in publicProfiles.documents) {
                    val reqDocs = profileDoc.reference.collection("requests")
                        .whereEqualTo("ownerUid", userId)
                        .get()
                        .await()
                    for (reqDoc in reqDocs.documents) {
                        reqDoc.reference.delete().await()
                    }
                    profileDoc.reference.delete().await()
                }
            } catch (e: Throwable) {
                Log.w(TAG, "Error wiping public booking documents for $userId", e)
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
