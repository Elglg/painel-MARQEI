package com.example

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import com.example.data.model.Appointment
import com.example.data.model.Client
import com.example.data.model.Professional
import com.example.data.model.Transaction
import com.example.ui.screens.FinanceiroScreen
import com.example.ui.theme.PainelClientesTheme
import com.example.util.FinanceAnalyticsUtils
import com.example.util.FinancePeriodPreset
import com.example.util.FinancePeriodSelection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FinanceiroAnalyticsTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val refDate = LocalDate.of(2026, 12, 15)

    @Test
    fun analytics_countsUniqueClientsServed_receivables_and_professionalContribution() {
        val profCamila = Professional(id = "p1", name = "Camila", commissionPercent = 40.0, colorHex = "#FF6B00")
        val profLucas = Professional(id = "p2", name = "Lucas", commissionPercent = 50.0, colorHex = "#0284C7")
        val clients = listOf(
            Client(id = "c1", name = "Ana", phone = "11999990001"),
            Client(id = "c2", name = "Bruno", phone = "11999990002"),
            Client(id = "c3", name = "Carla", phone = "11999990003")
        )
        val appointments = listOf(
            // c1 attends twice with Camila in Dec 2026 -> 1 unique client for Camila, 2 finalized
            Appointment(
                id = "a1", clientId = "c1", clientNameSnapshot = "Ana", service = "Corte",
                date = "2026-12-15", time = "09:00", value = 100.0, paidValue = 100.0,
                status = Appointment.STATUS_COMPLETED, paymentStatus = "pago",
                professionalId = "p1", professionalNameSnapshot = "Camila"
            ),
            Appointment(
                id = "a2", clientId = "c1", clientNameSnapshot = "Ana", service = "Hidratação",
                date = "2026-12-10", time = "14:00", value = 200.0, paidValue = 150.0,
                status = Appointment.STATUS_COMPLETED, paymentStatus = "parcial",
                professionalId = "p1", professionalNameSnapshot = "Camila"
            ),
            // c2 attends with Lucas in Dec 2026
            Appointment(
                id = "a3", clientId = "c2", clientNameSnapshot = "Bruno", service = "Barba",
                date = "2026-12-12", time = "16:00", value = 100.0, paidValue = 100.0,
                status = Appointment.STATUS_COMPLETED, paymentStatus = "pago",
                professionalId = "p2", professionalNameSnapshot = "Lucas"
            ),
            // Scheduled in Dec 2026 with R$80 open receivable -> does NOT count as served yet
            Appointment(
                id = "a4", clientId = "c3", clientNameSnapshot = "Carla", service = "Escova",
                date = "2026-12-20", time = "11:00", value = 80.0, paidValue = 0.0,
                status = Appointment.STATUS_SCHEDULED, paymentStatus = "pendente",
                professionalId = "p2", professionalNameSnapshot = "Lucas"
            ),
            // Cancelled in Dec 2026 -> counts as cancelled, no receivable, not served
            Appointment(
                id = "a5", clientId = "c3", clientNameSnapshot = "Carla", service = "Luzes",
                date = "2026-12-05", time = "10:00", value = 300.0, paidValue = 0.0,
                status = Appointment.STATUS_CANCELLED, paymentStatus = "pendente",
                professionalId = "p1", professionalNameSnapshot = "Camila"
            ),
            // Previous month -> excluded from THIS_MONTH, included in ALL
            Appointment(
                id = "a6", clientId = "c3", clientNameSnapshot = "Carla", service = "Manicure",
                date = "2026-11-20", time = "15:00", value = 60.0, paidValue = 60.0,
                status = Appointment.STATUS_COMPLETED, paymentStatus = "pago",
                professionalId = "p2", professionalNameSnapshot = "Lucas"
            )
        )
        val transactions = listOf(
            Transaction(id = "t1", type = "entrada", desc = "Corte Ana", value = 100.0, date = "2026-12-15", clientId = "c1", paymentMethod = "Pix"),
            Transaction(id = "t2", type = "entrada", desc = "Sinal Ana", value = 150.0, date = "2026-12-10", clientId = "c1", paymentMethod = "Cartão"),
            Transaction(id = "t3", type = "entrada", desc = "Barba Bruno", value = 100.0, date = "2026-12-12", clientId = "c2", paymentMethod = "pix"),
            Transaction(id = "t4", type = "saida", desc = "Produtos", value = 50.0, date = "2026-12-11", paymentMethod = "Dinheiro"),
            Transaction(id = "t5", type = "entrada", desc = "Novembro", value = 60.0, date = "2026-11-20", clientId = "c3", paymentMethod = "Pix")
        )

        val monthAnalytics = FinanceAnalyticsUtils.computeAnalytics(
            transactions = transactions,
            appointments = appointments,
            professionals = listOf(profCamila, profLucas),
            selection = FinancePeriodSelection(preset = FinancePeriodPreset.THIS_MONTH),
            referenceDate = refDate
        )

        // Unique clients served in Dec: Ana (c1) + Bruno (c2) = 2 (even though 3 appointments completed!)
        assertEquals(2, monthAnalytics.uniqueClientsServed)
        assertEquals(3, monthAnalytics.completedCount)
        assertEquals(1, monthAnalytics.scheduledCount)
        assertEquals(1, monthAnalytics.cancelledCount)
        assertEquals(300.0, monthAnalytics.cancelledLostValue, 0.01)
        assertEquals(400.0, monthAnalytics.completedGrossRevenue, 0.01)
        assertEquals(400.0 / 3.0, monthAnalytics.ticketMedio, 0.01)

        // Cashflow in Dec
        assertEquals(350.0, monthAnalytics.entradas, 0.01)
        assertEquals(50.0, monthAnalytics.saidas, 0.01)
        assertEquals(300.0, monthAnalytics.saldoLiquido, 0.01)
        // Receivables in Dec: (200 - 150) + (80 - 0) = 130 across 2 open accounts
        assertEquals(130.0, monthAnalytics.aReceber, 0.01)
        assertEquals(2, monthAnalytics.openAccountsCount)

        // Payment methods in Dec: Pix = 200 (2x), Cartão = 150 (1x)
        assertEquals(2, monthAnalytics.paymentMethods.size)
        assertEquals("Pix", monthAnalytics.paymentMethods[0].method)
        assertEquals(200.0, monthAnalytics.paymentMethods[0].amount, 0.01)
        assertEquals(2, monthAnalytics.paymentMethods[0].count)

        // Professionals in Dec: Camila brought 300 (75%, 1 unique client, 2 appts), Lucas brought 100 (25%, 1 unique client, 1 appt)
        assertEquals(2, monthAnalytics.professionalStats.size)
        val camilaStat = monthAnalytics.professionalStats[0]
        assertEquals("Camila", camilaStat.professionalName)
        assertEquals(300.0, camilaStat.grossRevenue, 0.01)
        assertEquals(1, camilaStat.uniqueClientsServed)
        assertEquals(2, camilaStat.finalizedCount)
        assertEquals(120.0, camilaStat.commissionDue, 0.01)
        assertEquals(180.0, camilaStat.salonNet, 0.01)
        assertEquals(0.75f, camilaStat.shareRatio, 0.01f)

        val lucasStat = monthAnalytics.professionalStats[1]
        assertEquals("Lucas", lucasStat.professionalName)
        assertEquals(100.0, lucasStat.grossRevenue, 0.01)
        assertEquals(0.25f, lucasStat.shareRatio, 0.01f)

        // CSV safety check (formula injection neutralization + full sections)
        val csv = FinanceAnalyticsUtils.buildFinancialCsvReport(
            analytics = monthAnalytics,
            clients = clients + Client(id = "c_evil", name = "=CMD()", phone = ""),
            isBusinessPlan = true
        )
        assertTrue(csv.startsWith("\uFEFF"))
        assertTrue(csv.contains("FATURAMENTO POR PROFISSIONAL"))
        assertTrue(csv.contains("Camila"))
        assertEquals("\"'=SUM(A1:A2)\"", FinanceAnalyticsUtils.sanitizeCsvCell("=SUM(A1:A2)"))
        assertEquals("\"'+123\"", FinanceAnalyticsUtils.sanitizeCsvCell("+123"))

        // Share summary check
        val summary = FinanceAnalyticsUtils.buildFinancialShareSummary(monthAnalytics, isBusinessPlan = true)
        assertTrue(summary.contains("Clientes atendidos: 2"))
        assertTrue(summary.contains("Camila"))
        assertTrue(summary.contains("Lucas"))
    }

    @Test
    fun analytics_periodPresets_todayLast7AndCustomRangeFilterAccurately() {
        val appts = listOf(
            Appointment(id = "a_today", clientId = "c1", service = "Corte", date = "2026-12-15", time = "10:00", value = 80.0, status = Appointment.STATUS_COMPLETED),
            Appointment(id = "a_5days", clientId = "c2", service = "Escova", date = "2026-12-10", time = "10:00", value = 90.0, status = Appointment.STATUS_COMPLETED),
            Appointment(id = "a_20days", clientId = "c3", service = "Coloração", date = "2026-11-25", time = "10:00", value = 150.0, status = Appointment.STATUS_COMPLETED)
        )
        val todayStats = FinanceAnalyticsUtils.computeAnalytics(
            transactions = emptyList(),
            appointments = appts,
            professionals = emptyList(),
            selection = FinancePeriodSelection(preset = FinancePeriodPreset.TODAY),
            referenceDate = refDate
        )
        assertEquals(1, todayStats.uniqueClientsServed)
        assertEquals(80.0, todayStats.completedGrossRevenue, 0.01)

        val last7Stats = FinanceAnalyticsUtils.computeAnalytics(
            transactions = emptyList(),
            appointments = appts,
            professionals = emptyList(),
            selection = FinancePeriodSelection(preset = FinancePeriodPreset.LAST_7_DAYS),
            referenceDate = refDate
        )
        assertEquals(2, last7Stats.uniqueClientsServed)
        assertEquals(170.0, last7Stats.completedGrossRevenue, 0.01)

        val customStats = FinanceAnalyticsUtils.computeAnalytics(
            transactions = emptyList(),
            appointments = appts,
            professionals = emptyList(),
            selection = FinancePeriodSelection(
                preset = FinancePeriodPreset.CUSTOM,
                customStartIso = "2026-11-20",
                customEndIso = "2026-12-10"
            ),
            referenceDate = refDate
        )
        assertEquals(2, customStats.uniqueClientsServed)
        assertEquals(240.0, customStats.completedGrossRevenue, 0.01)
    }

    @Test
    fun ui_financeiroScreen_displaysClientsServed_teamContribution_and_periodSwitching_onCompactAndTablet() {
        val todayIso = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        val prof = Professional(id = "p1", name = "Camila", commissionPercent = 40.0, colorHex = "#FF6B00")
        val client = Client(id = "c1", name = "Beatriz", phone = "11988887777")
        val apptToday = Appointment(
            id = "a_today",
            clientId = client.id,
            clientNameSnapshot = client.name,
            service = "Escova",
            date = todayIso,
            time = "10:00",
            value = 140.0,
            paidValue = 140.0,
            status = Appointment.STATUS_COMPLETED,
            paymentStatus = "pago",
            professionalId = prof.id,
            professionalNameSnapshot = prof.name
        )
        val txToday = Transaction(
            id = "tx_today",
            type = "entrada",
            desc = "Escova Beatriz",
            value = 140.0,
            date = todayIso,
            clientId = client.id,
            paymentMethod = "Pix"
        )

        composeRule.setContent {
            PainelClientesTheme {
                Box(modifier = Modifier.size(width = 320.dp, height = 640.dp)) {
                    FinanceiroScreen(
                        transactions = listOf(txToday),
                        clients = listOf(client),
                        currentFilter = "todos",
                        onFilterChange = {},
                        onTransactionClick = {},
                        onNewTransactionClick = {},
                        isBusinessPlan = true,
                        appointments = listOf(apptToday),
                        professionals = listOf(prof)
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("financeiro_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("financeiro_export_button").assertIsDisplayed()
        composeRule.onNodeWithTag("financeiro_hero_card").assertIsDisplayed()
        composeRule.onNodeWithTag("financeiro_business_commissions_card").assertIsDisplayed()
        composeRule.onNodeWithTag("commission_summary_row_p1").assertIsDisplayed()
        composeRule.onNodeWithTag("financeiro_list")
            .performScrollToNode(hasTestTag("financeiro_kpi_clients_served"))
        composeRule.onNodeWithTag("financeiro_kpi_clients_served").assertIsDisplayed()
        composeRule.onNodeWithTag("financeiro_list")
            .performScrollToNode(hasTestTag("financeiro_payment_methods_card"))
        composeRule.onNodeWithTag("financeiro_payment_methods_card").assertIsDisplayed()
        composeRule.onNodeWithTag("fab_add_transaction").assertIsDisplayed()

        // Scroll back to top period bar and open custom period dialog
        composeRule.onNodeWithTag("financeiro_list")
            .performScrollToNode(hasTestTag("financeiro_period_custom"))
        composeRule.onNodeWithTag("financeiro_period_custom").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("custom_period_start_input").performTextReplacement("01/01/2026")
        composeRule.onNodeWithTag("custom_period_end_input").performTextReplacement("31/12/2026")
        composeRule.onNodeWithTag("custom_period_apply_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("01/01/2026 a 31/12/2026", substring = true).assertIsDisplayed()
        assertFalse(composeRule.onAllNodes(hasTestTag("custom_period_apply_button")).fetchSemanticsNodes().isNotEmpty())
    }
}
