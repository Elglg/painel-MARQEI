package com.example.ui.screens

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Appointment
import com.example.data.model.Client
import com.example.data.model.Professional
import com.example.data.model.Transaction
import com.example.ui.theme.AppBorder
import com.example.ui.theme.GreenSoft
import com.example.ui.theme.GreenSuccess
import com.example.ui.theme.OrangeDeep
import com.example.ui.theme.OrangePrimary
import com.example.ui.theme.OrangeSoft
import com.example.ui.theme.RedDanger
import com.example.ui.theme.RedSoft
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSoft
import com.example.ui.theme.TextSoft2
import com.example.util.BusinessStatsUtils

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
    professionals: List<Professional> = emptyList()
) {
    val filtered = when (currentFilter) {
        "entrada" -> transactions.filter { it.type == "entrada" }
        "saida" -> transactions.filter { it.type == "saida" }
        else -> transactions
    }.sortedWith(compareByDescending<Transaction> { it.date }.thenByDescending { it.createdAt })

    val totalEntrada = transactions.filter { it.type == "entrada" }.sumOf { it.value }
    val totalSaida = transactions.filter { it.type == "saida" }.sumOf { it.value }
    val totalSaldo = totalEntrada - totalSaida

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF6F6F8))
            .testTag("financeiro_screen")
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item { Spacer(modifier = Modifier.height(6.dp)) }

            // Balance Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = androidx.compose.foundation.BorderStroke(1.dp, AppBorder)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("Saldo Geral", fontSize = 12.sp, color = TextPrimary, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = formatMoney(totalSaldo),
                            fontSize = 26.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (totalSaldo >= 0) GreenSuccess else RedDanger
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Entradas", fontSize = 11.5.sp, color = TextPrimary, fontWeight = FontWeight.SemiBold)
                                Text(
                                    formatMoney(totalEntrada),
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = GreenSuccess,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                horizontalAlignment = Alignment.End
                            ) {
                                Text("Saídas", fontSize = 11.5.sp, color = TextPrimary, fontWeight = FontWeight.SemiBold)
                                Text(
                                    formatMoney(totalSaida),
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = RedDanger,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // Plano Business: Comissões e Equipe (somente atendimentos concluídos)
            val showCommissionCard = isBusinessPlan && (
                professionals.isNotEmpty() ||
                    appointments.any { !it.professionalId.isNullOrBlank() || it.professionalNameSnapshot.isNotBlank() }
                )
            if (showCommissionCard) {
                item {
                    var commissionPeriod by remember { mutableStateOf("month") }
                    val summaries = remember(appointments, professionals, commissionPeriod) {
                        BusinessStatsUtils.summarizeByProfessional(
                            appointments = appointments,
                            professionals = professionals,
                            periodFilter = commissionPeriod
                        )
                    }
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("financeiro_business_commissions_card"),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        border = androidx.compose.foundation.BorderStroke(1.dp, AppBorder)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(Color(0xFFDBEAFE)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Groups,
                                            contentDescription = null,
                                            tint = Color(0xFF1D4ED8),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column {
                                        Text(
                                            text = "Comissões e Equipe",
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = TextPrimary
                                        )
                                        Text(
                                            text = "Baseado em atendimentos finalizados",
                                            fontSize = 11.sp,
                                            color = TextSoft
                                        )
                                    }
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(16.dp))
                                            .background(if (commissionPeriod == "month") OrangePrimary else Color(0xFFF3F4F6))
                                            .clickable { commissionPeriod = "month" }
                                            .padding(horizontal = 10.dp, vertical = 6.dp)
                                            .testTag("commission_period_month")
                                    ) {
                                        Text(
                                            text = "Mês",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (commissionPeriod == "month") Color.White else TextPrimary
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(16.dp))
                                            .background(if (commissionPeriod == "all") OrangePrimary else Color(0xFFF3F4F6))
                                            .clickable { commissionPeriod = "all" }
                                            .padding(horizontal = 10.dp, vertical = 6.dp)
                                            .testTag("commission_period_all")
                                    ) {
                                        Text(
                                            text = "Tudo",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (commissionPeriod == "all") Color.White else TextPrimary
                                        )
                                    }
                                }
                            }

                            if (summaries.isEmpty()) {
                                Text(
                                    text = "Nenhum atendimento finalizado vinculado à equipe neste período.",
                                    fontSize = 12.sp,
                                    color = TextSoft
                                )
                            } else {
                                summaries.forEach { item ->
                                    val dotColor = BusinessStatsUtils.parseColorSafe(item.colorHex)
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(Color(0xFFF9FAFB))
                                            .border(1.dp, AppBorder, RoundedCornerShape(12.dp))
                                            .padding(12.dp)
                                            .testTag("commission_summary_row_${item.professionalId}"),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(10.dp)
                                                        .clip(CircleShape)
                                                        .background(dotColor)
                                                )
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Text(
                                                    text = item.professionalName,
                                                    fontSize = 13.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = TextPrimary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Text(
                                                text = "${item.finalizedCount} atend.",
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = TextSoft
                                            )
                                        }

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column {
                                                Text("Bruto", fontSize = 10.5.sp, color = TextSoft)
                                                Text(
                                                    formatMoney(item.grossRevenue),
                                                    fontSize = 12.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = TextPrimary
                                                )
                                            }
                                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                Text("Comissão", fontSize = 10.5.sp, color = TextSoft)
                                                Text(
                                                    formatMoney(item.commissionDue),
                                                    fontSize = 12.5.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = OrangeDeep
                                                )
                                            }
                                            Column(horizontalAlignment = Alignment.End) {
                                                Text("Líquido Salão", fontSize = 10.5.sp, color = TextSoft)
                                                Text(
                                                    formatMoney(item.salonNet),
                                                    fontSize = 12.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = GreenSuccess
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Filter chips
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FinFilterChip(
                        label = "Todos",
                        selected = currentFilter == "todos",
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

            // Transactions list card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = androidx.compose.foundation.BorderStroke(1.dp, AppBorder)
                ) {
                    if (filtered.isEmpty()) {
                        EmptyBox("Sem lançamentos", "Toque no botão \"+\" para registrar uma nova entrada ou saída.")
                    } else {
                        Column {
                            filtered.forEachIndexed { index, trans ->
                                val client = clients.find { it.id == trans.clientId }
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

            item { Spacer(modifier = Modifier.height(84.dp)) }
        }

        // FAB to add transaction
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
            .padding(horizontal = 14.dp, vertical = 7.dp)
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
