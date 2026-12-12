package com.example

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.model.Appointment
import com.example.data.model.Client
import com.example.data.model.FullBackupData
import com.example.data.model.ServiceItem
import com.example.data.model.Transaction
import com.example.data.repository.AppRepository
import com.example.data.repository.ClientDeletionImpact
import com.example.ui.dialogs.AppointmentDetailSheet
import com.example.ui.dialogs.AppointmentDialog
import com.example.ui.dialogs.ClientDetailSheet
import com.example.ui.screens.AgendaScreen
import com.example.ui.screens.ClientesScreen
import com.example.ui.screens.FinanceiroScreen
import com.example.ui.theme.PainelClientesTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ClientArchivingTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var repository: AppRepository

    private val uidA = "user_a_archiving"
    private val uidB = "user_b_archiving"

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = AppRepository(db.appDao())
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun roomMigration4To5_preservesClientsAppointmentsAndTransactions_andBackfillsDefaults(): Unit = runBlocking {
        val dbName = "test_marqei_migration_4_5.db"
        context.deleteDatabase(dbName)

        val v4Helper = object : SQLiteOpenHelper(context, dbName, null, 4) {
            override fun onCreate(sqliteDb: SQLiteDatabase) {
                sqliteDb.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `clients` (
                        `id` TEXT NOT NULL, `name` TEXT NOT NULL, `phone` TEXT NOT NULL,
                        `type` TEXT NOT NULL, `notes` TEXT NOT NULL, `customSince` TEXT,
                        `customLastVisit` TEXT, `birthday` TEXT, `createdAt` INTEGER NOT NULL,
                        `ownerUid` TEXT NOT NULL DEFAULT '', PRIMARY KEY(`ownerUid`, `id`)
                    )
                    """.trimIndent()
                )
                sqliteDb.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `services` (
                        `id` TEXT NOT NULL, `name` TEXT NOT NULL, `price` REAL NOT NULL,
                        `durationMinutes` INTEGER NOT NULL, `ownerUid` TEXT NOT NULL DEFAULT '',
                        PRIMARY KEY(`ownerUid`, `id`)
                    )
                    """.trimIndent()
                )
                sqliteDb.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `appointments` (
                        `id` TEXT NOT NULL, `clientId` TEXT NOT NULL, `service` TEXT NOT NULL,
                        `date` TEXT NOT NULL, `time` TEXT NOT NULL, `duration` INTEGER NOT NULL,
                        `value` REAL NOT NULL, `paidValue` REAL NOT NULL, `status` TEXT NOT NULL,
                        `paymentStatus` TEXT NOT NULL, `notes` TEXT NOT NULL, `transId` TEXT,
                        `paidAt` INTEGER, `recurringFrom` TEXT, `createdAt` INTEGER NOT NULL,
                        `servicesJson` TEXT NOT NULL DEFAULT '', `ownerUid` TEXT NOT NULL DEFAULT '',
                        PRIMARY KEY(`ownerUid`, `id`)
                    )
                    """.trimIndent()
                )
                sqliteDb.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `blocked_times` (
                        `id` TEXT NOT NULL, `date` TEXT NOT NULL, `startTime` TEXT NOT NULL,
                        `endTime` TEXT NOT NULL, `reason` TEXT NOT NULL, `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL, `ownerUid` TEXT NOT NULL DEFAULT '',
                        PRIMARY KEY(`ownerUid`, `id`)
                    )
                    """.trimIndent()
                )
                sqliteDb.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `products` (
                        `id` TEXT NOT NULL, `name` TEXT NOT NULL, `qty` INTEGER NOT NULL,
                        `minQty` INTEGER NOT NULL, `cost` REAL NOT NULL, `price` REAL NOT NULL,
                        `ownerUid` TEXT NOT NULL DEFAULT '', PRIMARY KEY(`ownerUid`, `id`)
                    )
                    """.trimIndent()
                )
                sqliteDb.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `transactions` (
                        `id` TEXT NOT NULL, `type` TEXT NOT NULL, `desc` TEXT NOT NULL,
                        `value` REAL NOT NULL, `date` TEXT NOT NULL, `clientId` TEXT,
                        `paymentMethod` TEXT, `appointmentId` TEXT, `auto` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL, `ownerUid` TEXT NOT NULL DEFAULT '',
                        PRIMARY KEY(`ownerUid`, `id`)
                    )
                    """.trimIndent()
                )
                sqliteDb.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `app_settings` (
                        `id` INTEGER NOT NULL, `businessName` TEXT NOT NULL, `businessSubtitle` TEXT NOT NULL,
                        `notificationsEnabled` INTEGER NOT NULL, `reminderMinutesBefore` INTEGER NOT NULL,
                        `notifyCancelledAppointments` INTEGER NOT NULL, `notifyClientBirthday` INTEGER NOT NULL,
                        `notifyClientArrived` INTEGER NOT NULL, `notifyNewClient` INTEGER NOT NULL,
                        `notifyOnlineBookingRequest` INTEGER NOT NULL, `notifyUpcomingReminder` INTEGER NOT NULL,
                        `businessLogoBase64` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL,
                        `ownerUid` TEXT NOT NULL DEFAULT '', PRIMARY KEY(`ownerUid`, `id`)
                    )
                    """.trimIndent()
                )
                sqliteDb.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `sync_tombstones` (
                        `entityId` TEXT NOT NULL, `entityType` TEXT NOT NULL, `deletedAt` INTEGER NOT NULL,
                        `ownerUid` TEXT NOT NULL DEFAULT '', PRIMARY KEY(`ownerUid`, `entityId`)
                    )
                    """.trimIndent()
                )

                sqliteDb.execSQL(
                    """
                    INSERT INTO `clients` (`id`, `name`, `phone`, `type`, `notes`, `customSince`, `customLastVisit`, `birthday`, `createdAt`, `ownerUid`)
                    VALUES ('legacy_c1', 'Fernanda Souza', '31988887777', 'recorrente', '', NULL, NULL, NULL, 1700000123000, '$uidA')
                    """.trimIndent()
                )
                sqliteDb.execSQL(
                    """
                    INSERT INTO `appointments` (`id`, `clientId`, `service`, `date`, `time`, `duration`, `value`, `paidValue`, `status`, `paymentStatus`, `notes`, `transId`, `paidAt`, `recurringFrom`, `createdAt`, `servicesJson`, `ownerUid`)
                    VALUES ('legacy_a1', 'legacy_c1', 'Escova', '2026-11-10', '14:00', 45, 75.0, 75.0, 'concluido', 'pago', '', 'legacy_t1', 1700000500000, NULL, 1700000200000, '', '$uidA')
                    """.trimIndent()
                )
                sqliteDb.execSQL(
                    """
                    INSERT INTO `transactions` (`id`, `type`, `desc`, `value`, `date`, `clientId`, `paymentMethod`, `appointmentId`, `auto`, `createdAt`, `ownerUid`)
                    VALUES ('legacy_t1', 'entrada', 'Atendimento: Escova', 75.0, '2026-11-10', 'legacy_c1', 'Pix', 'legacy_a1', 1, 1700000500000, '$uidA')
                    """.trimIndent()
                )
            }

            override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }
        v4Helper.writableDatabase.close()
        v4Helper.close()

        val migratedDb = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(*AppDatabase.ALL_MIGRATIONS)
            .allowMainThreadQueries()
            .build()

        try {
            val migratedClients = migratedDb.appDao().getAllClientsSync(uidA)
            assertEquals(1, migratedClients.size)
            val c = migratedClients.first()
            assertEquals("Fernanda Souza", c.name)
            assertFalse(c.archived)
            assertNull(c.archivedAt)
            assertEquals(1700000123000L, c.updatedAt)

            val migratedAppts = migratedDb.appDao().getAllAppointmentsSync(uidA)
            assertEquals(1, migratedAppts.size)
            assertEquals("", migratedAppts.first().clientNameSnapshot)

            val migratedTx = migratedDb.appDao().getAllTransactionsSync(uidA)
            assertEquals(1, migratedTx.size)
            assertEquals("", migratedTx.first().clientNameSnapshot)
        } finally {
            migratedDb.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun archiveAndRestoreClient_preservesAppointmentsAndTransactions_andIsolatesAccounts(): Unit = runBlocking {
        repository.setActiveUser(uidA)
        val camila = Client(id = "shared_client_1", name = "Camila Oliveira", phone = "31999991111")
        repository.saveClient(camila)

        val appt = Appointment(
            id = "appt_camila_1",
            clientId = camila.id,
            service = "Manicure",
            date = "2026-11-15",
            time = "10:00",
            value = 45.0,
            paidValue = 45.0,
            status = Appointment.STATUS_COMPLETED,
            paymentStatus = "pago"
        )
        repository.saveAppointment(appt)
        repository.insertTransaction(
            Transaction(
                id = "tx_camila_1",
                type = "entrada",
                desc = "Atendimento: Manicure",
                value = 45.0,
                date = "2026-11-15",
                clientId = camila.id,
                appointmentId = appt.id,
                paymentMethod = "Pix"
            )
        )

        // Seed another account with the same primary id
        repository.setActiveUser(uidB)
        repository.saveClient(Client(id = "shared_client_1", name = "Cliente Conta B", phone = "21988882222"))

        // Switch back to Account A and archive Camila
        repository.setActiveUser(uidA)
        assertTrue(repository.archiveClient(camila.id))

        assertTrue(repository.activeClients.first().isEmpty())
        val archivedList = repository.archivedClients.first()
        assertEquals(1, archivedList.size)
        assertEquals("Camila Oliveira", archivedList.first().name)
        assertTrue(archivedList.first().archived)
        assertNotNull(archivedList.first().archivedAt)

        // Appointments & transactions preserved without touching financial links
        val storedAppts = repository.appointments.first()
        assertEquals(1, storedAppts.size)
        assertEquals(camila.id, storedAppts.first().clientId)
        assertEquals("Camila Oliveira", storedAppts.first().clientNameSnapshot)

        val storedTx = repository.transactions.first()
        assertEquals(1, storedTx.size)
        assertEquals(camila.id, storedTx.first().clientId)
        assertEquals("Camila Oliveira", storedTx.first().clientNameSnapshot)

        // Account B unaffected
        repository.setActiveUser(uidB)
        val bActive = repository.activeClients.first()
        assertEquals(1, bActive.size)
        assertEquals("Cliente Conta B", bActive.first().name)
        assertFalse(bActive.first().archived)

        // Restore in Account A
        repository.setActiveUser(uidA)
        assertTrue(repository.restoreClient(camila.id))
        assertEquals(1, repository.activeClients.first().size)
        assertTrue(repository.archivedClients.first().isEmpty())
        assertFalse(repository.activeClients.first().first().archived)
        assertNull(repository.activeClients.first().first().archivedAt)
    }

    @Test
    fun permanentDeleteClient_propagatesSnapshotToLegacyRecordsAndReportsImpact(): Unit = runBlocking {
        repository.setActiveUser(uidA)
        val client = Client(id = "c_del_1", name = "Patrícia Lima", phone = "31977776666")
        repository.saveClient(client)

        // Insert directly into DAO without snapshot (simulating legacy pre-v5 records)
        db.appDao().insertAppointment(
            Appointment(
                id = "a_active",
                clientId = client.id,
                service = "Design de sobrancelha",
                date = "2026-11-16",
                time = "11:00",
                status = Appointment.STATUS_SCHEDULED,
                ownerUid = uidA
            )
        )
        db.appDao().insertAppointment(
            Appointment(
                id = "a_cancelled",
                clientId = client.id,
                service = "Hidratação",
                date = "2026-11-10",
                time = "09:00",
                status = Appointment.STATUS_CANCELLED,
                ownerUid = uidA
            )
        )
        db.appDao().insertTransaction(
            Transaction(
                id = "tx_legacy",
                type = "entrada",
                desc = "Sinal",
                value = 30.0,
                date = "2026-11-15",
                clientId = client.id,
                ownerUid = uidA
            )
        )

        val impact = repository.getClientDeletionImpact(client.id)
        assertEquals(2, impact.totalAppointments)
        assertEquals(1, impact.activeAppointments)
        assertEquals(1, impact.transactionsCount)

        // Permanently delete client
        repository.deleteClient(client.id)

        assertTrue(repository.clients.first().isEmpty())

        // Existing appointments and transactions are NOT deleted and retain original name snapshot
        val apptsAfter = repository.appointments.first()
        assertEquals(2, apptsAfter.size)
        assertTrue(apptsAfter.all { it.clientNameSnapshot == "Patrícia Lima" })

        val txAfter = repository.transactions.first()
        assertEquals(1, txAfter.size)
        assertEquals("Patrícia Lima", txAfter.first().clientNameSnapshot)
    }

    @Test
    fun backupRestore_legacyJsonWithoutSnapshots_backfillsClientNameSnapshots(): Unit = runBlocking {
        repository.setActiveUser(uidA)
        val legacyBackup = FullBackupData(
            version = 2,
            clients = listOf(Client(id = "bc1", name = "Juliana Backup", archived = true, archivedAt = 1700001000L)),
            appointments = listOf(
                Appointment(id = "ba1", clientId = "bc1", service = "Corte", date = "2026-11-15", time = "15:00")
            ),
            transactions = listOf(
                Transaction(id = "bt1", type = "entrada", desc = "Corte", value = 80.0, date = "2026-11-15", clientId = "bc1")
            )
        )
        val jsonStr = Json { ignoreUnknownKeys = true; encodeDefaults = true }.encodeToString(legacyBackup)
        val result = repository.restoreFullBackupJson(jsonStr, replaceAll = true)

        assertTrue(result.success)
        assertEquals(1, repository.archivedClients.first().size)
        assertEquals("Juliana Backup", repository.appointments.first().first().clientNameSnapshot)
        assertEquals("Juliana Backup", repository.transactions.first().first().clientNameSnapshot)
    }

    @Test
    fun ui_clientesScreen_hidesArchivedFromActiveList_andAllowsFilteringAndRestoring() {
        val activeClient = Client(id = "c_active", name = "Amanda Ativa", phone = "31911112222")
        val archivedClient = Client(id = "c_arch", name = "Beatriz Arquivada", phone = "31933334444", archived = true, archivedAt = 1000L)
        var restoredId: String? = null

        composeRule.setContent {
            PainelClientesTheme {
                var filter by remember { mutableStateOf("all") }
                var search by remember { mutableStateOf("") }
                ClientesScreen(
                    clients = listOf(activeClient),
                    archivedClients = listOf(archivedClient),
                    transactions = emptyList(),
                    searchQuery = search,
                    onSearchChange = { search = it },
                    currentFilter = filter,
                    onFilterChange = { filter = it },
                    onClientClick = {},
                    onNewClientClick = {},
                    onRestoreClient = { restoredId = it.id }
                )
            }
        }

        // Main "Todos" tab displays active client and excludes archived client
        composeRule.onNodeWithText("Amanda Ativa").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("Beatriz Arquivada").fetchSemanticsNodes().isEmpty())

        // Switch to "Arquivados" chip
        composeRule.onNodeWithTag("filter_chip_archived").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Beatriz Arquivada").assertIsDisplayed()
        composeRule.onNodeWithTag("restore_client_button_${archivedClient.id}").performClick()
        assertEquals("c_arch", restoredId)
    }

    @Test
    fun ui_appointmentDialog_preventsSelectingArchivedClientForNewBooking_butResolvesOnEdit() {
        val activeClient = Client(id = "c_active", name = "Amanda Ativa", phone = "31911112222")
        val archivedClient = Client(id = "c_arch", name = "Beatriz Arquivada", phone = "31933334444", archived = true, archivedAt = 1000L)
        val service = ServiceItem(id = "s1", name = "Manicure", price = 40.0, durationMinutes = 40)

        // 1. New appointment: open client selector and confirm Beatriz Arquivada is not listed
        composeRule.setContent {
            PainelClientesTheme {
                AppointmentDialog(
                    appointment = null,
                    clients = listOf(activeClient),
                    lookupClients = listOf(activeClient, archivedClient),
                    services = listOf(service),
                    defaultDate = "2026-11-15",
                    onDismiss = {}
                )
            }
        }

        composeRule.onNodeWithTag("appointment_client_selector").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Amanda Ativa").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("Beatriz Arquivada").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun ui_appointmentDialog_editExistingArchivedClientAppointment_preservesSelectedClientName() {
        val activeClient = Client(id = "c_active", name = "Amanda Ativa", phone = "31911112222")
        val archivedClient = Client(id = "c_arch", name = "Beatriz Arquivada", phone = "31933334444", archived = true, archivedAt = 1000L)
        val existingAppt = Appointment(
            id = "a_existing",
            clientId = archivedClient.id,
            clientNameSnapshot = archivedClient.name,
            service = "Manicure",
            date = "2026-11-15",
            time = "14:00"
        )

        composeRule.setContent {
            PainelClientesTheme {
                AppointmentDialog(
                    appointment = existingAppt,
                    clients = listOf(activeClient),
                    lookupClients = listOf(activeClient, archivedClient),
                    services = emptyList(),
                    defaultDate = "2026-11-15",
                    onDismiss = {}
                )
            }
        }

        composeRule.onNodeWithText("Beatriz Arquivada (arquivado)").assertIsDisplayed()
    }

    @Test
    fun ui_clientDetailSheet_archiveAndGuardedPermanentDeleteShowConfirmationWithCounts() {
        val archivedClient = Client(
            id = "c_arch_del",
            name = "Larissa Antiga",
            phone = "31955556666",
            archived = true,
            archivedAt = 1000L
        )
        val appts = listOf(
            Appointment(id = "a1", clientId = archivedClient.id, service = "Corte", date = "2026-11-12", time = "10:00", status = "agendado"),
            Appointment(id = "a2", clientId = archivedClient.id, service = "Escova", date = "2026-11-01", time = "11:00", status = "concluido")
        )
        val txs = listOf(
            Transaction(id = "t1", type = "entrada", desc = "Escova", value = 60.0, date = "2026-11-01", clientId = archivedClient.id)
        )
        var permanentlyDeletedId: String? = null

        composeRule.setContent {
            PainelClientesTheme {
                ClientDetailSheet(
                    client = archivedClient,
                    appointments = appts,
                    transactions = txs,
                    onDismiss = {},
                    onEditClient = {},
                    onAppointmentClick = {},
                    onRestoreClient = {},
                    onInspectDeletion = { ClientDeletionImpact(totalAppointments = 2, activeAppointments = 2, transactionsCount = 1) },
                    onPermanentDeleteClient = { permanentlyDeletedId = it }
                )
            }
        }

        composeRule.onNodeWithTag("permanent_delete_client_button")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("confirm_permanent_delete_dialog").assertIsDisplayed()
        composeRule.onNodeWithText(
            "2 agendamento(s) vinculado(s)",
            substring = true
        ).assertIsDisplayed()
        composeRule.onNodeWithText(
            "1 lançamento(s) financeiro(s)",
            substring = true
        ).assertIsDisplayed()

        // Deletion has NOT run before confirmation
        assertNull(permanentlyDeletedId)

        composeRule.onNodeWithTag("confirm_permanent_delete_button").performClick()
        assertEquals("c_arch_del", permanentlyDeletedId)
    }

    @Test
    fun ui_agendaScreen_keepsOriginalClientNameWhenArchivedOrPermanentlyDeleted() {
        val todayIso = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        val archivedClient = Client(
            id = "c_arch",
            name = "Sofia Arquivada",
            phone = "31944445555",
            archived = true,
            archivedAt = 1000L
        )
        val apptArchived = Appointment(
            id = "appt_arch",
            clientId = archivedClient.id,
            clientNameSnapshot = archivedClient.name,
            service = "Manicure",
            date = todayIso,
            time = "09:00",
            value = 40.0
        )
        val apptDeleted = Appointment(
            id = "appt_del",
            clientId = "c_deleted_forever",
            clientNameSnapshot = "Renata Removida",
            service = "Pedicure",
            date = todayIso,
            time = "11:00",
            value = 50.0
        )

        composeRule.setContent {
            PainelClientesTheme {
                AgendaScreen(
                    currentDate = todayIso,
                    clients = listOf(archivedClient),
                    appointments = listOf(apptArchived, apptDeleted),
                    blockedTimes = emptyList(),
                    onDateChange = {},
                    onShiftDay = {},
                    onAppointmentClick = {},
                    onBlockedTimeClick = {},
                    onAddAppointmentClick = {}
                )
            }
        }
        composeRule.onNodeWithText("Sofia Arquivada · Manicure").assertIsDisplayed()
        composeRule.onNodeWithText("Renata Removida · Pedicure").assertIsDisplayed()
    }

    @Test
    fun ui_financeiroScreen_displaysDeletedClientSnapshotName() {
        val todayIso = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        val txDeleted = Transaction(
            id = "tx_del",
            type = "entrada",
            desc = "Pedicure avulso",
            value = 50.0,
            date = todayIso,
            clientId = "c_deleted_forever",
            clientNameSnapshot = "Renata Removida",
            paymentMethod = "Pix"
        )

        composeRule.setContent {
            PainelClientesTheme {
                FinanceiroScreen(
                    transactions = listOf(txDeleted),
                    clients = emptyList(),
                    currentFilter = "all",
                    onFilterChange = {},
                    onTransactionClick = {},
                    onNewTransactionClick = {}
                )
            }
        }
        composeRule.onNodeWithTag("financeiro_list")
            .performScrollToNode(hasText("Renata Removida", substring = true))
        composeRule.onNodeWithText("Renata Removida", substring = true).assertIsDisplayed()
    }

    @Test
    fun ui_appointmentDetailSheet_displaysArchivedClientAndBadge() {
        val todayIso = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        val archivedClient = Client(
            id = "c_arch",
            name = "Sofia Arquivada",
            phone = "31944445555",
            archived = true,
            archivedAt = 1000L
        )
        val apptArchived = Appointment(
            id = "appt_arch",
            clientId = archivedClient.id,
            clientNameSnapshot = archivedClient.name,
            service = "Manicure",
            date = todayIso,
            time = "09:00",
            value = 40.0
        )

        composeRule.setContent {
            PainelClientesTheme {
                AppointmentDetailSheet(
                    appointment = apptArchived,
                    allAppointments = listOf(apptArchived),
                    client = archivedClient,
                    products = emptyList(),
                    businessName = "Studio Marqei",
                    onDismiss = {},
                    onEditAppointment = {},
                    onCancelAppointment = {},
                    onFinishAppointment = {},
                    onCloseAccount = { _, _ -> },
                    onRegisterPartialPayment = { _, _, _ -> },
                    onRegisterProductUse = { _, _ -> },
                    onViewClientProfile = {}
                )
            }
        }
        composeRule.onNodeWithText("Sofia Arquivada").assertIsDisplayed()
        composeRule.onNodeWithText("ARQUIVADO", ignoreCase = true).assertIsDisplayed()
    }
}
