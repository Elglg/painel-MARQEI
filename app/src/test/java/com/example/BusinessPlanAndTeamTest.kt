package com.example

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.model.Appointment
import com.example.data.model.BlockedTime
import com.example.data.model.Client
import com.example.data.model.OnlineBookingRequest
import com.example.data.model.Professional
import com.example.data.model.ServiceItem
import com.example.data.model.UserSubscription
import com.example.data.repository.AppRepository
import com.example.ui.components.QuickActionsSheet
import com.example.ui.dialogs.EquipeSheet
import com.example.ui.dialogs.ProfessionalDialog
import com.example.ui.screens.AgendaScreen
import com.example.ui.screens.FinanceiroScreen
import com.example.ui.theme.MyApplicationTheme
import com.example.util.BusinessStatsUtils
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
import java.time.YearMonth

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BusinessPlanAndTeamTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var repository: AppRepository

    private val uidBusiness = "user_business_001"
    private val uidIndividual = "user_karol_individual_002"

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
    fun userSubscription_strictlyGatesBusinessFeaturesToActiveBusinessOrAdmin() {
        val future = System.currentTimeMillis() + 30L * 24 * 60 * 60 * 1000
        val past = System.currentTimeMillis() - 60_000L

        val trialSub = UserSubscription(status = "trial", planType = "trial", trialEndDate = future)
        assertTrue(trialSub.isAccessAllowed(isAdmin = false))
        assertFalse(trialSub.isBusinessPlan())
        assertFalse(trialSub.hasBusinessAccess(isAdmin = false))
        assertTrue(trialSub.hasBusinessAccess(isAdmin = true))

        val individualMonthly = UserSubscription(status = "active", planType = "mensal", validUntil = future)
        assertTrue(individualMonthly.isAccessAllowed())
        assertFalse(individualMonthly.isBusinessPlan())
        assertFalse(individualMonthly.hasBusinessAccess())
        assertEquals("Individual Mensal", individualMonthly.formattedPlanName())

        val individualYearly = UserSubscription(status = "active", planType = "anual", validUntil = future)
        assertFalse(individualYearly.hasBusinessAccess())
        assertEquals("Individual Anual", individualYearly.formattedPlanName())

        val individualLifetime = UserSubscription(status = "active", planType = "vitalicio", validUntil = 0L)
        assertFalse(individualLifetime.hasBusinessAccess())
        assertEquals("Individual Vitalício", individualLifetime.formattedPlanName())

        val businessMonthly = UserSubscription(status = "active", planType = "business_mensal", validUntil = future)
        assertTrue(businessMonthly.isAccessAllowed())
        assertTrue(businessMonthly.isBusinessPlan())
        assertTrue(businessMonthly.hasBusinessAccess())
        assertEquals("Business Mensal", businessMonthly.formattedPlanName())

        val businessYearly = UserSubscription(status = "active", planType = "business_anual", validUntil = future)
        assertTrue(businessYearly.hasBusinessAccess())
        assertEquals("Business Anual", businessYearly.formattedPlanName())

        val businessLifetime = UserSubscription(status = "active", planType = "business_vitalicio", validUntil = 0L)
        assertTrue(businessLifetime.hasBusinessAccess())
        assertEquals("Business Vitalício", businessLifetime.formattedPlanName())

        val expiredBusiness = UserSubscription(status = "active", planType = "business_mensal", validUntil = past)
        assertFalse(expiredBusiness.isAccessAllowed())
        assertFalse(expiredBusiness.hasBusinessAccess())

        val suspendedBusiness = UserSubscription(status = "suspended", planType = "business_vitalicio", validUntil = 0L)
        assertFalse(suspendedBusiness.isAccessAllowed())
        assertFalse(suspendedBusiness.hasBusinessAccess())
        assertTrue(suspendedBusiness.hasBusinessAccess(isAdmin = true))
    }

    @Test
    fun roomMigration7To8_preservesAllExistingIndividualDataAndAddsBusinessColumns() {
        val dbName = "migration_7_to_8_test.db"
        context.deleteDatabase(dbName)

        val v7Helper = object : SQLiteOpenHelper(context, dbName, null, 7) {
            override fun onCreate(sqDb: SQLiteDatabase) {
                sqDb.execSQL(
                    """
                    CREATE TABLE `clients` (
                        `id` TEXT NOT NULL, `name` TEXT NOT NULL, `phone` TEXT NOT NULL,
                        `type` TEXT NOT NULL, `notes` TEXT NOT NULL, `customSince` TEXT,
                        `customLastVisit` TEXT, `birthday` TEXT, `createdAt` INTEGER NOT NULL,
                        `ownerUid` TEXT NOT NULL DEFAULT '', `archived` INTEGER NOT NULL DEFAULT 0,
                        `archivedAt` INTEGER, `updatedAt` INTEGER NOT NULL DEFAULT 0,
                        PRIMARY KEY(`ownerUid`, `id`)
                    )
                    """.trimIndent()
                )
                sqDb.execSQL(
                    """
                    CREATE TABLE `services` (
                        `id` TEXT NOT NULL, `name` TEXT NOT NULL, `price` REAL NOT NULL,
                        `durationMinutes` INTEGER NOT NULL, `ownerUid` TEXT NOT NULL DEFAULT '',
                        PRIMARY KEY(`ownerUid`, `id`)
                    )
                    """.trimIndent()
                )
                sqDb.execSQL(
                    """
                    CREATE TABLE `appointments` (
                        `id` TEXT NOT NULL, `clientId` TEXT NOT NULL, `service` TEXT NOT NULL,
                        `date` TEXT NOT NULL, `time` TEXT NOT NULL, `duration` INTEGER NOT NULL,
                        `value` REAL NOT NULL, `paidValue` REAL NOT NULL, `status` TEXT NOT NULL,
                        `paymentStatus` TEXT NOT NULL, `notes` TEXT NOT NULL, `transId` TEXT,
                        `paidAt` INTEGER, `recurringFrom` TEXT, `createdAt` INTEGER NOT NULL,
                        `ownerUid` TEXT NOT NULL DEFAULT '', `servicesJson` TEXT NOT NULL DEFAULT '',
                        `clientNameSnapshot` TEXT NOT NULL DEFAULT '', `updatedAt` INTEGER NOT NULL DEFAULT 0,
                        PRIMARY KEY(`ownerUid`, `id`)
                    )
                    """.trimIndent()
                )
                sqDb.execSQL(
                    """
                    CREATE TABLE `blocked_times` (
                        `id` TEXT NOT NULL, `date` TEXT NOT NULL, `startTime` TEXT NOT NULL,
                        `endTime` TEXT NOT NULL, `reason` TEXT NOT NULL, `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL, `ownerUid` TEXT NOT NULL DEFAULT '',
                        PRIMARY KEY(`ownerUid`, `id`)
                    )
                    """.trimIndent()
                )
                sqDb.execSQL(
                    """
                    CREATE TABLE `app_settings` (
                        `id` INTEGER NOT NULL, `businessName` TEXT NOT NULL, `businessSubtitle` TEXT NOT NULL,
                        `notificationsEnabled` INTEGER NOT NULL, `reminderMinutesBefore` INTEGER NOT NULL,
                        `notifyCancelledAppointments` INTEGER NOT NULL, `notifyClientBirthday` INTEGER NOT NULL,
                        `notifyClientArrived` INTEGER NOT NULL, `notifyNewClient` INTEGER NOT NULL,
                        `notifyOnlineBookingRequest` INTEGER NOT NULL, `notifyUpcomingReminder` INTEGER NOT NULL,
                        `businessLogoBase64` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL,
                        `ownerUid` TEXT NOT NULL DEFAULT '',
                        `onlineBookingEnabled` INTEGER NOT NULL DEFAULT 0,
                        `bookingSlug` TEXT NOT NULL DEFAULT '',
                        `bookingWorkingDays` TEXT NOT NULL DEFAULT '1,2,3,4,5,6',
                        `bookingStartHour` TEXT NOT NULL DEFAULT '08:00',
                        `bookingEndHour` TEXT NOT NULL DEFAULT '19:00',
                        `bookingSlotStepMinutes` INTEGER NOT NULL DEFAULT 30,
                        `bookingMinAdvanceHours` INTEGER NOT NULL DEFAULT 2,
                        `bookingMaxDaysAhead` INTEGER NOT NULL DEFAULT 30,
                        `bookingBaseUrl` TEXT NOT NULL DEFAULT '',
                        PRIMARY KEY(`ownerUid`, `id`)
                    )
                    """.trimIndent()
                )
                sqDb.execSQL(
                    """
                    CREATE TABLE `online_booking_requests` (
                        `id` TEXT NOT NULL, `slug` TEXT NOT NULL, `ownerUid` TEXT NOT NULL DEFAULT '',
                        `clientName` TEXT NOT NULL, `clientPhone` TEXT NOT NULL,
                        `serviceId` TEXT NOT NULL, `serviceName` TEXT NOT NULL,
                        `servicePrice` REAL NOT NULL, `durationMinutes` INTEGER NOT NULL,
                        `date` TEXT NOT NULL, `time` TEXT NOT NULL, `notes` TEXT NOT NULL DEFAULT '',
                        `status` TEXT NOT NULL DEFAULT 'pendente', `appointmentId` TEXT, `clientId` TEXT,
                        `rejectionReason` TEXT, `source` TEXT NOT NULL DEFAULT 'web_link',
                        `createdAt` INTEGER NOT NULL DEFAULT 0, `updatedAt` INTEGER NOT NULL DEFAULT 0,
                        PRIMARY KEY(`ownerUid`, `id`)
                    )
                    """.trimIndent()
                )
                sqDb.execSQL(
                    """
                    CREATE TABLE `sync_tombstones` (
                        `entityId` TEXT NOT NULL, `entityType` TEXT NOT NULL,
                        `deletedAt` INTEGER NOT NULL, `ownerUid` TEXT NOT NULL DEFAULT '',
                        PRIMARY KEY(`ownerUid`, `entityId`)
                    )
                    """.trimIndent()
                )
                sqDb.execSQL(
                    """
                    CREATE TABLE `products` (
                        `id` TEXT NOT NULL, `name` TEXT NOT NULL, `qty` INTEGER NOT NULL,
                        `minQty` INTEGER NOT NULL, `cost` REAL NOT NULL, `price` REAL NOT NULL,
                        `ownerUid` TEXT NOT NULL DEFAULT '',
                        PRIMARY KEY(`ownerUid`, `id`)
                    )
                    """.trimIndent()
                )
                sqDb.execSQL(
                    """
                    CREATE TABLE `transactions` (
                        `id` TEXT NOT NULL, `type` TEXT NOT NULL, `desc` TEXT NOT NULL,
                        `value` REAL NOT NULL, `date` TEXT NOT NULL, `clientId` TEXT,
                        `paymentMethod` TEXT, `appointmentId` TEXT, `auto` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL, `ownerUid` TEXT NOT NULL DEFAULT '',
                        `clientNameSnapshot` TEXT NOT NULL DEFAULT '',
                        PRIMARY KEY(`ownerUid`, `id`)
                    )
                    """.trimIndent()
                )

                sqDb.execSQL(
                    "INSERT INTO `clients` VALUES ('c-karol', 'Cliente Karol V7', '11999990000', 'fiel', '', NULL, NULL, NULL, 100, '$uidIndividual', 0, NULL, 100)"
                )
                sqDb.execSQL(
                    "INSERT INTO `appointments` VALUES ('a-karol', 'c-karol', 'Sobrancelha', '2026-11-28', '10:00', 45, 90.0, 90.0, 'concluido', 'pago', '', NULL, NULL, NULL, 100, '$uidIndividual', '', 'Cliente Karol V7', 100)"
                )
            }

            override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }
        v7Helper.writableDatabase.close()
        v7Helper.close()

        val migratedDb = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(*AppDatabase.ALL_MIGRATIONS)
            .allowMainThreadQueries()
            .build()

        runBlocking {
            val dao = migratedDb.appDao()
            val clients = dao.getAllClientsSync(uidIndividual)
            assertEquals(1, clients.size)
            assertEquals("Cliente Karol V7", clients[0].name)

            val appts = dao.getAllAppointmentsSync(uidIndividual)
            assertEquals(1, appts.size)
            assertEquals(90.0, appts[0].value, 0.01)
            assertNull(appts[0].professionalId)
            assertEquals("", appts[0].professionalNameSnapshot)
            assertNull(appts[0].commissionPercent)

            // New professionals table works seamlessly after migration
            val newProf = Professional(
                id = "p-mig",
                name = "Camila",
                specialty = "Unhas",
                commissionPercent = 40.0,
                ownerUid = uidIndividual
            )
            dao.insertProfessional(newProf)
            assertEquals(1, dao.getAllProfessionalsSync(uidIndividual).size)
        }

        migratedDb.close()
        context.deleteDatabase(dbName)
    }

    @Test
    fun repository_multiProfessionalConflicts_and_requestApprovalRespectLanes(): Unit = runBlocking {
        repository.setActiveUser(uidBusiness)

        val profA = Professional(id = "prof-a", name = "Camila", commissionPercent = 40.0, ownerUid = uidBusiness)
        val profB = Professional(id = "prof-b", name = "Amanda", commissionPercent = 30.0, ownerUid = uidBusiness)
        repository.insertProfessional(profA)
        repository.insertProfessional(profB)

        val client1 = Client(id = "c1", name = "Maria", phone = "11999991111", ownerUid = uidBusiness)
        val client2 = Client(id = "c2", name = "Paula", phone = "11999992222", ownerUid = uidBusiness)
        repository.insertClient(client1)
        repository.insertClient(client2)

        val service = ServiceItem(id = "srv-1", name = "Escova", price = 100.0, durationMinutes = 60, ownerUid = uidBusiness)
        repository.insertService(service)

        // Appt for Prof A at 14:00-15:00
        repository.insertAppointment(
            Appointment(
                id = "appt-a",
                clientId = client1.id,
                service = "Escova",
                date = "2026-12-10",
                time = "14:00",
                duration = 60,
                value = 100.0,
                professionalId = profA.id,
                professionalNameSnapshot = profA.name,
                ownerUid = uidBusiness
            )
        )

        // Same time for Prof A MUST conflict, while Prof B MUST be allowed
        assertTrue(repository.checkConflict("2026-12-10", "14:30", 30, professionalId = profA.id).hasConflict)
        assertFalse(repository.checkConflict("2026-12-10", "14:30", 30, professionalId = profB.id).hasConflict)
        // Unassigned (professionalId = null) MUST conflict with any existing appointment at that time
        assertTrue(repository.checkConflict("2026-12-10", "14:30", 30, professionalId = null).hasConflict)

        // Studio-wide BlockedTime blocks EVERY professional
        repository.insertBlockedTime(
            BlockedTime(
                id = "blk-lunch",
                date = "2026-12-10",
                startTime = "12:00",
                endTime = "13:00",
                reason = "Almoço do Salão",
                ownerUid = uidBusiness
            )
        )
        assertTrue(repository.checkConflict("2026-12-10", "12:15", 30, professionalId = profB.id).hasConflict)

        // Online booking request for Prof B at 14:00 approves cleanly despite Prof A being busy!
        val reqProfB = OnlineBookingRequest(
            id = "req-b",
            slug = "studio-biz",
            ownerUid = uidBusiness,
            clientName = "Paula",
            clientPhone = "(11) 99999-2222",
            serviceId = service.id,
            serviceName = service.name,
            servicePrice = service.price,
            durationMinutes = 60,
            date = "2026-12-10",
            time = "14:00",
            professionalId = profB.id,
            professionalName = profB.name
        )
        repository.insertOnlineBookingRequest(reqProfB)
        val resB = repository.approveBookingRequest("req-b")
        assertTrue(resB.success)
        assertEquals(profB.id, resB.appointment?.professionalId)
        assertEquals("Amanda", resB.appointment?.professionalNameSnapshot)
        assertEquals(30.0, resB.appointment?.commissionPercent ?: -1.0, 0.01)

        // Another request for Prof A at 14:00 MUST fail conflict check
        val reqProfA = OnlineBookingRequest(
            id = "req-a",
            slug = "studio-biz",
            ownerUid = uidBusiness,
            clientName = "Juliana",
            clientPhone = "(11) 98888-3333",
            serviceId = service.id,
            serviceName = service.name,
            servicePrice = service.price,
            durationMinutes = 60,
            date = "2026-12-10",
            time = "14:00",
            professionalId = profA.id,
            professionalName = profA.name
        )
        repository.insertOnlineBookingRequest(reqProfA)
        val resA = repository.approveBookingRequest("req-a")
        assertFalse(resA.success)
    }

    @Test
    fun businessStatsUtils_and_deleteProfessional_calculateCommissionsFromFinalizedAndPreserveSnapshots(): Unit = runBlocking {
        repository.setActiveUser(uidBusiness)
        val prof = Professional(
            id = "prof-camila",
            name = "Camila",
            colorHex = "#0284C7",
            commissionPercent = 40.0,
            ownerUid = uidBusiness
        )
        repository.insertProfessional(prof)
        repository.insertClient(Client(id = "c1", name = "Cli 1", phone = "11900001111", ownerUid = uidBusiness))

        // 1. Finalized with default prof commission (40% of 100 = 40)
        repository.insertAppointment(
            Appointment(
                id = "a-default",
                clientId = "c1",
                service = "Corte",
                date = "2026-11-10",
                time = "10:00",
                duration = 60,
                value = 100.0,
                status = Appointment.STATUS_COMPLETED,
                professionalId = prof.id,
                professionalNameSnapshot = prof.name,
                commissionPercent = null,
                ownerUid = uidBusiness
            )
        )
        // 2. Finalized with explicit per-appointment commission override (50% of 200 = 100)
        repository.insertAppointment(
            Appointment(
                id = "a-override",
                clientId = "c1",
                service = "Mechas",
                date = "2026-11-15",
                time = "14:00",
                duration = 120,
                value = 200.0,
                status = Appointment.STATUS_COMPLETED,
                professionalId = prof.id,
                professionalNameSnapshot = prof.name,
                commissionPercent = 50.0,
                ownerUid = uidBusiness
            )
        )
        // 3. Scheduled (NOT finalized) -> must be ignored in commissions
        repository.insertAppointment(
            Appointment(
                id = "a-sched",
                clientId = "c1",
                service = "Escova",
                date = "2026-11-28",
                time = "09:00",
                duration = 60,
                value = 500.0,
                status = Appointment.STATUS_SCHEDULED,
                professionalId = prof.id,
                professionalNameSnapshot = prof.name,
                commissionPercent = 40.0,
                ownerUid = uidBusiness
            )
        )
        // 4. Cancelled -> must be ignored
        repository.insertAppointment(
            Appointment(
                id = "a-cancel",
                clientId = "c1",
                service = "Hidratação",
                date = "2026-11-12",
                time = "11:00",
                duration = 60,
                value = 300.0,
                status = Appointment.STATUS_CANCELLED,
                professionalId = prof.id,
                professionalNameSnapshot = prof.name,
                ownerUid = uidBusiness
            )
        )
        // 5. Previous month finalized -> excluded in "month", included in "all"
        repository.insertAppointment(
            Appointment(
                id = "a-oct",
                clientId = "c1",
                service = "Escova",
                date = "2026-10-15",
                time = "11:00",
                duration = 60,
                value = 100.0,
                status = Appointment.STATUS_COMPLETED,
                professionalId = prof.id,
                professionalNameSnapshot = prof.name,
                commissionPercent = 40.0,
                ownerUid = uidBusiness
            )
        )

        val appts = repository.appointments.first()
        val profs = repository.professionals.first()

        val novSummary = BusinessStatsUtils.summarizeByProfessional(
            appointments = appts,
            professionals = profs,
            periodFilter = "month",
            referenceYearMonth = YearMonth.of(2026, 11)
        )
        assertEquals(1, novSummary.size)
        assertEquals(2, novSummary[0].finalizedCount)
        assertEquals(300.0, novSummary[0].grossRevenue, 0.01)
        assertEquals(140.0, novSummary[0].commissionDue, 0.01) // 40 + 100
        assertEquals(160.0, novSummary[0].salonNet, 0.01)

        val allSummary = BusinessStatsUtils.summarizeByProfessional(
            appointments = appts,
            professionals = profs,
            periodFilter = "all"
        )
        assertEquals(3, allSummary[0].finalizedCount)
        assertEquals(400.0, allSummary[0].grossRevenue, 0.01)
        assertEquals(180.0, allSummary[0].commissionDue, 0.01)

        // Delete professional: preserves commissionPercent & snapshot name on historical appointments + inserts tombstone
        repository.deleteProfessional(prof.id)
        assertTrue(repository.professionals.first().isEmpty())

        val tombstone = db.appDao().getAllTombstones(uidBusiness).find { it.entityId == prof.id }
        assertNotNull(tombstone)
        assertEquals("professional", tombstone?.entityType)

        val afterDeleteAppts = repository.appointments.first()
        val deletedSummary = BusinessStatsUtils.summarizeByProfessional(
            appointments = afterDeleteAppts,
            professionals = emptyList(),
            periodFilter = "month",
            referenceYearMonth = YearMonth.of(2026, 11)
        )
        assertEquals(1, deletedSummary.size)
        assertTrue(deletedSummary[0].isDeletedSnapshot)
        assertEquals("Camila", deletedSummary[0].professionalName)
        assertEquals(140.0, deletedSummary[0].commissionDue, 0.01)
    }

    @Test
    fun backupRestore_preservesProfessionalsAndAppointmentCommissions(): Unit = runBlocking {
        repository.setActiveUser(uidBusiness)
        val prof = Professional(
            id = "prof-bkp",
            name = "Beatriz",
            specialty = "Colorimetria",
            commissionPercent = 45.0,
            colorHex = "#7C3AED",
            ownerUid = uidBusiness
        )
        repository.insertProfessional(prof)
        repository.insertClient(Client(id = "c-bkp", name = "Lúcia", phone = "11911112222", ownerUid = uidBusiness))
        repository.insertAppointment(
            Appointment(
                id = "a-bkp",
                clientId = "c-bkp",
                service = "Luzes",
                date = "2026-11-18",
                time = "13:00",
                duration = 120,
                value = 350.0,
                status = Appointment.STATUS_COMPLETED,
                professionalId = prof.id,
                professionalNameSnapshot = prof.name,
                commissionPercent = 50.0,
                ownerUid = uidBusiness
            )
        )

        val json = repository.exportFullBackupJson()
        repository.wipeAllData(uidBusiness)
        assertTrue(repository.professionals.first().isEmpty())

        val result = repository.restoreFullBackupJson(json, replaceAll = true)
        assertTrue(result.success)

        val restoredProfs = repository.professionals.first()
        assertEquals(1, restoredProfs.size)
        assertEquals("Beatriz", restoredProfs[0].name)
        assertEquals(45.0, restoredProfs[0].commissionPercent, 0.01)

        val restoredAppts = repository.appointments.first()
        assertEquals(1, restoredAppts.size)
        assertEquals(prof.id, restoredAppts[0].professionalId)
        assertEquals(50.0, restoredAppts[0].commissionPercent ?: -1.0, 0.01)
    }

    @Test
    fun ui_individualAgenda_hidesTeamFilterRow() {
        val prof = Professional(id = "p1", name = "Camila", commissionPercent = 40.0)
        val appt = Appointment(
            id = "a1",
            clientId = "c1",
            service = "Escova",
            date = "2026-11-20",
            time = "10:00",
            duration = 60,
            value = 100.0,
            status = Appointment.STATUS_COMPLETED,
            professionalId = prof.id,
            professionalNameSnapshot = prof.name,
            commissionPercent = 40.0
        )

        composeRule.setContent {
            MyApplicationTheme {
                AgendaScreen(
                    currentDate = "2026-11-20",
                    clients = listOf(Client(id = "c1", name = "Ana", phone = "11999990000")),
                    appointments = listOf(appt),
                    blockedTimes = emptyList(),
                    onDateChange = {},
                    onShiftDay = {},
                    onAppointmentClick = {},
                    onBlockedTimeClick = {},
                    onAddAppointmentClick = {},
                    isBusinessPlan = false,
                    professionals = listOf(prof)
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("agenda_prof_filter_row").assertDoesNotExist()
    }

    @Test
    fun ui_individualFinanceiro_hidesBusinessCommissionsCard() {
        val prof = Professional(id = "p1", name = "Camila", commissionPercent = 40.0)
        val appt = Appointment(
            id = "a1",
            clientId = "c1",
            service = "Escova",
            date = "2026-11-20",
            time = "10:00",
            duration = 60,
            value = 100.0,
            status = Appointment.STATUS_COMPLETED,
            professionalId = prof.id,
            professionalNameSnapshot = prof.name,
            commissionPercent = 40.0
        )

        composeRule.setContent {
            MyApplicationTheme {
                FinanceiroScreen(
                    transactions = emptyList(),
                    clients = emptyList(),
                    currentFilter = "all",
                    onFilterChange = {},
                    onTransactionClick = {},
                    onNewTransactionClick = {},
                    isBusinessPlan = false,
                    appointments = listOf(appt),
                    professionals = listOf(prof)
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("financeiro_business_commissions_card").assertDoesNotExist()
    }

    @Test
    fun ui_individualQuickActions_gatesBookingLinkAndTeamBehindBusinessUpgrade() {
        var upgradeFeatureRequested: String? = null
        var openBookingLinkCalled = false
        var openOnlineRequestsCalled = false
        var openTeamCalled = false

        composeRule.setContent {
            MyApplicationTheme {
                QuickActionsSheet(
                    onDismiss = {},
                    onNewAppointment = {},
                    onNewClient = {},
                    onNewTransaction = {},
                    onManageServices = {},
                    onBlockTime = {},
                    onOpenInventory = {},
                    onImportContact = {},
                    onOpenNotifications = {},
                    hasBusinessAccess = false,
                    onOpenBookingLink = { openBookingLinkCalled = true },
                    onOpenOnlineBookingRequests = { openOnlineRequestsCalled = true },
                    onOpenTeam = { openTeamCalled = true },
                    onRequireBusinessUpgrade = { upgradeFeatureRequested = it }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("action_booking_link").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertFalse(openBookingLinkCalled)
        assertEquals("Agendamento por Link", upgradeFeatureRequested)

        composeRule.onNodeWithTag("action_online_requests").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertFalse(openOnlineRequestsCalled)
        assertEquals("Solicitações Online", upgradeFeatureRequested)

        composeRule.onNodeWithTag("action_team").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertFalse(openTeamCalled)
        assertEquals("Equipe e Comissões", upgradeFeatureRequested)
    }

    @Test
    fun ui_businessAgenda_showsProfessionalFilterChips() {
        val prof = Professional(id = "p1", name = "Camila", specialty = "Cabelo", commissionPercent = 40.0)
        val appt = Appointment(
            id = "a1",
            clientId = "c1",
            service = "Escova",
            date = "2026-11-20",
            time = "10:00",
            duration = 60,
            value = 150.0,
            status = Appointment.STATUS_COMPLETED,
            professionalId = prof.id,
            professionalNameSnapshot = prof.name,
            commissionPercent = 40.0
        )

        composeRule.setContent {
            MyApplicationTheme {
                AgendaScreen(
                    currentDate = "2026-11-20",
                    clients = listOf(Client(id = "c1", name = "Ana", phone = "11999990000")),
                    appointments = listOf(appt),
                    blockedTimes = emptyList(),
                    onDateChange = {},
                    onShiftDay = {},
                    onAppointmentClick = {},
                    onBlockedTimeClick = {},
                    onAddAppointmentClick = {},
                    isBusinessPlan = true,
                    professionals = listOf(prof)
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("agenda_prof_filter_row").assertIsDisplayed()
        composeRule.onNodeWithTag("agenda_prof_chip_p1").assertIsDisplayed()
    }

    @Test
    fun ui_businessFinanceiro_displaysCommissionsCardAndAllHistoryToggle() {
        val prof = Professional(id = "p1", name = "Camila", specialty = "Cabelo", commissionPercent = 40.0)
        val appt = Appointment(
            id = "a1",
            clientId = "c1",
            service = "Escova",
            date = "2026-11-20",
            time = "10:00",
            duration = 60,
            value = 150.0,
            status = Appointment.STATUS_COMPLETED,
            professionalId = prof.id,
            professionalNameSnapshot = prof.name,
            commissionPercent = 40.0
        )

        composeRule.setContent {
            MyApplicationTheme {
                FinanceiroScreen(
                    transactions = emptyList(),
                    clients = emptyList(),
                    currentFilter = "all",
                    onFilterChange = {},
                    onTransactionClick = {},
                    onNewTransactionClick = {},
                    isBusinessPlan = true,
                    appointments = listOf(appt),
                    professionals = listOf(prof)
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("financeiro_business_commissions_card").assertIsDisplayed()
        composeRule.onNodeWithTag("commission_period_all").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("commission_summary_row_p1").assertIsDisplayed()
    }

    @Test
    fun ui_businessEquipeSheet_displaysTeamMember() {
        val prof = Professional(id = "p1", name = "Camila", specialty = "Cabelo", commissionPercent = 40.0)

        composeRule.setContent {
            MyApplicationTheme {
                EquipeSheet(
                    professionals = listOf(prof),
                    onDismiss = {},
                    onAddNewProfessional = {},
                    onEditProfessional = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("equipe_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("professional_item_p1").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun ui_businessProfessionalDialog_savesNewMemberAndCommission() {
        var savedName: String? = null
        var savedCommission: Double? = null

        composeRule.setContent {
            MyApplicationTheme {
                ProfessionalDialog(
                    professional = null,
                    onDismiss = {},
                    onSave = { _, name, _, _, _, commission, _, _ ->
                        savedName = name
                        savedCommission = commission
                    }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("professional_name_input").performScrollTo().performTextInput("Fernanda")
        composeRule.onNodeWithTag("professional_commission_input").performScrollTo().performTextInput("35")
        composeRule.onNodeWithTag("save_professional_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals("Fernanda", savedName)
        assertEquals(35.0, savedCommission ?: -1.0, 0.01)
    }
}
