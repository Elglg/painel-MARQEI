package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.model.Appointment
import com.example.data.model.Client
import com.example.data.repository.AppRepository
import com.example.ui.dialogs.AppointmentDetailSheet
import com.example.ui.dialogs.ClientDetailSheet
import com.example.ui.theme.PainelClientesTheme
import com.example.util.ClientVisitUtils
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ClientLastVisitTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun clientVisitUtils_ignoresFuturePendingConfirmedAndCancelledAppointments() {
        val referenceDate = LocalDate.of(2026, 8, 19)
        val appointments = listOf(
            // Other client's finalized appointment (must be ignored)
            Appointment(
                id = "a_other",
                clientId = "c_other",
                service = "Escova",
                date = "2026-08-18",
                time = "10:00",
                status = Appointment.STATUS_COMPLETED
            ),
            // Future appointment even if status is concluded (must be ignored)
            Appointment(
                id = "a_future",
                clientId = "c1",
                service = "Hidratação",
                date = "2026-08-25",
                time = "14:00",
                status = Appointment.STATUS_COMPLETED
            ),
            // Cancelled appointment (must be ignored)
            Appointment(
                id = "a_cancelled",
                clientId = "c1",
                service = "Pedicure",
                date = "2026-08-15",
                time = "11:00",
                status = Appointment.STATUS_CANCELLED
            ),
            // Pending / scheduled appointment (must be ignored)
            Appointment(
                id = "a_scheduled",
                clientId = "c1",
                service = "Manicure",
                date = "2026-08-17",
                time = "09:00",
                status = Appointment.STATUS_SCHEDULED
            ),
            // Confirmed appointment (must be ignored)
            Appointment(
                id = "a_confirmed",
                clientId = "c1",
                service = "Manicure",
                date = "2026-08-16",
                time = "09:00",
                status = "confirmado"
            ),
            // Valid finalized earlier visit
            Appointment(
                id = "a_old_done",
                clientId = "c1",
                service = "Manicure",
                date = "2026-06-10",
                time = "10:00",
                status = Appointment.STATUS_COMPLETED
            ),
            // Valid finalized most recent visit
            Appointment(
                id = "a_recent_done",
                clientId = "c1",
                service = "Manutenção gel",
                date = "2026-07-25",
                time = "17:00",
                status = Appointment.STATUS_COMPLETED
            )
        )

        val calculated = ClientVisitUtils.calculateLastVisitDate(
            clientId = "c1",
            appointments = appointments,
            referenceDate = referenceDate
        )
        assertEquals("2026-07-25", calculated)

        // When client only has non-finalized/future appointments -> null
        val noneQualifying = ClientVisitUtils.calculateLastVisitDate(
            clientId = "c2",
            appointments = listOf(
                Appointment(
                    id = "c2_sched",
                    clientId = "c2",
                    service = "Corte",
                    date = "2026-08-10",
                    time = "10:00",
                    status = Appointment.STATUS_SCHEDULED
                )
            ),
            referenceDate = referenceDate
        )
        assertNull(noneQualifying)

        // Registration date resolution without fabricating dates
        val zone = ZoneId.of("America/Sao_Paulo")
        val createdMillis = LocalDate.of(2026, 5, 24).atStartOfDay(zone).toInstant().toEpochMilli()
        val clientFromCreatedAt = Client(id = "c1", name = "Elaine", customSince = null, createdAt = createdMillis)
        assertEquals("2026-05-24", ClientVisitUtils.resolveClientSinceDate(clientFromCreatedAt, zone))

        val clientCustomSince = clientFromCreatedAt.copy(customSince = "2026-01-12")
        assertEquals("2026-01-12", ClientVisitUtils.resolveClientSinceDate(clientCustomSince, zone))

        val clientWithoutDates = Client(id = "c3", name = "Sem Data", customSince = null, createdAt = 0L)
        assertNull(ClientVisitUtils.resolveClientSinceDate(clientWithoutDates, zone))

        // Display format check
        assertEquals(
            ClientVisitUtils.formatClientMetaDate("2026-07-25"),
            ClientVisitUtils.formatClientMetaDate(calculated)
        )
    }

    @Test
    fun appRepository_recalculatesAndPersistsClientLastVisit_whenFinalizedEditedReopenedCancelledOrDeleted() = runBlocking<Unit> {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbFile = File(context.cacheDir, "last_visit_persistence_test.db")
        dbFile.delete()

        val uid = "user_visit_test"
        val today = LocalDate.now()
        val olderDate = today.minusDays(15).toString()
        val newerDate = today.minusDays(2).toString()
        val futureDate = today.plusDays(5).toString()

        var db = Room.databaseBuilder(context, AppDatabase::class.java, dbFile.absolutePath)
            .allowMainThreadQueries()
            .build()
        var repo = AppRepository(db.appDao(), syncManager = null, initialUserId = uid)

        val client = Client(
            id = "client_1",
            name = "Elaine",
            phone = "31999990000",
            customSince = today.minusDays(60).toString(),
            ownerUid = uid
        )
        repo.insertClient(client)

        val olderAppt = Appointment(
            id = "appt_old",
            clientId = client.id,
            service = "Manicure",
            date = olderDate,
            time = "10:00",
            status = Appointment.STATUS_SCHEDULED,
            ownerUid = uid
        )
        val newerAppt = Appointment(
            id = "appt_new",
            clientId = client.id,
            service = "Pedicure",
            date = newerDate,
            time = "15:00",
            status = Appointment.STATUS_SCHEDULED,
            ownerUid = uid
        )
        val futureAppt = Appointment(
            id = "appt_future",
            clientId = client.id,
            service = "Escova",
            date = futureDate,
            time = "16:00",
            status = Appointment.STATUS_COMPLETED,
            ownerUid = uid
        )

        repo.insertAppointments(listOf(olderAppt, newerAppt, futureAppt))
        // Future completed + past scheduled should leave customLastVisit null
        assertNull(repo.getClientById(client.id)?.customLastVisit)

        // Finalize older appointment -> customLastVisit becomes olderDate
        repo.updateAppointment(olderAppt.copy(status = Appointment.STATUS_COMPLETED))
        assertEquals(olderDate, repo.getClientById(client.id)?.customLastVisit)

        // Finalize newer appointment -> customLastVisit advances to newerDate
        repo.updateAppointment(newerAppt.copy(status = Appointment.STATUS_COMPLETED))
        assertEquals(newerDate, repo.getClientById(client.id)?.customLastVisit)

        // Simulate closing and reopening the app / Room database
        db.close()
        db = Room.databaseBuilder(context, AppDatabase::class.java, dbFile.absolutePath)
            .allowMainThreadQueries()
            .build()
        repo = AppRepository(db.appDao(), syncManager = null, initialUserId = uid)
        assertEquals(newerDate, repo.getClientById(client.id)?.customLastVisit)

        // Reopen newer appointment back to scheduled -> recalculates back to olderDate
        repo.updateAppointment(newerAppt.copy(status = Appointment.STATUS_SCHEDULED))
        assertEquals(olderDate, repo.getClientById(client.id)?.customLastVisit)

        // Edit older appointment to future date -> no valid past finalized visit left -> null
        repo.updateAppointment(olderAppt.copy(status = Appointment.STATUS_COMPLETED, date = futureDate))
        assertNull(repo.getClientById(client.id)?.customLastVisit)

        // Move older appointment back to olderDate completed, then cancel -> null
        repo.updateAppointment(olderAppt.copy(status = Appointment.STATUS_COMPLETED, date = olderDate))
        assertEquals(olderDate, repo.getClientById(client.id)?.customLastVisit)
        repo.cancelAppointment(olderAppt.id)
        assertNull(repo.getClientById(client.id)?.customLastVisit)

        // Finalize newer appointment then delete it -> null
        repo.updateAppointment(newerAppt.copy(status = Appointment.STATUS_COMPLETED))
        assertEquals(newerDate, repo.getClientById(client.id)?.customLastVisit)
        repo.deleteAppointment(newerAppt.id)
        assertNull(repo.getClientById(client.id)?.customLastVisit)

        db.close()
        dbFile.delete()
    }

    @Test
    fun clientDetailSheet_displaysRegistrationDateLatestFinalizedVisitOrEmptyState() {
        val zone = ZoneId.systemDefault()
        val createdMillis = LocalDate.of(2026, 5, 24).atStartOfDay(zone).toInstant().toEpochMilli()
        val client = Client(
            id = "c_sheet_1",
            name = "Elaine",
            phone = "(31) 9129-8861",
            customSince = null,
            createdAt = createdMillis
        )
        val pendingOnly = listOf(
            Appointment(
                id = "p1",
                clientId = client.id,
                service = "Manutenção gel",
                date = LocalDate.now().plusDays(1).toString(),
                time = "17:00",
                status = Appointment.STATUS_SCHEDULED
            )
        )

        var appointmentsState = androidx.compose.runtime.mutableStateOf(pendingOnly)

        composeRule.setContent {
            PainelClientesTheme {
                ClientDetailSheet(
                    client = client,
                    appointments = appointmentsState.value,
                    transactions = emptyList(),
                    onDismiss = {},
                    onEditClient = {},
                    onAppointmentClick = {}
                )
            }
        }
        composeRule.waitForIdle()

        val expectedSince = ClientVisitUtils.formatClientMetaDate("2026-05-24")
        composeRule.onNodeWithTag("client_visit_info_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("client_detail_since_value").assertTextEquals(expectedSince)
        composeRule.onNodeWithTag("client_detail_last_visit_value").assertTextEquals("Nenhuma visita registrada")

        // Now finalize an appointment on a past date -> UI immediately updates Última visita
        val finalizedDate = LocalDate.now().minusDays(3).toString()
        val finalizedAppt = Appointment(
            id = "f1",
            clientId = client.id,
            service = "Manicure",
            date = finalizedDate,
            time = "14:00",
            status = Appointment.STATUS_COMPLETED
        )
        composeRule.runOnUiThread {
            appointmentsState.value = pendingOnly + finalizedAppt
        }
        composeRule.waitForIdle()

        val expectedLastVisit = ClientVisitUtils.formatClientMetaDate(finalizedDate)
        composeRule.onNodeWithTag("client_detail_last_visit_value").assertTextEquals(expectedLastVisit)
    }

    @Test
    fun appointmentDetailSheet_neverUsesPendingOrFutureAppointmentDateAsLastVisit() {
        val futureDate = LocalDate.now().plusDays(7).toString()
        val pastCompletedDate = LocalDate.now().minusDays(10).toString()
        val client = Client(
            id = "c_appt_1",
            name = "Elaine",
            phone = "(31) 9129-8861",
            customSince = "2026-05-24"
        )
        val pendingAppt = Appointment(
            id = "a_pending",
            clientId = client.id,
            service = "Manutenção gel",
            date = futureDate,
            time = "17:00",
            duration = 60,
            value = 100.0,
            status = Appointment.STATUS_SCHEDULED
        )

        val allApptsState = androidx.compose.runtime.mutableStateOf(listOf(pendingAppt))

        composeRule.setContent {
            PainelClientesTheme {
                AppointmentDetailSheet(
                    appointment = pendingAppt,
                    allAppointments = allApptsState.value,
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
                    onViewClientProfile = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("appt_detail_client_meta_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("appt_detail_client_since_value")
            .assertTextEquals(ClientVisitUtils.formatClientMetaDate("2026-05-24"))
        composeRule.onNodeWithTag("appt_detail_last_visit_value")
            .assertTextEquals("Nenhuma visita registrada")

        // Adding a finalized past visit updates Última visita without using pendingAppt.date
        val pastCompleted = Appointment(
            id = "a_done",
            clientId = client.id,
            service = "Pedicure",
            date = pastCompletedDate,
            time = "10:00",
            status = Appointment.STATUS_COMPLETED
        )
        composeRule.runOnUiThread {
            allApptsState.value = listOf(pendingAppt, pastCompleted)
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("appt_detail_last_visit_value")
            .assertTextEquals(ClientVisitUtils.formatClientMetaDate(pastCompletedDate))
    }
}
