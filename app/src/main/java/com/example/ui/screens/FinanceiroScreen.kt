package com.example.ui.screens

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Appointment
import com.example.data.model.Client
import com.example.data.model.Professional
import com.example.data.model.Transaction
import com.example.ui.theme.AppBackground
import com.example.ui.theme.AppBorder
import com.example.ui.theme.GreenSoft
import com.example.ui.theme.GreenSuccess
import com.example.ui.theme.OrangeDeep
import com.example.ui.theme.OrangePrimary
import com.example.ui.theme.RedDanger
import com.example.ui.theme.RedSoft
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSoft
import com.example.util.FinanceAnalyticsUtils
import com.example.util.FinancePeriodPreset
import com.example.util.FinancePeriodSelection
import com.example.util.safeCopyToClipboard
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@Composable
fun FinanceiroScreen(
    transactions: List<Transaction>,
    clients: List<Client>,
    currentFilter: String,
    onFilterChange: (String) -> Unit,
    onTransactionClick: (Transaction) -> Unit,
    onNewTransactionClick: () -> Unit,
    isBusinessPlan: Boolean = false,
    appointments: List<Appointment> = emptyList(),
    professionals: List<Professional> = emptyList(),
    initialPeriodSelection: FinancePeriodSelection = FinancePeriodSelection(preset = FinancePeriodPreset.THIS_MONTH)
) {
    val context = LocalContext.current
    var periodSelection by remember { mutableStateOf(initialPeriodSelection) }
    var showCustomRangeDialog by remember { mutableStateOf(false) }
    var showExportSheet by remember { mutableStateOf(false) }

    val analytics = remember(transactions, appointments, professionals, periodSelection) {
        FinanceAnalyticsUtils.computeAnalytics(
            transactions = transactions,
            appointments = appointments,
            professionals = professionals,
            selection = periodSelection
        )
    }

    val clientMap = remember(clients) { clients.associateBy { it.id } }

    val filtered = remember(analytics.filteredTransactions, currentFilter) {
        when (currentFilter) {
            "entrada" -> analytics.filteredTransactions.filter { it.type == "entrada" }
            "saida" -> analytics.filteredTransactions.filter { it.type == "saida" }
            else -> analytics.filteredTransactions
        }
    }

    val csvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            try {
                val csvContent = FinanceAnalyticsUtils.buildFinancialCsvReport(
                    analytics = analytics,
                    clients = clients,
                    isBusinessPlan = isBusinessPlan
                )
                context.contentResolver.openOutputStream(uri)?.use { stream ->
                    stream.write(csvContent.toByteArray(Charsets.UTF_8))
                }
                Toast.makeText(context, "Planilha financeira salva com sucesso!", Toast.LENGTH_SHORT).show()
            } catch (_: Throwable) {
                Toast.makeText(context, "Não foi possível salvar a planilha.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AppBackground)
            .testTag("financeiro_screen")
    ) {
        LazyColumn(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .widthIn(max = 880.dp)
                .fillMaxSize()
                .padding(horizontal = 16.dp)
                .testTag("financeiro_list"),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                FinanceHeaderBar(
                    periodDescription = analytics.periodDescription,
                    onExportClick = { showExportSheet = true }
                )
            }

            item {
                FinancePeriodSelectorBar(
                    selection = periodSelection,
                    onSelectPreset = { preset ->
                        if (preset == FinancePeriodPreset.CUSTOM) {
                            showCustomRangeDialog = true
                        } else {
                            periodSelection = FinancePeriodSelection(preset = preset)
                        }
                    }
                )
            }

            item {
                FinanceHeroCashflowCard(analytics = analytics)
            }

            val showCommissionCard = isBusinessPlan && (
                professionals.isNotEmpty() ||
                    appointments.any { !it.professionalId.isNullOrBlank() || it.professionalNameSnapshot.isNotBlank() }
                )
            if (showCommissionCard) {
                item {
                    ProfessionalContributionCard(
                        analytics = analytics,
                        activePreset = periodSelection.preset,
                        onSelectMonthPreset = {
                            periodSelection = FinancePeriodSelection(preset = FinancePeriodPreset.THIS_MONTH)
                        },
                        onSelectAllPreset = {
                            periodSelection = FinancePeriodSelection(preset = FinancePeriodPreset.ALL)
                        }
                    )
                }
            }

            item {
                FinanceAttendanceKpiSection(analytics = analytics)
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Lançamentos",
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                        Text(
                            text = "${filtered.size} no período",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = TextSoft
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FinFilterChip(
                            label = "Todos",
                            selected = currentFilter == "todos" || currentFilter == "all",
                            onClick = { onFilterChange("todos") }
                        )
                        FinFilterChip(
                            label = "Entradas",
                            selected = currentFilter == "entrada",
                            onClick = { onFilterChange("entrada") }
                        )
                        FinFilterChip(
                            label = "Saídas",
                            selected = currentFilter == "saida",
                            onClick = { onFilterChange("saida") }
                        )
                    }
                }
            }

            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, AppBorder)
                ) {
                    if (filtered.isEmpty()) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            EmptyBox(
                                title = "Sem lançamentos neste período",
                                subtitle = if (transactions.isNotEmpty() && periodSelection.preset != FinancePeriodPreset.ALL) {
                                    "Há lançamentos em outras datas ou filtros. Toque em \"+\" para adicionar."
                                } else {
                                    "Toque no botão \"+\" para registrar uma nova entrada ou saída."
                                }
                            )
                            if (transactions.isNotEmpty() && periodSelection.preset != FinancePeriodPreset.ALL) {
                                TextButton(
                                    onClick = {
                                        periodSelection = FinancePeriodSelection(preset = FinancePeriodPreset.ALL)
                                        onFilterChange("todos")
                                    },
                                    modifier = Modifier.padding(bottom = 12.dp)
                                ) {
                                    Text(
                                        text = "Ver todo o histórico",
                                        color = OrangeDeep,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    } else {
                        Column {
                            filtered.forEachIndexed { index, trans ->
                                val client = trans.clientId?.let { clientMap[it] }
                                val isEntrada = trans.type == "entrada"
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onTransactionClick(trans) }
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (isEntrada) GreenSoft else RedSoft),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = if (isEntrada) Icons.Default.ArrowUpward else Icons.Default.ArrowDownward,
                                            contentDescription = null,
                                            tint = if (isEntrada) GreenSuccess else RedDanger,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = trans.desc,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.5.sp,
                                            color = TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val resolvedClientName = client?.name?.takeIf { it.isNotBlank() }
                                            ?: trans.clientNameSnapshot.ifBlank { null }
                                        Text(
                                            text = "${resolvedClientName ?: "sem cliente vinculado"} · ${formatDateDisplay(trans.date)}${if (!trans.paymentMethod.isNullOrBlank()) " · " + trans.paymentMethod else ""}",
                                            fontSize = 12.sp,
                                            color = TextSoft,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "${if (isEntrada) "+" else "-"} ${formatMoney(trans.value)}",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.5.sp,
                                        color = if (isEntrada) GreenSuccess else RedDanger
                                    )
                                }
                                if (index < filtered.size - 1) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(1.dp)
                                            .background(AppBorder)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (analytics.paymentMethods.isNotEmpty()) {
                item {
                    PaymentMethodBreakdownCard(paymentMethods = analytics.paymentMethods)
                }
            }

            item { Spacer(modifier = Modifier.height(88.dp)) }
        }

        FloatingActionButton(
            onClick = onNewTransactionClick,
            containerColor = OrangePrimary,
            contentColor = Color.White,
            shape = CircleShape,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 20.dp, bottom = 20.dp)
                .testTag("fab_add_transaction")
        ) {
            Icon(
                imageVector = Icons.Default.Add,
                contentDescription = "Novo lançamento",
                modifier = Modifier.size(28.dp)
            )
        }
    }

    if (showCustomRangeDialog) {
        CustomPeriodRangeDialog(
            initialStartIso = periodSelection.customStartIso,
            initialEndIso = periodSelection.customEndIso,
            onDismiss = { showCustomRangeDialog = false },
            onApply = { startIso, endIso ->
                periodSelection = FinancePeriodSelection(
                    preset = FinancePeriodPreset.CUSTOM,
                    customStartIso = startIso,
                    customEndIso = endIso
                )
                showCustomRangeDialog = false
            }
        )
    }

    if (showExportSheet) {
        FinanceExportSheet(
            periodDescription = analytics.periodDescription,
            onDismiss = { showExportSheet = false },
            onSaveCsv = {
                showExportSheet = false
                val todayTag = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
                try {
                    csvLauncher.launch("marqei_financeiro_$todayTag.csv")
                } catch (_: Throwable) {
                    Toast.makeText(context, "Não foi possível abrir o seletor de arquivos.", Toast.LENGTH_SHORT).show()
                }
            },
            onShareSummary = {
                showExportSheet = false
                try {
                    val summary = FinanceAnalyticsUtils.buildFinancialShareSummary(
                        analytics = analytics,
                        isBusinessPlan = isBusinessPlan
                    )
                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, summary)
                    }
                    context.startActivity(Intent.createChooser(sendIntent, "Compartilhar resumo financeiro"))
                } catch (_: Throwable) {
                    Toast.makeText(context, "Não foi possível abrir o compartilhamento.", Toast.LENGTH_SHORT).show()
                }
            },
            onCopySummary = {
                showExportSheet = false
                val summary = FinanceAnalyticsUtils.buildFinancialShareSummary(
                    analytics = analytics,
                    isBusinessPlan = isBusinessPlan
                )
                context.safeCopyToClipboard(
                    label = "Resumo Financeiro MARQEI",
                    text = summary,
                    successMessage = "Resumo financeiro copiado!"
                )
            }
        )
    }
}

@Composable
private fun FinFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(if (selected) OrangePrimary else Color.White)
            .border(1.dp, if (selected) OrangePrimary else AppBorder, RoundedCornerShape(20.dp))
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = if (selected) Color.White else TextPrimary,
            maxLines = 1
        )
    }
}
