package com.example.data.repository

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
import com.example.data.sync.FirestoreSyncManager
import com.example.util.BookingLinkUtils
import com.example.util.ClientVisitUtils
import java.text.Normalizer
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.Locale
import java.util.UUID

data class RestoreResult(
    val success: Boolean,
    val message: String = "",
    val clientsCount: Int = 0,
    val appointmentsCount: Int = 0,
    val transactionsCount: Int = 0,
    val servicesCount: Int = 0
)

data class LegacyOwnerlessSummary(
    val clientsCount: Int = 0,
    val servicesCount: Int = 0,
    val appointmentsCount: Int = 0,
    val blockedTimesCount: Int = 0,
    val productsCount: Int = 0,
    val transactionsCount: Int = 0,
    val professionalsCount: Int = 0
) {
    val totalCount: Int
        get() = clientsCount + servicesCount + appointmentsCount + blockedTimesCount + productsCount + transactionsCount + professionalsCount
}

data class DemoRecordsInspection(
    val clients: List<Client> = emptyList(),
    val appointments: List<Appointment> = emptyList(),
    val transactions: List<Transaction> = emptyList(),
    val services: List<ServiceItem> = emptyList(),
    val products: List<Product> = emptyList()
) {
    val totalCount: Int
        get() = clients.size + appointments.size + transactions.size + services.size + products.size
}

data class ResidualRecordsReview(
    val ddd11Clients: List<Client> = emptyList(),
    val templateServices: List<ServiceItem> = emptyList()
) {
    val totalCount: Int
        get() = ddd11Clients.size + templateServices.size
}

data class ClientDeletionImpact(
    val totalAppointments: Int = 0,
    val activeAppointments: Int = 0,
    val transactionsCount: Int = 0
) {
    val hasLinkedRecords: Boolean
        get() = totalAppointments > 0 || transactionsCount > 0
}

data class ApproveBookingResult(
    val success: Boolean,
    val message: String,
    val appointment: Appointment? = null,
    val updatedRequest: OnlineBookingRequest? = null,
    val createdNewClient: Boolean = false
)

