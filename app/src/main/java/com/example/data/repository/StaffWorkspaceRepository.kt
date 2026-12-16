package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.R
import com.example.data.model.AppSettings
import com.example.data.model.Appointment
import com.example.data.model.AppointmentProductEntry
import com.example.data.model.AppointmentServiceEntry
import com.example.data.model.BlockedTime
import com.example.data.model.Professional
import com.example.data.model.StaffWorkspaceLink
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

/**
 * Gerencia o "Modo Equipe" de forma 100% isolada do Room e da conta pessoal do usuário.
 * Lê APENAS:
 * - /staff_access (convites ativos para o e-mail logado)
 * - /users/{ownerUid}/appointments onde professionalId == profId
 * - /users/{ownerUid}/blocked_times
 * - /users/{ownerUid}/settings/1
 * - /users/{ownerUid}/professionals/{profId}
 *
 * Nunca consulta ou armazena finanças gerais, clientes ou agendamentos de outros profissionais.
 */
class StaffWorkspaceRepository(private val context: Context) {

    private val TAG = "StaffWorkspaceRepo"

    private val db: FirebaseFirestore? by lazy {
        val databaseId = try {
            context.getString(R.string.firestore_database_id)
        } catch (_: Throwable) {
            ""
        }
        try {
            if (databaseId.isNotBlank() && databaseId != "default") {
                FirebaseFirestore.getInstance(databaseId)
            } else {
                FirebaseFirestore.getInstance()
            }
        } catch (_: Throwable) {
            try {
                FirebaseFirestore.getInstance()
            } catch (t: Throwable) {
                Log.w(TAG, "FirebaseFirestore indisponível: ${t.message}")
                null
            }
        }
    }

    private val _staffWorkspaces = MutableStateFlow<List<StaffWorkspaceLink>>(emptyList())
    val staffWorkspaces: StateFlow<List<StaffWorkspaceLink>> = _staffWorkspaces.asStateFlow()

    private val _activeWorkspace = MutableStateFlow<StaffWorkspaceLink?>(null)
    val activeWorkspace: StateFlow<StaffWorkspaceLink?> = _activeWorkspace.asStateFlow()

    private val _staffAppointments = MutableStateFlow<List<Appointment>>(emptyList())
    val staffAppointments: StateFlow<List<Appointment>> = _staffAppointments.asStateFlow()

    private val _staffBlockedTimes = MutableStateFlow<List<BlockedTime>>(emptyList())
    val staffBlockedTimes: StateFlow<List<BlockedTime>> = _staffBlockedTimes.asStateFlow()

    private val _staffSettings = MutableStateFlow<AppSettings?>(null)
    val staffSettings: StateFlow<AppSettings?> = _staffSettings.asStateFlow()

    private val _staffProfessional = MutableStateFlow<Professional?>(null)
    val staffProfessional: StateFlow<Professional?> = _staffProfessional.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _workspaceError = MutableStateFlow<String?>(null)
    val workspaceError: StateFlow<String?> = _workspaceError.asStateFlow()

    @Volatile
    private var listenedStaffEmail: String? = null
    private var invitesListener: ListenerRegistration? = null

    private val workspaceListeners = mutableListOf<ListenerRegistration>()
    private val workspaceSessionCounter = AtomicLong(0L)

    @Synchronized
    fun startListeningToStaffInvites(staffEmail: String?) {
        val normalized = staffEmail?.trim()?.lowercase(Locale.ROOT).orEmpty()
        if (normalized.isBlank()) {
            stopAll()
            return
        }
        if (listenedStaffEmail == normalized && invitesListener != null) {
            return
        }
        invitesListener?.remove()
        invitesListener = null
        listenedStaffEmail = normalized

        val firestore = db ?: return
        try {
            invitesListener = firestore.collection("staff_access")
                .whereEqualTo("staffEmail", normalized)
                .addSnapshotListener { snapshot, error ->
                    if (listenedStaffEmail != normalized) return@addSnapshotListener
                    if (error != null) {
                        Log.w(TAG, "Erro ao buscar acessos de equipe: ${error.message}")
                        invitesListener?.remove()
                        invitesListener = null
                        listenedStaffEmail = null
                        return@addSnapshotListener
                    }
                    if (snapshot == null) return@addSnapshotListener

                    val links = snapshot.documents.mapNotNull { doc ->
                        val ownerUid = doc.getString("ownerUid")?.trim().orEmpty()
                        val profId = doc.getString("professionalId")?.trim().orEmpty()
                        val email = doc.getString("staffEmail")?.trim()?.lowercase(Locale.ROOT).orEmpty()
                        val active = doc.getBoolean("active") ?: false
                        if (ownerUid.isBlank() || profId.isBlank() || email.isBlank() || !active) {
                            return@mapNotNull null
                        }
                        StaffWorkspaceLink(
                            ownerUid = ownerUid,
                            professionalId = profId,
                            professionalName = doc.getString("professionalName") ?: "Profissional",
                            businessName = doc.getString("businessName") ?: "Salão Parceiro",
                            staffEmail = email,
                            colorHex = doc.getString("colorHex") ?: "#FF6B00",
                            commissionPercent = doc.getDouble("commissionPercent") ?: 0.0,
                            active = active,
                            updatedAt = doc.getLong("updatedAt") ?: 0L
                        )
                    }.sortedWith(
                        compareBy<StaffWorkspaceLink> { it.businessName.lowercase(Locale.ROOT) }
                            .thenBy { it.professionalName.lowercase(Locale.ROOT) }
                    )

                    _staffWorkspaces.value = links

                    val currentActive = _activeWorkspace.value
                    if (currentActive != null) {
                        val updatedMatch = links.find {
                            it.ownerUid == currentActive.ownerUid &&
                                it.professionalId == currentActive.professionalId
                        }
                        if (updatedMatch == null) {
                            exitWorkspace("Seu acesso a este salão foi desativado.")
                        } else if (updatedMatch != currentActive) {
                            _activeWorkspace.value = updatedMatch
                        }
                    }
                }
        } catch (t: Throwable) {
            Log.e(TAG, "Falha ao iniciar listener de convites de equipe", t)
        }
    }

