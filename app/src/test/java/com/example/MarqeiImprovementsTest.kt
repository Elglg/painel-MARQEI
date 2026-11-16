package com.example

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.model.Appointment
import com.example.data.model.Client
import com.example.data.model.PixConfig
import com.example.data.model.ServiceItem
import com.example.data.model.Transaction
import com.example.data.model.UserSubscription
import com.example.data.repository.AppRepository
import com.example.ui.AppTab
import com.example.ui.components.BottomNavBar
import com.example.ui.components.TopBar
import com.example.ui.dialogs.AppointmentDialog
import com.example.ui.dialogs.EditBusinessNameDialog
import com.example.ui.screens.AgendaScreen
import com.example.ui.screens.BlockedAccessScreen
import com.example.ui.screens.ClientesScreen
import com.example.ui.screens.FinanceiroScreen
import com.example.ui.screens.SignInScreen
import com.example.ui.theme.PainelClientesTheme
import com.example.util.BusinessLogoUtils
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MarqeiImprovementsTest {

    @get:Rule
    val composeRule = createComposeRule()

    // =========================================================================
    // 1. AGENDAMENTO - SELECAO EXATA DE HORARIOS (00:00 A 23:00)
    // =========================================================================

    @Test
    fun agendaScreen_clickingAllRequiredHours_passesExactFormattedTime() {
        var clickedTime: String? = "unset"
        composeRule.setContent {
            PainelClientesTheme {
                AgendaScreen(
                    currentDate = "2026-11-12",
                    clients = emptyList(),
                    appointments = emptyList(),
                    blockedTimes = emptyList(),
                    onDateChange = {},
                    onShiftDay = {},
                    onAppointmentClick = {},
                    onBlockedTimeClick = {},
                    onAddAppointmentClick = { clickedTime = it }
                )
            }
        }
        composeRule.waitForIdle()

        val hoursToVerify = listOf(0, 1, 6, 12, 18, 22, 23)
        for (hour in hoursToVerify) {
            val expected = String.format("%02d:00", hour)
            clickedTime = "unset"
            composeRule.onNodeWithTag("agenda_slot_$hour")
                .performScrollTo()
                .performClick()
            assertEquals("Failed on right-column slot $expected", expected, clickedTime)

            clickedTime = "unset"
            composeRule.onNodeWithTag("agenda_hour_label_$hour")
                .performScrollTo()
                .performClick()
            assertEquals("Failed on left-column hour label $expected", expected, clickedTime)
        }

        // FAB must pass null (uses default time)
        clickedTime = "unset"
        composeRule.onNodeWithTag("add_appointment_fab").performClick()
        assertNull(clickedTime)
    }

    @Test
    fun appointmentDialog_initializesExactHourForAllTestSlots() {
        val sampleService = ServiceItem(
            id = "srv_1",
            name = "Banho de gel",
            price = 100.0,
            durationMinutes = 150
        )
        val hoursToVerify = listOf("00:00", "01:00", "06:00", "12:00", "18:00", "22:00", "23:00")
        var currentDefaultTime by mutableStateOf(hoursToVerify.first())

        composeRule.setContent {
            PainelClientesTheme {
                key(currentDefaultTime) {
                    AppointmentDialog(
                        appointment = null,
                        clients = listOf(Client(id = "c1", name = "Maria")),
                        services = listOf(sampleService),
                        defaultDate = "2026-11-12",
                        defaultTime = currentDefaultTime,
                        onDismiss = {},
                        onSave = { _, _, _, _, _, _, _, _, _, _, _ -> }
                    )
                }
            }
        }

        for (targetTime in hoursToVerify) {
            composeRule.runOnUiThread {
                currentDefaultTime = targetTime
            }
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("appointment_selected_time_text", useUnmergedTree = true)
                .assertTextEquals(targetTime)
        }
    }

    @Test
    fun appointmentDialog_midnightAndLateNightChips_preserveDurationAndFields() {
        val sampleAppt = Appointment(
            id = "appt_1",
            clientId = "c1",
            service = "Corte Premium",
            date = "2026-11-12",
            time = "00:00",
            duration = 90,
            value = 80.0,
            notes = "Observacao preservada"
        )
        var savedTime = ""
        var savedDuration = 0
        var savedNotes = ""
        composeRule.setContent {
            PainelClientesTheme {
                AppointmentDialog(
                    appointment = sampleAppt,
                    clients = listOf(Client(id = "c1", name = "Maria")),
                    services = listOf(ServiceItem(id = "s1", name = "Corte Premium", price = 80.0, durationMinutes = 90)),
                    defaultDate = "2026-11-12",
                    defaultTime = "14:00",
                    onDismiss = {},
                    onSave = { _, _, _, _, t, dur, _, notes, _, _, _ ->
                        savedTime = t
                        savedDuration = dur
                        savedNotes = notes
                    }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("appointment_selected_time_text", useUnmergedTree = true)
            .assertTextEquals("00:00")

        // Change to 23:00 and ensure duration (90 min) & notes are preserved
        composeRule.onNodeWithTag("appointment_hours_row")
            .performScrollTo()
            .performScrollToNode(hasTestTag("appointment_hour_chip_23"))
        composeRule.onNodeWithTag("appointment_hour_chip_23")
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("appointment_selected_time_text", useUnmergedTree = true)
            .assertTextEquals("23:00")

        composeRule.onNodeWithTag("save_appointment_button")
            .performScrollTo()
            .performClick()
        assertEquals("23:00", savedTime)
        assertEquals(90, savedDuration)
        assertEquals("Observacao preservada", savedNotes)
    }

    @Test
    fun conflictCheck_midnightAndLateNightBoundaries_detectAccurateOverlap(): Unit = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repo = AppRepository(db.appDao(), initialUserId = "test_uid")
            repo.saveAppointment(
                Appointment(
                    id = "a_00",
                    clientId = "c1",
                    service = "Atendimento 00h",
                    date = "2026-11-12",
                    time = "00:00",
                    duration = 60,
                    value = 50.0
                )
            )
            repo.saveAppointment(
                Appointment(
                    id = "a_23",
                    clientId = "c2",
                    service = "Atendimento 23h",
                    date = "2026-11-12",
                    time = "23:00",
                    duration = 60,
                    value = 50.0
                )
            )

            assertTrue(repo.checkConflict("2026-11-12", "00:30", 30).hasConflict)
            assertFalse(repo.checkConflict("2026-11-12", "01:00", 60).hasConflict)
            assertTrue(repo.checkConflict("2026-11-12", "23:15", 30).hasConflict)
            assertFalse(repo.checkConflict("2026-11-12", "22:00", 60).hasConflict)
        } finally {
            db.close()
        }
    }

    // =========================================================================
    // 2. RESPONSIVIDADE EM CELULARES PEQUENOS E TABLETS
    // =========================================================================

    @Test
    fun topBar_onSmallPhone320dp_fitsWithinScreenBoundsWithoutClipping() {
        composeRule.setContent {
            PainelClientesTheme {
                Box(modifier = Modifier.size(width = 320.dp, height = 560.dp)) {
                    TopBar(
                        businessName = "Salao de Beleza Nome Bem Grande",
                        businessSubtitle = "Subtitulo bem longo para testar elipse sem quebra",
                        notificationsEnabled = true,
                        trialDaysRemaining = 7,
                        isAdmin = true,
                        onEditBusinessNameClick = {},
                        onNotificationsClick = {},
                        onBackupClick = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()
        val topBarBounds = composeRule.onNodeWithTag("top_bar").getBoundsInRoot()
        val backupBounds = composeRule.onNodeWithTag("backup_button").getBoundsInRoot()
        assertTrue("TopBar backup button overflows 320dp width: $backupBounds", backupBounds.right <= topBarBounds.right + 1.dp)
        composeRule.onNodeWithTag("top_bar_business_avatar").assertIsDisplayed()
        composeRule.onNodeWithTag("notifications_button").assertIsDisplayed()
        composeRule.onNodeWithTag("backup_button").assertIsDisplayed()
    }

    @Test
    fun clientesAndFinanceiroScreens_renderCleanlyOn320dpPhoneAnd840dpTablet() {
        val sampleClient = Client(id = "c1", name = "Ana Beatriz Muito Longa Para Testar", phone = "11999990000", type = "recorrente")
        val sampleTx = Transaction(
            id = "t1",
            type = "entrada",
            desc = "Pagamento Banho de Gel Completo",
            value = 120.0,
            date = "2026-11-12",
            clientId = "c1",
            paymentMethod = "Pix"
        )
        var useTablet by mutableStateOf(false)

        composeRule.setContent {
            PainelClientesTheme {
                val width = if (useTablet) 840.dp else 320.dp
                val height = if (useTablet) 1100.dp else 560.dp
                Box(modifier = Modifier.size(width = width, height = height)) {
                    if (!useTablet) {
                        ClientesScreen(
                            clients = listOf(sampleClient),
                            transactions = listOf(sampleTx),
                            searchQuery = "",
                            onSearchChange = {},
                            currentFilter = "todos",
                            onFilterChange = {},
                            onClientClick = {},
                            onNewClientClick = {},
                            onImportContactClick = { _, _ -> }
                        )
                    } else {
                        FinanceiroScreen(
                            transactions = listOf(sampleTx),
                            clients = listOf(sampleClient),
                            currentFilter = "todos",
                            onFilterChange = {},
                            onTransactionClick = {},
                            onNewTransactionClick = {}
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("clientes_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("fab_add_client").assertIsDisplayed()
        composeRule.onNodeWithTag("importar_contatos_button").assertIsDisplayed()

        composeRule.runOnUiThread { useTablet = true }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("financeiro_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("fab_add_transaction").assertIsDisplayed()
    }

    @Test
    fun authAndBlockedScreens_renderActionButtonsWithinCompactAndTabletBounds() {
        var showBlocked by mutableStateOf(false)
        composeRule.setContent {
            PainelClientesTheme {
                Box(modifier = Modifier.size(width = 320.dp, height = 560.dp)) {
                    if (!showBlocked) {
                        SignInScreen(onSignInSuccess = {})
                    } else {
                        BlockedAccessScreen(
                            subscription = UserSubscription(userId = "u1", status = "expired"),
                            pixConfig = PixConfig(),
                            userEmail = "teste@marqei.com",
                            onReportPayment = {},
                            onRefreshAccess = {},
                            onSignOut = {}
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("sign_in_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("google_sign_in_button")
            .performScrollTo()
            .assertIsDisplayed()

        composeRule.runOnUiThread { showBlocked = true }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("blocked_access_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("blocked_check_access_button")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun bottomNavBar_on320dp_allItemsRemainInsideBounds() {
        composeRule.setContent {
            PainelClientesTheme {
                Box(modifier = Modifier.size(width = 320.dp, height = 100.dp)) {
                    BottomNavBar(
                        selectedTab = AppTab.AGENDA,
                        onTabSelected = {},
                        onQuickAddClick = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("nav_home").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_agenda").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_quick_add").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_financeiro").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_clientes").assertIsDisplayed()
    }

    // =========================================================================
    // 3. IMAGEM DE PERFIL DO NEGOCIO - OTIMIZACAO, MIGRACAO E PERSISTENCIA
    // =========================================================================

    @Test
    fun businessLogoUtils_downscalesOversizedBitmapAndRoundTrips() {
        val largeBitmap = Bitmap.createBitmap(1200, 800, Bitmap.Config.ARGB_8888)
        largeBitmap.eraseColor(AndroidColor.rgb(245, 114, 0))

        val encoded = BusinessLogoUtils.encodeBitmapToOptimizedBase64(largeBitmap)
        assertTrue("Encoded Base64 should not be blank", encoded.isNotBlank())
        assertTrue("Encoded Base64 should be optimized <= 125_000 chars", encoded.length <= 125_000)

        val decoded = BusinessLogoUtils.decodeBase64ToBitmap(encoded)
        assertNotNull("Decoded bitmap should not be null", decoded)
        assertTrue("Width must be <= 256px, was ${decoded!!.width}", decoded.width <= 256)
        assertTrue("Height must be <= 256px, was ${decoded.height}", decoded.height <= 256)
        assertTrue("Aspect ratio should preserve landscape (width > height)", decoded.width > decoded.height)

        assertNull(BusinessLogoUtils.decodeBase64ToBitmap(""))
        assertNull(BusinessLogoUtils.decodeBase64ToBitmap("==="))
    }

    @Test
    fun roomMigration1To2_preservesExistingDataAndPersistsBusinessLogo(): Unit = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "test_marqei_migration_1_2.db"
        context.deleteDatabase(dbName)

        // 1. Create a v1 SQLite database containing legacy rows
        val v1Helper = object : SQLiteOpenHelper(context, dbName, null, 1) {
            override fun onCreate(db: SQLiteDatabase) {
                db.execSQL(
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
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `services` (
                        `id` TEXT NOT NULL PRIMARY KEY,
                        `name` TEXT NOT NULL,
                        `price` REAL NOT NULL,
                        `durationMinutes` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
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
                db.execSQL(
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
                db.execSQL(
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
                        `notifyUpcomingReminder` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `sync_tombstones` (
                        `entityId` TEXT NOT NULL PRIMARY KEY,
                        `entityType` TEXT NOT NULL,
                        `deletedAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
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
                db.execSQL(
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

                // Insert legacy v1 data
                db.execSQL(
                    "INSERT INTO clients VALUES ('c_legacy', 'Maria Antiga', '11912345678', 'recorrente', '', NULL, NULL, NULL, 1000)"
                )
                db.execSQL(
                    "INSERT INTO app_settings VALUES (1, 'Studio Legacy', 'Lema Legacy', 1, 30, 1, 1, 1, 1, 1, 1)"
                )
            }

            override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {}
        }
        v1Helper.writableDatabase.close()
        v1Helper.close()

        // 2. Open with Room v3 + ALL_MIGRATIONS (MIGRATION_1_2 + MIGRATION_2_3)
        val migratedDb = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(*AppDatabase.ALL_MIGRATIONS)
            .allowMainThreadQueries()
            .build()

        // Pre-existing ownerless rows are quarantined in ownerUid = '' (never auto-assigned to any signed-in user!)
        val quarantinedClients = migratedDb.appDao().getAllClientsSync("")
        assertEquals(1, quarantinedClients.size)
        assertEquals("Maria Antiga", quarantinedClients[0].name)
        assertTrue(migratedDb.appDao().getAllClientsSync("uid_account_a").isEmpty())

        val quarantinedSettings = migratedDb.appDao().getSettingsSync("")
        assertNotNull(quarantinedSettings)
        assertEquals("Studio Legacy", quarantinedSettings!!.businessName)
        assertEquals("", quarantinedSettings.businessLogoBase64)
        assertEquals(0L, quarantinedSettings.updatedAt)

        // 3. Save a business logo for uid_account_a and reopen DB to confirm persistence and isolation
        val bmp = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(AndroidColor.BLUE)
        val encodedLogo = BusinessLogoUtils.encodeBitmapToOptimizedBase64(bmp)
        migratedDb.appDao().insertSettings(
            quarantinedSettings.copy(
                businessLogoBase64 = encodedLogo,
                updatedAt = 999999L,
                ownerUid = "uid_account_a"
            )
        )
        migratedDb.close()

        val reopenedDb = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(*AppDatabase.ALL_MIGRATIONS)
            .allowMainThreadQueries()
            .build()
        val persistedSettings = reopenedDb.appDao().getSettingsSync("uid_account_a")
        assertNotNull(persistedSettings)
        assertEquals(encodedLogo, persistedSettings!!.businessLogoBase64)
        assertEquals(999999L, persistedSettings.updatedAt)
        assertEquals("Studio Legacy", persistedSettings.businessName)
        assertEquals(1, reopenedDb.appDao().countLegacyOwnerlessClients())
        reopenedDb.close()
        context.deleteDatabase(dbName)
    }

    @Test
    fun editDialog_displaysPreviewRemovesLogoAndSavesChanges() {
        val bmp = Bitmap.createBitmap(80, 80, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(AndroidColor.MAGENTA)
        val sampleLogo = BusinessLogoUtils.encodeBitmapToOptimizedBase64(bmp)

        var savedName = ""
        var savedSubtitle = ""
        var savedLogo = "unset"

        composeRule.setContent {
            PainelClientesTheme {
                EditBusinessNameDialog(
                    currentName = "Studio Marqei",
                    currentSubtitle = "Agendamentos VIP",
                    currentLogoBase64 = sampleLogo,
                    onDismiss = {},
                    onSave = { n, s, logo ->
                        savedName = n
                        savedSubtitle = s
                        savedLogo = logo
                    }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("edit_business_logo_image").assertIsDisplayed()
        composeRule.onNodeWithTag("remove_business_logo_button").assertIsDisplayed()

        // Remove logo and save
        composeRule.onNodeWithTag("remove_business_logo_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("save_business_profile_button")
            .performScrollTo()
            .performClick()

        assertEquals("Studio Marqei", savedName)
        assertEquals("Agendamentos VIP", savedSubtitle)
        assertEquals("", savedLogo)
    }

    @Test
    fun topBar_showsLogoImageWhenPresent() {
        val bmp = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(AndroidColor.GREEN)
        val sampleLogo = BusinessLogoUtils.encodeBitmapToOptimizedBase64(bmp)
        assertTrue("Sample logo should encode cleanly", sampleLogo.isNotBlank())
        val decoded = BusinessLogoUtils.decodeBase64ToBitmap(sampleLogo)
        assertNotNull("Sample logo should decode cleanly", decoded)
        assertTrue("Decoded width must be > 0, was ${decoded!!.width}", decoded.width > 0)
        assertTrue("Decoded height must be > 0, was ${decoded.height}", decoded.height > 0)

        composeRule.setContent {
            PainelClientesTheme {
                Box(modifier = Modifier.size(width = 360.dp, height = 120.dp)) {
                    TopBar(
                        businessName = "Meu Espaco",
                        businessSubtitle = "Painel",
                        businessLogoBase64 = sampleLogo,
                        notificationsEnabled = true,
                        onEditBusinessNameClick = {},
                        onNotificationsClick = {},
                        onBackupClick = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("top_bar_business_avatar").assertIsDisplayed()
        val logoNode = composeRule.onNodeWithTag("top_bar_business_logo_image", useUnmergedTree = true)
        logoNode.assertExists()
        val bounds = logoNode.getBoundsInRoot()
        assertTrue(
            "Expected non-zero logo bounds, got $bounds (avatar=${composeRule.onNodeWithTag("top_bar_business_avatar").getBoundsInRoot()})",
            bounds.right > bounds.left && bounds.bottom > bounds.top
        )
        logoNode.assertIsDisplayed()
    }
}
