package com.example

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.model.Appointment
import com.example.data.model.AppointmentServiceEntry
import com.example.data.model.Client
import com.example.data.model.FullBackupData
import com.example.data.model.ServiceItem
import com.example.data.repository.AppRepository
import com.example.ui.dialogs.AppointmentDetailSheet
import com.example.ui.dialogs.AppointmentDialog
import com.example.ui.theme.PainelClientesTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MultiServiceAppointmentTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val testJson = Json { ignoreUnknownKeys = true }

    @Test
    fun appointmentDialog_selectMultipleServices_updatesTotalsDurationAndConflictCheck() {
        val manicure = ServiceItem(id = "s1", name = "Manicure", price = 35.0, durationMinutes = 30)
        val pedicure = ServiceItem(id = "s2", name = "Pedicure", price = 35.0, durationMinutes = 30)
        val escova = ServiceItem(id = "s3", name = "Escova", price = 50.0, durationMinutes = 45)

        val conflictCheckedDurations = mutableListOf<Int>()
        var savedSummary = ""
        var savedServicesJson = ""
        var savedDuration = 0
        var savedPrice = 0.0

        val apptWithClient = Appointment(
            id = "appt_edit",
            clientId = "c1",
            service = "",
            date = "2026-11-14",
            time = "14:00",
            duration = 60,
            value = 0.0
        )

        composeRule.setContent {
            PainelClientesTheme {
                AppointmentDialog(
                    appointment = apptWithClient,
                    clients = listOf(Client(id = "c1", name = "Maria")),
                    services = listOf(manicure, pedicure, escova),
                    defaultDate = "2026-11-14",
                    defaultTime = "14:00",
                    onDismiss = {},
                    onSaveWithServices = { _, _, srv, srvJson, _, _, dur, price, _, _, _, _ ->
                        savedSummary = srv
                        savedServicesJson = srvJson
                        savedDuration = dur
                        savedPrice = price
                    },
                    onCheckConflict = { _, _, dur, _ ->
                        conflictCheckedDurations.add(dur)
                        if (dur >= 90) "Conflito de horário às 15:00" else null
                    }
                )
            }
        }
        composeRule.waitForIdle()

        // 1. Add Manicure (R$ 35.00, 30 min)
        composeRule.onNodeWithTag("add_service_dropdown_button")
            .performScrollTo()
            .performClick()
        composeRule.onNodeWithText("Manicure").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("selected_services_count_badge", useUnmergedTree = true)
            .performScrollTo()
            .assertTextEquals("1")
        composeRule.onNodeWithText("Tempo total: 30 min")
            .performScrollTo()
            .assertIsDisplayed()

        // 2. Add Pedicure (R$ 35.00, 30 min) -> Total: R$ 70.00 e 60 min (1 hora)
        composeRule.onNodeWithTag("add_service_dropdown_button")
            .performScrollTo()
            .performClick()
        composeRule.onNodeWithText("Pedicure").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("selected_services_count_badge", useUnmergedTree = true)
            .performScrollTo()
            .assertTextEquals("2")
        composeRule.onNodeWithText("Tempo total: 1 hora(s) (60 min)")
            .performScrollTo()
            .assertIsDisplayed()
        assertTrue(
            "Conflict check must evaluate total combined duration of 60 min",
            conflictCheckedDurations.contains(60)
        )

        // 3. Add Escova (+45 min = 105 min) -> Triggers conflict warning based on combined duration!
        composeRule.onNodeWithTag("add_service_dropdown_button")
            .performScrollTo()
            .performClick()
        composeRule.onNodeWithText("Escova").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("selected_services_count_badge", useUnmergedTree = true)
            .performScrollTo()
            .assertTextEquals("3")
        assertTrue(conflictCheckedDurations.contains(105))
        composeRule.onNodeWithTag("conflict_warning_card")
            .performScrollTo()
            .assertIsDisplayed()

        // 4. Remove Escova (index 2) -> Returns to R$ 70.00 and 60 min without conflict
        composeRule.onNodeWithTag("remove_service_button_2")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("selected_services_count_badge", useUnmergedTree = true)
            .performScrollTo()
            .assertTextEquals("2")
        composeRule.onNodeWithText("Tempo total: 1 hora(s) (60 min)")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithTag("conflict_warning_card").assertDoesNotExist()

        // 5. Save and verify summary, summed value, summed duration, and JSON entries
        composeRule.onNodeWithTag("save_appointment_button")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()

        assertEquals("Manicure + Pedicure", savedSummary)
        assertEquals(60, savedDuration)
        assertEquals(70.0, savedPrice, 0.01)
        val decoded = Appointment.decodeServices(savedServicesJson)
        assertEquals(2, decoded.size)
        assertEquals("Manicure", decoded[0].name)
        assertEquals("Pedicure", decoded[1].name)
    }

    @Test
    fun appointmentDialog_duplicateServiceConfirmation_preventsAccidentalDuplicateAndAllowsIntentionalRepeat() {
        val manicure = ServiceItem(id = "s1", name = "Manicure", price = 35.0, durationMinutes = 30)
        var savedPrice = 0.0
        var savedDuration = 0
        var savedServicesJson = ""

        val appt = Appointment(
            id = "appt_dup",
            clientId = "c1",
            service = "",
            date = "2026-11-14",
            time = "10:00",
            duration = 30,
            value = 0.0
        )

        composeRule.setContent {
            PainelClientesTheme {
                AppointmentDialog(
                    appointment = appt,
                    clients = listOf(Client(id = "c1", name = "Ana")),
                    services = listOf(manicure),
                    defaultDate = "2026-11-14",
                    defaultTime = "10:00",
                    onDismiss = {},
                    onSaveWithServices = { _, _, _, srvJson, _, _, dur, price, _, _, _, _ ->
                        savedServicesJson = srvJson
                        savedDuration = dur
                        savedPrice = price
                    }
                )
            }
        }
        composeRule.waitForIdle()

        // First addition
        composeRule.onNodeWithTag("add_service_dropdown_button").performScrollTo().performClick()
        composeRule.onNodeWithTag("service_dropdown_item_s1").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("selected_services_count_badge", useUnmergedTree = true)
            .performScrollTo()
            .assertTextEquals("1")

        // Second attempt -> triggers duplicate confirmation dialog; cancel first
        composeRule.onNodeWithTag("add_service_dropdown_button").performScrollTo().performClick()
        composeRule.onNodeWithTag("service_dropdown_item_s1").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("duplicate_service_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("cancel_duplicate_service_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("selected_services_count_badge", useUnmergedTree = true)
            .performScrollTo()
            .assertTextEquals("1")

        // Third attempt -> confirm intentional repeat
        composeRule.onNodeWithTag("add_service_dropdown_button").performScrollTo().performClick()
        composeRule.onNodeWithTag("service_dropdown_item_s1").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("confirm_duplicate_service_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("selected_services_count_badge", useUnmergedTree = true)
            .performScrollTo()
            .assertTextEquals("2")

        composeRule.onNodeWithTag("save_appointment_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        assertEquals(70.0, savedPrice, 0.01)
        assertEquals(60, savedDuration)
        assertEquals(2, Appointment.decodeServices(savedServicesJson).size)
    }

    @Test
    fun appointmentDetailSheet_displaysAllServicesValuesAndTotalToPay() {
        val entries = listOf(
            AppointmentServiceEntry(serviceId = "s1", name = "Manicure", price = 35.0, durationMinutes = 30),
            AppointmentServiceEntry(serviceId = "s2", name = "Pedicure", price = 45.0, durationMinutes = 40)
        )
        val multiAppt = Appointment(
            id = "multi_1",
            clientId = "c1",
            service = Appointment.joinServiceNames(entries),
            date = "2026-11-14",
            time = "15:00",
            duration = 70,
            value = 80.0,
            paidValue = 20.0,
            paymentStatus = "parcial",
            servicesJson = Appointment.encodeServices(entries)
        )

        composeRule.setContent {
            PainelClientesTheme {
                AppointmentDetailSheet(
                    appointment = multiAppt,
                    allAppointments = listOf(multiAppt),
                    client = Client(id = "c1", name = "Bruna", phone = "11999999999"),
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
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("detail_services_list_multi_1")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithTag("detail_service_item_multi_1_0").assertIsDisplayed()
        composeRule.onNodeWithTag("detail_service_item_multi_1_1").assertIsDisplayed()
        composeRule.onNodeWithText("Serviços incluídos (2)").assertIsDisplayed()
        composeRule.onNodeWithText("Manicure").assertIsDisplayed()
        composeRule.onNodeWithText("Pedicure").assertIsDisplayed()
        composeRule.onNodeWithText("Total dos serviços").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Total a pagar").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun roomMigration3To4_preservesSingleServiceAppointmentsAndSupportsMultiService(): Unit = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "test_marqei_migration_3_4.db"
        context.deleteDatabase(dbName)

        // 1. Create a v3 SQLite database without servicesJson column
        val v3Helper = object : SQLiteOpenHelper(context, dbName, null, 3) {
            override fun onCreate(db: SQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `clients` (
                        `id` TEXT NOT NULL, `name` TEXT NOT NULL, `phone` TEXT NOT NULL,
                        `type` TEXT NOT NULL, `notes` TEXT NOT NULL, `customSince` TEXT,
                        `customLastVisit` TEXT, `birthday` TEXT, `createdAt` INTEGER NOT NULL,
                        `ownerUid` TEXT NOT NULL DEFAULT '', PRIMARY KEY(`ownerUid`, `id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `services` (
                        `id` TEXT NOT NULL, `name` TEXT NOT NULL, `price` REAL NOT NULL,
                        `durationMinutes` INTEGER NOT NULL, `ownerUid` TEXT NOT NULL DEFAULT '',
                        PRIMARY KEY(`ownerUid`, `id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `appointments` (
                        `id` TEXT NOT NULL, `clientId` TEXT NOT NULL, `service` TEXT NOT NULL,
                        `date` TEXT NOT NULL, `time` TEXT NOT NULL, `duration` INTEGER NOT NULL,
                        `value` REAL NOT NULL, `paidValue` REAL NOT NULL, `status` TEXT NOT NULL,
                        `paymentStatus` TEXT NOT NULL, `notes` TEXT NOT NULL, `transId` TEXT,
                        `paidAt` INTEGER, `recurringFrom` TEXT, `createdAt` INTEGER NOT NULL,
                        `ownerUid` TEXT NOT NULL DEFAULT '', PRIMARY KEY(`ownerUid`, `id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `blocked_times` (
                        `id` TEXT NOT NULL, `date` TEXT NOT NULL, `startTime` TEXT NOT NULL,
                        `endTime` TEXT NOT NULL, `reason` TEXT NOT NULL, `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL, `ownerUid` TEXT NOT NULL DEFAULT '',
                        PRIMARY KEY(`ownerUid`, `id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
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
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `sync_tombstones` (
                        `entityId` TEXT NOT NULL, `entityType` TEXT NOT NULL, `deletedAt` INTEGER NOT NULL,
                        `ownerUid` TEXT NOT NULL DEFAULT '', PRIMARY KEY(`ownerUid`, `entityId`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `products` (
                        `id` TEXT NOT NULL, `name` TEXT NOT NULL, `qty` INTEGER NOT NULL,
                        `minQty` INTEGER NOT NULL, `cost` REAL NOT NULL, `price` REAL NOT NULL,
                        `ownerUid` TEXT NOT NULL DEFAULT '', PRIMARY KEY(`ownerUid`, `id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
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

                db.execSQL(
                    """
                    INSERT INTO appointments VALUES (
                        'old_single_1', 'c1', 'Limpeza de Pele', '2026-11-10', '09:00', 60,
                        120.0, 0.0, 'agendado', 'pendente', 'Pele sensível', NULL, NULL, NULL, 1000, 'uid_1'
                    )
                    """.trimIndent()
                )
            }

            override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {}
        }
        v3Helper.writableDatabase.close()
        v3Helper.close()

        // 2. Open with Room v4 + ALL_MIGRATIONS
        val migratedDb = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(*AppDatabase.ALL_MIGRATIONS)
            .allowMainThreadQueries()
            .build()

        val legacyAppt = migratedDb.appDao().getAppointmentById("old_single_1", "uid_1")!!
        assertEquals("Limpeza de Pele", legacyAppt.service)
        assertEquals(120.0, legacyAppt.value, 0.01)
        assertEquals(60, legacyAppt.duration)
        assertEquals("", legacyAppt.servicesJson)
        val legacyResolved = legacyAppt.resolvedServices()
        assertEquals(1, legacyResolved.size)
        assertEquals("Limpeza de Pele", legacyResolved[0].name)
        assertEquals(120.0, legacyResolved[0].price, 0.01)
        assertEquals(60, legacyResolved[0].durationMinutes)

        // 3. Save a multi-service appointment and verify persistence
        val entries = listOf(
            AppointmentServiceEntry(serviceId = "s1", name = "Manicure", price = 35.0, durationMinutes = 30),
            AppointmentServiceEntry(serviceId = "s2", name = "Pedicure", price = 35.0, durationMinutes = 30)
        )
        migratedDb.appDao().insertAppointment(
            Appointment(
                id = "multi_db_1",
                clientId = "c1",
                service = Appointment.joinServiceNames(entries),
                date = "2026-11-14",
                time = "14:00",
                duration = 60,
                value = 70.0,
                ownerUid = "uid_1",
                servicesJson = Appointment.encodeServices(entries)
            )
        )

        val multiSaved = migratedDb.appDao().getAppointmentById("multi_db_1", "uid_1")!!
        assertEquals("Manicure + Pedicure", multiSaved.service)
        assertEquals(2, multiSaved.resolvedServices().size)
        assertEquals(70.0, multiSaved.value, 0.01)

        migratedDb.close()
        context.deleteDatabase(dbName)
    }

    @Test
    fun backupRestore_preservesMultiServiceAppointmentsAndLegacyAppointments(): Unit = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repo = AppRepository(db.appDao(), initialUserId = "uid_backup")
            val entries = listOf(
                AppointmentServiceEntry("s1", "Manicure", 35.0, 30),
                AppointmentServiceEntry("s2", "Pedicure", 35.0, 30)
            )
            val multi = Appointment(
                id = "a_multi",
                clientId = "c1",
                service = "Manicure + Pedicure",
                date = "2026-11-14",
                time = "11:00",
                duration = 60,
                value = 70.0,
                servicesJson = Appointment.encodeServices(entries)
            )
            val legacy = Appointment(
                id = "a_legacy",
                clientId = "c1",
                service = "Corte",
                date = "2026-11-15",
                time = "16:00",
                duration = 45,
                value = 60.0
            )
            val backupJson = testJson.encodeToString(
                FullBackupData(
                    version = 2,
                    appointments = listOf(multi, legacy)
                )
            )

            val res = repo.restoreFullBackupJson(backupJson, replaceAll = true)
            assertTrue(res.success)

            val restored = repo.appointments.first().associateBy { it.id }
            assertEquals(2, restored["a_multi"]?.resolvedServices()?.size)
            assertEquals(1, restored["a_legacy"]?.resolvedServices()?.size)
            assertEquals("Corte", restored["a_legacy"]?.resolvedServices()?.first()?.name)
        } finally {
            db.close()
        }
    }
}
