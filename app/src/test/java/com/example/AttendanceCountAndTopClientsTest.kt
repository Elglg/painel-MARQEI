package com.example

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.model.Appointment
import com.example.data.model.AppointmentServiceEntry
import com.example.data.model.Client
import com.example.data.model.Transaction
import com.example.data.repository.AppRepository
import com.example.ui.dialogs.AppointmentDetailSheet
import com.example.ui.dialogs.ClientDetailSheet
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.formatMoney
import com.example.ui.theme.PainelClientesTheme
import com.example.util.ClientVisitUtils
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AttendanceCountAndTopClientsTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun mandatoryJourney_create3_finalize1_finalizeRemaining2_edit_reopenView_cancelPending_crossDeviceSync(): Unit = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbFileA = File(context.cacheDir, "device_a_attendance.db")
        val dbFileB = File(context.cacheDir, "device_b_attendance.db")
        dbFileA.delete()
        dbFileB.delete()

        val uid = "user_mandatory_test"
        val dbA = Room.databaseBuilder(context, AppDatabase::class.java, dbFileA.absolutePath)
            .allowMainThreadQueries()
            .build()
        val dbB = Room.databaseBuilder(context, AppDatabase::class.java, dbFileB.absolutePath)
            .allowMainThreadQueries()
            .build()

        val repoA = AppRepository(dbA.appDao(), syncManager = null, initialUserId = uid)
        val repoB = AppRepository(dbB.appDao(), syncManager = null, initialUserId = uid)

        val client = Client(
            id = "cli_maria",
            name = "Maria Clara",
            phone = "31999990001",
            ownerUid = uid
        )
        repoA.insertClient(client)
        repoB.insertClient(client)

        val today = LocalDate.now()
        val multiServiceJson = Appointment.encodeServices(
            listOf(
                AppointmentServiceEntry(serviceId = "s1", name = "Manicure", price = 35.0, durationMinutes = 30),
                AppointmentServiceEntry(serviceId = "s2", name = "Pedicure", price = 35.0, durationMinutes = 30)
            )
        )

        // 1) Criar 3 agendamentos (incluindo datas futuras e agendamento com múltiplos serviços) -> 0 atendimentos
        val a1 = Appointment(
            id = "appt_m1",
            clientId = client.id,
            service = "Manicure + Pedicure",
            servicesJson = multiServiceJson,
            date = today.plusDays(1).toString(),
            time = "09:00",
            duration = 60,
            value = 70.0,
            status = Appointment.STATUS_SCHEDULED,
            ownerUid = uid
        )
        val a2 = Appointment(
            id = "appt_m2",
            clientId = client.id,
            service = "Escova",
            date = today.plusDays(3).toString(),
            time = "11:00",
            duration = 45,
            value = 50.0,
            status = Appointment.STATUS_SCHEDULED,
            ownerUid = uid
        )
        val a3 = Appointment(
            id = "appt_m3",
            clientId = client.id,
            service = "Hidratação",
            date = today.plusDays(5).toString(),
            time = "14:00",
            duration = 60,
            value = 80.0,
            status = "confirmado",
            ownerUid = uid
        )
        repoA.insertAppointments(listOf(a1, a2, a3))

        var stats = ClientVisitUtils.calculateClientProfileStats(client.id, repoA.appointments.first())
        assertEquals(0, stats.finalizedCount)
        assertEquals(0.0, stats.totalSpent, 0.001)

        // 2) Finalizar 1 deles (o agendamento com múltiplos serviços) -> deve mostrar 1 atendimento
        val a1Persisted = dbA.appDao().getAppointmentById(a1.id, uid)!!
        repoA.updateAppointment(a1Persisted.copy(status = Appointment.STATUS_COMPLETED))
        stats = ClientVisitUtils.calculateClientProfileStats(client.id, repoA.appointments.first())
        assertEquals(1, stats.finalizedCount)
        assertEquals(70.0, stats.totalSpent, 0.001)

        // 3) Finalizar os outros 2 -> deve mostrar 3 atendimentos
        val a2Persisted = dbA.appDao().getAppointmentById(a2.id, uid)!!
        val a3Persisted = dbA.appDao().getAppointmentById(a3.id, uid)!!
        repoA.updateAppointment(a2Persisted.copy(status = Appointment.STATUS_COMPLETED))
        repoA.updateAppointment(a3Persisted.copy(status = Appointment.STATUS_COMPLETED))
        stats = ClientVisitUtils.calculateClientProfileStats(client.id, repoA.appointments.first())
        assertEquals(3, stats.finalizedCount)
        assertEquals(200.0, stats.totalSpent, 0.001)

        // 4) Editar um dos atendimentos (alterando valor e horário mantendo mesmo ID) -> deve continuar mostrando 3
        val a2ToEdit = dbA.appDao().getAppointmentById(a2.id, uid)!!
        repoA.saveAppointment(a2ToEdit.copy(value = 65.0, time = "12:00"))
        stats = ClientVisitUtils.calculateClientProfileStats(client.id, repoA.appointments.first())
        assertEquals(3, stats.finalizedCount)
        assertEquals(215.0, stats.totalSpent, 0.001)

        // 5) Abrir novamente / salvar novamente um atendimento já finalizado -> deve continuar mostrando 3
        val a1ReopenedView = dbA.appDao().getAppointmentById(a1.id, uid)!!
        repoA.updateAppointment(a1ReopenedView)
        stats = ClientVisitUtils.calculateClientProfileStats(client.id, repoA.appointments.first())
        assertEquals(3, stats.finalizedCount)
        assertEquals(215.0, stats.totalSpent, 0.001)

        // 6) Criar um 4º agendamento ainda não realizado e cancelá-lo -> contagem não deve ser alterada (permanece 3)
        val a4Pending = Appointment(
            id = "appt_m4_cancel",
            clientId = client.id,
            service = "Design",
            date = today.plusDays(7).toString(),
            time = "16:00",
            value = 40.0,
            status = Appointment.STATUS_SCHEDULED,
            ownerUid = uid
        )
        repoA.insertAppointment(a4Pending)
        assertEquals(3, ClientVisitUtils.calculateClientProfileStats(client.id, repoA.appointments.first()).finalizedCount)
        repoA.cancelAppointment(a4Pending.id)
        stats = ClientVisitUtils.calculateClientProfileStats(client.id, repoA.appointments.first())
        assertEquals(3, stats.finalizedCount)
        assertEquals(215.0, stats.totalSpent, 0.001)

        // 7) Sincronizar com outro dispositivo (Dispositivo B recebe registros do Dispositivo A e também re-aplica updates com mesmo ID)
        val snapshotFromA = dbA.appDao().getAllAppointmentsSync(uid)
        dbB.appDao().insertAppointments(snapshotFromA)
        dbB.appDao().insertAppointments(snapshotFromA)
        val apptsOnB = repoB.appointments.first()
        val statsOnB = ClientVisitUtils.calculateClientProfileStats(client.id, apptsOnB)
        assertEquals(3, statsOnB.finalizedCount)
        assertEquals(215.0, statsOnB.totalSpent, 0.001)
        assertEquals(4, dbB.appDao().getAllAppointmentsSync(uid).size)

        // Conferir monotonicidade de updatedAt após edição/finalização
        assertTrue(a1ReopenedView.updatedAt > a1.createdAt)

        // Se um atendimento deixar de estar finalizado (ex.: revertido para agendado), indicadores recalculam para 2
        val a3Latest = dbA.appDao().getAppointmentById(a3.id, uid)!!
        repoA.updateAppointment(a3Latest.copy(status = Appointment.STATUS_SCHEDULED))
        val recalculated = ClientVisitUtils.calculateClientProfileStats(client.id, repoA.appointments.first())
        assertEquals(2, recalculated.finalizedCount)
        assertEquals(135.0, recalculated.totalSpent, 0.001)

        dbA.close()
        dbB.close()
        dbFileA.delete()
        dbFileB.delete()
    }

    @Test
    fun homeScreen_topClientsAndProfile_reflectOnlyFinalizedAppointments_acrossCreateFinalizeEditReopenAndCancel() {
        val today = LocalDate.now()
        val client = Client(
            id = "cli_top_1",
            name = "Juliana Alves",
            phone = "(31) 99999-2222",
            customSince = today.minusDays(20).toString()
        )
        val multiServiceJson = Appointment.encodeServices(
            listOf(
                AppointmentServiceEntry("s1", "Manicure", 35.0, 30),
                AppointmentServiceEntry("s2", "Pedicure", 45.0, 40)
            )
        )
        val a1 = Appointment(
            id = "top_a1",
            clientId = client.id,
            service = "Manicure + Pedicure",
            servicesJson = multiServiceJson,
            date = today.plusDays(2).toString(),
            time = "10:00",
            duration = 70,
            value = 80.0,
            status = Appointment.STATUS_SCHEDULED
        )
        val a2 = Appointment(
            id = "top_a2",
            clientId = client.id,
            service = "Escova",
            date = today.plusDays(4).toString(),
            time = "13:00",
            value = 60.0,
            status = Appointment.STATUS_SCHEDULED
        )
        val a3 = Appointment(
            id = "top_a3",
            clientId = client.id,
            service = "Hidratação",
            date = today.plusDays(6).toString(),
            time = "15:00",
            value = 90.0,
            status = "confirmado"
        )
        val unfinalizedDeposit = Transaction(
            id = "tx_future_deposit",
            type = "entrada",
            desc = "Sinal futuro",
            value = 50.0,
            date = today.toString(),
            clientId = client.id,
            appointmentId = a1.id
        )

        val apptsState = mutableStateOf(listOf(a1, a2, a3))
        val showProfile = mutableStateOf(false)
        val showApptDetail = mutableStateOf<Appointment?>(null)

        composeRule.setContent {
            PainelClientesTheme {
                HomeScreen(
                    clients = listOf(client),
                    appointments = apptsState.value,
                    transactions = listOf(unfinalizedDeposit),
                    selectedPeriod = "month",
                    onPeriodChange = {},
                    onGoToFinanceiro = {},
                    onGoToAgenda = {},
                    onGoToClientes = {},
                    onNewTransactionClick = {},
                    onAppointmentClick = {},
                    onClientClick = {},
                    onManageServices = {}
                )
                if (showProfile.value) {
                    ClientDetailSheet(
                        client = client,
                        appointments = apptsState.value,
                        transactions = listOf(unfinalizedDeposit),
                        onDismiss = {},
                        onEditClient = {},
                        onAppointmentClick = {}
                    )
                }
                showApptDetail.value?.let { appt ->
                    AppointmentDetailSheet(
                        appointment = appt,
                        allAppointments = apptsState.value,
                        client = client,
                        products = emptyList(),
                        businessName = "MARQEI",
                        onDismiss = { showApptDetail.value = null },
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
        }
        composeRule.waitForIdle()

        // 1) 3 agendamentos criados e não finalizados -> cliente não aparece como atendido/rentável no ranking
        composeRule.onNodeWithTag("home_screen").performScrollToNode(hasTestTag("top_clients_card"))
        composeRule.onNodeWithTag("top_clients_card").assertIsDisplayed()
        composeRule.onNodeWithTag("top_client_row_${client.id}").assertDoesNotExist()

        composeRule.runOnUiThread { showProfile.value = true }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("client_stat_attendances").performScrollTo().assertTextEquals("0")
        composeRule.onNodeWithTag("client_stat_total_spent").assertTextEquals(formatMoney(0.0))

        // 2) Finalizar 1 atendimento (multi-serviço R$ 80,00) -> 1 atendimento e R$ 80,00
        composeRule.runOnUiThread {
            apptsState.value = listOf(
                a1.copy(status = Appointment.STATUS_COMPLETED),
                a2,
                a3
            )
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("client_stat_attendances").performScrollTo().assertTextEquals("1")
        composeRule.onNodeWithTag("client_stat_total_spent").assertTextEquals(formatMoney(80.0))

        composeRule.runOnUiThread { showProfile.value = false }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("home_screen").performScrollToNode(hasTestTag("top_client_row_${client.id}"))
        composeRule.onNodeWithTag("top_client_row_${client.id}").assertIsDisplayed()
        composeRule.onNodeWithTag("top_client_count_${client.id}", useUnmergedTree = true)
            .assertTextEquals("1 atendimento(s)")
        composeRule.onNodeWithTag("top_client_total_${client.id}", useUnmergedTree = true)
            .assertTextEquals(formatMoney(80.0))

        // 3) Finalizar os outros 2 -> 3 atendimentos e R$ 230,00
        val a1Done = a1.copy(status = Appointment.STATUS_COMPLETED)
        val a2Done = a2.copy(status = Appointment.STATUS_COMPLETED)
        val a3Done = a3.copy(status = Appointment.STATUS_COMPLETED)
        composeRule.runOnUiThread {
            apptsState.value = listOf(a1Done, a2Done, a3Done)
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("top_client_count_${client.id}", useUnmergedTree = true)
            .assertTextEquals("3 atendimento(s)")
        composeRule.onNodeWithTag("top_client_total_${client.id}", useUnmergedTree = true)
            .assertTextEquals(formatMoney(230.0))

        // 4) Editar atendimento finalizado (valor de a2 de 60 para 75) e reabrir visualização -> continua 3
        val a2Edited = a2Done.copy(value = 75.0)
        composeRule.runOnUiThread {
            apptsState.value = listOf(a1Done, a2Edited, a3Done)
            showApptDetail.value = a1Done
        }
        composeRule.waitForIdle()
        composeRule.runOnUiThread { showApptDetail.value = null }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("top_client_count_${client.id}", useUnmergedTree = true)
            .assertTextEquals("3 atendimento(s)")
        composeRule.onNodeWithTag("top_client_total_${client.id}", useUnmergedTree = true)
            .assertTextEquals(formatMoney(245.0))

        // 5) Cancelar um 4º agendamento não realizado -> mantém 3 atendimentos
        val a4Cancelled = Appointment(
            id = "top_a4_cancelled",
            clientId = client.id,
            service = "Sobrancelha",
            date = today.plusDays(9).toString(),
            time = "17:00",
            value = 35.0,
            status = Appointment.STATUS_CANCELLED
        )
        composeRule.runOnUiThread {
            apptsState.value = listOf(a1Done, a2Edited, a3Done, a4Cancelled)
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("top_client_count_${client.id}", useUnmergedTree = true)
            .assertTextEquals("3 atendimento(s)")
        composeRule.onNodeWithTag("top_client_total_${client.id}", useUnmergedTree = true)
            .assertTextEquals(formatMoney(245.0))
    }

    @Test
    fun roomMigration5To6_preservesHistoricalAppointments_withoutMiscountingPendingAsCompleted() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_5_to_6_test.db"
        context.deleteDatabase(dbName)
        val uid = "user_mig_56"

        val v5Helper = object : SQLiteOpenHelper(context, dbName, null, 5) {
            override fun onCreate(db: SQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `clients` (
                        `id` TEXT NOT NULL, `name` TEXT NOT NULL, `phone` TEXT NOT NULL,
                        `type` TEXT NOT NULL, `notes` TEXT NOT NULL, `customSince` TEXT,
                        `customLastVisit` TEXT, `birthday` TEXT, `createdAt` INTEGER NOT NULL,
                        `ownerUid` TEXT NOT NULL DEFAULT '', `archived` INTEGER NOT NULL DEFAULT 0,
                        `archivedAt` INTEGER, `updatedAt` INTEGER NOT NULL DEFAULT 0,
                        PRIMARY KEY(`ownerUid`, `id`)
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
                        `servicesJson` TEXT NOT NULL DEFAULT '', `clientNameSnapshot` TEXT NOT NULL DEFAULT '',
                        `ownerUid` TEXT NOT NULL DEFAULT '',
                        PRIMARY KEY(`ownerUid`, `id`)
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
                        `createdAt` INTEGER NOT NULL, `clientNameSnapshot` TEXT NOT NULL DEFAULT '',
                        `ownerUid` TEXT NOT NULL DEFAULT '', PRIMARY KEY(`ownerUid`, `id`)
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
                    INSERT INTO `appointments` (`id`, `clientId`, `service`, `date`, `time`, `duration`, `value`, `paidValue`, `status`, `paymentStatus`, `notes`, `transId`, `paidAt`, `recurringFrom`, `createdAt`, `servicesJson`, `clientNameSnapshot`, `ownerUid`)
                    VALUES
                        ('hist_done', 'cli_hist', 'Escova', '2026-10-01', '10:00', 45, 70.0, 70.0, 'concluido', 'pago', '', NULL, NULL, NULL, 1700000100000, '', 'Ana', '$uid'),
                        ('hist_pending', 'cli_hist', 'Manicure', '2026-10-05', '11:00', 30, 40.0, 0.0, 'agendado', 'pendente', '', NULL, NULL, NULL, 1700000200000, '', 'Ana', '$uid'),
                        ('hist_cancelled', 'cli_hist', 'Pedicure', '2026-10-06', '14:00', 30, 45.0, 0.0, 'cancelado', 'pendente', '', NULL, NULL, NULL, 1700000300000, '', 'Ana', '$uid')
                    """.trimIndent()
                )
            }

            override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }
        v5Helper.writableDatabase.close()
        v5Helper.close()

        val db = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(*AppDatabase.ALL_MIGRATIONS)
            .allowMainThreadQueries()
            .build()

        runBlocking {
            val appts = db.appDao().getAllAppointmentsSync(uid)
            assertEquals(3, appts.size)
            val done = appts.first { it.id == "hist_done" }
            assertEquals(1700000100000L, done.updatedAt)

            val stats = ClientVisitUtils.calculateClientProfileStats("cli_hist", appts)
            assertEquals(1, stats.finalizedCount)
            assertEquals(70.0, stats.totalSpent, 0.001)
        }

        db.close()
        context.deleteDatabase(dbName)
    }
}
