package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Appointment
import com.example.data.model.Client
import com.example.data.model.Transaction
import com.example.ui.onboarding.ChecklistItemId
import com.example.ui.onboarding.DashboardChecklistCard
import com.example.ui.onboarding.DashboardChecklistState
import com.example.ui.onboarding.TourTargetId
import com.example.ui.onboarding.TourTargetRegistry
import com.example.ui.onboarding.tourTarget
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
import com.example.util.ClientVisitUtils
import com.example.util.DateUtils
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

@Composable
fun HomeScreen(
    clients: List<Client>,
    appointments: List<Appointment>,
    transactions: List<Transaction>,
    selectedPeriod: String,
    onPeriodChange: (String) -> Unit,
    onGoToFinanceiro: () -> Unit,
    onGoToAgenda: () -> Unit,
    onGoToClientes: () -> Unit,
    onNewTransactionClick: () -> Unit,
    onAppointmentClick: (Appointment) -> Unit,
    onClientClick: (Client) -> Unit,
    onManageServices: () -> Unit,
    pendingOnlineRequestsCount: Int = 0,
    onOpenOnlineBookingRequests: () -> Unit = {},
    checklistState: DashboardChecklistState? = null,
    onChecklistItemClick: (ChecklistItemId) -> Unit = {},
    onResumeOnboarding: () -> Unit = {},
    onDismissChecklist: () -> Unit = {},
    onOpenBusinessUpgrade: () -> Unit = {},
    tourTargetRegistry: TourTargetRegistry? = null
) {
    val context = LocalContext.current
    val today = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)

    // Calculate period transactions
    val filteredTransactions = transactions.filter { t ->
        inPeriod(t.date, selectedPeriod)
    }
    val inSum = filteredTransactions.filter { it.type == "entrada" }.sumOf { it.value }
    val outSum = filteredTransactions.filter { it.type == "saida" }.sumOf { it.value }
    val balance = inSum - outSum

    // Ranking of clients by realized revenue (active clients, strictly finalized appointments)
    val clientTotals = clients
        .filter { !it.archived }
        .distinctBy { it.id }
        .map { client ->
            val stats = ClientVisitUtils.calculateClientProfileStats(client.id, appointments)
            Triple(client, stats.totalSpent, stats.finalizedCount)
        }
        .filter { it.third > 0 && it.second > 0 }
        .sortedByDescending { it.second }

    // Upcoming appointments (agendados for today or future)
    val upcoming = appointments
        .distinctBy { it.id }
        .filter { it.status == Appointment.STATUS_SCHEDULED && it.date >= today }
        .sortedWith(compareBy({ it.date }, { it.time }))
        .take(5)

    // New clients appointments (strictly based on real finalized attendance history)
    val newClientIds = clients
        .filter { ClientVisitUtils.resolveClientClassificationType(it.id, appointments) == Client.TYPE_NEW }
        .map { it.id }
        .toSet()
    val newClientsAppts = appointments
        .distinctBy { it.id }
        .filter { it.clientId in newClientIds }
        .sortedWith(compareByDescending<Appointment> { it.date }.thenByDescending { it.time })
        .take(5)

    // Receivables (accounts in open with due value)
    val openAccounts = appointments
        .distinctBy { it.id }
        .filter {
            it.value > 0 && (it.value - it.paidValue) > 0.009 && it.status != Appointment.STATUS_CANCELLED
        }.sortedWith(compareBy({ it.date }, { it.time }))
    val totalDue = openAccounts.sumOf { (it.value - it.paidValue).coerceAtLeast(0.0) }

    // Today's summary metrics
    val todayAppts = appointments
        .distinctBy { it.id }
        .filter { it.date == today && it.status != Appointment.STATUS_CANCELLED }
    val todayExpected = todayAppts.sumOf { it.value }
    val todayReceived = todayAppts.sumOf { it.paidValue }
    val todayDue = (todayExpected - todayReceived).coerceAtLeast(0.0)

    val currentMonth = today.substring(0, 7) // YYYY-MM
    val monthTransactions = transactions.filter { it.date.startsWith(currentMonth) }
    val monthIn = monthTransactions.filter { it.type == "entrada" }.sumOf { it.value }
    val monthOut = monthTransactions.filter { it.type == "saida" }.sumOf { it.value }
    val monthConcludedAppts = appointments
        .distinctBy { it.id }
        .count { it.date.startsWith(currentMonth) && ClientVisitUtils.isFinalizedAppointment(it) }

    // Dormant clients (last visit >= 30 days ago, active clients only)
    val dormantList = clients.filter { !it.archived }.mapNotNull { c ->
        val lastDateStr = ClientVisitUtils.calculateLastVisitDate(c.id, appointments) ?: c.customLastVisit
        if (lastDateStr != null) {
            try {
                val lastDate = LocalDate.parse(lastDateStr, DateTimeFormatter.ISO_LOCAL_DATE)
                val daysAgo = ChronoUnit.DAYS.between(lastDate, LocalDate.now())
                if (daysAgo >= 30) Triple(c, daysAgo, lastDateStr) else null
            } catch (e: Exception) { null }
        } else null
    }.sortedByDescending { it.second }.take(6)

    // Top services (strictly finalized appointments, deduplicated by appointment id)
    val serviceStatsMap = mutableMapOf<String, Pair<Int, Double>>()
    appointments
        .distinctBy { it.id }
        .filter { ClientVisitUtils.isFinalizedAppointment(it) }
        .forEach { appt ->
            val entries = appt.resolvedServices()
            if (entries.isEmpty()) {
                val key = appt.service.ifBlank { "Serviço" }
                val current = serviceStatsMap[key] ?: (0 to 0.0)
                serviceStatsMap[key] = (current.first + 1) to (current.second + appt.servicesOnlyValue())
            } else if (entries.size == 1) {
                val key = entries[0].name.ifBlank { "Serviço" }
                val current = serviceStatsMap[key] ?: (0 to 0.0)
                serviceStatsMap[key] = (current.first + 1) to (current.second + appt.servicesOnlyValue())
            } else {
                entries.forEach { entry ->
                    val key = entry.name.ifBlank { "Serviço" }
                    val current = serviceStatsMap[key] ?: (0 to 0.0)
                    serviceStatsMap[key] = (current.first + 1) to (current.second + entry.price)
                }
            }
        }
    val serviceStats = serviceStatsMap.entries
        .map { (serviceName, pair) -> Triple(serviceName, pair.first, pair.second) }
        .sortedByDescending { it.second }
        .take(5)

    val birthdayClientsToday = clients.filter { DateUtils.isBirthdayToday(it.birthday) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF6F6F8))
            .padding(horizontal = 16.dp)
            .testTag("home_screen"),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item { Spacer(modifier = Modifier.height(8.dp)) }

        if (pendingOnlineRequestsCount > 0) {
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenOnlineBookingRequests() }
                        .testTag("home_pending_online_requests_banner"),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = OrangeSoft),
                    border = androidx.compose.foundation.BorderStroke(1.5.dp, OrangePrimary)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(
                                text = "$pendingOnlineRequestsCount solicitação(ões) de agendamento online",
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = OrangeDeep
                            )
                            Text(
                                text = "Toque para revisar, aprovar ou recusar.",
                                fontSize = 11.5.sp,
                                color = TextSoft
                            )
                        }
                        Icon(
                            imageVector = Icons.Default.ChevronRight,
                            contentDescription = "Abrir solicitações online",
                            tint = OrangeDeep
                        )
                    }
                }
            }
        }

        // ANIVERSARIANTES DE HOJE
        if (birthdayClientsToday.isNotEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = OrangeSoft),
                    border = androidx.compose.foundation.BorderStroke(1.5.dp, OrangePrimary)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("🎂", fontSize = 20.sp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Aniversariantes de Hoje (${birthdayClientsToday.size})",
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = OrangeDeep,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        birthdayClientsToday.forEach { client ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color.White)
                                    .clickable { onClientClick(client) }
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                    Text(
                                        client.name,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.5.sp,
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val age = DateUtils.calculateAge(client.birthday)
                                    Text(
                                        text = if (age != null) "Completando $age anos hoje! 🎉" else "Fazendo aniversário hoje! 🎉",
                                        fontSize = 11.5.sp,
                                        color = TextSoft,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                if (client.phone.isNotBlank()) {
                                    val cleanPhone = client.phone.replace("\\D".toRegex(), "")
                                    val waMsg = "Olá, ${client.name}! 🎂🎉 Desejo a você um Feliz Aniversário repleto de saúde, paz e muitas felicidades! Que seu dia seja maravilhoso! ❤️✨"
                                    androidx.compose.material3.Button(
                                        onClick = {
                                            if (cleanPhone.isEmpty()) {
                                                Toast.makeText(context, "Número de WhatsApp inválido", Toast.LENGTH_SHORT).show()
                                            } else {
                                                try {
                                                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/55$cleanPhone?text=${Uri.encode(waMsg)}"))
                                                    context.startActivity(intent)
                                                } catch (_: Exception) {
                                                    Toast.makeText(context, "Não foi possível abrir o WhatsApp", Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                        },
                                        modifier = Modifier.height(34.dp),
                                        shape = RoundedCornerShape(8.dp),
                                        colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = Color(0xFF25D366)),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp)
                                    ) {
                                        Text("📱 Parabenizar", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                        }
                    }
                }
            }
        }

        if (checklistState != null && checklistState.items.isNotEmpty() && !checklistState.dismissed) {
            item {
                DashboardChecklistCard(
                    state = checklistState,
                    onItemClick = onChecklistItemClick,
                    onResumeWizard = onResumeOnboarding,
                    onDismissChecklist = onDismissChecklist,
                    onOpenBusinessUpgrade = onOpenBusinessUpgrade,
                    modifier = Modifier.tourTarget(tourTargetRegistry, TourTargetId.CHECKLIST_CARD)
                )
            }
        }

        // SUMMARY CARD ("Dados do meu negócio")
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .tourTarget(tourTargetRegistry, TourTargetId.HOME_SUMMARY),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = androidx.compose.foundation.BorderStroke(1.dp, AppBorder)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Dados do meu negócio",
                            fontSize = 12.5.sp,
                            color = TextSoft,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(end = 8.dp)
                        )

                        // Period selector
                        var menuExpanded by remember { mutableStateOf(false) }
                        Box {
                            Text(
                                text = when (selectedPeriod) {
                                    "week" -> "últimos 7 dias ▾"
                                    "all" -> "tudo ▾"
                                    else -> "este mês ▾"
                                },
                                fontSize = 11.5.sp,
                                color = TextSoft,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(20.dp))
                                    .border(1.dp, AppBorder, RoundedCornerShape(20.dp))
                                    .clickable { menuExpanded = true }
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                            DropdownMenu(
                                expanded = menuExpanded,
                                onDismissRequest = { menuExpanded = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("este mês") },
                                    onClick = {
                                        onPeriodChange("month")
                                        menuExpanded = false
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("últimos 7 dias") },
                                    onClick = {
                                        onPeriodChange("week")
                                        menuExpanded = false
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("tudo") },
                                    onClick = {
                                        onPeriodChange("all")
                                        menuExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // 3 Columns: Receitas, Despesas, Saldo
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Receitas", fontSize = 12.sp, color = TextPrimary, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                text = formatMoney(inSum),
                                fontSize = 17.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = GreenSuccess,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Despesas", fontSize = 12.sp, color = TextPrimary, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                text = formatMoney(outSum),
                                fontSize = 17.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = RedDanger,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Saldo", fontSize = 12.sp, color = TextPrimary, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                text = formatMoney(balance),
                                fontSize = 17.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (balance >= 0) GreenSuccess else RedDanger,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Buttons
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onGoToFinanceiro,
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                            shape = RoundedCornerShape(10.dp),
                            border = androidx.compose.foundation.BorderStroke(1.5.dp, OrangePrimary)
                        ) {
                            Text(
                                "Ver financeiro",
                                color = OrangeDeep,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        androidx.compose.material3.Button(
                            onClick = onNewTransactionClick,
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = OrangePrimary)
                        ) {
                            Text(
                                "Lançar agora",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // PRÓXIMOS COMPROMISSOS
        item {
            SectionHeader(
                title = "Meus próximos compromissos",
                actionLabel = "ver agenda",
                onActionClick = onGoToAgenda
            )
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = androidx.compose.foundation.BorderStroke(1.dp, AppBorder)
            ) {
                if (upcoming.isEmpty()) {
                    EmptyBox("Sem compromissos por aqui", "Toque em \"Ações\" para marcar um novo horário.")
                } else {
                    Column {
                        upcoming.forEachIndexed { index, appt ->
                            val client = clients.find { it.id == appt.clientId }
                            val isPaid = (appt.value > 0 && appt.paidValue >= appt.value - 0.01) ||
                                appt.paymentStatus.equals("pago", ignoreCase = true)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onAppointmentClick(appt) }
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (isPaid) GreenSoft else OrangeSoft),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CalendarMonth,
                                        contentDescription = null,
                                        tint = if (isPaid) GreenSuccess else OrangeDeep,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f).padding(end = 6.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = client?.name?.takeIf { it.isNotBlank() } ?: appt.clientNameSnapshot.ifBlank { "Cliente" },
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 14.sp,
                                            color = TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        if (client != null && ClientVisitUtils.resolveClientClassificationType(client.id, appointments) == Client.TYPE_NEW) {
                                            Spacer(modifier = Modifier.width(6.dp))
                                            BadgeText(
                                                text = Client.TYPE_NEW,
                                                bgColor = OrangeSoft,
                                                textColor = OrangeDeep,
                                                modifier = Modifier.testTag("home_upcoming_client_badge_${appt.id}")
                                            )
                                        }
                                    }
                                    Text(
                                        text = "${appt.service} · ${formatDateDisplay(appt.date)} · ${appt.time}",
                                        fontSize = 12.sp,
                                        color = TextSoft,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                BadgeText(
                                    text = if (isPaid) "Pago" else "Confirmado",
                                    bgColor = if (isPaid) GreenSoft else Color(0xFFE8E8EE),
                                    textColor = if (isPaid) GreenSuccess else TextPrimary
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(
                                    imageVector = Icons.Default.ChevronRight,
                                    contentDescription = null,
                                    tint = TextSoft2,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            if (index < upcoming.size - 1) {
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

        // CLIENTES QUE MAIS RENDERAM
        item {
            SectionHeader(
                title = "Clientes que mais renderam",
                actionLabel = "ver todos",
                onActionClick = onGoToClientes
            )
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("top_clients_card"),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = androidx.compose.foundation.BorderStroke(1.dp, AppBorder)
            ) {
                if (clientTotals.isEmpty()) {
                    EmptyBox("Ainda sem dados", "Finalize atendimentos para ver o ranking aqui.")
                } else {
                    Column {
                        clientTotals.take(5).forEachIndexed { index, (client, total, apptCount) ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onClientClick(client) }
                                    .padding(horizontal = 16.dp, vertical = 12.dp)
                                    .testTag("top_client_row_${client.id}"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(GreenSoft),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "${index + 1}",
                                        color = GreenSuccess,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f).padding(end = 6.dp)) {
                                    Text(
                                        text = client.name,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.5.sp,
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "$apptCount atendimento(s)",
                                        fontSize = 12.sp,
                                        color = TextSoft,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.testTag("top_client_count_${client.id}")
                                    )
                                }
                                Text(
                                    text = formatMoney(total),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.5.sp,
                                    color = GreenSuccess,
                                    modifier = Modifier.testTag("top_client_total_${client.id}")
                                )
                            }
                            if (index < clientTotals.take(5).size - 1) {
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

        // CLIENTES NOVOS
        item {
            SectionHeader(title = "Clientes novos", actionLabel = null, onActionClick = null)
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = androidx.compose.foundation.BorderStroke(1.dp, AppBorder)
            ) {
                if (newClientsAppts.isEmpty()) {
                    EmptyBox("Sem clientes novos ainda", "Marque o tipo \"Novo\" ao cadastrar um cliente.")
                } else {
                    Column {
                        newClientsAppts.forEachIndexed { index, appt ->
                            val client = clients.find { it.id == appt.clientId }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onAppointmentClick(appt) }
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(OrangeSoft),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CalendarMonth,
                                        contentDescription = null,
                                        tint = OrangeDeep,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 8.dp)
                                ) {
                                    Text(
                                        text = client?.name?.takeIf { it.isNotBlank() } ?: appt.clientNameSnapshot.ifBlank { "Cliente" },
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.5.sp,
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${appt.service} · ${formatDateDisplay(appt.date)}",
                                        fontSize = 12.sp,
                                        color = TextSoft,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                BadgeText(
                                    text = Client.TYPE_NEW,
                                    bgColor = OrangeSoft,
                                    textColor = OrangeDeep,
                                    modifier = Modifier.testTag("home_new_client_appt_badge_${appt.id}")
                                )
                            }
                            if (index < newClientsAppts.size - 1) {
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

        // A RECEBER (CONTAS EM ABERTO)
        item {
            SectionHeader(
                title = "A receber",
                actionLabel = "ver todos",
                onActionClick = onGoToFinanceiro
            )
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFF1DFD0))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Contas em aberto",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp)
                        )
                        Text(formatMoney(totalDue), fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = OrangeDeep)
                    }

                    if (openAccounts.isEmpty()) {
                        EmptyBox("Nada pendente", "Os atendimentos em aberto aparecerão aqui.")
                    } else {
                        Spacer(modifier = Modifier.height(8.dp))
                        openAccounts.take(5).forEachIndexed { index, appt ->
                            val client = clients.find { it.id == appt.clientId }
                            val due = (appt.value - appt.paidValue).coerceAtLeast(0.0)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onAppointmentClick(appt) }
                                    .padding(vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 8.dp)
                                ) {
                                    Text(
                                        text = client?.name?.takeIf { it.isNotBlank() } ?: appt.clientNameSnapshot.ifBlank { "Cliente" },
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.5.sp,
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${appt.service} · ${formatDateDisplay(appt.date)}",
                                        fontSize = 11.5.sp,
                                        color = TextSoft,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(formatMoney(due), fontWeight = FontWeight.ExtraBold, fontSize = 13.sp, color = OrangeDeep)
                            }
                            if (index < openAccounts.take(5).size - 1) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(1.dp)
                                        .background(Color(0xFFEEEEEE))
                                )
                            }
                        }
                    }
                }
            }
        }

        // RESUMO DE HOJE (6 METRIC CARDS)
        item {
            SectionHeader(title = "Resumo de hoje", actionLabel = null, onActionClick = null)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MetricCard(
                        modifier = Modifier.weight(1f),
                        label = "Atendimentos",
                        value = "${todayAppts.size}",
                        sub = "marcados hoje"
                    )
                    MetricCard(
                        modifier = Modifier.weight(1f),
                        label = "Recebido hoje",
                        value = formatMoney(todayReceived),
                        sub = "pagamentos de hoje",
                        valueColor = GreenSuccess
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MetricCard(
                        modifier = Modifier.weight(1f),
                        label = "Previsto hoje",
                        value = formatMoney(todayExpected),
                        sub = "valor dos serviços"
                    )
                    MetricCard(
                        modifier = Modifier.weight(1f),
                        label = "A receber hoje",
                        value = formatMoney(todayDue),
                        sub = "contas em aberto",
                        valueColor = OrangeDeep
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MetricCard(
                        modifier = Modifier.weight(1f),
                        label = "Faturamento mês",
                        value = formatMoney(monthIn),
                        sub = "$monthConcludedAppts concluídos",
                        valueColor = GreenSuccess
                    )
                    MetricCard(
                        modifier = Modifier.weight(1f),
                        label = "Lucro mês",
                        value = formatMoney(monthIn - monthOut),
                        sub = "receitas menos despesas",
                        valueColor = if (monthIn >= monthOut) GreenSuccess else RedDanger
                    )
                }
            }
        }

        // FATURAMENTO (ÚLTIMOS 7 DIAS - BARCHART)
        item {
            SectionHeader(title = "Faturamento", actionLabel = "últimos 7 dias", onActionClick = null)
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = androidx.compose.foundation.BorderStroke(1.dp, AppBorder)
            ) {
                val last7Days = remember(today) {
                    (6 downTo 0).map { LocalDate.now().minusDays(it.toLong()) }
                }
                val dailyTotals = last7Days.map { dayDate ->
                    val dStr = dayDate.format(DateTimeFormatter.ISO_LOCAL_DATE)
                    val total = transactions
                        .filter { it.type == "entrada" && it.date == dStr }
                        .sumOf { if (it.value.isFinite()) it.value else 0.0 }
                    Pair(dayDate, if (total.isFinite() && total > 0.0) total else 0.0)
                }
                val maxVal = (dailyTotals.maxOfOrNull { it.second } ?: 10.0)
                    .let { if (it.isFinite()) it.coerceAtLeast(10.0) else 10.0 }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(150.dp)
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    dailyTotals.forEach { (date, value) ->
                        val safeRatio = if (value.isFinite() && maxVal > 0.0) (value / maxVal) else 0.0
                        val barHeight = if (safeRatio.isFinite()) {
                            (safeRatio * 85).coerceIn(4.0, 85.0).dp
                        } else {
                            4.dp
                        }
                        val dayLabel = date.format(DateTimeFormatter.ofPattern("E", Locale("pt", "BR"))).take(3)
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.weight(1f)
                        ) {
                            if (value > 0) {
                                Text(
                                    text = (value.toInt()).toString(),
                                    fontSize = 8.5.sp,
                                    color = TextSoft,
                                    maxLines = 1
                                )
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            Box(
                                modifier = Modifier
                                    .width(24.dp)
                                    .height(barHeight)
                                    .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                                    .background(if (value > 0) OrangePrimary else Color(0xFFE0E0E6))
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = dayLabel,
                                fontSize = 9.sp,
                                color = TextSoft
                            )
                        }
                    }
                }
            }
        }

        // CLIENTES PARA CHAMAR (DORMANT CLIENTS 30+ DAYS)
        item {
            SectionHeader(
                title = "Clientes para chamar",
                actionLabel = "ver clientes",
                onActionClick = onGoToClientes
            )
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = androidx.compose.foundation.BorderStroke(1.dp, AppBorder)
            ) {
                if (dormantList.isEmpty()) {
                    EmptyBox("Nenhuma cliente parada", "Quando uma cliente ficar 30 dias sem vir, ela aparecerá aqui.")
                } else {
                    Column {
                        dormantList.forEachIndexed { index, (client, days, lastDate) ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 6.dp)) {
                                    Text(
                                        client.name,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.5.sp,
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        "Última visita: ${formatDateDisplay(lastDate)}",
                                        fontSize = 11.5.sp,
                                        color = TextSoft,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = "$days dias",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = OrangeDeep
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                if (client.phone.isNotBlank()) {
                                    val cleanPhone = client.phone.replace("\\D".toRegex(), "")
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(GreenSoft)
                                            .clickable {
                                                if (cleanPhone.isEmpty()) {
                                                    Toast.makeText(context, "Número de WhatsApp inválido", Toast.LENGTH_SHORT).show()
                                                } else {
                                                    try {
                                                        val msg = "Olá, ${client.name}! 💅 Tudo bem? Faz $days dias desde seu último atendimento. Quer agendar seu próximo horário? ❤️"
                                                        val intent = Intent(Intent.ACTION_VIEW).apply {
                                                            data = Uri.parse("https://wa.me/55$cleanPhone?text=${Uri.encode(msg)}")
                                                        }
                                                        context.startActivity(intent)
                                                    } catch (_: Exception) {
                                                        Toast.makeText(context, "Não foi possível abrir o WhatsApp", Toast.LENGTH_SHORT).show()
                                                    }
                                                }
                                            }
                                            .padding(horizontal = 10.dp, vertical = 6.dp)
                                    ) {
                                        Text("WhatsApp", color = Color(0xFF178847), fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                    }
                                }
                            }
                            if (index < dormantList.size - 1) {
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

        // SERVIÇOS MAIS REALIZADOS
        item {
            SectionHeader(
                title = "Serviços mais realizados",
                actionLabel = "gerenciar serviços",
                onActionClick = onManageServices
            )
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = androidx.compose.foundation.BorderStroke(1.dp, AppBorder)
            ) {
                if (serviceStats.isEmpty()) {
                    EmptyBox("Sem atendimentos", "Os serviços mais realizados aparecerão aqui.")
                } else {
                    Column {
                        serviceStats.forEachIndexed { index, (name, count, rev) ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(GreenSoft),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("${index + 1}", color = GreenSuccess, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f).padding(end = 6.dp)) {
                                    Text(name, fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("$count atendimento(s)", fontSize = 12.sp, color = TextSoft, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Text(formatMoney(rev), fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = GreenSuccess)
                            }
                            if (index < serviceStats.size - 1) {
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

        item { Spacer(modifier = Modifier.height(24.dp)) }
    }
}

@Composable
fun SectionHeader(
    title: String,
    actionLabel: String?,
    onActionClick: (() -> Unit)?
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title.uppercase(),
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
            color = TextPrimary,
            letterSpacing = 0.5.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(end = 8.dp)
        )
        if (actionLabel != null && onActionClick != null) {
            Text(
                text = actionLabel,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = OrangePrimary,
                maxLines = 1,
                modifier = Modifier.clickable { onActionClick() }
            )
        }
    }
}

@Composable
fun MetricCard(
    modifier: Modifier = Modifier,
    label: String,
    value: String,
    sub: String,
    valueColor: Color = TextPrimary
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = androidx.compose.foundation.BorderStroke(1.dp, AppBorder)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(label, fontSize = 11.5.sp, color = TextSoft, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(modifier = Modifier.height(4.dp))
            Text(value, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = valueColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(modifier = Modifier.height(2.dp))
            Text(sub, fontSize = 10.5.sp, color = TextSoft, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun BadgeText(
    text: String,
    bgColor: Color,
    textColor: Color,
    modifier: Modifier = Modifier
) {
    Text(
        text = text.uppercase(),
        fontSize = 10.sp,
        fontWeight = FontWeight.Bold,
        color = textColor,
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(bgColor)
            .padding(horizontal = 7.dp, vertical = 2.dp)
    )
}

@Composable
fun EmptyBox(title: String, subtitle: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(title, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = TextPrimary)
        Spacer(modifier = Modifier.height(4.dp))
        Text(subtitle, fontSize = 12.5.sp, color = TextSoft)
    }
}

private fun inPeriod(dateStr: String, period: String): Boolean {
    if (period == "all") return true
    try {
        val date = LocalDate.parse(dateStr, DateTimeFormatter.ISO_LOCAL_DATE)
        val now = LocalDate.now()
        if (period == "week") {
            val daysDiff = ChronoUnit.DAYS.between(date, now)
            return daysDiff in 0..7
        }
        return date.year == now.year && date.monthValue == now.monthValue
    } catch (e: Exception) {
        return false
    }
}

fun formatMoney(value: Double): String {
    val format = NumberFormat.getCurrencyInstance(Locale("pt", "BR"))
    return format.format(value)
}

fun formatDateDisplay(isoDate: String): String {
    return try {
        val date = LocalDate.parse(isoDate, DateTimeFormatter.ISO_LOCAL_DATE)
        val formatter = DateTimeFormatter.ofPattern("dd 'de' MMM", Locale("pt", "BR"))
        date.format(formatter)
    } catch (e: Exception) {
        isoDate
    }
}
