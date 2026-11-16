package com.example

import android.content.Context
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.model.Appointment
import com.example.data.model.Client
import com.example.data.model.Transaction
import com.example.data.repository.AppRepository
import com.example.ui.dialogs.AppointmentDetailSheet
import com.example.ui.dialogs.ClientDetailSheet
import com.example.ui.screens.formatMoney
import com.example.ui.theme.PainelClientesTheme
import com.example.util.ClientVisitUtils
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ClientProfileIndicatorsTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun calculateClientProfileStats_excludesPendingConfirmedFutureAndCancelled_andDeduplicates() {
        val refDate = LocalDate.of(2026, 8, 19)
        val appointments = listOf(
            Appointment(
                id = "a_pending",
                clientId = "c1",
                service = "Manicure",
                date = "2026-08-18",
                time = "09:00",
                value = 40.0,
                status = Appointment.STATUS_SCHEDULED
            ),
            Appointment(
                id = "a_pendente_legacy",
                clientId = "c1",
                service = "Pedicure",
                date = "2026-08-17",
                time = "10:00",
                value = 45.0,
                status = "pendente"
            ),
            Appointment(
                id = "a_confirmed",
                clientId = "c1",
                service = "Escova",
                date = "2026-08-19",
                time = "11:00",
                value = 60.0,
                status = "confirmado"
            ),
            Appointment(
                id = "a_future_scheduled",
                clientId = "c1",
                service = "Hidratação",
                date = "2026-08-25",
                time = "14:00",
                value = 150.0,
                status = Appointment.STATUS_SCHEDULED
            ),
            Appointment(
                id = "a_cancelled",
                clientId = "c1",
                service = "Design",
                date = "2026-08-10",
                time = "15:00",
                value = 50.0,
                status = Appointment.STATUS_CANCELLED
            ),
            Appointment(
                id = "a_other_client",
                clientId = "c_other",
                service = "Corte",
                date = "2026-08-15",
                time = "16:00",
                value = 90.0,
                status = Appointment.STATUS_COMPLETED
            )
        )

        val emptyStats = ClientVisitUtils.calculateClientProfileStats("c1", appointments, refDate)
        assertEquals(0, emptyStats.finalizedCount)
        assertEquals(0.0, emptyStats.totalSpent, 0.001)
        assertEquals(0.0, emptyStats.averageTicket, 0.001)
        assertNull(emptyStats.lastVisitIsoDate)

        val done1 = Appointment(
            id = "a_done_1",
            clientId = "c1",
            service = "Manicure",
            date = "2026-07-10",
            time = "10:00",
            value = 45.0,
            status = Appointment.STATUS_COMPLETED
        )
        val done2 = Appointment(
            id = "a_done_2",
            clientId = "c1",
            service = "Manutenção gel",
            date = "2026-08-19",
            time = "15:00",
            value = 95.0,
            status = Appointment.STATUS_COMPLETED
        )
        // Include duplicate done1 id to verify deduplication
        val mixed = appointments + done1 + done2 + done1.copy(value = 45.0)
        val stats = ClientVisitUtils.calculateClientProfileStats("c1", mixed, refDate)
        assertEquals(2, stats.finalizedCount)
        assertEquals(140.0, stats.totalSpent, 0.001)
        assertEquals(70.0, stats.averageTicket, 0.001)
        assertEquals("2026-08-19", stats.lastVisitIsoDate)

        // Revert done2 back to scheduled and edit done1 value -> recalculates cleanly
        val reverted = (appointments + done1.copy(value = 60.0) + done2.copy(status = Appointment.STATUS_SCHEDULED))
        val updatedStats = ClientVisitUtils.calculateClientProfileStats("c1", reverted, refDate)
        assertEquals(1, updatedStats.finalizedCount)
        assertEquals(60.0, updatedStats.totalSpent, 0.001)
        assertEquals(60.0, updatedStats.averageTicket, 0.001)
        assertEquals("2026-07-10", updatedStats.lastVisitIsoDate)
    }

    @Test
    fun repository_recalculatesProfileIndicators_acrossFinalizeEditReopenAndCancel(): Unit = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbFile = File(context.cacheDir, "profile_indicators_repo_test.db")
        dbFile.delete()

        val uid = "user_indicators_test"
        val today = LocalDate.now()
        val pastDate1 = today.minusDays(10).toString()
        val pastDate2 = today.minusDays(3).toString()
        val futureDate = today.plusDays(4).toString()

        val db = Room.databaseBuilder(context, AppDatabase::class.java, dbFile.absolutePath)
            .allowMainThreadQueries()
            .build()
        val repo = AppRepository(db.appDao(), syncManager = null, initialUserId = uid)

        val client = Client(
            id = "client_ind_1",
            name = "Mariana",
            phone = "31999991111",
            ownerUid = uid
        )
        repo.insertClient(client)

        val a1 = Appointment(
            id = "appt_1",
            clientId = client.id,
            service = "Manicure",
            date = pastDate1,
            time = "10:00",
            value = 40.0,
            status = Appointment.STATUS_SCHEDULED,
            ownerUid = uid
        )
        val a2 = Appointment(
            id = "appt_2",
            clientId = client.id,
            service = "Pedicure",
            date = pastDate2,
            time = "14:00",
            value = 80.0,
            status = Appointment.STATUS_SCHEDULED,
            ownerUid = uid
        )
        val aFuture = Appointment(
            id = "appt_future",
            clientId = client.id,
            service = "Escova",
            date = futureDate,
            time = "16:00",
            value = 100.0,
            status = Appointment.STATUS_SCHEDULED,
            ownerUid = uid
        )
        repo.insertAppointments(listOf(a1, a2, aFuture))

        val initialStats = ClientVisitUtils.calculateClientProfileStats(client.id, repo.appointments.first())
        assertEquals(0, initialStats.finalizedCount)
        assertEquals(0.0, initialStats.totalSpent, 0.001)
        assertEquals(0.0, initialStats.averageTicket, 0.001)
        assertNull(initialStats.lastVisitIsoDate)

        // Finalize a1 and a2
        repo.updateAppointment(a1.copy(status = Appointment.STATUS_COMPLETED))
        repo.updateAppointment(a2.copy(status = Appointment.STATUS_COMPLETED))
        val afterFinalize = ClientVisitUtils.calculateClientProfileStats(client.id, repo.appointments.first())
        assertEquals(2, afterFinalize.finalizedCount)
        assertEquals(120.0, afterFinalize.totalSpent, 0.001)
        assertEquals(60.0, afterFinalize.averageTicket, 0.001)
        assertEquals(pastDate2, afterFinalize.lastVisitIsoDate)

        // Edit a1 value and reopen a2 -> 1 finalized worth 55.0
        repo.updateAppointment(a1.copy(status = Appointment.STATUS_COMPLETED, value = 55.0))
        repo.updateAppointment(a2.copy(status = Appointment.STATUS_SCHEDULED))
        val afterEditReopen = ClientVisitUtils.calculateClientProfileStats(client.id, repo.appointments.first())
        assertEquals(1, afterEditReopen.finalizedCount)
        assertEquals(55.0, afterEditReopen.totalSpent, 0.001)
        assertEquals(55.0, afterEditReopen.averageTicket, 0.001)
        assertEquals(pastDate1, afterEditReopen.lastVisitIsoDate)

        // Cancel a1 -> back to 0 across all metrics
        repo.cancelAppointment(a1.id)
        val afterCancel = ClientVisitUtils.calculateClientProfileStats(client.id, repo.appointments.first())
        assertEquals(0, afterCancel.finalizedCount)
        assertEquals(0.0, afterCancel.totalSpent, 0.001)
        assertEquals(0.0, afterCancel.averageTicket, 0.001)
        assertNull(afterCancel.lastVisitIsoDate)

        db.close()
        dbFile.delete()
    }

    @Test
    fun clientDetailSheet_updatesIndicatorsOnFinalizeEditAndRevert_andLabelsPendingAndFutureHistory() {
        val today = LocalDate.now()
        val pastDate = today.minusDays(4).toString()
        val futureDate = today.plusDays(3).toString()
        val client = Client(
            id = "c_ui_1",
            name = "Fernanda",
            phone = "(31) 98888-7777",
            customSince = today.minusDays(30).toString()
        )

        val pendingPastAppt = Appointment(
            id = "ui_pending",
            clientId = client.id,
            service = "Manicure",
            date = pastDate,
            time = "10:00",
            value = 40.0,
            status = Appointment.STATUS_SCHEDULED
        )
        val futureAppt = Appointment(
            id = "ui_future",
            clientId = client.id,
            service = "Hidratação",
            date = futureDate,
            time = "15:00",
            value = 120.0,
            status = Appointment.STATUS_SCHEDULED
        )
        val cancelledAppt = Appointment(
            id = "ui_cancelled",
            clientId = client.id,
            service = "Pedicure",
            date = pastDate,
            time = "11:00",
            value = 50.0,
            status = Appointment.STATUS_CANCELLED
        )
        // Even if a deposit/partial transaction exists before finalization, Total gasto must only count finalized appointments
        val depositTransaction = Transaction(
            id = "tx_deposit",
            type = "entrada",
            desc = "Sinal",
            value = 30.0,
            date = pastDate,
            clientId = client.id,
            appointmentId = pendingPastAppt.id
        )

        val apptsState = mutableStateOf(listOf(pendingPastAppt, futureAppt, cancelledAppt))

        composeRule.setContent {
            PainelClientesTheme {
                ClientDetailSheet(
                    client = client,
                    appointments = apptsState.value,
                    transactions = listOf(depositTransaction),
                    onDismiss = {},
                    onEditClient = {},
                    onAppointmentClick = {}
                )
            }
        }
        composeRule.waitForIdle()

        // 1) Before any finalization: 0 attendances, R$ 0,00 total, R$ 0,00 average, Nenhuma visita registrada
        composeRule.onNodeWithTag("client_stat_attendances").performScrollTo().assertTextEquals("0")
        composeRule.onNodeWithTag("client_stat_total_spent").assertTextEquals(formatMoney(0.0))
        composeRule.onNodeWithTag("client_stat_average").assertTextEquals(formatMoney(0.0))
        composeRule.onNodeWithTag("client_detail_last_visit_value").assertTextEquals("Nenhuma visita registrada")

        // Pending & future appointments remain visible in history with clear non-concluded labels
        composeRule.onNodeWithTag("client_history_status_${pendingPastAppt.id}", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithText("AGENDAMENTO PENDENTE", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("client_history_status_${futureAppt.id}", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithText("AGENDAMENTO FUTURO", useUnmergedTree = true).assertIsDisplayed()

        // 2) Finalize pendingPastAppt (R$ 40,00) + add second finalized appointment (R$ 80,00)
        val newerPastDate = today.minusDays(1).toString()
        val secondDone = Appointment(
            id = "ui_done_2",
            clientId = client.id,
            service = "Escova",
            date = newerPastDate,
            time = "16:00",
            value = 80.0,
            status = Appointment.STATUS_COMPLETED
        )
        composeRule.runOnUiThread {
            apptsState.value = listOf(
                pendingPastAppt.copy(status = Appointment.STATUS_COMPLETED),
                secondDone,
                futureAppt,
                cancelledAppt
            )
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("client_stat_attendances").performScrollTo().assertTextEquals("2")
        composeRule.onNodeWithTag("client_stat_total_spent").assertTextEquals(formatMoney(120.0))
        composeRule.onNodeWithTag("client_stat_average").assertTextEquals(formatMoney(60.0))
        composeRule.onNodeWithTag("client_detail_last_visit_value")
            .assertTextEquals(ClientVisitUtils.formatClientMetaDate(newerPastDate))
        composeRule.onNodeWithTag("client_history_status_${secondDone.id}", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onAllNodes(hasText("CONCLUÍDO"), useUnmergedTree = true).assertCountEquals(2)

        // 3) Revert secondDone back to scheduled and edit pendingPastAppt value to R$ 50,00 -> 1 attendance, R$ 50,00
        composeRule.runOnUiThread {
            apptsState.value = listOf(
                pendingPastAppt.copy(status = Appointment.STATUS_COMPLETED, value = 50.0),
                secondDone.copy(status = Appointment.STATUS_SCHEDULED),
                futureAppt,
                cancelledAppt
            )
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("client_stat_attendances").performScrollTo().assertTextEquals("1")
        composeRule.onNodeWithTag("client_stat_total_spent").assertTextEquals(formatMoney(50.0))
        composeRule.onNodeWithTag("client_stat_average").assertTextEquals(formatMoney(50.0))
        composeRule.onNodeWithTag("client_detail_last_visit_value")
            .assertTextEquals(ClientVisitUtils.formatClientMetaDate(pastDate))
        composeRule.onAllNodes(hasText("CONCLUÍDO"), useUnmergedTree = true).assertCountEquals(1)
    }

    @Test
    fun appointmentDetailSheet_displaysReopenButtonForCompletedAppointmentAndTriggersCallback() {
        val client = Client(id = "c_reopen", name = "Carla", phone = "31988886666")
        val completedAppt = Appointment(
            id = "appt_done_1",
            clientId = client.id,
            service = "Manicure",
            date = LocalDate.now().minusDays(1).toString(),
            time = "14:00",
            value = 45.0,
            status = Appointment.STATUS_COMPLETED
        )
        var reopenedId: String? = null

        composeRule.setContent {
            PainelClientesTheme {
                AppointmentDetailSheet(
                    appointment = completedAppt,
                    allAppointments = listOf(completedAppt),
                    client = client,
                    products = emptyList(),
                    businessName = "MARQEI",
                    onDismiss = {},
                    onEditAppointment = {},
                    onCancelAppointment = {},
                    onFinishAppointment = {},
                    onCloseAccount = { _, _ -> },
                    onRegisterPartialPayment = { _, _, _ -> },
                    onRegisterProductUse = { _, _ -> },
                    onViewClientProfile = {},
                    onReopenAppointment = { id -> reopenedId = id }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("reopen_appointment_button_${completedAppt.id}")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()

        assertEquals(completedAppt.id, reopenedId)
    }
}
