package com.example

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.model.AppSettings
import com.example.data.model.Appointment
import com.example.data.model.BlockedTime
import com.example.data.model.Client
import com.example.data.model.FullBackupData
import com.example.data.model.Professional
import com.example.data.model.StaffWorkspaceLink
import com.example.data.model.UserSubscription
import com.example.data.repository.AppRepository
import com.example.ui.dialogs.EquipeSheet
import com.example.ui.dialogs.ProfessionalDialog
import com.example.ui.screens.BlockedAccessScreen
import com.example.ui.screens.StaffModeScreen
import com.example.ui.screens.StaffTab
import com.example.ui.theme.MyApplicationTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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
class StaffWorkspaceAndLoginTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var repository: AppRepository

    private val uidKarol = "uid_karol_preserved_001"
    private val uidSalonOwner = "uid_salon_business_002"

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
    fun roomMigration8To9_preservesExistingAccountDataAndAddsEmailColumn(): Unit = runBlocking {
        val dbName = "migration_8_to_9_test.db"
        context.deleteDatabase(dbName)

        val v8Helper = object : SQLiteOpenHelper(context, dbName, null, 8) {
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
                        `professionalId` TEXT, `professionalName` TEXT NOT NULL DEFAULT '',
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
                        `phone` TEXT NOT NULL, `colorHex` TEXT NOT NULL, `commissionPercent` REAL NOT NULL,
                        `active` INTEGER NOT NULL, `availableOnline` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL,
                        `ownerUid` TEXT NOT NULL DEFAULT '',
                        PRIMARY KEY(`ownerUid`, `id`)
                    )
                    """.trimIndent()
                )

                // Pre-existing Karol individual data
                sqDb.execSQL(
                    "INSERT INTO `clients` VALUES ('c-karol-v8', 'Juliana Fiel', '11988887777', 'fiel', '', NULL, NULL, NULL, 1000, '$uidKarol', 0, NULL, 1000)"
                )
                sqDb.execSQL(
                    "INSERT INTO `appointments` VALUES ('a-karol-v8', 'c-karol-v8', 'Design de Sobrancelha', '2026-12-01', '15:00', 45, 85.0, 85.0, 'concluido', 'pago', '', NULL, NULL, NULL, 1000, '$uidKarol', '', 'Juliana Fiel', 1000, NULL, '', NULL)"
                )
                // Pre-existing Business salon team member (before email existed)
                sqDb.execSQL(
                    "INSERT INTO `professionals` VALUES ('p-camila-v8', 'Camila Souza', 'Unhas', '11977776666', '#0284C7', 40.0, 1, 1, 1000, 1000, '$uidSalonOwner')"
                )
            }

            override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }
        v8Helper.writableDatabase.close()
        v8Helper.close()

        val migratedDb = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(*AppDatabase.ALL_MIGRATIONS)
            .allowMainThreadQueries()
            .build()

        val dao = migratedDb.appDao()
        val karolClients = dao.getAllClientsSync(uidKarol)
        assertEquals(1, karolClients.size)
        assertEquals("Juliana Fiel", karolClients[0].name)

        val karolAppts = dao.getAllAppointmentsSync(uidKarol)
        assertEquals(1, karolAppts.size)
        assertEquals(85.0, karolAppts[0].value, 0.01)

        val salonProfs = dao.getAllProfessionalsSync(uidSalonOwner)
        assertEquals(1, salonProfs.size)
        assertEquals("Camila Souza", salonProfs[0].name)
        assertEquals("", salonProfs[0].email)

        dao.insertProfessional(salonProfs[0].copy(email = "camila@gmail.com"))
        assertEquals("camila@gmail.com", dao.getProfessionalById("p-camila-v8", uidSalonOwner)?.email)

        migratedDb.close()
        context.deleteDatabase(dbName)
    }

    @Test
    fun fullBackupData_roundTripPreservesEmailAndDecodesLegacyJsonWithoutEmail(): Unit = runBlocking {
        repository.setActiveUser(uidSalonOwner)
        repository.saveProfessional(
            Professional(
                id = "prof-bkp-email",
                name = "Larissa",
                specialty = "Cabelos",
                email = "  Larissa.Equipe@Gmail.COM ",
                commissionPercent = 45.0,
                ownerUid = uidSalonOwner
            )
        )

        val jsonText = repository.exportFullBackupJson()
        repository.wipeAllData(uidSalonOwner)
        val result = repository.restoreFullBackupJson(jsonText, replaceAll = true)
        assertTrue(result.success)

        val restored = repository.professionals.first()
        assertEquals(1, restored.size)
        assertEquals("larissa.equipe@gmail.com", restored[0].email)

        // Legacy JSON missing "email" field must decode cleanly with default ""
        val legacyJson = """
            {
              "version": 1,
              "professionals": [
                {
                  "id": "legacy-p1",
                  "name": "Prof Legada",
                  "specialty": "Depilação",
                  "phone": "",
                  "colorHex": "#FF6B00",
                  "commissionPercent": 30.0,
                  "active": true,
                  "availableOnline": true
                }
              ]
            }
        """.trimIndent()
        val parser = Json { ignoreUnknownKeys = true; coerceInputValues = true }
        val decodedLegacy = parser.decodeFromString<FullBackupData>(legacyJson)
        assertEquals(1, decodedLegacy.professionals.size)
        assertEquals("", decodedLegacy.professionals[0].email)
    }

    @Test
    fun repository_normalizesProfessionalEmailAndBlocksDuplicatesWhileAllowingBlanks(): Unit = runBlocking {
        repository.setActiveUser(uidSalonOwner)

        val prof1 = Professional(
            id = "p1",
            name = "Camila",
            email = "  Camila.Studio@Gmail.com ",
            commissionPercent = 40.0,
            ownerUid = uidSalonOwner
        )
        val prof2Blank = Professional(
            id = "p2",
            name = "Amanda",
            email = "",
            commissionPercent = 35.0,
            ownerUid = uidSalonOwner
        )
        val prof3Blank = Professional(
            id = "p3",
            name = "Bianca",
            email = "   ",
            commissionPercent = 30.0,
            ownerUid = uidSalonOwner
        )

        repository.saveProfessional(prof1)
        repository.saveProfessional(prof2Blank)
        repository.saveProfessional(prof3Blank)

        val saved = repository.professionals.first()
        assertEquals(3, saved.size)
        assertEquals("camila.studio@gmail.com", saved.first { it.id == "p1" }.email)
        assertEquals("", saved.first { it.id == "p3" }.email)

        // Duplicate detected for different professional ID, case-insensitive
        assertTrue(repository.hasDuplicateProfessionalEmail("CAMILA.STUDIO@GMAIL.COM", excludeProfessionalId = "p2"))
        assertTrue(repository.hasDuplicateProfessionalEmail("camila.studio@gmail.com", excludeProfessionalId = null))

        // Allowed when editing the same professional
        assertFalse(repository.hasDuplicateProfessionalEmail("camila.studio@gmail.com", excludeProfessionalId = "p1"))

        // Blank emails are always allowed for multiple team members
        assertFalse(repository.hasDuplicateProfessionalEmail("", excludeProfessionalId = "p2"))
    }

    @Test
    fun ui_staffModeScreen_showsOnlyOwnAgendaAndReadOnlyDetailWithoutOwnerControls() {
        val link = StaffWorkspaceLink(
            ownerUid = uidSalonOwner,
            professionalId = "p-camila",
            professionalName = "Camila",
            businessName = "Studio Bella",
            staffEmail = "camila@gmail.com",
            colorHex = "#0284C7",
            commissionPercent = 40.0
        )
        val todayIso = "2026-12-01"
        val appt = Appointment(
            id = "appt-camila-1",
            clientId = "c-hidden-1",
            clientNameSnapshot = "Mariana Cliente",
            service = "Escova Modelada",
            date = todayIso,
            time = "10:00",
            duration = 60,
            value = 120.0,
            status = Appointment.STATUS_SCHEDULED,
            notes = "Chegar 10 min antes",
            professionalId = "p-camila",
            professionalNameSnapshot = "Camila",
            commissionPercent = 40.0
        )
        var clickedAppt: Appointment? = null

        composeRule.setContent {
            MyApplicationTheme {
                StaffModeScreen(
                    activeWorkspace = link,
                    allWorkspaces = listOf(link),
                    appointments = listOf(appt),
                    blockedTimes = listOf(
                        BlockedTime(
                            id = "blk-1",
                            date = todayIso,
                            startTime = "12:00",
                            endTime = "13:00",
                            reason = "Almoço"
                        )
                    ),
                    settings = AppSettings(businessName = "Studio Bella"),
                    professional = Professional(
                        id = "p-camila",
                        name = "Camila",
                        email = "camila@gmail.com",
                        colorHex = "#0284C7",
                        commissionPercent = 40.0
                    ),
                    userEmail = "camila@gmail.com",
                    isSyncing = false,
                    currentTab = StaffTab.AGENDA,
                    agendaDate = todayIso,
                    commissionsPeriod = "all",
                    selectedAppointmentDetail = appt,
                    onTabSelected = {},
                    onAgendaDateChange = {},
                    onShiftAgendaDay = {},
                    onCommissionsPeriodChange = {},
                    onAppointmentClick = { clickedAppt = it },
                    onDismissAppointmentDetail = {},
                    onSelectWorkspace = {},
                    onExitToPersonalAccount = {},
                    onSignOut = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("staff_mode_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("staff_top_bar").assertIsDisplayed()
        composeRule.onNodeWithTag("staff_mode_badge").assertIsDisplayed()
        composeRule.onNodeWithTag("staff_nav_agenda").assertIsDisplayed()
        composeRule.onNodeWithTag("staff_nav_commissions").assertIsDisplayed()

        // No owner financial/client/create controls exist
        composeRule.onNodeWithTag("add_appointment_fab").assertDoesNotExist()
        composeRule.onNodeWithTag("agenda_prof_filter_row").assertDoesNotExist()
        composeRule.onAllNodesWithText("Financeiro").assertCountZero()
        composeRule.onAllNodesWithText("Clientes").assertCountZero()

        // Read-only detail sheet shows client display name & own commission without Edit/Delete
        composeRule.onNodeWithTag("staff_appointment_detail_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("staff_detail_commission_card").assertIsDisplayed()
        composeRule.onAllNodesWithText("Editar").assertCountZero()
        composeRule.onAllNodesWithText("Excluir").assertCountZero()
        assertNotNull(appt)
        clickedAppt?.let { assertEquals("appt-camila-1", it.id) }
    }

    @Test
    fun ui_staffModeScreen_commissionsTabCalculatesOnlyOwnFinalizedCommissions() {
        val currentMonthIso = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy-MM")) + "-10"
        val link = StaffWorkspaceLink(
            ownerUid = uidSalonOwner,
            professionalId = "p-camila",
            professionalName = "Camila",
            businessName = "Studio Bella",
            staffEmail = "camila@gmail.com",
            commissionPercent = 40.0
        )
        val appts = listOf(
            // 40% of 100 = 40
            Appointment(
                id = "done-1",
                clientId = "c1",
                clientNameSnapshot = "Ana",
                service = "Corte",
                date = currentMonthIso,
                time = "09:00",
                duration = 60,
                value = 100.0,
                status = Appointment.STATUS_COMPLETED,
                professionalId = "p-camila",
                commissionPercent = null
            ),
            // Override 50% of 200 = 100
            Appointment(
                id = "done-2",
                clientId = "c2",
                clientNameSnapshot = "Bia",
                service = "Mechas",
                date = currentMonthIso,
                time = "11:00",
                duration = 120,
                value = 200.0,
                status = Appointment.STATUS_COMPLETED,
                professionalId = "p-camila",
                commissionPercent = 50.0
            ),
            // Scheduled (ignored from commission total)
            Appointment(
                id = "sched-1",
                clientId = "c3",
                clientNameSnapshot = "Clara",
                service = "Escova",
                date = currentMonthIso,
                time = "15:00",
                duration = 60,
                value = 400.0,
                status = Appointment.STATUS_SCHEDULED,
                professionalId = "p-camila",
                commissionPercent = 40.0
            )
        )

        var selectedPeriod: String? = null
        var tappedAppt: Appointment? = null

        composeRule.setContent {
            MyApplicationTheme {
                StaffModeScreen(
                    activeWorkspace = link,
                    allWorkspaces = listOf(link),
                    appointments = appts,
                    blockedTimes = emptyList(),
                    settings = AppSettings(businessName = "Studio Bella"),
                    professional = Professional(
                        id = "p-camila",
                        name = "Camila",
                        email = "camila@gmail.com",
                        commissionPercent = 40.0
                    ),
                    userEmail = "camila@gmail.com",
                    isSyncing = false,
                    currentTab = StaffTab.COMISSOES,
                    agendaDate = currentMonthIso,
                    commissionsPeriod = "month",
                    selectedAppointmentDetail = null,
                    onTabSelected = {},
                    onAgendaDateChange = {},
                    onShiftAgendaDay = {},
                    onCommissionsPeriodChange = { selectedPeriod = it },
                    onAppointmentClick = { tappedAppt = it },
                    onDismissAppointmentDetail = {},
                    onSelectWorkspace = {},
                    onExitToPersonalAccount = {},
                    onSignOut = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("staff_commissions_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("staff_commissions_summary_card").assertIsDisplayed()
        composeRule.onNodeWithTag("staff_total_commission_text").assertTextContains("140,00", substring = true)

        composeRule.onNodeWithTag("staff_comm_period_all").performClick()
        composeRule.waitForIdle()
        assertEquals("all", selectedPeriod)

        composeRule.onNodeWithTag("staff_commission_row_done-2").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals("done-2", tappedAppt?.id)
    }

    @Test
    fun ui_blockedAccessScreen_showsStaffInviteAndEntersWorkspace() {
        val link = StaffWorkspaceLink(
            ownerUid = uidSalonOwner,
            professionalId = "p-camila",
            professionalName = "Camila",
            businessName = "Studio Bella",
            staffEmail = "camila@gmail.com",
            commissionPercent = 40.0
        )
        var enteredLink: StaffWorkspaceLink? = null

        composeRule.setContent {
            MyApplicationTheme {
                BlockedAccessScreen(
                    subscription = UserSubscription(status = "trial", planType = "trial", trialEndDate = 1L),
                    pixConfig = com.example.data.model.PixConfig(),
                    userEmail = "camila@gmail.com",
                    onReportPayment = {},
                    onRefreshAccess = {},
                    onSignOut = {},
                    staffWorkspaces = listOf(link),
                    onEnterStaffWorkspace = { enteredLink = it }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("blocked_staff_invites_card").assertIsDisplayed()
        composeRule.onNodeWithTag("blocked_enter_staff_${link.docId}").performClick()
        composeRule.waitForIdle()
        assertEquals(link.docId, enteredLink?.docId)
    }

    @Test
    fun ui_professionalDialog_savesNormalizedEmailAndValidatesInvalidEmail() {
        var savedEmail: String? = null

        composeRule.setContent {
            MyApplicationTheme {
                ProfessionalDialog(
                    professional = null,
                    onDismiss = {},
                    onSave = { _, _, _, _, _, _, _, _ -> },
                    onSaveWithEmail = { _, _, _, _, email, _, _, _, _ ->
                        savedEmail = email
                    }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("professional_name_input").performScrollTo().performTextInput("Camila")
        composeRule.onNodeWithTag("professional_email_input").performScrollTo().performTextInput("email-invalido")
        composeRule.onNodeWithTag("save_professional_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        // Invalid email must be rejected before calling onSaveWithEmail
        assertEquals(null, savedEmail)

        composeRule.onNodeWithTag("professional_email_input").performScrollTo().performTextInput("@gmail.com")
        composeRule.onNodeWithTag("save_professional_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals("email-invalido@gmail.com", savedEmail)
    }

    @Test
    fun ui_equipeSheet_displaysLinkedEmailBadge() {
        val profWithEmail = Professional(
            id = "p-email",
            name = "Camila",
            specialty = "Unhas",
            email = "camila@gmail.com",
            commissionPercent = 40.0
        )

        composeRule.setContent {
            MyApplicationTheme {
                EquipeSheet(
                    professionals = listOf(profWithEmail),
                    onDismiss = {},
                    onAddNewProfessional = {},
                    onEditProfessional = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("professional_item_p-email").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("professional_email_badge_p-email", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("Login: camila@gmail.com", useUnmergedTree = true).assertIsDisplayed()
    }
}

private fun androidx.compose.ui.test.SemanticsNodeInteractionCollection.assertCountZero() {
    assertEquals(0, fetchSemanticsNodes().size)
}
