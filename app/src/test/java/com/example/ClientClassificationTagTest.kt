package com.example

import android.content.Context
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.model.Appointment
import com.example.data.model.AppointmentServiceEntry
import com.example.data.model.Client
import com.example.data.repository.AppRepository
import com.example.data.sync.FirestoreSyncManager
import com.example.ui.dialogs.ClientDetailSheet
import com.example.ui.dialogs.FullScreenClientSelectorDialog
import com.example.ui.screens.ClientesScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.theme.PainelClientesTheme
import com.example.util.ClientVisitUtils
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ClientClassificationTagTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun resolveClientClassificationType_countsOnlyUniqueFinalizedAttendances_for0_1_2_3() {
        val today = LocalDate.now()
        val multiServiceJson = Appointment.encodeServices(
            listOf(
                AppointmentServiceEntry("s1", "Manicure", 40.0, 30),
                AppointmentServiceEntry("s2", "Pedicure", 45.0, 40),
                AppointmentServiceEntry("s3", "Spa dos Pés", 55.0, 30)
            )
        )

        val nonFinalizedNoise = listOf(
            Appointment(
                id = "a_sched",
                clientId = "c1",
                service = "Escova",
                date = today.plusDays(2).toString(),
                time = "10:00",
                status = Appointment.STATUS_SCHEDULED
            ),
            Appointment(
                id = "a_pend",
                clientId = "c1",
                service = "Corte",
                date = today.toString(),
                time = "11:00",
                status = "pendente"
            ),
            Appointment(
                id = "a_conf",
                clientId = "c1",
                service = "Hidratação",
                date = today.plusDays(1).toString(),
                time = "14:00",
                status = "confirmado"
            ),
            Appointment(
                id = "a_canc",
                clientId = "c1",
                service = "Design",
                date = today.minusDays(5).toString(),
                time = "16:00",
                status = Appointment.STATUS_CANCELLED
            ),
            Appointment(
                id = "a_other_client_1",
                clientId = "c_other",
                service = "Manicure",
                date = today.minusDays(1).toString(),
                time = "09:00",
                status = Appointment.STATUS_COMPLETED
            ),
            Appointment(
                id = "a_other_client_2",
                clientId = "c_other",
                service = "Pedicure",
                date = today.toString(),
                time = "10:00",
                status = Appointment.STATUS_COMPLETED
            )
        )

        // 0 atendimentos finalizados -> Novo cliente
        assertEquals(Client.TYPE_NEW, ClientVisitUtils.resolveClientClassificationType("c1", nonFinalizedNoise))

        // 1 atendimento finalizado (mesmo com 3 serviços e duplicado na lista) -> Novo cliente
        val finalized1 = Appointment(
            id = "a_done_1",
            clientId = "c1",
            service = "Manicure + Pedicure + Spa dos Pés",
            servicesJson = multiServiceJson,
            date = today.minusDays(4).toString(),
            time = "09:00",
            value = 140.0,
            status = Appointment.STATUS_COMPLETED
        )
        assertEquals(
            Client.TYPE_NEW,
            ClientVisitUtils.resolveClientClassificationType("c1", nonFinalizedNoise + finalized1 + finalized1)
        )

        // 2 atendimentos finalizados -> Recorrente
        val finalized2 = Appointment(
            id = "a_done_2",
            clientId = "c1",
            service = "Escova",
            date = today.minusDays(2).toString(),
            time = "15:00",
            value = 70.0,
            status = Appointment.STATUS_COMPLETED
        )
        assertEquals(
            Client.TYPE_RECURRING,
            ClientVisitUtils.resolveClientClassificationType("c1", nonFinalizedNoise + finalized1 + finalized2)
        )

        // 3 atendimentos finalizados -> Recorrente
        val finalized3 = Appointment(
            id = "a_done_3",
            clientId = "c1",
            service = "Hidratação",
            date = today.toString(),
            time = "17:00",
            value = 90.0,
            status = Appointment.STATUS_COMPLETED
        )
        assertEquals(
            Client.TYPE_RECURRING,
            ClientVisitUtils.resolveClientClassificationType("c1", nonFinalizedNoise + finalized1 + finalized2 + finalized3)
        )
    }

    @Test
    fun repositoryAndSync_updateClassificationAutomatically_acrossFinalizeReopenCancelDeleteLoginAndCrossDevice(): Unit = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbFileA = File(context.cacheDir, "client_tag_device_a.db")
        val dbFileB = File(context.cacheDir, "client_tag_device_b.db")
        dbFileA.delete()
        dbFileB.delete()

        val uidA = "user_tag_a"
        val uidB = "user_tag_b"
        val today = LocalDate.now()

        var dbA = Room.databaseBuilder(context, AppDatabase::class.java, dbFileA.absolutePath)
            .allowMainThreadQueries()
            .build()
        var repoA = AppRepository(dbA.appDao(), syncManager = null, initialUserId = uidA)

        // Mesmo tentando salvar manualmente como "recorrente" sem atendimentos, prevalece o histórico real ("novo")
        val client = Client(
            id = "cli_1",
            name = "Beatriz Martins",
            phone = "31999991111",
            type = Client.TYPE_RECURRING,
            ownerUid = uidA
        )
        repoA.insertClient(client)
        assertEquals(Client.TYPE_NEW, repoA.getClientById(client.id)?.type)

        // Mesmo cliente em outra conta permanece isolado
        repoA.setActiveUser(uidB)
        repoA.insertClient(client.copy(type = Client.TYPE_NEW, ownerUid = uidB))
        assertEquals(Client.TYPE_NEW, repoA.getClientById(client.id)?.type)
        repoA.setActiveUser(uidA)

        val multiServiceJson = Appointment.encodeServices(
            listOf(
                AppointmentServiceEntry("s1", "Corte", 80.0, 45),
                AppointmentServiceEntry("s2", "Escova", 60.0, 30)
            )
        )
        val appt1 = Appointment(
            id = "ap_1",
            clientId = client.id,
            service = "Corte + Escova",
            servicesJson = multiServiceJson,
            date = today.minusDays(5).toString(),
            time = "10:00",
            value = 140.0,
            status = Appointment.STATUS_SCHEDULED,
            ownerUid = uidA
        )
        val appt2 = Appointment(
            id = "ap_2",
            clientId = client.id,
            service = "Manicure",
            date = today.minusDays(2).toString(),
            time = "14:00",
            value = 45.0,
            status = "confirmado",
            ownerUid = uidA
        )
        val appt3 = Appointment(
            id = "ap_3",
            clientId = client.id,
            service = "Pedicure",
            date = today.plusDays(2).toString(),
            time = "16:00",
            value = 50.0,
            status = Appointment.STATUS_SCHEDULED,
            ownerUid = uidA
        )

        // 0 finalizados -> novo
        repoA.insertAppointments(listOf(appt1, appt2, appt3))
        assertEquals(Client.TYPE_NEW, repoA.getClientById(client.id)?.type)

        // 1 finalizado (multi-serviço) -> continua novo
        repoA.updateAppointment(dbA.appDao().getAppointmentById(appt1.id, uidA)!!.copy(status = Appointment.STATUS_COMPLETED))
        assertEquals(Client.TYPE_NEW, repoA.getClientById(client.id)?.type)

        // Editar/reabrir registro de appt1 já finalizado não duplica contagem -> continua novo
        repoA.saveAppointment(dbA.appDao().getAppointmentById(appt1.id, uidA)!!.copy(notes = "Cliente pontual"))
        assertEquals(Client.TYPE_NEW, repoA.getClientById(client.id)?.type)

        // 2 finalizados -> muda automaticamente para recorrente
        repoA.updateAppointment(dbA.appDao().getAppointmentById(appt2.id, uidA)!!.copy(status = Appointment.STATUS_COMPLETED))
        assertEquals(Client.TYPE_RECURRING, repoA.getClientById(client.id)?.type)

        // 3 finalizados -> continua recorrente
        repoA.updateAppointment(dbA.appDao().getAppointmentById(appt3.id, uidA)!!.copy(status = Appointment.STATUS_COMPLETED))
        assertEquals(Client.TYPE_RECURRING, repoA.getClientById(client.id)?.type)

        // Editar dados cadastrais do cliente tentando forçar "novo" preserva "recorrente" pelo histórico real
        val savedRecurrent = repoA.getClientById(client.id)!!
        repoA.saveClient(savedRecurrent.copy(name = "Beatriz M.", type = Client.TYPE_NEW))
        assertEquals(Client.TYPE_RECURRING, repoA.getClientById(client.id)?.type)

        // Outro usuário com o mesmo clientId continua isolado como "novo"
        repoA.setActiveUser(uidB)
        assertEquals(Client.TYPE_NEW, repoA.getClientById(client.id)?.type)

        // Logout -> Login + fechamento/reabertura do banco preserva classificação "recorrente"
        repoA.setActiveUser(null)
        dbA.close()
        dbA = Room.databaseBuilder(context, AppDatabase::class.java, dbFileA.absolutePath)
            .allowMainThreadQueries()
            .build()
        repoA = AppRepository(dbA.appDao(), syncManager = null, initialUserId = uidA)
        repoA.recalculateAllClientsDerivedFields()
        assertEquals(Client.TYPE_RECURRING, repoA.getClientById(client.id)?.type)

        // Reabrir appt2 e appt3 (voltando para 1 finalizado) -> volta para "novo"
        repoA.updateAppointment(dbA.appDao().getAppointmentById(appt3.id, uidA)!!.copy(status = Appointment.STATUS_SCHEDULED))
        assertEquals(Client.TYPE_RECURRING, repoA.getClientById(client.id)?.type) // ainda 2
        repoA.updateAppointment(dbA.appDao().getAppointmentById(appt2.id, uidA)!!.copy(status = Appointment.STATUS_SCHEDULED))
        assertEquals(Client.TYPE_NEW, repoA.getClientById(client.id)?.type) // caiu para 1

        // Finalizar appt2 novamente -> recorrente; cancelar appt2 -> volta para novo
        repoA.updateAppointment(dbA.appDao().getAppointmentById(appt2.id, uidA)!!.copy(status = Appointment.STATUS_COMPLETED))
        assertEquals(Client.TYPE_RECURRING, repoA.getClientById(client.id)?.type)
        repoA.cancelAppointment(appt2.id)
        assertEquals(Client.TYPE_NEW, repoA.getClientById(client.id)?.type)

        // Finalizar appt2 novamente -> recorrente; excluir appt2 -> volta para novo
        repoA.updateAppointment(dbA.appDao().getAppointmentById(appt2.id, uidA)!!.copy(status = Appointment.STATUS_COMPLETED))
        assertEquals(Client.TYPE_RECURRING, repoA.getClientById(client.id)?.type)
        repoA.deleteAppointment(appt2.id)
        assertEquals(Client.TYPE_NEW, repoA.getClientById(client.id)?.type)

        // Re-finalizar appt3 -> volta para recorrente (2 finalizados: appt1 e appt3) e testar sincronização em Dispositivo B
        repoA.updateAppointment(dbA.appDao().getAppointmentById(appt3.id, uidA)!!.copy(status = Appointment.STATUS_COMPLETED))
        assertEquals(Client.TYPE_RECURRING, repoA.getClientById(client.id)?.type)

        val dbB = Room.databaseBuilder(context, AppDatabase::class.java, dbFileB.absolutePath)
            .allowMainThreadQueries()
            .build()
        val syncManagerB = FirestoreSyncManager(context, dbB.appDao())
        // Simula Dispositivo B recebendo documento de cliente antigo com tag "novo" + agendamentos sincronizados
        dbB.appDao().insertClient(repoA.getClientById(client.id)!!.copy(type = Client.TYPE_NEW))
        dbB.appDao().insertAppointments(dbA.appDao().getAllAppointmentsSync(uidA))
        syncManagerB.reconcileClientDerivedFields(uidA, pushToRemote = false)
        assertEquals(Client.TYPE_RECURRING, dbB.appDao().getClientById(client.id, uidA)?.type)

        // Simula Dispositivo B recebendo cancelamento remoto de appt3 -> volta para "novo"
        dbB.appDao().insertAppointment(
            dbA.appDao().getAppointmentById(appt3.id, uidA)!!.copy(status = Appointment.STATUS_CANCELLED)
        )
        syncManagerB.reconcileClientDerivedFields(uidA, targetClientIds = listOf(client.id), pushToRemote = false)
        assertEquals(Client.TYPE_NEW, dbB.appDao().getClientById(client.id, uidA)?.type)

        // Backup/Restore com dado legado desatualizado normaliza a TAG
        val backupJson = repoA.exportFullBackupJson().replace("\"recorrente\"", "\"novo\"")
        val restoreResult = repoA.restoreFullBackupJson(backupJson, replaceAll = true)
        assertEquals(true, restoreResult.success)
        assertEquals(Client.TYPE_RECURRING, repoA.getClientById(client.id)?.type)
        assertEquals(2, ClientVisitUtils.calculateClientProfileStats(client.id, repoA.appointments.first()).finalizedCount)

        dbA.close()
        dbB.close()
        dbFileA.delete()
        dbFileB.delete()
    }

    @Test
    fun uiScreensAndDialogs_reflectAutomaticClassificationAcross_0_1_2_3_FinalizedAttendances() {
        val today = LocalDate.now()
        val client = Client(
            id = "ui_cli_1",
            name = "Camila Nogueira",
            phone = "31999990000",
            type = Client.TYPE_NEW,
            customSince = today.minusDays(15).toString()
        )

        val appts0 = listOf(
            Appointment(
                id = "u1",
                clientId = client.id,
                service = "Manicure",
                date = today.plusDays(1).toString(),
                time = "10:00",
                value = 50.0,
                status = Appointment.STATUS_SCHEDULED
            ),
            Appointment(
                id = "u2",
                clientId = client.id,
                service = "Pedicure",
                date = today.plusDays(2).toString(),
                time = "11:00",
                value = 60.0,
                status = "confirmado"
            ),
            Appointment(
                id = "u3",
                clientId = client.id,
                service = "Escova",
                date = today.plusDays(3).toString(),
                time = "15:00",
                value = 80.0,
                status = Appointment.STATUS_SCHEDULED
            )
        )
        val appts1 = appts0.mapIndexed { idx, a ->
            if (idx == 0) a.copy(status = Appointment.STATUS_COMPLETED) else a
        }
        val appts2 = appts1.mapIndexed { idx, a ->
            if (idx == 1) a.copy(status = Appointment.STATUS_COMPLETED) else a
        }
        val appts3 = appts2.mapIndexed { idx, a ->
            if (idx == 2) a.copy(status = Appointment.STATUS_COMPLETED) else a
        }

        val appointmentsState = mutableStateOf(appts0)
        val filterState = mutableStateOf("all")
        val showProfileState = mutableStateOf(false)
        val showSelectorState = mutableStateOf(false)
        val showHomeState = mutableStateOf(false)

        composeRule.setContent {
            PainelClientesTheme {
                if (showHomeState.value) {
                    HomeScreen(
                        clients = listOf(client),
                        appointments = appointmentsState.value,
                        transactions = emptyList(),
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
                } else {
                    ClientesScreen(
                        clients = listOf(client),
                        transactions = emptyList(),
                        searchQuery = "",
                        onSearchChange = {},
                        currentFilter = filterState.value,
                        onFilterChange = { filterState.value = it },
                        onClientClick = {},
                        onNewClientClick = {},
                        appointments = appointmentsState.value
                    )
                }

                if (showProfileState.value) {
                    ClientDetailSheet(
                        client = client,
                        appointments = appointmentsState.value,
                        transactions = emptyList(),
                        onDismiss = { showProfileState.value = false },
                        onEditClient = {},
                        onAppointmentClick = {}
                    )
                }

                if (showSelectorState.value) {
                    FullScreenClientSelectorDialog(
                        clients = listOf(client),
                        selectedClient = null,
                        onClientSelected = {},
                        onDismiss = { showSelectorState.value = false },
                        appointments = appointmentsState.value
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // 0 finalizados: lista = NOVO, filtro Novos inclui, Recorrentes vazio
        composeRule.onNodeWithTag("client_type_badge_${client.id}", useUnmergedTree = true)
            .assertTextEquals("NOVO")
        composeRule.onNodeWithTag("filter_chip_novo").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("client_item_${client.id}").assertIsDisplayed()
        composeRule.onNodeWithTag("filter_chip_recorrente").performClick()
        composeRule.waitForIdle()
        composeRule.onAllNodesWithTag("client_item_${client.id}").assertCountEquals(0)

        // Perfil e seletor com 0 finalizados -> NOVO (abertos sequencialmente como no app real)
        composeRule.runOnUiThread {
            filterState.value = "all"
            showProfileState.value = true
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("client_detail_type_badge", useUnmergedTree = true)
            .assertTextEquals("NOVO")

        composeRule.runOnUiThread {
            showProfileState.value = false
            showSelectorState.value = true
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("selector_client_type_badge_${client.id}", useUnmergedTree = true)
            .assertTextEquals("NOVO")

        // 1 finalizado -> ainda NOVO em tudo
        composeRule.runOnUiThread {
            appointmentsState.value = appts1
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("selector_client_type_badge_${client.id}", useUnmergedTree = true)
            .assertTextEquals("NOVO")

        composeRule.runOnUiThread {
            showSelectorState.value = false
            showProfileState.value = true
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("client_detail_type_badge", useUnmergedTree = true)
            .assertTextEquals("NOVO")

        composeRule.runOnUiThread { showProfileState.value = false }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("client_type_badge_${client.id}", useUnmergedTree = true)
            .assertTextEquals("NOVO")

        // 2 finalizados -> muda para RECORRENTE em tudo + filtro Recorrentes inclui
        composeRule.runOnUiThread {
            appointmentsState.value = appts2
            showProfileState.value = true
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("client_detail_type_badge", useUnmergedTree = true)
            .assertTextEquals("RECORRENTE")

        composeRule.runOnUiThread {
            showProfileState.value = false
            showSelectorState.value = true
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("selector_client_type_badge_${client.id}", useUnmergedTree = true)
            .assertTextEquals("RECORRENTE")

        composeRule.runOnUiThread {
            showSelectorState.value = false
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("client_type_badge_${client.id}", useUnmergedTree = true)
            .assertTextEquals("RECORRENTE")

        composeRule.runOnUiThread { filterState.value = "recorrente" }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("client_item_${client.id}").assertIsDisplayed()
        composeRule.onNodeWithTag("filter_chip_novo").performClick()
        composeRule.waitForIdle()
        composeRule.onAllNodesWithTag("client_item_${client.id}").assertCountEquals(0)

        // 3 finalizados -> continua RECORRENTE e Home não exibe mais badge "novo"
        composeRule.runOnUiThread {
            appointmentsState.value = appts3
            showProfileState.value = true
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("client_detail_type_badge", useUnmergedTree = true)
            .assertTextEquals("RECORRENTE")

        composeRule.runOnUiThread {
            showProfileState.value = false
            showSelectorState.value = true
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("selector_client_type_badge_${client.id}", useUnmergedTree = true)
            .assertTextEquals("RECORRENTE")

        composeRule.runOnUiThread {
            showSelectorState.value = false
            showHomeState.value = true
        }
        composeRule.waitForIdle()
        composeRule.onAllNodesWithTag("home_new_client_appt_badge_u1", useUnmergedTree = true).assertCountEquals(0)
        composeRule.onAllNodesWithTag("home_upcoming_client_badge_u3", useUnmergedTree = true).assertCountEquals(0)

        // Home com 1 finalizado volta a mostrar badge "novo" no agendamento futuro u3
        composeRule.runOnUiThread {
            appointmentsState.value = appts1
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("home_upcoming_client_badge_u3", useUnmergedTree = true).assertIsDisplayed()
    }
}
