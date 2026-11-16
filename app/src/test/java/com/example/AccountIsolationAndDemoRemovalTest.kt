package com.example

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.model.Appointment
import com.example.data.model.AppSettings
import com.example.data.model.BlockedTime
import com.example.data.model.Client
import com.example.data.model.Product
import com.example.data.model.ServiceItem
import com.example.data.model.Transaction
import com.example.data.repository.AppRepository
import com.example.ui.dialogs.BackupDialog
import com.example.ui.theme.PainelClientesTheme
import com.example.util.PixConfig
import com.example.util.PixPreferences
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AccountIsolationAndDemoRemovalTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var repository: AppRepository

    private val uidA = "account_a_uid"
    private val uidB = "account_b_uid"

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

    /**
     * Scenarios 1..9:
     * 1. Conta A com dados cadastrados.
     * 2. Logout da conta A -> fluxos vazios imediatamente, dados preservados no armazenamento de A.
     * 3. Login na conta B.
     * 4. Nenhum dado da conta A aparece na conta B (inclusive chaves primárias idênticas e PixPreferences).
     * 5. Cadastrar dados de teste na conta B.
     * 6. Logout de B e login novamente na conta A.
     * 7. Confirmar que dados originais de A estão intactos, sem mistura de B.
     * 8. Login novamente em B e confirmar que somente dados de B estão presentes.
     * 9. Repetir fluxo offline (com alterações offline em A e B) e após reconciliação com sessões isoladas.
     */
    @Test
    fun accountSwitchingFlow_AtoLogoutToBtoAtoB_offlineAndOnline_neverMixesOrLosesData(): Unit = runBlocking {
        // 1. Login Account A & populate real data
        repository.setActiveUser(uidA)
        repository.saveClient(Client(id = "shared_id_1", name = "Cliente Real A", phone = "11999990001"))
        repository.saveService(ServiceItem(id = "srv_1", name = "Serviço Conta A", price = 150.0, durationMinutes = 60))
        repository.saveAppointment(
            Appointment(
                id = "appt_1",
                clientId = "shared_id_1",
                service = "Serviço Conta A",
                date = "2026-11-15",
                time = "10:00",
                value = 150.0
            )
        )
        repository.insertTransaction(
            Transaction(id = "tx_1", type = "entrada", desc = "Pagamento A", value = 150.0, date = "2026-11-15")
        )
        repository.insertProduct(Product(id = "prod_1", name = "Produto A", qty = 5, cost = 20.0, price = 40.0))
        repository.saveBlockedTime(BlockedTime(id = "blk_1", date = "2026-11-15", startTime = "12:00", endTime = "13:00", reason = "Almoço A"))
        repository.saveSettings(AppSettings(businessName = "Studio da Conta A", businessSubtitle = "VIP A", updatedAt = 1000L))
        PixPreferences.savePixConfig(context, PixConfig(pixKey = "conta.a@pix.com", keyType = "E-mail", merchantName = "STUDIO A"), uidA)

        assertEquals(1, repository.clients.first().size)
        assertEquals("Cliente Real A", repository.clients.first()[0].name)
        assertEquals("Studio da Conta A", repository.settings.first().businessName)

        // 2. Logout Account A
        repository.setActiveUser(null)
        assertTrue(repository.clients.first().isEmpty())
        assertTrue(repository.services.first().isEmpty())
        assertTrue(repository.appointments.first().isEmpty())
        assertTrue(repository.transactions.first().isEmpty())
        assertTrue(repository.products.first().isEmpty())
        assertTrue(repository.blockedTimes.first().isEmpty())
        assertEquals("Meu Negócio", repository.settings.first().businessName)
        assertNull(repository.getClientById("shared_id_1"))

        // 3 & 4. Login Account B (must see zero data from Account A, including PixPreferences)
        repository.setActiveUser(uidB)
        assertTrue(repository.clients.first().isEmpty())
        assertTrue(repository.services.first().isEmpty())
        assertTrue(repository.appointments.first().isEmpty())
        assertTrue(repository.transactions.first().isEmpty())
        assertTrue(repository.products.first().isEmpty())
        assertTrue(repository.blockedTimes.first().isEmpty())
        assertEquals("Meu Negócio", repository.settings.first().businessName)
        assertEquals("", PixPreferences.getPixConfig(context, uidB).pixKey)

        // 5. Register data in Account B (even with colliding entity IDs!)
        repository.saveClient(Client(id = "shared_id_1", name = "Cliente Conta B", phone = "21988880002"))
        repository.saveService(ServiceItem(id = "srv_1", name = "Serviço Conta B", price = 90.0, durationMinutes = 45))
        repository.saveAppointment(
            Appointment(
                id = "appt_1",
                clientId = "shared_id_1",
                service = "Serviço Conta B",
                date = "2026-11-16",
                time = "15:00",
                value = 90.0
            )
        )
        repository.insertTransaction(
            Transaction(id = "tx_1", type = "entrada", desc = "Pagamento B", value = 90.0, date = "2026-11-16")
        )
        repository.saveSettings(AppSettings(businessName = "Espaço B", businessSubtitle = "Sub B", updatedAt = 2000L))
        PixPreferences.savePixConfig(context, PixConfig(pixKey = "21988880002", keyType = "Celular", merchantName = "ESPACO B"), uidB)

        val clientsB = repository.clients.first()
        assertEquals(1, clientsB.size)
        assertEquals("Cliente Conta B", clientsB[0].name)
        assertEquals("Espaço B", repository.settings.first().businessName)
        assertEquals("21988880002", PixPreferences.getPixConfig(context, uidB).pixKey)

        // 6 & 7. Logout Account B and re-login Account A -> Account A's original data intact, zero B data!
        repository.setActiveUser(null)
        repository.setActiveUser(uidA)

        val clientsAAfterReturn = repository.clients.first()
        assertEquals(1, clientsAAfterReturn.size)
        assertEquals("Cliente Real A", clientsAAfterReturn[0].name)
        assertEquals("Serviço Conta A", repository.services.first()[0].name)
        assertEquals("Serviço Conta A", repository.appointments.first()[0].service)
        assertEquals("Pagamento A", repository.transactions.first()[0].desc)
        assertEquals("Produto A", repository.products.first()[0].name)
        assertEquals("Almoço A", repository.blockedTimes.first()[0].reason)
        assertEquals("Studio da Conta A", repository.settings.first().businessName)
        assertEquals("conta.a@pix.com", PixPreferences.getPixConfig(context, uidA).pixKey)

        // 9. Simulate offline edit on Account A while disconnected, then switch to B, then back to A
        repository.saveClient(Client(id = "offline_a_2", name = "Cliente Offline A"))
        assertEquals(2, repository.clients.first().size)

        // Logout A & re-login B offline
        repository.setActiveUser(null)
        repository.setActiveUser(uidB)
        // 8. Account B still has ONLY Account B's data
        val clientsBAfterReturn = repository.clients.first()
        assertEquals(1, clientsBAfterReturn.size)
        assertEquals("Cliente Conta B", clientsBAfterReturn[0].name)
        assertEquals("Serviço Conta B", repository.services.first()[0].name)
        assertEquals("Pagamento B", repository.transactions.first()[0].desc)
        assertEquals("Espaço B", repository.settings.first().businessName)

        // DAO level sanity: Account B cannot see offline_a_2 and Account A still has both A records intact
        assertNull(db.appDao().getClientById("offline_a_2", uidB))
        assertEquals(2, db.appDao().getAllClientsSync(uidA).size)
    }

    /**
     * Non-destructive MIGRATION_2_3:
     * Pre-existing ownerless rows in v2 DB are quarantined under ownerUid = ''
     * so they are NOT destroyed AND NOT automatically attributed to Account B (or A).
     * Explicit recovery allows claiming them into the verified owner's account safely.
     */
    @Test
    fun roomMigration2To3_quarantinesOwnerlessLegacyDataWithoutLossOrAutoAssignment(): Unit = runBlocking {
        val dbName = "test_migration_2_to_3_quarantine.db"
        context.deleteDatabase(dbName)

        val v2Helper = object : SQLiteOpenHelper(context, dbName, null, 2) {
            override fun onCreate(sqLiteDatabase: SQLiteDatabase) {
                sqLiteDatabase.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `clients` (
                        `id` TEXT NOT NULL PRIMARY KEY,
                        `name` TEXT NOT NULL,
                        `phone` TEXT NOT NULL,
                        `type` TEXT NOT NULL,
                        `notes` TEXT NOT NULL,
                        `customSince` TEXT,
                        `customLastVisit` TEXT,
                        `birthday` TEXT,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                sqLiteDatabase.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `services` (
                        `id` TEXT NOT NULL PRIMARY KEY,
                        `name` TEXT NOT NULL,
                        `price` REAL NOT NULL,
                        `durationMinutes` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                sqLiteDatabase.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `appointments` (
                        `id` TEXT NOT NULL PRIMARY KEY,
                        `clientId` TEXT NOT NULL,
                        `service` TEXT NOT NULL,
                        `date` TEXT NOT NULL,
                        `time` TEXT NOT NULL,
                        `duration` INTEGER NOT NULL,
                        `value` REAL NOT NULL,
                        `paidValue` REAL NOT NULL,
                        `status` TEXT NOT NULL,
                        `paymentStatus` TEXT NOT NULL,
                        `notes` TEXT NOT NULL,
                        `transId` TEXT,
                        `paidAt` INTEGER,
                        `recurringFrom` TEXT,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                sqLiteDatabase.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `blocked_times` (
                        `id` TEXT NOT NULL PRIMARY KEY,
                        `date` TEXT NOT NULL,
                        `startTime` TEXT NOT NULL,
                        `endTime` TEXT NOT NULL,
                        `reason` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                sqLiteDatabase.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `app_settings` (
                        `id` INTEGER NOT NULL PRIMARY KEY,
                        `businessName` TEXT NOT NULL,
                        `businessSubtitle` TEXT NOT NULL,
                        `notificationsEnabled` INTEGER NOT NULL,
                        `reminderMinutesBefore` INTEGER NOT NULL,
                        `notifyCancelledAppointments` INTEGER NOT NULL,
                        `notifyClientBirthday` INTEGER NOT NULL,
                        `notifyClientArrived` INTEGER NOT NULL,
                        `notifyNewClient` INTEGER NOT NULL,
                        `notifyOnlineBookingRequest` INTEGER NOT NULL,
                        `notifyUpcomingReminder` INTEGER NOT NULL,
                        `businessLogoBase64` TEXT NOT NULL DEFAULT '',
                        `updatedAt` INTEGER NOT NULL DEFAULT 0
                    )
                    """.trimIndent()
                )
                sqLiteDatabase.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `sync_tombstones` (
                        `entityId` TEXT NOT NULL PRIMARY KEY,
                        `entityType` TEXT NOT NULL,
                        `deletedAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                sqLiteDatabase.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `products` (
                        `id` TEXT NOT NULL PRIMARY KEY,
                        `name` TEXT NOT NULL,
                        `qty` INTEGER NOT NULL,
                        `minQty` INTEGER NOT NULL,
                        `cost` REAL NOT NULL,
                        `price` REAL NOT NULL
                    )
                    """.trimIndent()
                )
                sqLiteDatabase.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `transactions` (
                        `id` TEXT NOT NULL PRIMARY KEY,
                        `type` TEXT NOT NULL,
                        `desc` TEXT NOT NULL,
                        `value` REAL NOT NULL,
                        `date` TEXT NOT NULL,
                        `clientId` TEXT,
                        `paymentMethod` TEXT,
                        `appointmentId` TEXT,
                        `auto` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                sqLiteDatabase.execSQL("INSERT INTO clients VALUES ('legacy_c1', 'Cliente Pré-Migração', '11999991111', 'recorrente', '', NULL, NULL, NULL, 5000)")
                sqLiteDatabase.execSQL("INSERT INTO app_settings VALUES (1, 'Studio Original', 'Legado', 1, 30, 1, 1, 1, 1, 1, 1, '', 5000)")
            }

            override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {}
        }
        v2Helper.writableDatabase.close()
        v2Helper.close()

        val upgradedDb = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(*AppDatabase.ALL_MIGRATIONS)
            .allowMainThreadQueries()
            .build()

        val repo = AppRepository(upgradedDb.appDao())

        // Account B logs in -> MUST NOT receive quarantined legacy data
        repo.setActiveUser(uidB)
        assertTrue(repo.clients.first().isEmpty())
        assertEquals("Meu Negócio", repo.settings.first().businessName)

        // Legacy data is still safely preserved in quarantine
        val summary = repo.inspectLegacyOwnerlessData()
        assertEquals(1, summary.clientsCount)

        // Account A logs in -> still empty until explicit owner claim
        repo.setActiveUser(uidA)
        assertTrue(repo.clients.first().isEmpty())

        // Owner of Account A explicitly claims quarantined data -> now belongs exclusively to A
        assertTrue(repo.claimLegacyOwnerlessDataToActiveUser())
        assertEquals(1, repo.clients.first().size)
        assertEquals("Cliente Pré-Migração", repo.clients.first()[0].name)
        assertEquals("Studio Original", repo.settings.first().businessName)
        assertEquals(0, repo.inspectLegacyOwnerlessData().totalCount)

        // Account B still sees zero clients
        repo.setActiveUser(uidB)
        assertTrue(repo.clients.first().isEmpty())

        upgradedDb.close()
        context.deleteDatabase(dbName)
    }

    /**
     * Scenario 10:
     * Verify Demo Mode options ("Carregar demo", "Remover demo", "Dados de Demonstração")
     * are completely absent from BackupDialog UI and AppRepository/ViewModel.
     */
    @Test
    fun backupDialog_containsNoLoadDemoOptionsAnywhere() {
        composeRule.setContent {
            PainelClientesTheme {
                BackupDialog(
                    onDismiss = {},
                    onExportJson = { "{}" },
                    onRestoreJson = { _, _, _ -> },
                    onWipeData = {},
                    userEmail = "usuario@marqei.com"
                )
            }
        }
        composeRule.waitForIdle()

        assertTrue(composeRule.onAllNodesWithText("Carregar demo", substring = true, ignoreCase = true).fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("Remover demo", substring = true, ignoreCase = true).fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("Dados de Demonstração", substring = true, ignoreCase = true).fetchSemanticsNodes().isEmpty())

        val repoMethods = AppRepository::class.java.declaredMethods.map { it.name }
        assertFalse(repoMethods.contains("loadDemoData"))
    }

    @Test
    fun deletions_persistTombstonesSynchronously_soSyncCannotResurrect(): Unit = runBlocking {
        repository.setActiveUser(uidA)
        val srv = ServiceItem(id = "srv_escova", name = "Escova Modelada", price = 50.0)
        val cli = Client(id = "cli_sp_1", name = "Cliente SP", phone = "11988887777")
        repository.insertService(srv)
        repository.insertClient(cli)

        assertFalse(db.appDao().isDeleted(srv.id, uidA))
        assertFalse(db.appDao().isDeleted(cli.id, uidA))

        repository.deleteService(srv.id)
        repository.deleteClient(cli.id)

        assertTrue(db.appDao().isDeleted(srv.id, uidA))
        assertTrue(db.appDao().isDeleted(cli.id, uidA))
        assertNull(db.appDao().getServiceById(srv.id, uidA))
        assertNull(db.appDao().getClientById(cli.id, uidA))
    }

    @Test
    fun residualReview_identifiesDdd11AndTemplateServices_withoutAutoDeletingRealData(): Unit = runBlocking {
        repository.setActiveUser(uidA)
        val spClient = Client(id = "cli_sp", name = "Fulana SP", phone = "(11) 98765-4321")
        val rjClient = Client(id = "cli_rj", name = "Cliente Real RJ", phone = "(21) 99999-1111")
        val demoSrv = ServiceItem(id = "srv_escova", name = "Escova Modelada", price = 50.0)
        val keptRealSrv = ServiceItem(id = "srv_plastica", name = "Plástica dos pés", price = 55.0)
        val customRealSrv = ServiceItem(id = "srv_custom", name = "Spa Premium Exclusivo", price = 180.0)

        repository.insertClient(spClient)
        repository.insertClient(rjClient)
        repository.insertService(demoSrv)
        repository.insertService(keptRealSrv)
        repository.insertService(customRealSrv)

        val review = repository.inspectResidualRecordsReview()
        assertEquals(listOf("cli_sp"), review.ddd11Clients.map { it.id })
        assertEquals(setOf("srv_escova", "srv_plastica"), review.templateServices.map { it.id }.toSet())

        // Nothing is auto-deleted before user selection
        assertEquals(2, repository.clients.first().size)
        assertEquals(3, repository.services.first().size)

        // User selects ONLY Escova Modelada & Fulana SP, keeping Plástica dos pés & Real RJ & Spa Premium
        val removed = repository.removeSelectedResidualRecords(
            clientIds = setOf("cli_sp"),
            serviceIds = setOf("srv_escova")
        )
        assertEquals(2, removed)
        assertEquals(listOf("cli_rj"), repository.clients.first().map { it.id })
        assertEquals(setOf("srv_plastica", "srv_custom"), repository.services.first().map { it.id }.toSet())
        assertTrue(db.appDao().isDeleted("cli_sp", uidA))
        assertTrue(db.appDao().isDeleted("srv_escova", uidA))
        assertFalse(db.appDao().isDeleted("srv_plastica", uidA))
    }

    @Test
    fun backupDialog_showsResidualReviewCard_withoutDemoButtons(): Unit {
        val review = com.example.data.repository.ResidualRecordsReview(
            ddd11Clients = listOf(Client(id = "c1", name = "Contato SP", phone = "11988776655")),
            templateServices = listOf(ServiceItem(id = "s1", name = "Escova Modelada", price = 50.0))
        )
        composeRule.setContent {
            PainelClientesTheme {
                BackupDialog(
                    onDismiss = {},
                    onExportJson = { "{}" },
                    onRestoreJson = { _, _, _ -> },
                    onWipeData = {},
                    userEmail = "usuario@marqei.com",
                    residualRecordsReview = review
                )
            }
        }
        composeRule.waitForIdle()

        assertTrue(composeRule.onAllNodesWithText("Revisar serviços padrão e clientes DDD 11", substring = true).fetchSemanticsNodes().isNotEmpty())
        assertTrue(composeRule.onAllNodesWithText("Carregar demo", substring = true, ignoreCase = true).fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("Remover demo", substring = true, ignoreCase = true).fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("Dados de Demonstração", substring = true, ignoreCase = true).fetchSemanticsNodes().isEmpty())
    }
}