    @Synchronized
    fun enterWorkspace(link: StaffWorkspaceLink) {
        if (link.ownerUid.isBlank() || link.professionalId.isBlank() || !link.active) return

        val existing = _activeWorkspace.value
        if (existing != null &&
            existing.ownerUid == link.ownerUid &&
            existing.professionalId == link.professionalId &&
            workspaceListeners.isNotEmpty()
        ) {
            _activeWorkspace.value = link
            return
        }

        detachWorkspaceListeners()
        val sessionId = workspaceSessionCounter.incrementAndGet()
        _activeWorkspace.value = link
        _workspaceError.value = null
        _isSyncing.value = true
        _staffAppointments.value = emptyList()
        _staffBlockedTimes.value = emptyList()
        _staffSettings.value = AppSettings(
            businessName = link.businessName.ifBlank { "Salão" },
            businessSubtitle = "Modo Equipe · ${link.professionalName}",
            ownerUid = link.ownerUid
        )
        _staffProfessional.value = Professional(
            id = link.professionalId,
            name = link.professionalName,
            email = link.staffEmail,
            colorHex = link.colorHex,
            commissionPercent = link.commissionPercent,
            active = true,
            ownerUid = link.ownerUid
        )

        val firestore = db ?: run {
            _isSyncing.value = false
            _workspaceError.value = "Conexão indisponível no momento."
            return
        }

        val ownerDoc = firestore.collection("users").document(link.ownerUid)

        try {
            // 1. Apenas agendamentos vinculados ao professionalId desta profissional
            val apptsReg = ownerDoc.collection("appointments")
                .whereEqualTo("professionalId", link.professionalId)
                .addSnapshotListener { snapshot, error ->
                    if (workspaceSessionCounter.get() != sessionId) return@addSnapshotListener
                    if (error != null) {
                        Log.w(TAG, "Erro ao carregar agenda da profissional: ${error.message}")
                        _workspaceError.value = "Sem permissão ou conexão instável ao carregar agenda."
                        _isSyncing.value = false
                        return@addSnapshotListener
                    }
                    if (snapshot != null) {
                        val list = snapshot.documents.map { doc -> parseAppointment(doc, link.ownerUid) }
                            .sortedWith(compareBy<Appointment> { it.date }.thenBy { it.time })
                        _staffAppointments.value = list
                        _workspaceError.value = null
                    }
                    _isSyncing.value = false
                }
            workspaceListeners.add(apptsReg)

            // 2. Bloqueios de horário gerais do salão
            val blocksReg = ownerDoc.collection("blocked_times")
                .addSnapshotListener { snapshot, error ->
                    if (workspaceSessionCounter.get() != sessionId) return@addSnapshotListener
                    if (error != null) {
                        Log.w(TAG, "Erro ao carregar bloqueios do salão: ${error.message}")
                        return@addSnapshotListener
                    }
                    if (snapshot != null) {
                        val blocks = snapshot.documents.map { doc ->
                            BlockedTime(
                                id = doc.id,
                                date = doc.getString("date") ?: "",
                                startTime = doc.getString("startTime") ?: "",
                                endTime = doc.getString("endTime") ?: "",
                                reason = doc.getString("reason") ?: "",
                                createdAt = doc.getLong("createdAt") ?: 0L,
                                updatedAt = doc.getLong("updatedAt") ?: 0L,
                                ownerUid = link.ownerUid
                            )
                        }
                        _staffBlockedTimes.value = blocks
                    }
                }
            workspaceListeners.add(blocksReg)

            // 3. Configurações básicas (nome e logo do salão)
            val settingsReg = ownerDoc.collection("settings")
                .document(AppSettings.DEFAULT_ID.toString())
                .addSnapshotListener { snapshot, error ->
                    if (workspaceSessionCounter.get() != sessionId) return@addSnapshotListener
                    if (error != null) return@addSnapshotListener
                    if (snapshot != null && snapshot.exists()) {
                        val bName = snapshot.getString("businessName")
                            ?: snapshot.getString("companyName")
                            ?: link.businessName
                        val bSub = snapshot.getString("businessSubtitle")
                            ?: snapshot.getString("subtitle")
                            ?: "Modo Equipe"
                        val logo = snapshot.getString("businessLogoBase64") ?: ""
                        _staffSettings.value = AppSettings(
                            id = AppSettings.DEFAULT_ID,
                            businessName = bName.ifBlank { link.businessName },
                            businessSubtitle = bSub,
                            businessLogoBase64 = logo,
                            ownerUid = link.ownerUid
                        )
                    }
                }
            workspaceListeners.add(settingsReg)

            // 4. Dados atualizados da própria profissional (nome, cor, % comissão)
            val profReg = ownerDoc.collection("professionals")
                .document(link.professionalId)
                .addSnapshotListener { snapshot, error ->
                    if (workspaceSessionCounter.get() != sessionId) return@addSnapshotListener
                    if (error != null) return@addSnapshotListener
                    if (snapshot != null && snapshot.exists()) {
                        val isActive = snapshot.getBoolean("active") ?: true
                        if (!isActive) {
                            exitWorkspace("Seu perfil foi desativado na equipe.")
                            return@addSnapshotListener
                        }
                        _staffProfessional.value = Professional(
                            id = snapshot.id,
                            name = snapshot.getString("name") ?: link.professionalName,
                            specialty = snapshot.getString("specialty") ?: "",
                            phone = snapshot.getString("phone") ?: "",
                            email = snapshot.getString("email")?.trim()?.lowercase(Locale.ROOT) ?: link.staffEmail,
                            colorHex = snapshot.getString("colorHex") ?: link.colorHex,
                            commissionPercent = snapshot.getDouble("commissionPercent") ?: link.commissionPercent,
                            active = isActive,
                            availableOnline = snapshot.getBoolean("availableOnline") ?: true,
                            photoBase64 = snapshot.getString("photoBase64") ?: "",
                            createdAt = snapshot.getLong("createdAt") ?: 0L,
                            updatedAt = snapshot.getLong("updatedAt") ?: 0L,
                            ownerUid = link.ownerUid
                        )
                    }
                }
            workspaceListeners.add(profReg)
        } catch (t: Throwable) {
            Log.e(TAG, "Erro ao entrar no workspace de equipe", t)
            _isSyncing.value = false
            _workspaceError.value = t.localizedMessage
        }
    }