@OptIn(ExperimentalCoroutinesApi::class)
class AppRepository(
    private val dao: AppDao,
    private val syncManager: FirestoreSyncManager? = null,
    initialUserId: String? = null
) {
    companion object {
        const val LEGACY_DEMO_PREFIX = "demo_"

        private val LEGACY_TEMPLATE_SERVICE_NAMES = setOf(
            "escova modelada",
            "esmaltacao em gel",
            "manicure",
            "manicure + pedicure",
            "manicure completa",
            "manicure completo",
            "manutencao de gel",
            "pedicure",
            "plastica dos pes",
            "reconstrucao de uma unha",
            "corte & escova",
            "corte feminino",
            "corte masculino",
            "hidratacao",
            "hidratacao capilar",
            "barba",
            "sobrancelha",
            "design de sobrancelhas",
            "depilacao",
            "limpeza de pele",
            "massagem relaxante",
            "banho de gel"
        )

        private fun normalizeText(value: String): String {
            val decomposed = Normalizer.normalize(value.trim().lowercase(), Normalizer.Form.NFD)
            return decomposed.replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
                .replace(Regex("\\s+"), " ")
        }

        fun extractNormalizedBrazilDigits(phone: String): String {
            val digits = phone.filter { it.isDigit() }
            return if (digits.startsWith("55") && digits.length >= 12) {
                digits.drop(2)
            } else {
                digits
            }
        }

        fun isDdd11Phone(phone: String): Boolean {
            val national = extractNormalizedBrazilDigits(phone)
            return national.length >= 10 && national.startsWith("11")
        }

        fun isKnownTemplateServiceName(name: String): Boolean {
            val normalized = normalizeText(name)
            if (normalized.isBlank()) return false
            if (normalized in LEGACY_TEMPLATE_SERVICE_NAMES) return true
            return normalized.startsWith("reconstrucao de uma unha")
        }

        fun isLegacyDemoClient(client: Client): Boolean {
            val notesNorm = normalizeText(client.notes)
            return client.id.startsWith(LEGACY_DEMO_PREFIX) ||
                notesNorm == "cliente demonstracao" ||
                notesNorm.contains("demonstracao") ||
                notesNorm.contains("dados ficticios") ||
                notesNorm.contains("cliente exemplo")
        }

        fun isLegacyDemoAppointment(appointment: Appointment): Boolean {
            val notesNorm = normalizeText(appointment.notes)
            return appointment.id.startsWith(LEGACY_DEMO_PREFIX) ||
                notesNorm.contains("demonstracao") ||
                notesNorm.contains("dados ficticios")
        }

        fun isLegacyDemoTransaction(transaction: Transaction): Boolean {
            val descNorm = normalizeText(transaction.desc)
            return transaction.id.startsWith(LEGACY_DEMO_PREFIX) ||
                descNorm.contains("demonstracao") ||
                descNorm.contains("dados ficticios")
        }

        fun isLegacyDemoService(service: ServiceItem): Boolean {
            val nameNorm = normalizeText(service.name)
            return service.id.startsWith(LEGACY_DEMO_PREFIX) ||
                nameNorm.contains("demonstracao") ||
                nameNorm.contains("servico exemplo")
        }

        fun isLegacyDemoProduct(product: Product): Boolean {
            val nameNorm = normalizeText(product.name)
            return product.id.startsWith(LEGACY_DEMO_PREFIX) ||
                nameNorm.contains("demonstracao") ||
                nameNorm.contains("produto exemplo")
        }
    }

    private val _activeUserId = MutableStateFlow(initialUserId?.takeIf { it.isNotBlank() })
    val activeUserId: StateFlow<String?> = _activeUserId.asStateFlow()

    fun setActiveUser(userId: String?) {
        _activeUserId.value = userId?.takeIf { it.isNotBlank() }
    }

    private fun requireActiveUid(): String? = _activeUserId.value?.takeIf { it.isNotBlank() }

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    // Clients (strictly scoped by active user UID; emits emptyList() when logged out)
    val clients: Flow<List<Client>> = _activeUserId.flatMapLatest { uid ->
        if (uid.isNullOrBlank()) flowOf(emptyList()) else dao.getAllClients(uid)
    }

    val activeClients: Flow<List<Client>> = clients.map { list -> list.filter { !it.archived } }
    val archivedClients: Flow<List<Client>> = clients.map { list -> list.filter { it.archived } }

    suspend fun getClientById(id: String): Client? {
        val uid = requireActiveUid() ?: return null
        return dao.getClientById(id, uid)
    }

    suspend fun insertClient(client: Client) {
        val uid = requireActiveUid() ?: return
        val existing = dao.getClientById(client.id, uid)
        val clientAppts = dao.getAppointmentsByClientSync(client.id, uid)
        val derivedType = ClientVisitUtils.resolveClientClassificationType(client.id, clientAppts)
        val now = System.currentTimeMillis()
        val nextUpdatedAt = if (existing != null) maxOf(now, existing.updatedAt + 1L) else maxOf(client.updatedAt, now)
        val scoped = client.copy(
            type = derivedType,
            ownerUid = uid,
            updatedAt = nextUpdatedAt
        )
        dao.deleteTombstone(scoped.id, uid)
        dao.insertClient(scoped)
        syncManager?.pushClient(scoped, uid)
        if (existing != null && existing.name != scoped.name && scoped.name.isNotBlank()) {
            propagateClientNameSnapshot(uid, scoped.id, scoped.name)
        }
    }

    suspend fun saveClient(client: Client) {
        val uid = requireActiveUid() ?: return
        val now = System.currentTimeMillis()
        val resolvedId = client.id.ifBlank { UUID.randomUUID().toString() }
        val existing = if (client.id.isNotBlank()) dao.getClientById(client.id, uid) else null
        val clientAppts = dao.getAppointmentsByClientSync(resolvedId, uid)
        val derivedType = ClientVisitUtils.resolveClientClassificationType(resolvedId, clientAppts)
        val toSave = if (client.id.isBlank()) {
            client.copy(
                id = resolvedId,
                type = derivedType,
                createdAt = now,
                updatedAt = now,
                ownerUid = uid
            )
        } else {
            client.copy(
                type = derivedType,
                ownerUid = uid,
                updatedAt = if (existing != null) maxOf(now, existing.updatedAt + 1L) else now
            )
        }
        dao.deleteTombstone(toSave.id, uid)
        dao.insertClient(toSave)
        syncManager?.pushClient(toSave, uid)
        if (existing != null && existing.name != toSave.name && toSave.name.isNotBlank()) {
            propagateClientNameSnapshot(uid, toSave.id, toSave.name)
        }
    }

    suspend fun archiveClient(clientId: String): Boolean {
        val uid = requireActiveUid() ?: return false
        val existing = dao.getClientById(clientId, uid) ?: return false
        val now = System.currentTimeMillis()
        val archivedClient = existing.copy(
            archived = true,
            archivedAt = existing.archivedAt ?: now,
            updatedAt = now,
            ownerUid = uid
        )
        dao.deleteTombstone(clientId, uid)
        dao.insertClient(archivedClient)
        syncManager?.pushClient(archivedClient, uid)
        return true
    }

    suspend fun restoreClient(clientId: String): Boolean {
        val uid = requireActiveUid() ?: return false
        val existing = dao.getClientById(clientId, uid) ?: return false
        val now = System.currentTimeMillis()
        val restored = existing.copy(
            archived = false,
            archivedAt = null,
            updatedAt = now,
            ownerUid = uid
        )
        dao.deleteTombstone(clientId, uid)
        dao.insertClient(restored)
        syncManager?.pushClient(restored, uid)
        return true
    }

    suspend fun getClientDeletionImpact(clientId: String): ClientDeletionImpact {
        val uid = requireActiveUid() ?: return ClientDeletionImpact()
        return ClientDeletionImpact(
            totalAppointments = dao.countAppointmentsByClient(clientId, uid),
            activeAppointments = dao.countNonCancelledAppointmentsByClient(clientId, uid),
            transactionsCount = dao.countTransactionsByClient(clientId, uid)
        )
    }

    private suspend fun propagateClientNameSnapshot(uid: String, clientId: String, clientName: String) {
        if (clientId.isBlank() || clientName.isBlank()) return
        val appts = dao.getAppointmentsByClientSync(clientId, uid)
        appts.forEach { appt ->
            if (appt.clientNameSnapshot != clientName) {
                val updated = appt.copy(clientNameSnapshot = clientName, ownerUid = uid)
                dao.insertAppointment(updated)
                syncManager?.pushAppointment(updated, uid)
            }
        }
        val txs = dao.getTransactionsByClientSync(clientId, uid)
        txs.forEach { tx ->
            if (tx.clientNameSnapshot != clientName) {
                val updated = tx.copy(clientNameSnapshot = clientName, ownerUid = uid)
                dao.insertTransaction(updated)
                syncManager?.pushTransaction(updated, uid)
            }
        }
    }

    suspend fun deleteClient(clientId: String) {
        val uid = requireActiveUid() ?: return
        val existingClient = dao.getClientById(clientId, uid)
        if (existingClient != null && existingClient.name.isNotBlank()) {
            propagateClientNameSnapshot(uid, clientId, existingClient.name)
        }
        dao.insertTombstone(SyncTombstone(clientId, "client", System.currentTimeMillis(), ownerUid = uid))
        dao.deleteClientById(clientId, uid)
        syncManager?.pushDeletion(clientId, "client", uid)
    }

    // Services
    val services: Flow<List<ServiceItem>> = _activeUserId.flatMapLatest { uid ->
        if (uid.isNullOrBlank()) flowOf(emptyList()) else dao.getAllServices(uid)
    }

    suspend fun getServiceById(id: String): ServiceItem? {
        val uid = requireActiveUid() ?: return null
        return dao.getServiceById(id, uid)
    }

    suspend fun insertService(service: ServiceItem) {
        val uid = requireActiveUid() ?: return
        val scoped = service.copy(ownerUid = uid)
        dao.deleteTombstone(scoped.id, uid)
        dao.insertService(scoped)
        syncManager?.pushService(scoped, uid)
    }

    suspend fun saveService(service: ServiceItem) {
        val uid = requireActiveUid() ?: return
        val toSave = if (service.id.isBlank()) {
            service.copy(id = UUID.randomUUID().toString(), ownerUid = uid)
        } else {
            service.copy(ownerUid = uid)
        }
        dao.deleteTombstone(toSave.id, uid)
        dao.insertService(toSave)
        syncManager?.pushService(toSave, uid)
    }

    suspend fun deleteService(serviceId: String) {
        val uid = requireActiveUid() ?: return
        dao.insertTombstone(SyncTombstone(serviceId, "service", System.currentTimeMillis(), ownerUid = uid))
        dao.deleteServiceById(serviceId, uid)
        syncManager?.pushDeletion(serviceId, "service", uid)
    }

    // Appointments
    val appointments: Flow<List<Appointment>> = _activeUserId.flatMapLatest { uid ->
        if (uid.isNullOrBlank()) flowOf(emptyList()) else dao.getAllAppointments(uid)
    }

    fun getAppointmentsByDate(date: String): Flow<List<Appointment>> = _activeUserId.flatMapLatest { uid ->
        if (uid.isNullOrBlank()) flowOf(emptyList()) else dao.getAppointmentsByDate(date, uid)
    }

    suspend fun getAppointmentById(id: String): Appointment? {
        val uid = requireActiveUid() ?: return null
        return dao.getAppointmentById(id, uid)
    }

    suspend fun recalculateClientLastVisit(clientId: String) {
        val uid = requireActiveUid() ?: return
        recalculateClientLastVisitForUser(uid, clientId)
    }

    suspend fun recalculateAllClientsDerivedFields() {
        val uid = requireActiveUid() ?: return
        val allClients = dao.getAllClientsSync(uid)
        val allAppts = dao.getAllAppointmentsSync(uid)
        val apptsByClient = allAppts.groupBy { it.clientId }
        for (client in allClients) {
            val clientAppts = apptsByClient[client.id].orEmpty()
            val calculatedLastVisit = ClientVisitUtils.calculateLastVisitDate(client.id, clientAppts)
            val calculatedType = ClientVisitUtils.resolveClientClassificationType(client.id, clientAppts)
            if (client.customLastVisit != calculatedLastVisit || client.type != calculatedType) {
                val now = System.currentTimeMillis()
                val updated = client.copy(
                    customLastVisit = calculatedLastVisit,
                    type = calculatedType,
                    updatedAt = maxOf(now, client.updatedAt + 1L),
                    ownerUid = uid
                )
                dao.insertClient(updated)
                syncManager?.pushClient(updated, uid)
            }
        }
    }

    private suspend fun recalculateClientLastVisitForUser(uid: String, clientId: String) {
        if (clientId.isBlank()) return
        val client = dao.getClientById(clientId, uid) ?: return
        val clientAppts = dao.getAppointmentsByClientSync(clientId, uid)
        val calculatedLastVisit = ClientVisitUtils.calculateLastVisitDate(clientId, clientAppts)
        val calculatedType = ClientVisitUtils.resolveClientClassificationType(clientId, clientAppts)
        if (client.customLastVisit != calculatedLastVisit || client.type != calculatedType) {
            val now = System.currentTimeMillis()
            val updated = client.copy(
                customLastVisit = calculatedLastVisit,
                type = calculatedType,
                updatedAt = maxOf(now, client.updatedAt + 1L),
                ownerUid = uid
            )
            dao.insertClient(updated)
            syncManager?.pushClient(updated, uid)
        }
    }

    private suspend fun resolveClientNameSnapshot(uid: String, clientId: String, currentSnapshot: String): String {
        if (clientId.isBlank()) return currentSnapshot
        val resolved = dao.getClientById(clientId, uid)?.name?.trim()
        return if (!resolved.isNullOrBlank()) resolved else currentSnapshot
    }

    suspend fun insertAppointment(appointment: Appointment) {
        val uid = requireActiveUid() ?: return
        val existing = dao.getAppointmentById(appointment.id, uid)
        val snapshotName = resolveClientNameSnapshot(uid, appointment.clientId, appointment.clientNameSnapshot)
        val now = System.currentTimeMillis()
        val nextUpdatedAt = if (existing != null) maxOf(now, existing.updatedAt + 1L) else maxOf(appointment.updatedAt, now)
        val scoped = appointment.copy(
            ownerUid = uid,
            clientNameSnapshot = snapshotName,
            updatedAt = nextUpdatedAt
        )
        dao.deleteTombstone(scoped.id, uid)
        dao.insertAppointment(scoped)
        syncManager?.pushAppointment(scoped, uid)
        if (existing != null && existing.clientId != scoped.clientId) {
            recalculateClientLastVisitForUser(uid, existing.clientId)
        }
        recalculateClientLastVisitForUser(uid, scoped.clientId)
    }

    suspend fun insertAppointments(appointments: List<Appointment>) {
        val uid = requireActiveUid() ?: return
        val now = System.currentTimeMillis()
        val scopedList = appointments.map { appt ->
            val existing = dao.getAppointmentById(appt.id, uid)
            val snapshotName = resolveClientNameSnapshot(uid, appt.clientId, appt.clientNameSnapshot)
            val nextUpdatedAt = if (existing != null) maxOf(now, existing.updatedAt + 1L) else maxOf(appt.updatedAt, now)
            appt.copy(
                ownerUid = uid,
                clientNameSnapshot = snapshotName,
                updatedAt = nextUpdatedAt
            )
        }
        for (a in scopedList) {
            dao.deleteTombstone(a.id, uid)
        }
        dao.insertAppointments(scopedList)
        for (a in scopedList) {
            syncManager?.pushAppointment(a, uid)
        }
        scopedList.map { it.clientId }.distinct().forEach { clientId ->
            recalculateClientLastVisitForUser(uid, clientId)
        }
    }

    suspend fun saveAppointment(appointment: Appointment) {
        val uid = requireActiveUid() ?: return
        val existing = if (appointment.id.isNotBlank()) dao.getAppointmentById(appointment.id, uid) else null
        val snapshotName = resolveClientNameSnapshot(uid, appointment.clientId, appointment.clientNameSnapshot)
        val now = System.currentTimeMillis()
        val toSave = if (appointment.id.isBlank()) {
            appointment.copy(
                id = UUID.randomUUID().toString(),
                createdAt = now,
                ownerUid = uid,
                clientNameSnapshot = snapshotName,
                updatedAt = now
            )
        } else {
            val nextUpdatedAt = if (existing != null) maxOf(now, existing.updatedAt + 1L) else maxOf(appointment.updatedAt, now)
            appointment.copy(
                ownerUid = uid,
                clientNameSnapshot = snapshotName,
                updatedAt = nextUpdatedAt
            )
        }
        dao.deleteTombstone(toSave.id, uid)
        dao.insertAppointment(toSave)
        syncManager?.pushAppointment(toSave, uid)
        if (existing != null && existing.clientId != toSave.clientId) {
            recalculateClientLastVisitForUser(uid, existing.clientId)
        }
        recalculateClientLastVisitForUser(uid, toSave.clientId)
    }

    suspend fun updateAppointment(appointment: Appointment) {
        val uid = requireActiveUid() ?: return
        val existing = dao.getAppointmentById(appointment.id, uid)
        val snapshotName = resolveClientNameSnapshot(uid, appointment.clientId, appointment.clientNameSnapshot)
        val now = System.currentTimeMillis()
        val nextUpdatedAt = if (existing != null) maxOf(now, existing.updatedAt + 1L) else maxOf(appointment.updatedAt, now)
        val scoped = appointment.copy(
            ownerUid = uid,
            clientNameSnapshot = snapshotName,
            updatedAt = nextUpdatedAt
        )
        dao.deleteTombstone(scoped.id, uid)
        dao.insertAppointment(scoped)
        syncManager?.pushAppointment(scoped, uid)
        if (existing != null && existing.clientId != scoped.clientId) {
            recalculateClientLastVisitForUser(uid, existing.clientId)
        }
        recalculateClientLastVisitForUser(uid, scoped.clientId)
    }

    private suspend fun applyProductStockDeltas(
        uid: String,
        deltas: Map<String, Int>,
        strictDecrease: Boolean = true
    ): Result<Unit> {
        val nonZero = deltas.filterValues { it != 0 }
        if (nonZero.isEmpty()) return Result.success(Unit)
        val productsById = dao.getAllProductsSync(uid).associateBy { it.id }

        if (strictDecrease) {
            for ((productId, delta) in nonZero) {
                if (delta < 0) {
                    val product = productsById[productId]
                    val needed = -delta
                    val available = product?.qty ?: 0
                    if (product == null) {
                        return Result.failure(IllegalStateException("Produto não encontrado no estoque."))
                    }
                    if (available < needed) {
                        return Result.failure(
                            IllegalStateException("Estoque insuficiente para ${product.name} (disponível: $available, solicitado: $needed).")
                        )
                    }
                }
            }
        }

        val now = System.currentTimeMillis()
        for ((productId, delta) in nonZero) {
            val product = productsById[productId] ?: continue
            val nextQty = (product.qty + delta).coerceAtLeast(0)
            if (nextQty != product.qty) {
                val updated = product.copy(
                    qty = nextQty,
                    updatedAt = maxOf(now, product.updatedAt + 1L),
                    ownerUid = uid
                )
                dao.insertProduct(updated)
                syncManager?.pushProduct(updated, uid)
            }
        }
        return Result.success(Unit)
    }

    suspend fun saveAppointmentWithProducts(appointment: Appointment): Result<Appointment> {
        val uid = requireActiveUid()
            ?: return Result.failure(IllegalStateException("Faça login para salvar o agendamento."))
        val existing = if (appointment.id.isNotBlank()) dao.getAppointmentById(appointment.id, uid) else null
        val isNewCancelled = appointment.status.equals(Appointment.STATUS_CANCELLED, ignoreCase = true)
        val oldDeducted = if (existing != null && existing.stockDeducted && !existing.status.equals(Appointment.STATUS_CANCELLED, ignoreCase = true)) {
            existing.resolvedProducts()
                .filter { it.productId.isNotBlank() && it.qty > 0 }
                .groupBy { it.productId }
                .mapValues { (_, list) -> list.sumOf { it.qty } }
        } else {
            emptyMap()
        }
        val newDesired = if (!isNewCancelled) {
            appointment.resolvedProducts()
                .filter { it.productId.isNotBlank() && it.qty > 0 }
                .groupBy { it.productId }
                .mapValues { (_, list) -> list.sumOf { it.qty } }
        } else {
            emptyMap()
        }

        val allIds = (oldDeducted.keys + newDesired.keys).toSet()
        val deltas = buildMap {
            for (pid in allIds) {
                val oldQty = oldDeducted[pid] ?: 0
                val newQty = newDesired[pid] ?: 0
                val delta = oldQty - newQty // positive restores stock, negative deducts stock
                if (delta != 0) put(pid, delta)
            }
        }

        val stockResult = applyProductStockDeltas(uid, deltas, strictDecrease = true)
        if (stockResult.isFailure) {
            return Result.failure(
                stockResult.exceptionOrNull() ?: IllegalStateException("Estoque insuficiente para os produtos selecionados.")
            )
        }

        val resolvedProducts = appointment.resolvedProducts()
        val resolvedProductsTotal = resolvedProducts.sumOf { it.lineTotal }
        val resolvedId = appointment.id.ifBlank { UUID.randomUUID().toString() }
        val snapshotName = resolveClientNameSnapshot(uid, appointment.clientId, appointment.clientNameSnapshot)
        val now = System.currentTimeMillis()
        val nextUpdatedAt = if (existing != null) maxOf(now, existing.updatedAt + 1L) else maxOf(appointment.updatedAt, now)
        val finalAppt = appointment.copy(
            id = resolvedId,
            ownerUid = uid,
            clientNameSnapshot = snapshotName,
            createdAt = existing?.createdAt ?: appointment.createdAt.takeIf { it > 0L } ?: now,
            updatedAt = nextUpdatedAt,
            productsJson = Appointment.encodeProducts(resolvedProducts),
            productsTotal = resolvedProductsTotal,
            stockDeducted = resolvedProducts.isNotEmpty() && !isNewCancelled
        )

        dao.deleteTombstone(finalAppt.id, uid)
        dao.insertAppointment(finalAppt)
        syncManager?.pushAppointment(finalAppt, uid)
        if (existing != null && existing.clientId != finalAppt.clientId) {
            recalculateClientLastVisitForUser(uid, existing.clientId)
        }
        recalculateClientLastVisitForUser(uid, finalAppt.clientId)
        return Result.success(finalAppt)
    }

    suspend fun ensureAppointmentStockDeducted(appointmentId: String): Result<Appointment> {
        val uid = requireActiveUid()
            ?: return Result.failure(IllegalStateException("Sessão expirada."))
        val appt = dao.getAppointmentById(appointmentId, uid)
            ?: return Result.failure(IllegalStateException("Agendamento não encontrado."))
        val products = appt.resolvedProducts().filter { it.productId.isNotBlank() && it.qty > 0 }
        if (products.isEmpty() || appt.stockDeducted || appt.status.equals(Appointment.STATUS_CANCELLED, ignoreCase = true)) {
            return Result.success(appt)
        }
        val deltas = products.groupBy { it.productId }
            .mapValues { (_, list) -> -list.sumOf { it.qty } }
        val stockRes = applyProductStockDeltas(uid, deltas, strictDecrease = true)
        if (stockRes.isFailure) {
            return Result.failure(
                stockRes.exceptionOrNull() ?: IllegalStateException("Estoque insuficiente para os produtos do atendimento.")
            )
        }
        val now = System.currentTimeMillis()
        val updated = appt.copy(
            stockDeducted = true,
            updatedAt = maxOf(now, appt.updatedAt + 1L),
            ownerUid = uid
        )
        dao.insertAppointment(updated)
        syncManager?.pushAppointment(updated, uid)
        return Result.success(updated)
    }

    suspend fun cancelAppointment(appointmentId: String) {
        val uid = requireActiveUid() ?: return
        val appt = dao.getAppointmentById(appointmentId, uid) ?: return
        if (appt.stockDeducted && !appt.status.equals(Appointment.STATUS_CANCELLED, ignoreCase = true)) {
            val restoreDeltas = appt.resolvedProducts()
                .filter { it.productId.isNotBlank() && it.qty > 0 }
                .groupBy { it.productId }
                .mapValues { (_, list) -> list.sumOf { it.qty } }
            applyProductStockDeltas(uid, restoreDeltas, strictDecrease = false)
        }
        val now = System.currentTimeMillis()
        val cancelled = appt.copy(
            status = Appointment.STATUS_CANCELLED,
            stockDeducted = false,
            ownerUid = uid,
            updatedAt = maxOf(now, appt.updatedAt + 1L)
        )
        dao.insertAppointment(cancelled)
        syncManager?.pushAppointment(cancelled, uid)
        recalculateClientLastVisitForUser(uid, appt.clientId)
    }

    suspend fun deleteAppointment(appointmentId: String) {
        val uid = requireActiveUid() ?: return
        val existing = dao.getAppointmentById(appointmentId, uid)
        if (existing != null && existing.stockDeducted && !existing.status.equals(Appointment.STATUS_CANCELLED, ignoreCase = true)) {
            val restoreDeltas = existing.resolvedProducts()
                .filter { it.productId.isNotBlank() && it.qty > 0 }
                .groupBy { it.productId }
                .mapValues { (_, list) -> list.sumOf { it.qty } }
            applyProductStockDeltas(uid, restoreDeltas, strictDecrease = false)
        }
        dao.insertTombstone(SyncTombstone(appointmentId, "appointment", System.currentTimeMillis(), ownerUid = uid))
        dao.deleteAppointmentById(appointmentId, uid)
        syncManager?.pushDeletion(appointmentId, "appointment", uid)
        if (existing != null) {
            recalculateClientLastVisitForUser(uid, existing.clientId)
        }
    }

    suspend fun getUpcomingAppointmentsSync(date: String): List<Appointment> {
        val uid = requireActiveUid() ?: return emptyList()
        return dao.getUpcomingAppointmentsSync(date, uid)
    }

    // Blocked Times
    val blockedTimes: Flow<List<BlockedTime>> = _activeUserId.flatMapLatest { uid ->
        if (uid.isNullOrBlank()) flowOf(emptyList()) else dao.getAllBlockedTimes(uid)
    }

    fun getBlockedTimesByDate(date: String): Flow<List<BlockedTime>> = _activeUserId.flatMapLatest { uid ->
        if (uid.isNullOrBlank()) flowOf(emptyList()) else dao.getBlockedTimesByDate(date, uid)
    }

    suspend fun insertBlockedTime(blockedTime: BlockedTime) {
        val uid = requireActiveUid() ?: return
        val scoped = blockedTime.copy(ownerUid = uid)
        dao.deleteTombstone(scoped.id, uid)
        dao.insertBlockedTime(scoped)
        syncManager?.pushBlockedTime(scoped, uid)
    }

    suspend fun saveBlockedTime(blockedTime: BlockedTime) {
        val uid = requireActiveUid() ?: return
        val toSave = if (blockedTime.id.isBlank()) {
            blockedTime.copy(
                id = UUID.randomUUID().toString(),
                createdAt = System.currentTimeMillis(),
                updatedAt = System.currentTimeMillis(),
                ownerUid = uid
            )
        } else {
            blockedTime.copy(updatedAt = System.currentTimeMillis(), ownerUid = uid)
        }
        dao.deleteTombstone(toSave.id, uid)
        dao.insertBlockedTime(toSave)
        syncManager?.pushBlockedTime(toSave, uid)
    }

    suspend fun deleteBlockedTime(id: String) {
        val uid = requireActiveUid() ?: return
        dao.insertTombstone(SyncTombstone(id, "blocked_time", System.currentTimeMillis(), ownerUid = uid))
        dao.deleteBlockedTimeById(id, uid)
        syncManager?.pushDeletion(id, "blocked_time", uid)
    }

    // Products
    val products: Flow<List<Product>> = _activeUserId.flatMapLatest { uid ->
        if (uid.isNullOrBlank()) flowOf(emptyList()) else dao.getAllProducts(uid)
    }

    suspend fun insertProduct(product: Product) {
        val uid = requireActiveUid() ?: return
        val existing = dao.getProductById(product.id, uid)
        val now = System.currentTimeMillis()
        val scoped = product.copy(
            ownerUid = uid,
            updatedAt = if (existing != null) maxOf(now, existing.updatedAt + 1L) else maxOf(product.updatedAt, now)
        )
        dao.deleteTombstone(scoped.id, uid)
        dao.insertProduct(scoped)
        syncManager?.pushProduct(scoped, uid)
    }

    suspend fun updateProduct(product: Product) {
        val uid = requireActiveUid() ?: return
        val existing = dao.getProductById(product.id, uid)
        val now = System.currentTimeMillis()
        val scoped = product.copy(
            ownerUid = uid,
            updatedAt = if (existing != null) maxOf(now, existing.updatedAt + 1L) else maxOf(product.updatedAt, now)
        )
        dao.deleteTombstone(scoped.id, uid)
        dao.updateProduct(scoped)
        syncManager?.pushProduct(scoped, uid)
    }

    suspend fun deleteProduct(id: String) {
        val uid = requireActiveUid() ?: return
        dao.insertTombstone(SyncTombstone(id, "product", System.currentTimeMillis(), ownerUid = uid))
        dao.deleteProductById(id, uid)
        syncManager?.pushDeletion(id, "product", uid)
    }

    suspend fun sellProducts(
        items: List<AppointmentProductEntry>,
        clientId: String? = null,
        paymentMethod: String = "Pix"
    ): Result<Transaction> {
        val uid = requireActiveUid()
            ?: return Result.failure(IllegalStateException("Faça login para registrar vendas."))

        val groupedQuantities = linkedMapOf<String, Int>()
        val customPrices = hashMapOf<String, Double>()
        for (entry in items) {
            val pid = entry.productId.trim()
            if (pid.isEmpty() || entry.qty <= 0) continue
            groupedQuantities[pid] = (groupedQuantities[pid] ?: 0) + entry.qty
            if (entry.unitPrice > 0.0 && entry.unitPrice.isFinite()) {
                customPrices[pid] = entry.unitPrice
            }
        }
        if (groupedQuantities.isEmpty()) {
            return Result.failure(IllegalArgumentException("Selecione pelo menos um produto para vender."))
        }

        val productsById = dao.getAllProductsSync(uid).associateBy { it.id }
        val resolvedEntries = mutableListOf<AppointmentProductEntry>()
        for ((pid, qty) in groupedQuantities) {
            val product = productsById[pid]
                ?: return Result.failure(IllegalStateException("Produto selecionado não foi encontrado."))
            if (product.qty < qty) {
                return Result.failure(
                    IllegalStateException("Estoque insuficiente para ${product.name} (disponível: ${product.qty}).")
                )
            }
            val catalogPrice = product.effectivePrice()
            val unitPrice = customPrices[pid] ?: catalogPrice
            resolvedEntries.add(
                AppointmentProductEntry(
                    productId = product.id,
                    name = product.name.trim(),
                    unitPrice = unitPrice,
                    qty = qty
                )
            )
        }

        val deltas = groupedQuantities.mapValues { (_, qty) -> -qty }
        val stockRes = applyProductStockDeltas(uid, deltas, strictDecrease = true)
        if (stockRes.isFailure) {
            return Result.failure(
                stockRes.exceptionOrNull() ?: IllegalStateException("Não foi possível atualizar o estoque.")
            )
        }

        val totalValue = resolvedEntries.sumOf { it.lineTotal }
        val cleanClientId = clientId?.trim()?.takeIf { it.isNotEmpty() }
        val clientName = if (cleanClientId != null) {
            dao.getClientById(cleanClientId, uid)?.name?.trim().orEmpty()
        } else {
            ""
        }
        val today = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        val trans = Transaction(
            type = "entrada",
            desc = "Venda de produtos — ${Appointment.joinProductLabels(resolvedEntries)}",
            value = totalValue,
            date = today,
            clientId = cleanClientId,
            paymentMethod = paymentMethod.trim().ifBlank { "Pix" },
            auto = false,
            ownerUid = uid,
            clientNameSnapshot = clientName
        )
        insertTransaction(trans)
        return Result.success(trans)
    }

    // Transactions
    val transactions: Flow<List<Transaction>> = _activeUserId.flatMapLatest { uid ->
        if (uid.isNullOrBlank()) flowOf(emptyList()) else dao.getAllTransactions(uid)
    }

    suspend fun insertTransaction(transaction: Transaction) {
        val uid = requireActiveUid() ?: return
        val snapshotName = if (!transaction.clientId.isNullOrBlank()) {
            resolveClientNameSnapshot(uid, transaction.clientId, transaction.clientNameSnapshot)
        } else {
            transaction.clientNameSnapshot
        }
        val scoped = transaction.copy(ownerUid = uid, clientNameSnapshot = snapshotName)
        dao.deleteTombstone(scoped.id, uid)
        dao.insertTransaction(scoped)
        syncManager?.pushTransaction(scoped, uid)
    }

    suspend fun deleteTransaction(id: String) {
        val uid = requireActiveUid() ?: return
        dao.insertTombstone(SyncTombstone(id, "transaction", System.currentTimeMillis(), ownerUid = uid))
        dao.deleteTransactionById(id, uid)
        syncManager?.pushDeletion(id, "transaction", uid)
    }

    // Settings
    val settings: Flow<AppSettings> = _activeUserId.flatMapLatest { uid ->
        if (uid.isNullOrBlank()) {
            flowOf(AppSettings())
        } else {
            dao.getSettings(uid).map { it ?: AppSettings(ownerUid = uid) }
        }
    }

    suspend fun getSettingsSync(): AppSettings {
        val uid = requireActiveUid() ?: return AppSettings()
        return dao.getSettingsSync(uid) ?: AppSettings(ownerUid = uid).also { dao.insertSettings(it) }
    }

    suspend fun updateSettings(settings: AppSettings) {
        val uid = requireActiveUid() ?: return
        val scoped = settings.copy(ownerUid = uid)
        dao.insertSettings(scoped)
        syncManager?.pushSettings(scoped, uid)
    }

    suspend fun saveSettings(settings: AppSettings) {
        val uid = requireActiveUid() ?: return
        val scoped = settings.copy(ownerUid = uid)
        dao.insertSettings(scoped)
        syncManager?.pushSettings(scoped, uid)
    }

    suspend fun markWelcomeSeen(nextOnboardingStatus: String, nextStep: Int = 0) {
        val uid = requireActiveUid() ?: return
        val current = getSettingsSync()
        val now = System.currentTimeMillis()
        val updated = current.copy(
            onboardingWelcomeSeen = true,
            onboardingStatus = nextOnboardingStatus,
            onboardingStep = nextStep,
            updatedAt = maxOf(now, current.updatedAt + 1L),
            ownerUid = uid
        )
        dao.insertSettings(updated)
        syncManager?.pushSettings(updated, uid)
    }

    suspend fun updateOnboardingProgress(status: String, step: Int) {
        val uid = requireActiveUid() ?: return
        val current = getSettingsSync()
        val now = System.currentTimeMillis()
        val updated = current.copy(
            onboardingWelcomeSeen = true,
            onboardingStatus = status,
            onboardingStep = step.coerceAtLeast(0),
            updatedAt = maxOf(now, current.updatedAt + 1L),
            ownerUid = uid
        )
        dao.insertSettings(updated)
        syncManager?.pushSettings(updated, uid)
    }

    suspend fun markBookingLinkShared() {
        val uid = requireActiveUid() ?: return
        val current = getSettingsSync()
        if (current.bookingLinkShared) return
        val now = System.currentTimeMillis()
        val updated = current.copy(
            bookingLinkShared = true,
            updatedAt = maxOf(now, current.updatedAt + 1L),
            ownerUid = uid
        )
        dao.insertSettings(updated)
        syncManager?.pushSettings(updated, uid)
    }

    suspend fun updateTourProgress(status: String, stepIndex: Int) {
        val uid = requireActiveUid() ?: return
        val current = getSettingsSync()
        val now = System.currentTimeMillis()
        val updated = current.copy(
            tourStatus = status,
            tourStepIndex = stepIndex.coerceAtLeast(0),
            updatedAt = maxOf(now, current.updatedAt + 1L),
            ownerUid = uid
        )
        dao.insertSettings(updated)
        syncManager?.pushSettings(updated, uid)
    }

    suspend fun setChecklistDismissed(dismissed: Boolean) {
        val uid = requireActiveUid() ?: return
        val current = getSettingsSync()
        val now = System.currentTimeMillis()
        val updated = current.copy(
            checklistDismissed = dismissed,
            updatedAt = maxOf(now, current.updatedAt + 1L),
            ownerUid = uid
        )
        dao.insertSettings(updated)
        syncManager?.pushSettings(updated, uid)
    }

    // Professionals (Plano Business team)
    val professionals: Flow<List<Professional>> = _activeUserId.flatMapLatest { uid ->
        if (uid.isNullOrBlank()) flowOf(emptyList()) else dao.getAllProfessionals(uid)
    }

    suspend fun getProfessionalById(id: String): Professional? {
        val uid = requireActiveUid() ?: return null
        return dao.getProfessionalById(id, uid)
    }

    suspend fun hasDuplicateProfessionalEmail(
        email: String,
        excludeProfessionalId: String? = null
    ): Boolean {
        val uid = requireActiveUid() ?: return false
        val normalized = email.trim().lowercase(Locale.ROOT)
        if (normalized.isBlank()) return false
        return dao.getAllProfessionalsSync(uid).any { prof ->
            prof.id != excludeProfessionalId &&
                prof.email.trim().lowercase(Locale.ROOT) == normalized
        }
    }

    suspend fun insertProfessional(professional: Professional) {
        val uid = requireActiveUid() ?: return
        val existing = dao.getProfessionalById(professional.id, uid)
        val cleanEmail = professional.email.trim().lowercase(Locale.ROOT)
        val now = System.currentTimeMillis()
        val scoped = professional.copy(
            ownerUid = uid,
            email = cleanEmail,
            commissionPercent = professional.commissionPercent.coerceIn(0.0, 100.0),
            updatedAt = if (existing != null) maxOf(now, existing.updatedAt + 1L) else maxOf(professional.updatedAt, now)
        )
        dao.deleteTombstone(scoped.id, uid)
        dao.insertProfessional(scoped)
        syncManager?.pushProfessional(scoped, uid, existing?.email)
        if (existing != null && existing.name != scoped.name && scoped.name.isNotBlank()) {
            propagateProfessionalNameSnapshot(uid, scoped.id, scoped.name)
        }
    }

    suspend fun saveProfessional(professional: Professional) {
        val uid = requireActiveUid() ?: return
        val now = System.currentTimeMillis()
        val resolvedId = professional.id.ifBlank { UUID.randomUUID().toString() }
        val existing = if (professional.id.isNotBlank()) dao.getProfessionalById(professional.id, uid) else null
        val cleanEmail = professional.email.trim().lowercase(Locale.ROOT)
        val toSave = if (professional.id.isBlank()) {
            professional.copy(
                id = resolvedId,
                email = cleanEmail,
                commissionPercent = professional.commissionPercent.coerceIn(0.0, 100.0),
                createdAt = now,
                updatedAt = now,
                ownerUid = uid
            )
        } else {
            professional.copy(
                email = cleanEmail,
                commissionPercent = professional.commissionPercent.coerceIn(0.0, 100.0),
                updatedAt = if (existing != null) maxOf(now, existing.updatedAt + 1L) else now,
                ownerUid = uid
            )
        }
        dao.deleteTombstone(toSave.id, uid)
        dao.insertProfessional(toSave)
        syncManager?.pushProfessional(toSave, uid, existing?.email)
        if (existing != null && existing.name != toSave.name && toSave.name.isNotBlank()) {
            propagateProfessionalNameSnapshot(uid, toSave.id, toSave.name)
        }
    }

    private suspend fun propagateProfessionalNameSnapshot(
        uid: String,
        professionalId: String,
        professionalName: String
    ) {
        if (professionalId.isBlank() || professionalName.isBlank()) return
        val linkedAppts = dao.getAppointmentsByProfessionalSync(professionalId, uid)
        linkedAppts.forEach { appt ->
            if (appt.professionalNameSnapshot != professionalName) {
                val updated = appt.copy(
                    professionalNameSnapshot = professionalName,
                    ownerUid = uid,
                    updatedAt = maxOf(System.currentTimeMillis(), appt.updatedAt + 1L)
                )
                dao.insertAppointment(updated)
                syncManager?.pushAppointment(updated, uid)
            }
        }
    }

    suspend fun deleteProfessional(id: String) {
        val uid = requireActiveUid() ?: return
        val existing = dao.getProfessionalById(id, uid)
        if (existing != null) {
            val linkedAppts = dao.getAppointmentsByProfessionalSync(id, uid)
            val now = System.currentTimeMillis()
            linkedAppts.forEach { appt ->
                val resolvedSnapshot = appt.professionalNameSnapshot.ifBlank { existing.name }
                val resolvedCommission = appt.commissionPercent ?: existing.commissionPercent
                if (appt.professionalNameSnapshot != resolvedSnapshot || appt.commissionPercent == null) {
                    val updated = appt.copy(
                        professionalNameSnapshot = resolvedSnapshot,
                        commissionPercent = resolvedCommission,
                        ownerUid = uid,
                        updatedAt = maxOf(now, appt.updatedAt + 1L)
                    )
                    dao.insertAppointment(updated)
                    syncManager?.pushAppointment(updated, uid)
                }
            }
        }
        dao.insertTombstone(SyncTombstone(id, "professional", System.currentTimeMillis(), ownerUid = uid))
        dao.deleteProfessionalById(id, uid)
        syncManager?.pushDeletion(id, "professional", uid)
    }

    // Online Booking by Link
    val onlineBookingRequests: Flow<List<OnlineBookingRequest>> = _activeUserId.flatMapLatest { uid ->
        if (uid.isNullOrBlank()) flowOf(emptyList()) else dao.getAllOnlineBookingRequests(uid)
    }

    val pendingBookingRequests: Flow<List<OnlineBookingRequest>> = onlineBookingRequests.map { list ->
        list.filter { it.isPending }
    }

    suspend fun insertOnlineBookingRequest(request: OnlineBookingRequest) {
        val uid = requireActiveUid() ?: return
        dao.insertOnlineBookingRequest(request.copy(ownerUid = uid))
    }

    suspend fun saveOnlineBookingConfig(
        enabled: Boolean,
        requestedSlug: String,
        workingDays: List<Int>,
        startHour: String,
        endHour: String,
        slotStepMinutes: Int,
        minAdvanceHours: Int,
        maxDaysAhead: Int,
        baseUrl: String,
        dayHoursJson: String? = null,
        autoConfirmOnlineBooking: Boolean? = null,
        pixEnabled: Boolean? = null,
        pixMode: String? = null,
        pixKeyType: String? = null,
        pixKey: String? = null,
        pixRecipientName: String? = null,
        pixCity: String? = null
    ): Result<AppSettings> {
        val uid = requireActiveUid()
            ?: return Result.failure(IllegalStateException("Faça login para configurar o link de agendamento."))

        val current = getSettingsSync()
        val effectiveAutoConfirm = autoConfirmOnlineBooking ?: current.autoConfirmOnlineBooking
        val effectiveDayHoursJson = dayHoursJson ?: current.bookingDayHoursJson
        val effectivePixEnabled = pixEnabled ?: current.pixEnabled
        val rawPixMode = pixMode ?: current.pixMode
        val effectivePixMode = if (rawPixMode.equals(AppSettings.PIX_MODE_MERCADOPAGO, ignoreCase = true)) {
            AppSettings.PIX_MODE_MERCADOPAGO
        } else {
            AppSettings.PIX_MODE_MANUAL
        }
        val effectivePixKeyType = (pixKeyType ?: current.pixKeyType).trim().ifBlank { "cpf" }.take(20)
        val effectivePixKey = (pixKey ?: current.pixKey).trim().take(120)
        val effectivePixRecipient = (pixRecipientName ?: current.pixRecipientName)
            .trim()
            .ifBlank { current.businessName.trim() }
            .take(60)
        val effectivePixCity = (pixCity ?: current.pixCity).trim().take(40)

        if (enabled && effectivePixEnabled) {
            if (effectivePixMode == AppSettings.PIX_MODE_MANUAL && effectivePixKey.isBlank()) {
                return Result.failure(IllegalArgumentException("Informe sua chave PIX para cobrar pagamento antecipado."))
            }
            if (effectivePixMode == AppSettings.PIX_MODE_MERCADOPAGO) {
                val hasToken = current.pixAutoConfigured || (syncManager?.hasMercadoPagoAccessToken(uid) == true)
                if (!hasToken) {
                    return Result.failure(
                        IllegalArgumentException("Conecte seu Access Token do Mercado Pago antes de ativar o PIX automático.")
                    )
                }
            }
        }
        val oldSlug = current.bookingSlug.trim()
        val sanitizedRequested = BookingLinkUtils.sanitizeSlug(requestedSlug)
        val resolvedSlug = when {
            sanitizedRequested.isNotBlank() && BookingLinkUtils.isValidSlug(sanitizedRequested) -> sanitizedRequested
            sanitizedRequested.isNotBlank() -> {
                return Result.failure(
                    IllegalArgumentException("O identificador do link deve ter entre 4 e 40 caracteres (apenas letras minúsculas, números e hífen).")
                )
            }
            oldSlug.isNotBlank() && BookingLinkUtils.isValidSlug(oldSlug) -> oldSlug
            else -> BookingLinkUtils.generateDefaultSlug(current.businessName, uid)
        }

        if (!BookingLinkUtils.isValidHourMinute(startHour) || !BookingLinkUtils.isValidHourMinute(endHour)) {
            return Result.failure(IllegalArgumentException("Informe os horários no formato HH:mm (ex: 08:00 e 19:00)."))
        }
        if (BookingLinkUtils.timeToMinutes(endHour) <= BookingLinkUtils.timeToMinutes(startHour)) {
            return Result.failure(IllegalArgumentException("O horário de término deve ser após o horário de início."))
        }

        val normalizedDays = workingDays.filter { it in 1..7 }.distinct().sorted()
        if (enabled && normalizedDays.isEmpty()) {
            return Result.failure(IllegalArgumentException("Selecione pelo menos um dia da semana para atendimento online."))
        }

        val validatedDayHours = mutableMapOf<Int, com.example.util.DayScheduleWindow>()
        if (effectiveDayHoursJson.isNotBlank()) {
            try {
                val obj = org.json.JSONObject(effectiveDayHoursJson)
                for (day in 1..7) {
                    val dayObj = obj.optJSONObject(day.toString()) ?: continue
                    val dStart = dayObj.optString("startHour", "").trim()
                    val dEnd = dayObj.optString("endHour", "").trim()
                    if (day in normalizedDays) {
                        if (!BookingLinkUtils.isValidHourMinute(dStart) || !BookingLinkUtils.isValidHourMinute(dEnd)) {
                            val dayLabel = BookingLinkUtils.weekdayNamePt(day)
                            return Result.failure(IllegalArgumentException("Informe abertura e fechamento válidos (HH:mm) para $dayLabel."))
                        }
                        if (BookingLinkUtils.timeToMinutes(dEnd) <= BookingLinkUtils.timeToMinutes(dStart)) {
                            val dayLabel = BookingLinkUtils.weekdayNamePt(day)
                            return Result.failure(IllegalArgumentException("Em $dayLabel, o fechamento deve ser após a abertura."))
                        }
                    }
                    if (BookingLinkUtils.isValidHourMinute(dStart) &&
                        BookingLinkUtils.isValidHourMinute(dEnd) &&
                        BookingLinkUtils.timeToMinutes(dEnd) > BookingLinkUtils.timeToMinutes(dStart)
                    ) {
                        validatedDayHours[day] = com.example.util.DayScheduleWindow(dStart, dEnd)
                    }
                }
            } catch (_: Throwable) {
                return Result.failure(IllegalArgumentException("Não foi possível ler os horários personalizados dos dias."))
            }
        }
        val cleanDayHoursJson = BookingLinkUtils.encodeDayHoursJson(validatedDayHours)

        val now = System.currentTimeMillis()
        val updated = current.copy(
            onlineBookingEnabled = enabled,
            bookingSlug = resolvedSlug,
            bookingWorkingDays = BookingLinkUtils.formatWorkingDays(normalizedDays.ifEmpty { listOf(1, 2, 3, 4, 5, 6) }),
            bookingStartHour = startHour.trim(),
            bookingEndHour = endHour.trim(),
            bookingDayHoursJson = cleanDayHoursJson,
            bookingSlotStepMinutes = slotStepMinutes.coerceIn(15, 120),
            bookingMinAdvanceHours = minAdvanceHours.coerceIn(0, 168),
            bookingMaxDaysAhead = maxDaysAhead.coerceIn(1, 90),
            bookingBaseUrl = BookingLinkUtils.normalizeBaseUrl(baseUrl),
            autoConfirmOnlineBooking = effectiveAutoConfirm,
            pixEnabled = effectivePixEnabled,
            pixMode = effectivePixMode,
            pixKeyType = effectivePixKeyType,
            pixKey = effectivePixKey,
            pixRecipientName = effectivePixRecipient,
            pixCity = effectivePixCity,
            updatedAt = maxOf(now, current.updatedAt + 1L),
            ownerUid = uid
        )

        dao.insertSettings(updated)
        if (syncManager != null) {
            if (oldSlug.isNotBlank() && oldSlug != resolvedSlug) {
                val pushRes = syncManager.pushSettingsAndWait(updated, uid, waitForPublicMirror = false)
                if (pushRes.isFailure) {
                    return Result.failure(
                        pushRes.exceptionOrNull()
                            ?: IllegalStateException("Não foi possível salvar as configurações na nuvem.")
                    )
                }
                val rotateRes = syncManager.rotatePublicBookingSlugResult(uid, oldSlug, resolvedSlug)
                if (rotateRes.isFailure) {
                    return Result.failure(
                        rotateRes.exceptionOrNull()
                            ?: IllegalStateException("Não foi possível publicar o novo link online.")
                    )
                }
            } else {
                val pushRes = syncManager.pushSettingsAndWait(
                    updated,
                    uid,
                    waitForPublicMirror = enabled || oldSlug.isNotBlank()
                )
                if (pushRes.isFailure) {
                    return Result.failure(
                        pushRes.exceptionOrNull()
                            ?: IllegalStateException("Não foi possível publicar o link online.")
                    )
                }
            }
        }
        return Result.success(updated)
    }

    suspend fun saveMercadoPagoAccessToken(accessToken: String): Result<AppSettings> {
        val uid = requireActiveUid()
            ?: return Result.failure(IllegalStateException("Faça login para conectar o Mercado Pago."))
        if (syncManager != null) {
            val tokenRes = syncManager.saveMercadoPagoAccessToken(uid, accessToken)
            if (tokenRes.isFailure) {
                return Result.failure(
                    tokenRes.exceptionOrNull()
                        ?: IllegalStateException("Não foi possível salvar o token do Mercado Pago.")
                )
            }
        } else if (accessToken.trim().length < 16) {
            return Result.failure(IllegalArgumentException("Informe um Access Token válido do Mercado Pago."))
        }
        val current = getSettingsSync()
        val now = System.currentTimeMillis()
        val updated = current.copy(
            pixAutoConfigured = true,
            updatedAt = maxOf(now, current.updatedAt + 1L),
            ownerUid = uid
        )
        dao.insertSettings(updated)
        syncManager?.pushSettingsAndWait(updated, uid, waitForPublicMirror = updated.onlineBookingEnabled)
        return Result.success(updated)
    }

    suspend fun clearMercadoPagoAccessToken(): Result<AppSettings> {
        val uid = requireActiveUid()
            ?: return Result.failure(IllegalStateException("Faça login para gerenciar integrações."))
        if (syncManager != null) {
            val clearRes = syncManager.clearMercadoPagoAccessToken(uid)
            if (clearRes.isFailure) {
                return Result.failure(
                    clearRes.exceptionOrNull()
                        ?: IllegalStateException("Não foi possível remover o token do Mercado Pago.")
                )
            }
        }
        val current = getSettingsSync()
        val now = System.currentTimeMillis()
        val nextPixMode = if (current.pixMode == AppSettings.PIX_MODE_MERCADOPAGO) {
            AppSettings.PIX_MODE_MANUAL
        } else {
            current.pixMode
        }
        val updated = current.copy(
            pixAutoConfigured = false,
            pixMode = nextPixMode,
            updatedAt = maxOf(now, current.updatedAt + 1L),
            ownerUid = uid
        )
        dao.insertSettings(updated)
        syncManager?.pushSettingsAndWait(updated, uid, waitForPublicMirror = updated.onlineBookingEnabled)
        return Result.success(updated)
    }

    suspend fun rotateBookingSlug(customSlug: String? = null): Result<AppSettings> {
        val uid = requireActiveUid()
            ?: return Result.failure(IllegalStateException("Faça login para gerar um novo link."))
        val current = getSettingsSync()
        val oldSlug = current.bookingSlug.trim()
        val candidate = if (!customSlug.isNullOrBlank()) {
            BookingLinkUtils.sanitizeSlug(customSlug)
        } else {
            var next = BookingLinkUtils.generateRandomSlug(current.businessName)
            if (next == oldSlug) {
                next = BookingLinkUtils.generateRandomSlug(current.businessName)
            }
            next
        }

        if (!BookingLinkUtils.isValidSlug(candidate)) {
            return Result.failure(
                IllegalArgumentException("O identificador do link deve ter entre 4 e 40 caracteres (letras minúsculas, números e hífen).")
            )
        }

        val now = System.currentTimeMillis()
        val updated = current.copy(
            bookingSlug = candidate,
            updatedAt = maxOf(now, current.updatedAt + 1L),
            ownerUid = uid
        )
        dao.insertSettings(updated)
        if (syncManager != null) {
            val pushRes = syncManager.pushSettingsAndWait(updated, uid, waitForPublicMirror = false)
            if (pushRes.isFailure) {
                return Result.failure(
                    pushRes.exceptionOrNull()
                        ?: IllegalStateException("Não foi possível atualizar o novo link na nuvem.")
                )
            }
            val rotateRes = syncManager.rotatePublicBookingSlugResult(uid, oldSlug, candidate)
            if (rotateRes.isFailure) {
                return Result.failure(
                    rotateRes.exceptionOrNull()
                        ?: IllegalStateException("Não foi possível publicar o novo link online.")
                )
            }
        }
        return Result.success(updated)
    }

    suspend fun approveBookingRequest(
        requestId: String,
        markAdvanceAsPaid: Boolean = true,
        advancePaymentMethod: String = "Pix"
    ): ApproveBookingResult {
        val uid = requireActiveUid()
            ?: return ApproveBookingResult(false, "Faça login para aprovar solicitações.")
        val request = dao.getOnlineBookingRequestById(requestId, uid)
            ?: return ApproveBookingResult(false, "Solicitação não encontrada.")
        if (!request.isPending) {
            return ApproveBookingResult(false, "Esta solicitação já foi respondida (${request.status}).")
        }

        val allProducts = dao.getAllProductsSync(uid)
        val productsById = allProducts.associateBy { it.id }
        val requestedProducts = request.resolvedProducts()
        val finalProducts = requestedProducts.mapNotNull { entry ->
            val cleanQty = entry.qty.coerceAtLeast(1)
            val matchedProd = productsById[entry.productId.trim()]
                ?: allProducts.firstOrNull { it.name.equals(entry.name.trim(), ignoreCase = true) }
            if (matchedProd != null) {
                val effectiveUnit = matchedProd.effectivePrice()
                AppointmentProductEntry(
                    productId = matchedProd.id,
                    name = matchedProd.name.trim(),
                    unitPrice = if (effectiveUnit > 0.0) effectiveUnit else entry.unitPrice.coerceAtLeast(0.0),
                    qty = cleanQty
                )
            } else if (entry.name.isNotBlank()) {
                entry.copy(qty = cleanQty)
            } else {
                null
            }
        }
        val productQtyById = finalProducts
            .filter { it.productId.isNotBlank() }
            .groupBy { it.productId }
            .mapValues { (_, list) -> list.sumOf { it.qty } }

        if (!request.stockDeducted && productQtyById.isNotEmpty()) {
            for ((pid, neededQty) in productQtyById) {
                val prod = productsById[pid]
                if (prod == null || prod.qty < neededQty) {
                    return ApproveBookingResult(
                        success = false,
                        message = "Estoque insuficiente para ${prod?.name ?: "produto selecionado"} (disponível: ${prod?.qty ?: 0})."
                    )
                }
            }
        }

        suspend fun resolveOrCreateClient(): Pair<Client, Boolean> {
            val requestPhoneDigits = extractNormalizedBrazilDigits(request.clientPhone)
            val existingClients = dao.getAllClientsSync(uid).filter { !it.archived }
            val matchedClient = existingClients.firstOrNull { existing ->
                val existingDigits = extractNormalizedBrazilDigits(existing.phone)
                if (requestPhoneDigits.length >= 8 && existingDigits.length >= 8) {
                    existingDigits == requestPhoneDigits
                } else {
                    existing.name.equals(request.clientName.trim(), ignoreCase = true) &&
                        request.clientPhone.trim() == existing.phone.trim()
                }
            }
            val now = System.currentTimeMillis()
            return if (matchedClient != null) {
                matchedClient to false
            } else {
                val note = if (request.isProductOrder) {
                    "Cadastrado via pedido online de produto"
                } else {
                    "Cadastrado via agendamento por link"
                }
                val newClient = Client(
                    id = UUID.randomUUID().toString(),
                    name = request.clientName.trim(),
                    phone = request.clientPhone.trim(),
                    type = Client.TYPE_NEW,
                    notes = note,
                    createdAt = now,
                    ownerUid = uid,
                    updatedAt = now
                )
                insertClient(newClient)
                newClient to true
            }
        }

        if (request.isProductOrder) {
            if (finalProducts.isEmpty()) {
                return ApproveBookingResult(false, "Pedido sem produtos válidos para aprovar.")
            }
            if (!request.stockDeducted && productQtyById.isNotEmpty()) {
                val deltas = productQtyById.mapValues { (_, qty) -> -qty }
                val stockRes = applyProductStockDeltas(uid, deltas, strictDecrease = true)
                if (stockRes.isFailure) {
                    return ApproveBookingResult(
                        success = false,
                        message = stockRes.exceptionOrNull()?.message ?: "Estoque insuficiente."
                    )
                }
            }

            val (linkedClient, createdNewClient) = resolveOrCreateClient()
            val orderTotal = finalProducts.sumOf { it.lineTotal }
            val rawDeposit = when {
                request.isPixPaid -> (if (request.pixPaidAmount > 0.0) request.pixPaidAmount else request.advanceAmount)
                request.hasAdvanceDeposit && markAdvanceAsPaid -> request.advanceAmount
                else -> 0.0
            }.coerceIn(0.0, orderTotal)
            val effectivePixStatus = if (rawDeposit > 0.0) OnlineBookingRequest.PIX_STATUS_PAID else request.pixStatus
            val effectivePixPaidAt = if (rawDeposit > 0.0) (request.pixPaidAt ?: System.currentTimeMillis()) else request.pixPaidAt

            val allTxs = dao.getAllTransactionsSync(uid)
            val orderTxRef = "order_${request.id}"
            val advPixTxId = "advpix_${request.id}"
            val advPixTxValue = allTxs.filter { it.id == advPixTxId || it.appointmentId == advPixTxId }.sumOf { it.value }
            val hasOrderTx = allTxs.any { it.appointmentId == orderTxRef }
            if (orderTotal > 0.0 && !hasOrderTx) {
                val today = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
                val amountToRecord = (orderTotal - advPixTxValue).coerceAtLeast(0.0)
                if (amountToRecord > 0.01) {
                    insertTransaction(
                        Transaction(
                            type = "entrada",
                            desc = if (advPixTxValue > 0.01) {
                                "Saldo pedido online (${linkedClient.name}) — ${Appointment.joinProductLabels(finalProducts)}"
                            } else {
                                "Pedido online (${linkedClient.name}) — ${Appointment.joinProductLabels(finalProducts)}"
                            },
                            value = amountToRecord,
                            date = today,
                            clientId = linkedClient.id,
                            paymentMethod = if (rawDeposit > 0.0 && advPixTxValue <= 0.01) advancePaymentMethod else "Online / Retirada",
                            appointmentId = orderTxRef,
                            auto = true,
                            ownerUid = uid,
                            clientNameSnapshot = linkedClient.name
                        )
                    )
                }
            }

            val approvedReq = request.copy(
                status = OnlineBookingRequest.STATUS_APPROVED,
                clientId = linkedClient.id,
                productsJson = Appointment.encodeProducts(finalProducts),
                productsTotal = orderTotal,
                stockDeducted = true,
                pixStatus = effectivePixStatus,
                pixPaidAmount = rawDeposit,
                pixPaidAt = effectivePixPaidAt,
                ownerUid = uid,
                updatedAt = maxOf(System.currentTimeMillis(), request.updatedAt + 1L)
            )
            dao.insertOnlineBookingRequest(approvedReq)
            syncManager?.pushBookingRequestDecision(approvedReq, uid)

            return ApproveBookingResult(
                success = true,
                message = "Pedido de ${linkedClient.name} confirmado! Estoque atualizado e receita lançada no Financeiro.",
                appointment = null,
                updatedRequest = approvedReq,
                createdNewClient = createdNewClient
            )
        }

        val existingServices = dao.getAllServicesSync(uid)
        val requestedEntries = request.resolvedServices()
        val finalEntries = if (requestedEntries.isNotEmpty()) {
            requestedEntries.map { entry ->
                val matched = existingServices.firstOrNull {
                    (entry.serviceId.isNotBlank() && it.id == entry.serviceId) ||
                        it.name.equals(entry.name.trim(), ignoreCase = true)
                }
                AppointmentServiceEntry(
                    serviceId = matched?.id ?: entry.serviceId.trim(),
                    name = matched?.name?.takeIf { it.isNotBlank() } ?: entry.name.trim(),
                    price = (matched?.effectivePrice() ?: entry.price).coerceAtLeast(0.0),
                    durationMinutes = (matched?.durationMinutes ?: entry.durationMinutes).coerceIn(5, 720)
                )
            }
        } else {
            val matchedService = existingServices.firstOrNull {
                (request.serviceId.isNotBlank() && it.id == request.serviceId) ||
                    it.name.equals(request.serviceName.trim(), ignoreCase = true)
            }
            val fallbackName = matchedService?.name?.takeIf { it.isNotBlank() } ?: request.serviceName.trim()
            val fallbackPrice = (matchedService?.effectivePrice() ?: request.servicePrice).coerceAtLeast(0.0)
            val fallbackDur = (matchedService?.durationMinutes ?: request.durationMinutes).coerceIn(5, 720)
            if (fallbackName.isNotBlank()) {
                listOf(
                    AppointmentServiceEntry(
                        serviceId = matchedService?.id ?: request.serviceId.trim(),
                        name = fallbackName,
                        price = fallbackPrice,
                        durationMinutes = fallbackDur
                    )
                )
            } else {
                emptyList()
            }
        }

        val resolvedDuration = if (finalEntries.isNotEmpty()) {
            finalEntries.sumOf { it.durationMinutes }.coerceIn(5, 720)
        } else {
            request.durationMinutes.coerceIn(5, 720)
        }
        val resolvedServicesPrice = if (finalEntries.isNotEmpty()) {
            finalEntries.sumOf { it.price }.coerceAtLeast(0.0)
        } else {
            request.servicePrice.coerceAtLeast(0.0)
        }
        val productsTotal = finalProducts.sumOf { it.lineTotal }
        val resolvedTotalPrice = resolvedServicesPrice + productsTotal
        val resolvedServiceName = Appointment.joinServiceNames(finalEntries)
            .ifBlank { request.serviceName.trim() }

        val requestedProfId = request.professionalId?.trim()?.takeIf { it.isNotEmpty() }
        val conflict = checkConflict(
            date = request.date,
            startTime = request.time,
            durationMinutes = resolvedDuration,
            professionalId = requestedProfId
        )
        if (conflict.hasConflict) {
            return ApproveBookingResult(
                success = false,
                message = conflict.conflictingEntity ?: "Conflito com outro agendamento ou bloqueio neste horário."
            )
        }

        if (!request.stockDeducted && productQtyById.isNotEmpty()) {
            val deltas = productQtyById.mapValues { (_, qty) -> -qty }
            val stockRes = applyProductStockDeltas(uid, deltas, strictDecrease = true)
            if (stockRes.isFailure) {
                return ApproveBookingResult(
                    success = false,
                    message = stockRes.exceptionOrNull()?.message ?: "Estoque insuficiente para os produtos adicionados."
                )
            }
        }

        val (linkedClient, createdNewClient) = resolveOrCreateClient()
        val now = System.currentTimeMillis()
        val matchedProf = if (requestedProfId != null) {
            dao.getProfessionalById(requestedProfId, uid)?.takeIf { it.active }
        } else null
        val resolvedProfId = matchedProf?.id ?: requestedProfId
        val resolvedProfName = matchedProf?.name?.takeIf { it.isNotBlank() }
            ?: request.professionalName.trim()

        val paidDeposit = when {
            request.isPixPaid -> (if (request.pixPaidAmount > 0.0) request.pixPaidAmount else request.advanceAmount)
            request.hasAdvanceDeposit && markAdvanceAsPaid -> request.advanceAmount
            else -> 0.0
        }.coerceIn(0.0, resolvedTotalPrice)
        val resolvedPaymentStatus = when {
            paidDeposit <= 0.0 -> "pendente"
            paidDeposit >= resolvedTotalPrice - 0.01 -> "pago"
            else -> "parcial"
        }
        val effectivePixStatus = if (paidDeposit > 0.0) OnlineBookingRequest.PIX_STATUS_PAID else request.pixStatus
        val effectivePixPaidAt = if (paidDeposit > 0.0) (request.pixPaidAt ?: now) else request.pixPaidAt

        val hasProducts = finalProducts.isNotEmpty()
        val appt = Appointment(
            id = UUID.randomUUID().toString(),
            clientId = linkedClient.id,
            service = resolvedServiceName,
            date = request.date,
            time = request.time,
            duration = resolvedDuration,
            value = resolvedTotalPrice,
            paidValue = paidDeposit,
            status = Appointment.STATUS_SCHEDULED,
            paymentStatus = resolvedPaymentStatus,
            notes = request.notes.trim(),
            paidAt = if (paidDeposit > 0.0) effectivePixPaidAt else null,
            createdAt = now,
            ownerUid = uid,
            servicesJson = Appointment.encodeServices(finalEntries),
            clientNameSnapshot = linkedClient.name,
            updatedAt = now,
            professionalId = resolvedProfId,
            professionalNameSnapshot = resolvedProfName,
            commissionPercent = matchedProf?.commissionPercent,
            productsJson = Appointment.encodeProducts(finalProducts),
            productsTotal = productsTotal,
            stockDeducted = hasProducts
        )
        insertAppointment(appt)

        if (paidDeposit > 0.0) {
            val advPixTxId = "advpix_${request.id}"
            val allTxs = dao.getAllTransactionsSync(uid)
            val alreadyRecorded = allTxs.any {
                it.id == advPixTxId ||
                    it.appointmentId == advPixTxId ||
                    it.appointmentId == appt.id
            }
            if (!alreadyRecorded) {
                val today = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
                insertTransaction(
                    Transaction(
                        id = advPixTxId,
                        type = "entrada",
                        desc = "Sinal PIX (${linkedClient.name}) — $resolvedServiceName",
                        value = paidDeposit,
                        date = today,
                        clientId = linkedClient.id,
                        paymentMethod = advancePaymentMethod.ifBlank { "Pix" },
                        appointmentId = appt.id,
                        auto = true,
                        ownerUid = uid,
                        clientNameSnapshot = linkedClient.name
                    )
                )
            }
        }

        val approvedReq = request.copy(
            status = OnlineBookingRequest.STATUS_APPROVED,
            appointmentId = appt.id,
            clientId = linkedClient.id,
            productsJson = Appointment.encodeProducts(finalProducts),
            productsTotal = productsTotal,
            stockDeducted = hasProducts,
            pixStatus = effectivePixStatus,
            pixPaidAmount = paidDeposit,
            pixPaidAt = effectivePixPaidAt,
            ownerUid = uid,
            updatedAt = maxOf(System.currentTimeMillis(), request.updatedAt + 1L)
        )
        dao.insertOnlineBookingRequest(approvedReq)
        syncManager?.pushBookingRequestDecision(approvedReq, uid)

        return ApproveBookingResult(
            success = true,
            message = "Agendamento confirmado para ${linkedClient.name} em ${BookingLinkUtils.formatIsoDateShort(request.date)} às ${request.time}!",
            appointment = appt,
            updatedRequest = approvedReq,
            createdNewClient = createdNewClient
        )
    }

    suspend fun rejectBookingRequest(requestId: String, reason: String? = null): Boolean {
        val uid = requireActiveUid() ?: return false
        val request = dao.getOnlineBookingRequestById(requestId, uid) ?: return false
        if (!request.isPending) return false

        val cleanedReason = reason?.trim()?.take(240)?.ifBlank { null }
        val rejectedReq = request.copy(
            status = OnlineBookingRequest.STATUS_REJECTED,
            rejectionReason = cleanedReason,
            ownerUid = uid,
            updatedAt = maxOf(System.currentTimeMillis(), request.updatedAt + 1L)
        )
        dao.insertOnlineBookingRequest(rejectedReq)
        syncManager?.pushBookingRequestDecision(rejectedReq, uid)
        return true
    }

    // Conflict Detection (strictly scoped to active UID & multi-professional aware)
    suspend fun checkConflict(
        date: String,
        startTime: String,
        durationMinutes: Int,
        excludeAppointmentId: String? = null,
        professionalId: String? = null
    ): ConflictResult {
        val uid = requireActiveUid() ?: return ConflictResult(hasConflict = false)
        val startMins = timeToMinutes(startTime)
        val endMins = startMins + durationMinutes
        val targetProfId = professionalId?.trim()?.takeIf { it.isNotEmpty() }

        val appts = dao.getAppointmentsByDateSync(date, uid)
        for (a in appts) {
            if (a.id == excludeAppointmentId) continue
            if (a.status == Appointment.STATUS_CANCELLED) continue

            val existingProfId = a.professionalId?.trim()?.takeIf { it.isNotEmpty() }
            val sameLane = targetProfId == null || existingProfId == null || existingProfId == targetProfId
            if (!sameLane) continue

            val aStart = timeToMinutes(a.time)
            val aEnd = aStart + a.duration

            if (isOverlap(startMins, endMins, aStart, aEnd)) {
                val client = dao.getClientById(a.clientId, uid)
                val clientName = client?.name ?: a.clientNameSnapshot.ifBlank { "Cliente" }
                val profSuffix = a.professionalNameSnapshot.takeIf { it.isNotBlank() }?.let { " com $it" }.orEmpty()
                return ConflictResult(
                    hasConflict = true,
                    conflictingEntity = "Agendamento de $clientName$profSuffix às ${a.time} (${a.service})"
                )
            }
        }

        val blocked = dao.getBlockedTimesByDateSync(date, uid)
        for (b in blocked) {
            val bStart = timeToMinutes(b.startTime)
            val bEnd = timeToMinutes(b.endTime)

            if (isOverlap(startMins, endMins, bStart, bEnd)) {
                return ConflictResult(
                    hasConflict = true,
                    conflictingEntity = "Horário bloqueado (${b.startTime} - ${b.endTime}): ${b.reason}"
                )
            }
        }

        return ConflictResult(hasConflict = false)
    }

    data class ConflictResult(
        val hasConflict: Boolean,
        val conflictingEntity: String? = null
    )

    private fun isOverlap(start1: Int, end1: Int, start2: Int, end2: Int): Boolean {
        return start1 < end2 && end1 > start2
    }

    fun timeToMinutes(timeStr: String): Int {
        val parts = timeStr.split(":")
        val h = parts.getOrNull(0)?.toIntOrNull() ?: 0
        val m = parts.getOrNull(1)?.toIntOrNull() ?: 0
        return h * 60 + m
    }

    fun formatDuration(durationMinutes: Int): String {
        if (durationMinutes < 60) {
            return "$durationMinutes min"
        }
        val h = durationMinutes / 60
        val m = durationMinutes % 60
        return if (m == 0) "${h}h" else "${h}h ${m}min"
    }

    // Quarantined Legacy Ownerless Data Recovery (never auto-assigned)
    suspend fun inspectLegacyOwnerlessData(): LegacyOwnerlessSummary {
        return LegacyOwnerlessSummary(
            clientsCount = dao.countLegacyOwnerlessClients(),
            servicesCount = dao.countLegacyOwnerlessServices(),
            appointmentsCount = dao.countLegacyOwnerlessAppointments(),
            blockedTimesCount = dao.countLegacyOwnerlessBlockedTimes(),
            productsCount = dao.countLegacyOwnerlessProducts(),
            transactionsCount = dao.countLegacyOwnerlessTransactions(),
            professionalsCount = dao.countLegacyOwnerlessProfessionals()
        )
    }

    suspend fun claimLegacyOwnerlessDataToActiveUser(): Boolean {
        val uid = requireActiveUid() ?: return false
        dao.claimLegacyOwnerlessDataToUser(uid)
        recalculateAllClientsDerivedFields()
        syncManager?.refreshSync()
        return true
    }

    suspend fun discardLegacyOwnerlessData() {
        dao.discardLegacyOwnerlessData()
    }

    // Legacy Demo Records Inspection & Safe Separation (never deletes automatically)
    suspend fun inspectExistingDemoRecords(): DemoRecordsInspection {
        val uid = requireActiveUid() ?: return DemoRecordsInspection()
        val demoClients = dao.getAllClientsSync(uid).filter { isLegacyDemoClient(it) }
        val demoClientIds = demoClients.map { it.id }.toSet()
        val allAppts = dao.getAllAppointmentsSync(uid)
        val demoAppts = allAppts.filter {
            isLegacyDemoAppointment(it) || it.clientId in demoClientIds
        }
        val demoApptIds = demoAppts.map { it.id }.toSet()
        val demoTrans = dao.getAllTransactionsSync(uid).filter {
            isLegacyDemoTransaction(it) ||
                (it.clientId != null && it.clientId in demoClientIds) ||
                (it.appointmentId != null && it.appointmentId in demoApptIds)
        }
        return DemoRecordsInspection(
            clients = demoClients,
            appointments = demoAppts,
            transactions = demoTrans,
            services = dao.getAllServicesSync(uid).filter { isLegacyDemoService(it) },
            products = dao.getAllProductsSync(uid).filter { isLegacyDemoProduct(it) }
        )
    }

    suspend fun inspectResidualRecordsReview(): ResidualRecordsReview {
        val uid = requireActiveUid() ?: return ResidualRecordsReview()
        val allClients = dao.getAllClientsSync(uid)
        val allServices = dao.getAllServicesSync(uid)
        return ResidualRecordsReview(
            ddd11Clients = allClients.filter { !isLegacyDemoClient(it) && isDdd11Phone(it.phone) },
            templateServices = allServices.filter { !isLegacyDemoService(it) && isKnownTemplateServiceName(it.name) }
        )
    }

    suspend fun separateDemoAndRealClients(): Pair<List<Client>, List<Client>> {
        val uid = requireActiveUid() ?: return emptyList<Client>() to emptyList()
        val all = dao.getAllClientsSync(uid)
        val demo = all.filter { isLegacyDemoClient(it) }
        val real = all.filterNot { isLegacyDemoClient(it) }
        return real to demo
    }

    suspend fun removeInspectedDemoRecords(): Int {
        val uid = requireActiveUid() ?: return 0
        val inspection = inspectExistingDemoRecords()
        var removed = 0
        for (c in inspection.clients) {
            deleteClient(c.id)
            removed++
        }
        for (a in inspection.appointments) {
            deleteAppointment(a.id)
            removed++
        }
        for (t in inspection.transactions) {
            deleteTransaction(t.id)
            removed++
        }
        for (s in inspection.services) {
            deleteService(s.id)
            removed++
        }
        for (p in inspection.products) {
            deleteProduct(p.id)
            removed++
        }
        return removed
    }

    suspend fun removeSelectedResidualRecords(
        clientIds: Set<String>,
        serviceIds: Set<String>
    ): Int {
        val uid = requireActiveUid() ?: return 0
        if (clientIds.isEmpty() && serviceIds.isEmpty()) return 0
        var removed = 0
        for (clientId in clientIds) {
            deleteClient(clientId)
            removed++
        }
        for (serviceId in serviceIds) {
            deleteService(serviceId)
            removed++
        }
        return removed
    }

    // Backup & Restore (strictly scoped to active UID)
    suspend fun exportFullBackupJson(): String {
        val uid = requireActiveUid() ?: return json.encodeToString(FullBackupData())
        val backup = FullBackupData(
            exportDate = System.currentTimeMillis(),
            version = 2,
            settings = dao.getSettingsSync(uid),
            clients = dao.getAllClientsSync(uid),
            services = dao.getAllServicesSync(uid),
            appointments = dao.getAllAppointmentsSync(uid),
            blockedTimes = dao.getAllBlockedTimesSync(uid),
            products = dao.getAllProductsSync(uid),
            transactions = dao.getAllTransactionsSync(uid),
            onlineBookingRequests = dao.getAllOnlineBookingRequestsSync(uid),
            professionals = dao.getAllProfessionalsSync(uid)
        )
        return json.encodeToString(backup)
    }

    suspend fun exportBackupJson(): String = exportFullBackupJson()

    suspend fun restoreFullBackupJson(jsonString: String, replaceAll: Boolean): RestoreResult {
        val uid = requireActiveUid()
            ?: return RestoreResult(success = false, message = "Faça login para restaurar o backup.")
        return try {
            val backup = json.decodeFromString<FullBackupData>(jsonString)
            if (replaceAll) {
                dao.deleteAllAppointments(uid)
                dao.deleteAllClients(uid)
                dao.deleteAllServices(uid)
                dao.deleteAllBlockedTimes(uid)
                dao.deleteAllProducts(uid)
                dao.deleteAllTransactions(uid)
                dao.deleteAllOnlineBookingRequests(uid)
                dao.deleteAllProfessionals(uid)
                dao.deleteAllTombstones(uid)
                syncManager?.wipeCloudData(uid)
            }
            val scopedClients = backup.clients.map { it.copy(ownerUid = uid) }
            val restoredClientNames = scopedClients.associate { it.id to it.name.trim() }
            val scopedServices = backup.services.map { it.copy(ownerUid = uid) }
            val scopedProfessionals = backup.professionals.map { it.copy(ownerUid = uid) }
            val restoredProfNames = scopedProfessionals.associate { it.id to it.name.trim() }
            val scopedAppts = backup.appointments.map { appt ->
                appt.copy(
                    ownerUid = uid,
                    clientNameSnapshot = appt.clientNameSnapshot.ifBlank {
                        restoredClientNames[appt.clientId].orEmpty()
                    },
                    professionalNameSnapshot = appt.professionalNameSnapshot.ifBlank {
                        appt.professionalId?.let { pid -> restoredProfNames[pid] }.orEmpty()
                    }
                )
            }
            val scopedBlocked = backup.blockedTimes.map { it.copy(ownerUid = uid) }
            val scopedProducts = backup.products.map { it.copy(ownerUid = uid) }
            val scopedTransactions = backup.transactions.map { trans ->
                trans.copy(
                    ownerUid = uid,
                    clientNameSnapshot = trans.clientNameSnapshot.ifBlank {
                        trans.clientId?.let { cid -> restoredClientNames[cid] }.orEmpty()
                    }
                )
            }
            val scopedRequests = backup.onlineBookingRequests.map { it.copy(ownerUid = uid) }

            dao.insertClients(scopedClients)
            dao.insertServices(scopedServices)
            if (scopedProfessionals.isNotEmpty()) {
                dao.insertProfessionals(scopedProfessionals)
            }
            dao.insertAppointments(scopedAppts)
            scopedClients.forEach { recalculateClientLastVisitForUser(uid, it.id) }
            val finalClientsToPush = dao.getAllClientsSync(uid).let { currentClients ->
                val restoredIds = scopedClients.map { it.id }.toSet()
                currentClients.filter { it.id in restoredIds }
            }
            dao.insertBlockedTimes(scopedBlocked)
            for (p in scopedProducts) {
                dao.insertProduct(p)
            }
            for (t in scopedTransactions) {
                dao.insertTransaction(t)
            }
            if (scopedRequests.isNotEmpty()) {
                dao.insertOnlineBookingRequests(scopedRequests)
            }
            if (backup.settings != null) {
                val scopedSettings = backup.settings.copy(ownerUid = uid)
                dao.insertSettings(scopedSettings)
                syncManager?.pushSettings(scopedSettings, uid)
            } else if (replaceAll) {
                dao.getSettingsSync(uid)?.let { currentSettings ->
                    syncManager?.pushSettings(currentSettings, uid)
                }
            }

            finalClientsToPush.forEach { syncManager?.pushClient(it, uid) }
            scopedServices.forEach { syncManager?.pushService(it, uid) }
            scopedProfessionals.forEach { syncManager?.pushProfessional(it, uid) }
            scopedAppts.forEach { syncManager?.pushAppointment(it, uid) }
            scopedBlocked.forEach { syncManager?.pushBlockedTime(it, uid) }
            scopedProducts.forEach { syncManager?.pushProduct(it, uid) }
            scopedTransactions.forEach { syncManager?.pushTransaction(it, uid) }

            RestoreResult(
                success = true,
                message = "Backup restaurado com sucesso!",
                clientsCount = scopedClients.size,
                appointmentsCount = scopedAppts.size,
                transactionsCount = scopedTransactions.size,
                servicesCount = scopedServices.size
            )
        } catch (e: Exception) {
            RestoreResult(success = false, message = e.message ?: "Erro desconhecido ao restaurar")
        }
    }

    suspend fun restoreBackupJson(jsonString: String, overwriteExisting: Boolean = false): RestoreResult {
        return restoreFullBackupJson(jsonString, overwriteExisting)
    }

    suspend fun wipeAllData(userId: String? = requireActiveUid()) {
        val uid = userId?.takeIf { it.isNotBlank() } ?: requireActiveUid() ?: return
        dao.deleteAllAppointments(uid)
        dao.deleteAllClients(uid)
        dao.deleteAllServices(uid)
        dao.deleteAllBlockedTimes(uid)
        dao.deleteAllProducts(uid)
        dao.deleteAllTransactions(uid)
        dao.deleteAllOnlineBookingRequests(uid)
        dao.deleteAllProfessionals(uid)
        dao.deleteAllSettings(uid)
        dao.deleteAllTombstones(uid)
        syncManager?.wipeCloudData(uid)
        if (dao.getSettingsSync(uid) == null) {
            dao.insertSettings(AppSettings(ownerUid = uid))
        }
    }
}
