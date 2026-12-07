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
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.model.Appointment
import com.example.data.model.AppointmentServiceEntry
import com.example.data.model.AppSettings
import com.example.data.model.BlockedTime
import com.example.data.model.Client
import com.example.data.model.OnlineBookingRequest
import com.example.data.model.Professional
import com.example.data.model.ServiceItem
import com.example.data.repository.AppRepository
import com.example.ui.dialogs.BookingLinkSheet
import com.example.ui.dialogs.OnlineBookingRequestsSheet
import com.example.ui.theme.MyApplicationTheme
import com.example.util.BookingLinkUtils
import com.example.util.ClientVisitUtils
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
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OnlineBookingFeatureTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var repository: AppRepository

    private val uidA = "user_alpha_123456"
    private val uidB = "user_beta_789012"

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
    fun bookingLinkUtils_sanitizesSlugAndComputesPiiFreeFutureBusySlots() {
        assertEquals("estudio-julia-nails", BookingLinkUtils.sanitizeSlug("  Estúdio Júlia & Nails!! "))
        assertTrue(BookingLinkUtils.isValidSlug("estudio-julia-nails"))
        assertFalse(BookingLinkUtils.isValidSlug("abc"))
        assertFalse(BookingLinkUtils.isValidSlug("-invalido-"))

        val defaultSlug = BookingLinkUtils.generateDefaultSlug("Salão da Becca", uidA)
        assertTrue(BookingLinkUtils.isValidSlug(defaultSlug))
        assertTrue(defaultSlug.contains("salao-da-becca"))

        val today = LocalDate.of(2026, 11, 20)
        val appts = listOf(
            Appointment(
                id = "a_past",
                clientId = "c1",
                service = "Manicure",
                date = "2026-11-19",
                time = "10:00",
                duration = 45,
                clientNameSnapshot = "Sigiloso Passado"
            ),
            Appointment(
                id = "a_cancel",
                clientId = "c1",
                service = "Manicure",
                date = "2026-11-21",
                time = "11:00",
                duration = 60,
                status = Appointment.STATUS_CANCELLED
            ),
            Appointment(
                id = "a_valid",
                clientId = "c2",
                service = "Alongamento",
                date = "2026-11-22",
                time = "14:00",
                duration = 90,
                status = Appointment.STATUS_SCHEDULED,
                clientNameSnapshot = "Nome Privado Cliente"
            )
        )
        val blocks = listOf(
            BlockedTime(
                id = "b_valid",
                date = "2026-11-21",
                startTime = "12:00",
                endTime = "13:30",
                reason = "Almoço Privado"
            )
        )

        val busy = BookingLinkUtils.computeFutureBusySlots(
            appointments = appts,
            blockedTimes = blocks,
            startDate = today,
            maxDaysAhead = 15
        )
        assertEquals(2, busy.size)
        assertEquals("2026-11-21", busy[0].date)
        assertEquals("12:00", busy[0].startTime)
        assertEquals(90, busy[0].durationMinutes)
        assertEquals("2026-11-22", busy[1].date)
        assertEquals("14:00", busy[1].startTime)
        assertEquals(90, busy[1].durationMinutes)

        val defaultUrl = BookingLinkUtils.buildBookingUrl("studio-julia")
        assertEquals("https://marqeiagendamento.vercel.app/?p=studio-julia", defaultUrl)

        val url = BookingLinkUtils.buildBookingUrl("studio-julia", "marqei.web.app/")
        assertEquals("https://marqei.web.app/?p=studio-julia", url)
    }

    @Test
    fun repository_defaultsDisabled_configuresAndRotatesSlug_preservesClientVisitCount() = runBlocking {
        repository.setActiveUser(uidA)

        // Disabled by default
        val initialSettings = repository.getSettingsSync()
        assertFalse(initialSettings.onlineBookingEnabled)
        assertEquals("", initialSettings.bookingSlug)

        // Enable with clean config
        val saveRes = repository.saveOnlineBookingConfig(
            enabled = true,
            requestedSlug = "studio-becca",
            workingDays = listOf(1, 2, 3, 4, 5),
            startHour = "09:00",
            endHour = "18:00",
            slotStepMinutes = 30,
            minAdvanceHours = 2,
            maxDaysAhead = 30,
            baseUrl = ""
        )
        assertTrue(saveRes.isSuccess)
        val enabledSettings = repository.getSettingsSync()
        assertTrue(enabledSettings.onlineBookingEnabled)
        assertEquals("studio-becca", enabledSettings.bookingSlug)

        // Disable preserves slug and existing settings cleanly
        val disableRes = repository.saveOnlineBookingConfig(
            enabled = false,
            requestedSlug = enabledSettings.bookingSlug,
            workingDays = listOf(1, 2, 3, 4, 5),
            startHour = "09:00",
            endHour = "18:00",
            slotStepMinutes = 30,
            minAdvanceHours = 2,
            maxDaysAhead = 30,
            baseUrl = ""
        )
        assertTrue(disableRes.isSuccess)
        assertFalse(repository.getSettingsSync().onlineBookingEnabled)
        assertEquals("studio-becca", repository.getSettingsSync().bookingSlug)

        // Rotate generates distinct valid slug
        val rotated = repository.rotateBookingSlug().getOrThrow()
        assertTrue(BookingLinkUtils.isValidSlug(rotated.bookingSlug))
        assertTrue(rotated.bookingSlug != "studio-becca")
    }

    @Test
    fun repository_approveRejectAndConflictFlow_linksClientSafelyAndNeverCountsScheduledAsCompleted() = runBlocking {
        repository.setActiveUser(uidA)

        val existingClient = Client(
            id = "cli-existing",
            name = "Ana Beatriz",
            phone = "11988887777",
            ownerUid = uidA
        )
        repository.insertClient(existingClient)

        val service = ServiceItem(
            id = "srv-manicure",
            name = "Manicure Completa",
            price = 55.0,
            durationMinutes = 45,
            ownerUid = uidA
        )
        repository.insertService(service)

        // Request 1 matches existing client by normalized phone ((11) 98888-7777 -> 11988887777)
        val req1 = OnlineBookingRequest(
            id = "req-1",
            slug = "studio-a",
            ownerUid = uidA,
            clientName = "Ana B.",
            clientPhone = "+55 (11) 98888-7777",
            serviceId = service.id,
            serviceName = service.name,
            servicePrice = service.price,
            durationMinutes = 45,
            date = "2026-12-10",
            time = "14:00",
            notes = "Prefere esmalte claro"
        )
        repository.insertOnlineBookingRequest(req1)

        // Request 2 overlaps Request 1
        val req2Conflict = OnlineBookingRequest(
            id = "req-2",
            slug = "studio-a",
            ownerUid = uidA,
            clientName = "Carla Nova",
            clientPhone = "(11) 97777-6666",
            serviceId = service.id,
            serviceName = service.name,
            servicePrice = service.price,
            durationMinutes = 45,
            date = "2026-12-10",
            time = "14:30"
        )
        repository.insertOnlineBookingRequest(req2Conflict)

        // Request 3 is from a brand-new client at a free slot
        val req3NewClient = OnlineBookingRequest(
            id = "req-3",
            slug = "studio-a",
            ownerUid = uidA,
            clientName = "Fernanda Souza",
            clientPhone = "(21) 96666-5555",
            serviceId = service.id,
            serviceName = service.name,
            servicePrice = service.price,
            durationMinutes = 45,
            date = "2026-12-10",
            time = "16:00"
        )
        repository.insertOnlineBookingRequest(req3NewClient)

        // Approve Request 1 -> reuses existingClient, creates STATUS_SCHEDULED appointment
        val res1 = repository.approveBookingRequest("req-1")
        assertTrue(res1.success)
        assertFalse(res1.createdNewClient)
        assertEquals(existingClient.id, res1.appointment?.clientId)
        assertEquals(Appointment.STATUS_SCHEDULED, res1.appointment?.status)

        // Crucial MARQEI invariant: scheduled appointment counts as 0 finalized attendances!
        val apptsA = repository.appointments.first()
        val statsAna = ClientVisitUtils.calculateClientProfileStats(existingClient.id, apptsA)
        assertEquals(0, statsAna.finalizedCount)
        assertEquals(Client.TYPE_NEW, ClientVisitUtils.resolveClientClassificationType(existingClient.id, apptsA))

        // Trying to approve Request 2 MUST fail due to conflict at 14:00-14:45 vs 14:30-15:15
        val res2 = repository.approveBookingRequest("req-2")
        assertFalse(res2.success)
        assertTrue(res2.message.contains("Ana Beatriz"))

        // Reject Request 2 cleanly
        assertTrue(repository.rejectBookingRequest("req-2", "Horário já ocupado"))
        val updatedReq2 = repository.onlineBookingRequests.first().find { it.id == "req-2" }
        assertEquals(OnlineBookingRequest.STATUS_REJECTED, updatedReq2?.status)
        assertEquals("Horário já ocupado", updatedReq2?.rejectionReason)

        // Approve Request 3 -> creates new real client + appointment
        val res3 = repository.approveBookingRequest("req-3")
        assertTrue(res3.success)
        assertTrue(res3.createdNewClient)

        // Pending count should now be 0
        assertTrue(repository.pendingBookingRequests.first().isEmpty())

        // Strict account isolation: Account B sees 0 requests from Account A
        repository.setActiveUser(uidB)
        assertTrue(repository.onlineBookingRequests.first().isEmpty())
    }

    @Test
    fun backupRestore_preservesOnlineBookingSettingsAndRequestsSafely() = runBlocking {
        repository.setActiveUser(uidA)
        repository.saveOnlineBookingConfig(
            enabled = true,
            requestedSlug = "studio-backup",
            workingDays = listOf(2, 4, 6),
            startHour = "10:00",
            endHour = "17:00",
            slotStepMinutes = 45,
            minAdvanceHours = 4,
            maxDaysAhead = 15,
            baseUrl = "https://agende.meusalao.com"
        )
        repository.insertOnlineBookingRequest(
            OnlineBookingRequest(
                id = "req-backup",
                slug = "studio-backup",
                ownerUid = uidA,
                clientName = "Juliana Backup",
                clientPhone = "11955554444",
                serviceId = "s1",
                serviceName = "Escova",
                servicePrice = 80.0,
                durationMinutes = 45,
                date = "2026-12-15",
                time = "10:00"
            )
        )

        val backupJson = repository.exportFullBackupJson()
        repository.wipeAllData(uidA)
        assertFalse(repository.getSettingsSync().onlineBookingEnabled)
        assertTrue(repository.onlineBookingRequests.first().isEmpty())

        val restore = repository.restoreFullBackupJson(backupJson, replaceAll = true)
        assertTrue(restore.success)
        val restoredSettings = repository.getSettingsSync()
        assertTrue(restoredSettings.onlineBookingEnabled)
        assertEquals("studio-backup", restoredSettings.bookingSlug)
        assertEquals("https://agende.meusalao.com", restoredSettings.bookingBaseUrl)
        assertEquals(1, repository.onlineBookingRequests.first().size)
    }

    @Test
    fun roomMigration6To7_preservesExistingV6DataAndInitializesDefaults() {
        val dbName = "migration_6_to_7_test.db"
        context.deleteDatabase(dbName)

        // 1. Create a v6 schema database with pre-existing app_settings & clients row
        val v6Helper = object : SQLiteOpenHelper(context, dbName, null, 6) {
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
                    "INSERT INTO `app_settings` VALUES (1, 'Salão Migrado', 'Subtítulo V6', 1, 30, 1, 1, 1, 1, 1, 1, '', 500, '$uidA')"
                )
                sqDb.execSQL(
                    "INSERT INTO `clients` VALUES ('c-v6', 'Cliente V6 Preservada', '11912345678', 'novo', '', NULL, NULL, NULL, 100, '$uidA', 0, NULL, 100)"
                )
            }

            override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }
        v6Helper.writableDatabase.close()
        v6Helper.close()

        // 2. Open via Room with MIGRATION_6_7
        val migratedDb = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(*AppDatabase.ALL_MIGRATIONS)
            .allowMainThreadQueries()
            .build()

        runBlocking {
            val dao = migratedDb.appDao()
            val settings = dao.getSettingsSync(uidA)
            assertNotNull(settings)
            assertEquals("Salão Migrado", settings?.businessName)
            assertFalse(settings!!.onlineBookingEnabled)
            assertEquals("1,2,3,4,5,6", settings.bookingWorkingDays)

            val clients = dao.getAllClientsSync(uidA)
            assertEquals(1, clients.size)
            assertEquals("Cliente V6 Preservada", clients[0].name)
            assertTrue(dao.getAllOnlineBookingRequestsSync(uidA).isEmpty())
        }

        migratedDb.close()
        context.deleteDatabase(dbName)
    }

    @Test
    fun ui_bookingLinkSheet_and_onlineBookingRequestsSheet_renderAndTriggerActions() {
        var savedEnabled: Boolean? = null
        var approvedId: String? = null
        var rejectedPair: Pair<String, String?>? = null

        val pendingReq = OnlineBookingRequest(
            id = "req-ui-1",
            slug = "studio-ui",
            ownerUid = uidA,
            clientName = "Mariana Silva",
            clientPhone = "(11) 99999-1234",
            serviceId = "s1",
            serviceName = "Manicure + Pedicure",
            servicePrice = 85.0,
            durationMinutes = 60,
            date = "2026-12-22",
            time = "10:00",
            notes = "Chegar 5 min antes"
        )

        composeRule.setContent {
            MyApplicationTheme {
                BookingLinkSheet(
                    settings = AppSettings(businessName = "Studio UI", ownerUid = uidA, onlineBookingEnabled = false),
                    userUid = uidA,
                    servicesCount = 2,
                    pendingRequestsCount = 1,
                    onDismiss = {},
                    onOpenRequests = {},
                    onSaveConfig = { enabled, _, _, _, _, _, _, _, _, _ ->
                        savedEnabled = enabled
                    },
                    onRotateSlug = {}
                )
            }
        }

        composeRule.onNodeWithTag("booking_link_sheet").assertIsDisplayed()
        composeRule.onNodeWithText("Link público desativado").assertIsDisplayed()
        composeRule.onNodeWithTag("booking_link_toggle").performScrollTo().performClick()
        composeRule.onNodeWithText("Link público ativado").assertIsDisplayed()
        composeRule.onNodeWithTag("booking_save_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(true, savedEnabled)
    }

    @Test
    fun ui_onlineBookingRequestsSheet_displaysPendingConflictAndActions() {
        var approvedId: String? = null

        val pendingReq = OnlineBookingRequest(
            id = "req-free",
            slug = "studio-ui",
            ownerUid = uidA,
            clientName = "Beatriz Livre",
            clientPhone = "(11) 98888-0001",
            serviceId = "s1",
            serviceName = "Escova",
            servicePrice = 70.0,
            durationMinutes = 45,
            date = "2026-12-22",
            time = "11:00"
        )

        val conflictReq = OnlineBookingRequest(
            id = "req-busy",
            slug = "studio-ui",
            ownerUid = uidA,
            clientName = "Camila Conflito",
            clientPhone = "(11) 98888-0002",
            serviceId = "s1",
            serviceName = "Escova",
            servicePrice = 70.0,
            durationMinutes = 45,
            date = "2026-12-22",
            time = "14:00"
        )

        composeRule.setContent {
            MyApplicationTheme {
                OnlineBookingRequestsSheet(
                    requests = listOf(pendingReq, conflictReq),
                    businessName = "Studio UI",
                    onlineBookingEnabled = true,
                    onDismiss = {},
                    onOpenLinkSettings = {},
                    onCheckConflict = { _, time, _, _ ->
                        if (time == "14:00") "Já existe agendamento de Outra Cliente às 14:00" else null
                    },
                    onApproveRequest = { approvedId = it },
                    onRejectRequest = { _, _ -> }
                )
            }
        }

        composeRule.onNodeWithTag("online_booking_requests_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("booking_request_card_req-free").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("booking_request_conflict_req-busy").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("approve_request_button_req-free").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals("req-free", approvedId)
    }

    @Test
    fun bookingLinkUtils_pendingRequestsBlockSlotsScopedByProfessional() {
        val today = LocalDate.of(2026, 12, 1)
        val pendingBruno = OnlineBookingRequest(
            id = "req-bruno-9h",
            ownerUid = uidA,
            date = "2026-12-02",
            time = "09:00",
            durationMinutes = 60,
            status = OnlineBookingRequest.STATUS_PENDING,
            professionalId = "prof-bruno",
            professionalName = "Bruno",
            serviceName = "Corte + Barba"
        )
        val approvedAlreadyInAppts = OnlineBookingRequest(
            id = "req-approved",
            ownerUid = uidA,
            date = "2026-12-02",
            time = "11:00",
            durationMinutes = 30,
            status = OnlineBookingRequest.STATUS_APPROVED,
            professionalId = "prof-bruno"
        )
        val rejected = OnlineBookingRequest(
            id = "req-rejected",
            ownerUid = uidA,
            date = "2026-12-02",
            time = "13:00",
            durationMinutes = 30,
            status = OnlineBookingRequest.STATUS_REJECTED,
            professionalId = "prof-bruno"
        )

        val slots = BookingLinkUtils.computeFutureBusySlots(
            appointments = emptyList(),
            blockedTimes = emptyList(),
            startDate = today,
            maxDaysAhead = 15,
            pendingRequests = listOf(pendingBruno, approvedAlreadyInAppts, rejected)
        )

        assertEquals(1, slots.size)
        assertEquals("2026-12-02", slots[0].date)
        assertEquals("09:00", slots[0].startTime)
        assertEquals(60, slots[0].durationMinutes)
        assertEquals("prof-bruno", slots[0].professionalId)
    }

    @Test
    fun repository_approveMultiServiceRequest_itemizesAppointmentAndEnforcesCombinedConflict() = runBlocking {
        repository.setActiveUser(uidA)

        val profBruno = Professional(
            id = "prof-bruno",
            name = "Bruno",
            specialty = "Cabeleireiro",
            commissionPercent = 40.0,
            active = true,
            availableOnline = true,
            ownerUid = uidA
        )
        repository.insertProfessional(profBruno)

        val srvCorte = ServiceItem(id = "srv-corte", name = "Corte", price = 50.0, durationMinutes = 30, ownerUid = uidA)
        val srvBarba = ServiceItem(id = "srv-barba", name = "Barba", price = 35.0, durationMinutes = 30, ownerUid = uidA)
        val srvSobr = ServiceItem(id = "srv-sobr", name = "Sobrancelha", price = 20.0, durationMinutes = 15, ownerUid = uidA)
        repository.insertService(srvCorte)
        repository.insertService(srvBarba)
        repository.insertService(srvSobr)

        // Existing appointment for Bruno at 10:00 (30 min) -> so a 75 min multi-service starting at 09:00 (09:00-10:15) MUST conflict!
        val blockerClient = Client(id = "cli-blocker", name = "Lucas 10h", phone = "11911112222", ownerUid = uidA)
        repository.insertClient(blockerClient)
        repository.insertAppointment(
            Appointment(
                id = "appt-10h",
                clientId = blockerClient.id,
                service = "Corte",
                date = "2026-12-18",
                time = "10:00",
                duration = 30,
                value = 50.0,
                ownerUid = uidA,
                professionalId = profBruno.id,
                professionalNameSnapshot = profBruno.name
            )
        )

        val multiEntries = listOf(
            AppointmentServiceEntry(serviceId = "srv-corte", name = "Corte", price = 50.0, durationMinutes = 30),
            AppointmentServiceEntry(serviceId = "srv-barba", name = "Barba", price = 35.0, durationMinutes = 30),
            AppointmentServiceEntry(serviceId = "srv-sobr", name = "Sobrancelha", price = 20.0, durationMinutes = 15)
        )

        val conflictReq = OnlineBookingRequest(
            id = "req-multi-conflict",
            slug = "barbearia-bruno",
            ownerUid = uidA,
            clientName = "Pedro Conflito",
            clientPhone = "11933334444",
            serviceId = "srv-corte,srv-barba,srv-sobr",
            serviceName = "Corte + Barba + Sobrancelha",
            servicePrice = 105.0,
            durationMinutes = 75,
            date = "2026-12-18",
            time = "09:00",
            professionalId = profBruno.id,
            professionalName = profBruno.name,
            servicesJson = Appointment.encodeServices(multiEntries)
        )
        repository.insertOnlineBookingRequest(conflictReq)

        val conflictRes = repository.approveBookingRequest(conflictReq.id)
        assertFalse(conflictRes.success)

        // Same multi-service package at 11:00 succeeds and stores all 3 services itemized in Appointment.servicesJson
        val freeReq = conflictReq.copy(
            id = "req-multi-ok",
            clientName = "Marcos Livre",
            clientPhone = "11944445555",
            time = "11:00"
        )
        repository.insertOnlineBookingRequest(freeReq)

        val okRes = repository.approveBookingRequest(freeReq.id)
        assertTrue(okRes.success)
        val appt = okRes.appointment
        assertNotNull(appt)
        assertEquals("Corte + Barba + Sobrancelha", appt!!.service)
        assertEquals(75, appt.duration)
        assertEquals(105.0, appt.value, 0.001)
        assertEquals(profBruno.id, appt.professionalId)

        val itemized = appt.resolvedServices()
        assertEquals(3, itemized.size)
        assertEquals("Corte", itemized[0].name)
        assertEquals("Barba", itemized[1].name)
        assertEquals("Sobrancelha", itemized[2].name)
        assertEquals(20.0, itemized[2].price, 0.001)
    }

    @Test
    fun roomMigration9To10_preservesExistingDataAndAddsServicesJson() {
        val dbName = "migration_9_to_10_test.db"
        context.deleteDatabase(dbName)

        val v9Helper = object : SQLiteOpenHelper(context, dbName, null, 9) {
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
                        `professionalId` TEXT, `professionalNameSnapshot` TEXT NOT NULL DEFAULT '',
                        `commissionPercent` REAL,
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
                        `ownerUid` TEXT NOT NULL DEFAULT '', `onlineBookingEnabled` INTEGER NOT NULL DEFAULT 0,
                        `bookingSlug` TEXT NOT NULL DEFAULT '', `bookingWorkingDays` TEXT NOT NULL DEFAULT '1,2,3,4,5,6',
                        `bookingStartHour` TEXT NOT NULL DEFAULT '08:00', `bookingEndHour` TEXT NOT NULL DEFAULT '19:00',
                        `bookingSlotStepMinutes` INTEGER NOT NULL DEFAULT 30, `bookingMinAdvanceHours` INTEGER NOT NULL DEFAULT 2,
                        `bookingMaxDaysAhead` INTEGER NOT NULL DEFAULT 30, `bookingBaseUrl` TEXT NOT NULL DEFAULT '',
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
                    """
                    CREATE TABLE `professionals` (
                        `id` TEXT NOT NULL, `name` TEXT NOT NULL, `specialty` TEXT NOT NULL,
                        `phone` TEXT NOT NULL, `email` TEXT NOT NULL DEFAULT '', `colorHex` TEXT NOT NULL,
                        `commissionPercent` REAL NOT NULL, `active` INTEGER NOT NULL,
                        `availableOnline` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL, `ownerUid` TEXT NOT NULL DEFAULT '',
                        PRIMARY KEY(`ownerUid`, `id`)
                    )
                    """.trimIndent()
                )
                sqDb.execSQL(
                    """
                    CREATE TABLE `online_booking_requests` (
                        `id` TEXT NOT NULL, `slug` TEXT NOT NULL, `ownerUid` TEXT NOT NULL DEFAULT '',
                        `clientName` TEXT NOT NULL, `clientPhone` TEXT NOT NULL, `serviceId` TEXT NOT NULL,
                        `serviceName` TEXT NOT NULL, `servicePrice` REAL NOT NULL, `durationMinutes` INTEGER NOT NULL,
                        `date` TEXT NOT NULL, `time` TEXT NOT NULL, `notes` TEXT NOT NULL,
                        `status` TEXT NOT NULL, `appointmentId` TEXT, `clientId` TEXT,
                        `rejectionReason` TEXT, `source` TEXT NOT NULL, `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL, `professionalId` TEXT, `professionalName` TEXT NOT NULL DEFAULT '',
                        PRIMARY KEY(`ownerUid`, `id`)
                    )
                    """.trimIndent()
                )

                sqDb.execSQL(
                    "INSERT INTO `clients` VALUES ('cli-karol', 'Karol Legacy', '11999990000', 'vip', '', NULL, NULL, NULL, 100, '$uidA', 0, NULL, 100)"
                )
                sqDb.execSQL(
                    "INSERT INTO `professionals` VALUES ('prof-bruno', 'Bruno', 'Corte', '11988880000', 'bruno@salao.com', '#FF6B00', 40.0, 1, 1, 100, 100, '$uidA')"
                )
                sqDb.execSQL(
                    "INSERT INTO `online_booking_requests` VALUES ('req-v9', 'studio-karol', '$uidA', 'Julia V9', '11977776666', 's1', 'Escova', 60.0, 40, '2026-12-20', '15:00', '', 'pendente', NULL, NULL, NULL, 'web_link', 100, 100, 'prof-bruno', 'Bruno')"
                )
            }

            override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }
        v9Helper.writableDatabase.close()
        v9Helper.close()

        val migratedDb = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(*AppDatabase.ALL_MIGRATIONS)
            .allowMainThreadQueries()
            .build()

        runBlocking {
            val dao = migratedDb.appDao()
            val clients = dao.getAllClientsSync(uidA)
            assertEquals(1, clients.size)
            assertEquals("Karol Legacy", clients[0].name)

            val profs = dao.getAllProfessionalsSync(uidA)
            assertEquals(1, profs.size)
            assertEquals("bruno@salao.com", profs[0].email)

            val req = dao.getOnlineBookingRequestById("req-v9", uidA)
            assertNotNull(req)
            assertEquals("", req!!.servicesJson)
            assertEquals(1, req.resolvedServices().size)
            assertEquals("Escova", req.resolvedServices()[0].name)
        }

        migratedDb.close()
        context.deleteDatabase(dbName)
    }

    @Test
    fun ui_onlineBookingRequestsSheet_displaysMultipleServicesItemized() {
        val multiEntries = listOf(
            AppointmentServiceEntry(serviceId = "s1", name = "Corte Masculino", price = 45.0, durationMinutes = 30),
            AppointmentServiceEntry(serviceId = "s2", name = "Barba", price = 30.0, durationMinutes = 20)
        )
        val multiReq = OnlineBookingRequest(
            id = "req-ui-multi",
            slug = "studio-ui",
            ownerUid = uidA,
            clientName = "Gabriel Multi",
            clientPhone = "(11) 98888-1234",
            serviceId = "s1,s2",
            serviceName = "Corte Masculino + Barba",
            servicePrice = 75.0,
            durationMinutes = 50,
            date = "2026-12-22",
            time = "09:00",
            professionalId = "prof-bruno",
            professionalName = "Bruno",
            servicesJson = Appointment.encodeServices(multiEntries)
        )

        composeRule.setContent {
            MyApplicationTheme {
                OnlineBookingRequestsSheet(
                    requests = listOf(multiReq),
                    businessName = "Studio UI",
                    onlineBookingEnabled = true,
                    onDismiss = {},
                    onOpenLinkSettings = {},
                    onCheckConflict = { _, _, _, _ -> null },
                    onApproveRequest = {},
                    onRejectRequest = { _, _ -> }
                )
            }
        }

        composeRule.onNodeWithTag("request_services_list_req-ui-multi").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("2 serviços selecionados").assertIsDisplayed()
        composeRule.onNodeWithText("• Corte Masculino").assertIsDisplayed()
        composeRule.onNodeWithText("• Barba").assertIsDisplayed()
    }

    @Test
    fun bookingLinkUtils_fullDayBlockNotTruncated_and_inactiveProfAndCancelledApprovedRequestHandledCleanly() {
        val today = LocalDate.of(2026, 12, 1)
        val activeProf = Professional(
            id = "prof-active",
            name = "Karol",
            active = true,
            availableOnline = true,
            ownerUid = uidA
        )
        val inactiveProf = Professional(
            id = "prof-inactive",
            name = "Antiga",
            active = false,
            availableOnline = false,
            ownerUid = uidA
        )

        val fullDayBlock = BlockedTime(
            id = "block-full-day",
            date = "2026-12-03",
            startTime = "00:00",
            endTime = "23:59",
            reason = "Feriado",
            ownerUid = uidA
        )

        val cancelledFromReq = Appointment(
            id = "appt-from-req-cancelled",
            clientId = "c1",
            service = "Manicure",
            date = "2026-12-02",
            time = "14:00",
            duration = 60,
            status = Appointment.STATUS_CANCELLED,
            professionalId = activeProf.id,
            ownerUid = uidA
        )

        // Edge case: stale request still shows pendente even though its linked appointment exists and was cancelled
        val stalePendingReqLinkedToCancelled = OnlineBookingRequest(
            id = "req-stale-linked",
            ownerUid = uidA,
            date = "2026-12-02",
            time = "14:00",
            durationMinutes = 60,
            status = OnlineBookingRequest.STATUS_PENDING,
            appointmentId = cancelledFromReq.id,
            professionalId = activeProf.id
        )

        val orphanProfAppt = Appointment(
            id = "appt-orphan-prof",
            clientId = "c2",
            service = "Pedicure",
            date = "2026-12-04",
            time = "15:00",
            duration = 45,
            status = Appointment.STATUS_SCHEDULED,
            professionalId = inactiveProf.id,
            ownerUid = uidA
        )

        val slots = BookingLinkUtils.computeFutureBusySlots(
            appointments = listOf(cancelledFromReq, orphanProfAppt),
            blockedTimes = listOf(fullDayBlock),
            startDate = today,
            maxDaysAhead = 10,
            pendingRequests = listOf(stalePendingReqLinkedToCancelled),
            activeProfessionals = listOf(activeProf)
        )

        // Cancelled appointment + its linked request MUST leave 2026-12-02 14:00 completely FREE!
        assertFalse(slots.any { it.date == "2026-12-02" && it.startTime == "14:00" })

        // Full day block must cover 1439 minutes (not capped at 720)
        val blockSlot = slots.firstOrNull { it.date == "2026-12-03" }
        assertNotNull(blockSlot)
        assertEquals(1439, blockSlot!!.durationMinutes)

        // Deleted/inactive professional's active appointment must become studio-wide ("")
        val orphanSlot = slots.firstOrNull { it.date == "2026-12-04" }
        assertNotNull(orphanSlot)
        assertEquals("", orphanSlot!!.professionalId)
    }

    @Test
    fun repository_approveThenCancelOnlineRequest_freesSlotAndRebookingSucceeds() = runBlocking {
        repository.setActiveUser(uidA)

        val service = ServiceItem(
            id = "srv-alongamento",
            name = "Alongamento em gel",
            price = 145.0,
            durationMinutes = 60,
            ownerUid = uidA
        )
        repository.insertService(service)

        val req1 = OnlineBookingRequest(
            id = "req-approve-cancel",
            slug = "karol-unhas",
            ownerUid = uidA,
            clientName = "Maria Clara",
            clientPhone = "(11) 98888-1111",
            serviceId = service.id,
            serviceName = service.name,
            servicePrice = service.price,
            durationMinutes = 60,
            date = "2026-12-28",
            time = "14:00"
        )
        repository.insertOnlineBookingRequest(req1)

        val approveRes = repository.approveBookingRequest(req1.id)
        assertTrue(approveRes.success)
        val createdApptId = approveRes.appointment!!.id

        // While scheduled, 14:00 is blocked on busySlots
        val busyAfterApprove = BookingLinkUtils.computeFutureBusySlots(
            appointments = repository.appointments.first(),
            blockedTimes = emptyList(),
            startDate = LocalDate.of(2026, 12, 20),
            maxDaysAhead = 15,
            pendingRequests = repository.onlineBookingRequests.first().filter { it.isPending }
        )
        assertEquals(1, busyAfterApprove.size)
        assertEquals("14:00", busyAfterApprove[0].startTime)

        // Cancel the approved appointment -> 14:00 MUST become free again!
        repository.cancelAppointment(createdApptId)

        val busyAfterCancel = BookingLinkUtils.computeFutureBusySlots(
            appointments = repository.appointments.first(),
            blockedTimes = emptyList(),
            startDate = LocalDate.of(2026, 12, 20),
            maxDaysAhead = 15,
            pendingRequests = repository.onlineBookingRequests.first().filter { it.isPending }
        )
        assertTrue(busyAfterCancel.isEmpty())

        // Re-approving a new request at the exact same slot 14:00 must succeed without conflict
        val req2 = req1.copy(id = "req-rebook", clientName = "Paula Reagendamento")
        repository.insertOnlineBookingRequest(req2)
        val rebookRes = repository.approveBookingRequest(req2.id)
        assertTrue(rebookRes.success)
    }
}
