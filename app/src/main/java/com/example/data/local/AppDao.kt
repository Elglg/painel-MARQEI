package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.model.Appointment
import com.example.data.model.AppSettings
import com.example.data.model.BlockedTime
import com.example.data.model.Client
import com.example.data.model.OnlineBookingRequest
import com.example.data.model.Product
import com.example.data.model.Professional
import com.example.data.model.ServiceItem
import com.example.data.model.SyncTombstone
import com.example.data.model.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface AppDao {
    // Clients
    @Query("SELECT * FROM clients WHERE ownerUid = :ownerUid ORDER BY name COLLATE NOCASE ASC")
    fun getAllClients(ownerUid: String): Flow<List<Client>>

    @Query("SELECT * FROM clients WHERE ownerUid = :ownerUid ORDER BY name COLLATE NOCASE ASC")
    suspend fun getAllClientsSync(ownerUid: String): List<Client>

    @Query("SELECT * FROM clients WHERE id = :id AND ownerUid = :ownerUid LIMIT 1")
    suspend fun getClientById(id: String, ownerUid: String): Client?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertClient(client: Client)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertClients(clients: List<Client>)

    @Query("DELETE FROM clients WHERE id = :id AND ownerUid = :ownerUid")
    suspend fun deleteClientById(id: String, ownerUid: String)

    @Query("DELETE FROM clients WHERE ownerUid = :ownerUid")
    suspend fun deleteAllClients(ownerUid: String)

    // Services
    @Query("SELECT * FROM services WHERE ownerUid = :ownerUid ORDER BY name COLLATE NOCASE ASC")
    fun getAllServices(ownerUid: String): Flow<List<ServiceItem>>

    @Query("SELECT * FROM services WHERE ownerUid = :ownerUid ORDER BY name COLLATE NOCASE ASC")
    suspend fun getAllServicesSync(ownerUid: String): List<ServiceItem>

    @Query("SELECT * FROM services WHERE id = :id AND ownerUid = :ownerUid LIMIT 1")
    suspend fun getServiceById(id: String, ownerUid: String): ServiceItem?

    @Query("SELECT COUNT(*) FROM services WHERE ownerUid = :ownerUid")
    suspend fun getServicesCount(ownerUid: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertService(service: ServiceItem)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertServices(services: List<ServiceItem>)

    @Query("DELETE FROM services WHERE id = :id AND ownerUid = :ownerUid")
    suspend fun deleteServiceById(id: String, ownerUid: String)

    @Query("DELETE FROM services WHERE ownerUid = :ownerUid")
    suspend fun deleteAllServices(ownerUid: String)

    // Appointments
    @Query("SELECT * FROM appointments WHERE ownerUid = :ownerUid ORDER BY date DESC, time ASC")
    fun getAllAppointments(ownerUid: String): Flow<List<Appointment>>

    @Query("SELECT * FROM appointments WHERE ownerUid = :ownerUid ORDER BY date DESC, time ASC")
    suspend fun getAllAppointmentsSync(ownerUid: String): List<Appointment>

    @Query("SELECT * FROM appointments WHERE date = :date AND ownerUid = :ownerUid ORDER BY time ASC")
    fun getAppointmentsByDate(date: String, ownerUid: String): Flow<List<Appointment>>

    @Query("SELECT * FROM appointments WHERE date = :date AND ownerUid = :ownerUid ORDER BY time ASC")
    suspend fun getAppointmentsByDateSync(date: String, ownerUid: String): List<Appointment>

    @Query("SELECT * FROM appointments WHERE id = :id AND ownerUid = :ownerUid LIMIT 1")
    suspend fun getAppointmentById(id: String, ownerUid: String): Appointment?

    @Query("SELECT * FROM appointments WHERE date >= :date AND status != 'cancelado' AND ownerUid = :ownerUid ORDER BY date ASC, time ASC")
    suspend fun getUpcomingAppointmentsSync(date: String, ownerUid: String): List<Appointment>

    @Query("SELECT * FROM appointments WHERE clientId = :clientId AND ownerUid = :ownerUid ORDER BY date DESC, time ASC")
    suspend fun getAppointmentsByClientSync(clientId: String, ownerUid: String): List<Appointment>

    @Query("SELECT COUNT(*) FROM appointments WHERE clientId = :clientId AND ownerUid = :ownerUid")
    suspend fun countAppointmentsByClient(clientId: String, ownerUid: String): Int

    @Query("SELECT COUNT(*) FROM appointments WHERE clientId = :clientId AND ownerUid = :ownerUid AND status != 'cancelado'")
    suspend fun countNonCancelledAppointmentsByClient(clientId: String, ownerUid: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAppointment(appointment: Appointment)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAppointments(appointments: List<Appointment>)

    @Update
    suspend fun updateAppointment(appointment: Appointment)

    @Query("DELETE FROM appointments WHERE id = :id AND ownerUid = :ownerUid")
    suspend fun deleteAppointmentById(id: String, ownerUid: String)

    @Query("DELETE FROM appointments WHERE ownerUid = :ownerUid")
    suspend fun deleteAllAppointments(ownerUid: String)

    // BlockedTimes
    @Query("SELECT * FROM blocked_times WHERE ownerUid = :ownerUid ORDER BY date DESC, startTime ASC")
    fun getAllBlockedTimes(ownerUid: String): Flow<List<BlockedTime>>

    @Query("SELECT * FROM blocked_times WHERE ownerUid = :ownerUid ORDER BY date DESC, startTime ASC")
    suspend fun getAllBlockedTimesSync(ownerUid: String): List<BlockedTime>

    @Query("SELECT * FROM blocked_times WHERE date = :date AND ownerUid = :ownerUid ORDER BY startTime ASC")
    fun getBlockedTimesByDate(date: String, ownerUid: String): Flow<List<BlockedTime>>

    @Query("SELECT * FROM blocked_times WHERE date = :date AND ownerUid = :ownerUid ORDER BY startTime ASC")
    suspend fun getBlockedTimesByDateSync(date: String, ownerUid: String): List<BlockedTime>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBlockedTime(blockedTime: BlockedTime)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBlockedTimes(times: List<BlockedTime>)

    @Query("DELETE FROM blocked_times WHERE id = :id AND ownerUid = :ownerUid")
    suspend fun deleteBlockedTimeById(id: String, ownerUid: String)

    @Query("DELETE FROM blocked_times WHERE ownerUid = :ownerUid")
    suspend fun deleteAllBlockedTimes(ownerUid: String)

    // Products
    @Query("SELECT * FROM products WHERE ownerUid = :ownerUid ORDER BY name COLLATE NOCASE ASC")
    fun getAllProducts(ownerUid: String): Flow<List<Product>>

    @Query("SELECT * FROM products WHERE ownerUid = :ownerUid ORDER BY name COLLATE NOCASE ASC")
    suspend fun getAllProductsSync(ownerUid: String): List<Product>

    @Query("SELECT * FROM products WHERE id = :id AND ownerUid = :ownerUid LIMIT 1")
    suspend fun getProductById(id: String, ownerUid: String): Product?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProduct(product: Product)

    @Update
    suspend fun updateProduct(product: Product)

    @Query("DELETE FROM products WHERE id = :id AND ownerUid = :ownerUid")
    suspend fun deleteProductById(id: String, ownerUid: String)

    @Query("DELETE FROM products WHERE ownerUid = :ownerUid")
    suspend fun deleteAllProducts(ownerUid: String)

    // Transactions
    @Query("SELECT * FROM transactions WHERE ownerUid = :ownerUid ORDER BY date DESC, createdAt DESC")
    fun getAllTransactions(ownerUid: String): Flow<List<Transaction>>

    @Query("SELECT * FROM transactions WHERE ownerUid = :ownerUid ORDER BY date DESC, createdAt DESC")
    suspend fun getAllTransactionsSync(ownerUid: String): List<Transaction>

    @Query("SELECT * FROM transactions WHERE id = :id AND ownerUid = :ownerUid LIMIT 1")
    suspend fun getTransactionById(id: String, ownerUid: String): Transaction?

    @Query("SELECT * FROM transactions WHERE clientId = :clientId AND ownerUid = :ownerUid ORDER BY date DESC, createdAt DESC")
    suspend fun getTransactionsByClientSync(clientId: String, ownerUid: String): List<Transaction>

    @Query("SELECT COUNT(*) FROM transactions WHERE clientId = :clientId AND ownerUid = :ownerUid")
    suspend fun countTransactionsByClient(clientId: String, ownerUid: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTransaction(transaction: Transaction)

    @Query("DELETE FROM transactions WHERE id = :id AND ownerUid = :ownerUid")
    suspend fun deleteTransactionById(id: String, ownerUid: String)

    @Query("DELETE FROM transactions WHERE ownerUid = :ownerUid")
    suspend fun deleteAllTransactions(ownerUid: String)

    // AppSettings
    @Query("SELECT * FROM app_settings WHERE ownerUid = :ownerUid AND id = 1 LIMIT 1")
    fun getSettings(ownerUid: String): Flow<AppSettings?>

    @Query("SELECT * FROM app_settings WHERE ownerUid = :ownerUid AND id = 1 LIMIT 1")
    suspend fun getSettingsSync(ownerUid: String): AppSettings?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSettings(settings: AppSettings)

    @Query("DELETE FROM app_settings WHERE ownerUid = :ownerUid")
    suspend fun deleteAllSettings(ownerUid: String)

    // OnlineBookingRequests
    @Query("SELECT * FROM online_booking_requests WHERE ownerUid = :ownerUid ORDER BY createdAt DESC")
    fun getAllOnlineBookingRequests(ownerUid: String): Flow<List<OnlineBookingRequest>>

    @Query("SELECT * FROM online_booking_requests WHERE ownerUid = :ownerUid ORDER BY createdAt DESC")
    suspend fun getAllOnlineBookingRequestsSync(ownerUid: String): List<OnlineBookingRequest>

    @Query("SELECT * FROM online_booking_requests WHERE id = :id AND ownerUid = :ownerUid LIMIT 1")
    suspend fun getOnlineBookingRequestById(id: String, ownerUid: String): OnlineBookingRequest?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOnlineBookingRequest(request: OnlineBookingRequest)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOnlineBookingRequests(requests: List<OnlineBookingRequest>)

    @Query("DELETE FROM online_booking_requests WHERE id = :id AND ownerUid = :ownerUid")
    suspend fun deleteOnlineBookingRequestById(id: String, ownerUid: String)

    @Query("DELETE FROM online_booking_requests WHERE ownerUid = :ownerUid")
    suspend fun deleteAllOnlineBookingRequests(ownerUid: String)

    // Professionals
    @Query("SELECT * FROM professionals WHERE ownerUid = :ownerUid ORDER BY active DESC, name COLLATE NOCASE ASC")
    fun getAllProfessionals(ownerUid: String): Flow<List<Professional>>

    @Query("SELECT * FROM professionals WHERE ownerUid = :ownerUid ORDER BY active DESC, name COLLATE NOCASE ASC")
    suspend fun getAllProfessionalsSync(ownerUid: String): List<Professional>

    @Query("SELECT * FROM professionals WHERE id = :id AND ownerUid = :ownerUid LIMIT 1")
    suspend fun getProfessionalById(id: String, ownerUid: String): Professional?

    @Query("SELECT * FROM appointments WHERE professionalId = :professionalId AND ownerUid = :ownerUid")
    suspend fun getAppointmentsByProfessionalSync(professionalId: String, ownerUid: String): List<Appointment>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProfessional(professional: Professional)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProfessionals(professionals: List<Professional>)

    @Query("DELETE FROM professionals WHERE id = :id AND ownerUid = :ownerUid")
    suspend fun deleteProfessionalById(id: String, ownerUid: String)

    @Query("DELETE FROM professionals WHERE ownerUid = :ownerUid")
    suspend fun deleteAllProfessionals(ownerUid: String)

    // Tombstones
    @Query("SELECT * FROM sync_tombstones WHERE ownerUid = :ownerUid")
    suspend fun getAllTombstones(ownerUid: String): List<SyncTombstone>

    @Query("SELECT COUNT(*) > 0 FROM sync_tombstones WHERE entityId = :entityId AND ownerUid = :ownerUid")
    suspend fun isDeleted(entityId: String, ownerUid: String): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTombstone(tombstone: SyncTombstone)

    @Query("DELETE FROM sync_tombstones WHERE entityId = :entityId AND ownerUid = :ownerUid")
    suspend fun deleteTombstone(entityId: String, ownerUid: String)

    @Query("DELETE FROM sync_tombstones WHERE ownerUid = :ownerUid")
    suspend fun deleteAllTombstones(ownerUid: String)

    // Quarantined Legacy Ownerless Data Recovery (ownerUid == '')
    @Query("SELECT COUNT(*) FROM clients WHERE ownerUid = ''")
    suspend fun countLegacyOwnerlessClients(): Int

    @Query("SELECT COUNT(*) FROM services WHERE ownerUid = ''")
    suspend fun countLegacyOwnerlessServices(): Int

    @Query("SELECT COUNT(*) FROM appointments WHERE ownerUid = ''")
    suspend fun countLegacyOwnerlessAppointments(): Int

    @Query("SELECT COUNT(*) FROM blocked_times WHERE ownerUid = ''")
    suspend fun countLegacyOwnerlessBlockedTimes(): Int

    @Query("SELECT COUNT(*) FROM products WHERE ownerUid = ''")
    suspend fun countLegacyOwnerlessProducts(): Int

    @Query("SELECT COUNT(*) FROM transactions WHERE ownerUid = ''")
    suspend fun countLegacyOwnerlessTransactions(): Int

    @Query("SELECT COUNT(*) FROM professionals WHERE ownerUid = ''")
    suspend fun countLegacyOwnerlessProfessionals(): Int

    @androidx.room.Transaction
    suspend fun claimLegacyOwnerlessDataToUser(targetUid: String) {
        if (targetUid.isBlank()) return
        val legacyClients = getAllClientsSync("")
        val existingClientIds = getAllClientsSync(targetUid).map { it.id }.toSet()
        insertClients(legacyClients.filter { it.id !in existingClientIds }.map { it.copy(ownerUid = targetUid) })

        val legacyServices = getAllServicesSync("")
        val existingServiceIds = getAllServicesSync(targetUid).map { it.id }.toSet()
        insertServices(legacyServices.filter { it.id !in existingServiceIds }.map { it.copy(ownerUid = targetUid) })

        val legacyAppts = getAllAppointmentsSync("")
        val existingApptIds = getAllAppointmentsSync(targetUid).map { it.id }.toSet()
        insertAppointments(legacyAppts.filter { it.id !in existingApptIds }.map { it.copy(ownerUid = targetUid) })

        val legacyBlocked = getAllBlockedTimesSync("")
        val existingBlockedIds = getAllBlockedTimesSync(targetUid).map { it.id }.toSet()
        insertBlockedTimes(legacyBlocked.filter { it.id !in existingBlockedIds }.map { it.copy(ownerUid = targetUid) })

        val legacyProducts = getAllProductsSync("")
        val existingProductIds = getAllProductsSync(targetUid).map { it.id }.toSet()
        legacyProducts.filter { it.id !in existingProductIds }.forEach { insertProduct(it.copy(ownerUid = targetUid)) }

        val legacyTransactions = getAllTransactionsSync("")
        val existingTransIds = getAllTransactionsSync(targetUid).map { it.id }.toSet()
        legacyTransactions.filter { it.id !in existingTransIds }.forEach { insertTransaction(it.copy(ownerUid = targetUid)) }

        val legacyProfessionals = getAllProfessionalsSync("")
        val existingProfIds = getAllProfessionalsSync(targetUid).map { it.id }.toSet()
        insertProfessionals(legacyProfessionals.filter { it.id !in existingProfIds }.map { it.copy(ownerUid = targetUid) })

        val legacySettings = getSettingsSync("")
        val currentTargetSettings = getSettingsSync(targetUid)
        if (legacySettings != null && (currentTargetSettings == null || currentTargetSettings.updatedAt == 0L)) {
            insertSettings(legacySettings.copy(ownerUid = targetUid))
        }

        discardLegacyOwnerlessData()
    }

    @androidx.room.Transaction
    suspend fun discardLegacyOwnerlessData() {
        deleteAllAppointments("")
        deleteAllClients("")
        deleteAllServices("")
        deleteAllBlockedTimes("")
        deleteAllProducts("")
        deleteAllTransactions("")
        deleteAllSettings("")
        deleteAllOnlineBookingRequests("")
        deleteAllProfessionals("")
        deleteAllTombstones("")
    }
}