    @Synchronized
    fun exitWorkspace(reasonMessage: String? = null) {
        detachWorkspaceListeners()
        _activeWorkspace.value = null
        _staffAppointments.value = emptyList()
        _staffBlockedTimes.value = emptyList()
        _staffSettings.value = null
        _staffProfessional.value = null
        _isSyncing.value = false
        _workspaceError.value = reasonMessage
    }

    @Synchronized
    fun stopAll() {
        listenedStaffEmail = null
        try {
            invitesListener?.remove()
        } catch (_: Exception) {
        }
        invitesListener = null
        _staffWorkspaces.value = emptyList()
        exitWorkspace(null)
    }

    private fun detachWorkspaceListeners() {
        workspaceSessionCounter.incrementAndGet()
        workspaceListeners.forEach {
            try {
                it.remove()
            } catch (_: Exception) {
            }
        }
        workspaceListeners.clear()
    }

    private fun parseAppointment(doc: DocumentSnapshot, ownerUid: String): Appointment {
        val createdAt = doc.getLong("createdAt") ?: 0L
        val updatedAt = doc.getLong("updatedAt") ?: createdAt
        val serviceName = doc.getString("serviceName") ?: ""
        return Appointment(
            id = doc.id,
            clientId = doc.getString("clientId") ?: "",
            service = doc.getString("service") ?: serviceName,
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
            transId = null, // nunca expor IDs financeiros internos no modo equipe
            paidAt = doc.getLong("paidAt"),
            recurringFrom = doc.getString("recurringFrom"),
            createdAt = createdAt,
            ownerUid = ownerUid,
            servicesJson = extractServicesJson(doc),
            clientNameSnapshot = doc.getString("clientNameSnapshot") ?: "",
            updatedAt = updatedAt,
            professionalId = doc.getString("professionalId"),
            professionalNameSnapshot = doc.getString("professionalNameSnapshot") ?: "",
            commissionPercent = doc.getDouble("commissionPercent"),
            productsJson = extractProductsJson(doc),
            productsTotal = doc.getDouble("productsTotal") ?: 0.0,
            stockDeducted = doc.getBoolean("stockDeducted") ?: false
        )
    }

    private fun extractProductsJson(doc: DocumentSnapshot): String {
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
            val qty = (map["qty"] as? Number)?.toInt() ?: 1
            AppointmentProductEntry(
                productId = productId,
                name = name,
                unitPrice = unitPrice.coerceAtLeast(0.0),
                qty = qty.coerceAtLeast(1)
            )
        }
        return Appointment.encodeProducts(parsed)
    }

    private fun extractServicesJson(doc: DocumentSnapshot): String {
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
}
