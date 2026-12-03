package com.example

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.model.Appointment
import com.example.data.model.Client
import com.example.data.model.FullBackupData
import com.example.data.model.ServiceItem
import com.example.data.model.SyncTombstone
import com.example.data.repository.AppRepository
import com.example.ui.dialogs.AppointmentDialog
import com.example.ui.dialogs.BackupDialog
import com.example.ui.dialogs.ServiceDialog
import com.example.ui.theme.PainelClientesTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BugFixesRegressionTest {

    private val testJson = Json { ignoreUnknownKeys = true }

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var repository: AppRepository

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
    fun appointmentDialog_editingUnlistedService_preservesOriginalServiceName() {
        val sampleAppt = Appointment(
            id = "appt_unlisted",
            clientId = "c1",
            service = "Design Personalizado",
            date = "2026-11-12",
            time = "15:00",
            duration = 60,
            value = 135.0,
            notes = "Cliente VIP"
        )
        var savedService = ""
        var savedPrice = 0.0
        var dismissed = false

        composeRule.setContent {
            PainelClientesTheme {
                AppointmentDialog(
                    appointment = sampleAppt,
                    clients = listOf(Client(id = "c1", name = "Maria Silva")),
                    services = listOf(ServiceItem(id = "s1", name = "Outro Serviço", price = 50.0)),
                    defaultDate = "2026-11-12",
                    defaultTime = "14:00",
                    onDismiss = { dismissed = true },
                    onSave = { _, _, srv, _, _, _, price, _, _, _, _ ->
                        savedService = srv
                        savedPrice = price
                    }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("save_appointment_button")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()

        assertTrue("Dialog should dismiss after valid save", dismissed)
        assertEquals("Design Personalizado", savedService)
        assertEquals(135.0, savedPrice, 0.01)
    }

    @Test
    fun appointmentDialog_saveWithoutSelectedClient_keepsDialogOpenAndDoesNotCallOnSave() {
        var saveCalled = false
        var dismissCalled = false

        composeRule.setContent {
            PainelClientesTheme {
                AppointmentDialog(
                    appointment = null,
                    clients = listOf(Client(id = "c1", name = "Ana")),
                    services = emptyList(),
                    defaultDate = "2026-11-12",
                    defaultTime = "10:00",
                    onDismiss = { dismissCalled = true },
                    onSave = { _, _, _, _, _, _, _, _, _, _, _ -> saveCalled = true }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("save_appointment_button")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()

        assertFalse("onSave must not fire without a selected client", saveCalled)
        assertFalse("onDismiss must not fire when validation fails", dismissCalled)
        composeRule.onNodeWithTag("appointment_bottom_sheet_form").assertIsDisplayed()
    }

    @Test
    fun backupDialog_copyAndShare_withAsyncProvider_doNotCrash() {
        val sampleBackup = "{\"clients\":[],\"version\":2}"
        var toastMsg = ""
        var asyncInvocations = 0

        composeRule.setContent {
            PainelClientesTheme {
                BackupDialog(
                    onDismiss = {},
                    onExportJson = { "{}" },
                    onRestoreJson = { _, _, _ -> },
                    onWipeData = {},
                    onShowToast = { toastMsg = it },
                    onExportJsonAsync = {
                        asyncInvocations++
                        sampleBackup
                    }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Copiar texto do backup (JSON)")
            .performScrollTo()
            .performClick()

        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        composeRule.waitUntil(timeoutMillis = 3000) {
            clipboard.primaryClip?.getItemAt(0)?.text?.toString() == sampleBackup &&
                toastMsg.contains("copiado", ignoreCase = true)
        }
        val copied = clipboard.primaryClip?.getItemAt(0)?.text?.toString()
        assertEquals(sampleBackup, copied)

        // Share intent button should also handle missing chooser/activity cleanly without crashing
        composeRule.onNodeWithTag("export_backup_button")
            .performScrollTo()
            .performClick()
        composeRule.waitUntil(timeoutMillis = 3000) { asyncInvocations >= 2 }
        composeRule.waitForIdle()
    }

    @Test
    fun serviceDialog_normalizesCommaPriceAndSavesTrimmedNameAndDuration() {
        var savedName = ""
        var savedPrice = 0.0
        var savedDuration = 0

        composeRule.setContent {
            PainelClientesTheme {
                ServiceDialog(
                    service = null,
                    onDismiss = {},
                    onSave = { _, name, price, durationMinutes ->
                        savedName = name
                        savedPrice = price
                        savedDuration = durationMinutes
                    }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("service_name_input").performTextReplacement("  Manicure Completa  ")
        composeRule.onNodeWithTag("service_price_input").performTextReplacement("45,50")
        composeRule.onNodeWithTag("service_duration_chip_90")
            .performScrollTo()
            .performClick()
        composeRule.onNodeWithTag("save_service_button")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()

        assertEquals("Manicure Completa", savedName)
        assertEquals(45.50, savedPrice, 0.001)
        assertEquals(90, savedDuration)
    }

    @Test
    fun serviceDialog_editExisting_preloadsAndUpdatesDurationHoursAndMinutes() {
        var savedDuration = 0
        val existing = ServiceItem(
            id = "srv_edit",
            name = "Alongamento",
            price = 120.0,
            durationMinutes = 90
        )

        composeRule.setContent {
            PainelClientesTheme {
                ServiceDialog(
                    service = existing,
                    onDismiss = {},
                    onSave = { _, _, _, durationMinutes ->
                        savedDuration = durationMinutes
                    }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("service_duration_hours_input").performScrollTo().performTextReplacement("2")
        composeRule.onNodeWithTag("service_duration_minutes_input").performScrollTo().performTextReplacement("15")
        composeRule.onNodeWithTag("save_service_button")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()

        assertEquals(135, savedDuration)
    }

    @Test
    fun appRepository_restoreFullBackupJson_replaceAll_clearsOldTombstonesAndPreservesOtherAccount(): Unit = runBlocking {
        val uidA = "restore_uid_a"
        val uidB = "restore_uid_b"

        // Populate Account B with its own data and tombstone
        repository.setActiveUser(uidB)
        repository.saveClient(Client(id = "client_b", name = "Cliente B"))
        db.appDao().insertTombstone(SyncTombstone(entityId = "deleted_b", entityType = "client", deletedAt = 100L, ownerUid = uidB))

        // Populate Account A with stale data and a tombstone
        repository.setActiveUser(uidA)
        repository.saveClient(Client(id = "stale_a", name = "Cliente Antigo A"))
        db.appDao().insertTombstone(SyncTombstone(entityId = "restored_client_1", entityType = "client", deletedAt = 200L, ownerUid = uidA))

        val backupJson = testJson.encodeToString(
            FullBackupData(
                version = 2,
                clients = listOf(Client(id = "restored_client_1", name = "Cliente Restaurado A", ownerUid = uidB)),
                services = listOf(ServiceItem(id = "srv_restored", name = "Escova", price = 75.0))
            )
        )

        val result = repository.restoreFullBackupJson(backupJson, replaceAll = true)
        assertTrue(result.success)

        // Old records and tombstones for Account A are cleared; restored client belongs to uidA
        val clientsA = repository.clients.first()
        assertEquals(1, clientsA.size)
        assertEquals("restored_client_1", clientsA[0].id)
        assertEquals("Cliente Restaurado A", clientsA[0].name)
        assertEquals(uidA, clientsA[0].ownerUid)
        assertTrue(db.appDao().getAllTombstones(uidA).isEmpty())

        // Account B data and tombstones remain completely untouched
        assertEquals(1, db.appDao().getAllClientsSync(uidB).size)
        assertEquals(1, db.appDao().getAllTombstones(uidB).size)
    }
}
