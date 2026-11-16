package com.example.ui.dialogs

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cake
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Appointment
import com.example.data.model.Client
import com.example.data.model.Transaction
import com.example.data.repository.ClientDeletionImpact
import com.example.ui.screens.BadgeText
import com.example.ui.screens.formatDateDisplay
import com.example.ui.screens.formatMoney
import com.example.ui.theme.AppBorder
import com.example.ui.theme.GreenOnSoft
import com.example.ui.theme.GreenSoft
import com.example.ui.theme.GreenSuccess
import com.example.ui.theme.OrangeDeep
import com.example.ui.theme.OrangePrimary
import com.example.ui.theme.OrangeSoft
import com.example.ui.theme.RedDanger
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSoft
import com.example.util.ClientVisitUtils
import com.example.util.DateUtils
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClientDetailSheet(
    client: Client,
    appointments: List<Appointment>,
    transactions: List<Transaction>,
    onDismiss: () -> Unit,
    onEditClient: (Client) -> Unit,
    onAppointmentClick: (Appointment) -> Unit,
    onArchiveClient: ((String) -> Unit)? = null,
    onRestoreClient: ((String) -> Unit)? = null,
    onInspectDeletion: (suspend (String) -> ClientDeletionImpact)? = null,
    onPermanentDeleteClient: ((String) -> Unit)? = null
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()

    var showArchiveConfirm by remember { mutableStateOf(false) }
    var showPermanentDeleteConfirm by remember { mutableStateOf(false) }
    var deletionImpact by remember { mutableStateOf<ClientDeletionImpact?>(null) }

    val clientAppts = appointments
        .filter { it.clientId == client.id && !it.status.equals(Appointment.STATUS_CANCELLED, ignoreCase = true) }
        .distinctBy { it.id }
        .sortedWith(compareByDescending<Appointment> { it.date }.thenByDescending { it.time })

    val profileStats = ClientVisitUtils.calculateClientProfileStats(
        clientId = client.id,
        appointments = appointments
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color.White,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 18.dp)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 24.dp)
                .testTag("client_detail_sheet")
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Perfil do Cliente", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                IconButton(onClick = onDismiss) {
                    Icon(imageVector = Icons.Default.Close, contentDescription = "Fechar")
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Avatar + Name + Type
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .clip(CircleShape)
                        .background(OrangeSoft),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = (client.name.firstOrNull() ?: '?').uppercase(),
                        color = OrangeDeep,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 22.sp
                    )
                }

                Spacer(modifier = Modifier.width(14.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = client.name,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 18.sp,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        val resolvedType = ClientVisitUtils.resolveClientClassificationType(client.id, appointments)
                        BadgeText(
                            text = resolvedType,
                            bgColor = if (resolvedType == Client.TYPE_NEW) OrangeSoft else GreenSoft,
                            textColor = if (resolvedType == Client.TYPE_NEW) OrangeDeep else GreenOnSoft,
                            modifier = Modifier.testTag("client_detail_type_badge")
                        )
                        if (client.archived) {
                            Spacer(modifier = Modifier.width(6.dp))
                            BadgeText(
                                text = "arquivado",
                                bgColor = Color(0xFFECECEE),
                                textColor = TextSoft
                            )
                        }
                    }
                    Text(
                        text = client.phone.ifBlank { "Sem telefone cadastrado" },
                        fontSize = 13.sp,
                        color = TextSoft,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            val isBirthdayToday = DateUtils.isBirthdayToday(client.birthday)
            if (isBirthdayToday) {
                Spacer(modifier = Modifier.height(10.dp))
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = OrangeSoft),
                    border = androidx.compose.foundation.BorderStroke(1.5.dp, OrangePrimary)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("🎂", fontSize = 22.sp)
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Hoje é aniversário deste cliente!", fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = OrangeDeep)
                            Text("Aproveite para enviar uma mensagem carinhosa de parabéns!", fontSize = 11.5.sp, color = TextSoft)
                        }
                    }
                }
            }

            val sinceIso = ClientVisitUtils.resolveClientSinceDate(client)
            val sinceDisplay = if (sinceIso != null) {
                ClientVisitUtils.formatClientMetaDate(sinceIso)
            } else {
                "Não informada"
            }
            val lastVisitIso = profileStats.lastVisitIsoDate
            val lastVisitDisplay = if (lastVisitIso != null) {
                ClientVisitUtils.formatClientMetaDate(lastVisitIso)
            } else {
                "Nenhuma visita registrada"
            }

            Spacer(modifier = Modifier.height(14.dp))
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("client_visit_info_card"),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFF4F4F5))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("Cliente desde", fontSize = 12.5.sp, color = TextSoft)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = sinceDisplay,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.testTag("client_detail_since_value")
                        )
                    }

                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(40.dp)
                            .background(Color(0xFFCCCCCC))
                    )

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("Última visita", fontSize = 12.5.sp, color = TextSoft)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = lastVisitDisplay,
                            fontSize = if (lastVisitIso != null) 14.5.sp else 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (lastVisitIso != null) TextPrimary else TextSoft,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.testTag("client_detail_last_visit_value")
                        )
                    }
                }
            }

            if (!client.birthday.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                val age = DateUtils.calculateAge(client.birthday)
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFF9F9FB)),
                    border = androidx.compose.foundation.BorderStroke(1.dp, AppBorder)
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(imageVector = Icons.Default.Cake, contentDescription = null, tint = OrangePrimary, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Aniversário", fontSize = 11.5.sp, color = TextSoft, fontWeight = FontWeight.Medium)
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = DateUtils.formatIsoToBr(client.birthday) + (if (age != null) " ($age anos)" else ""),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Stats row (Total gasto, Atendimentos, Ticket médio)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StatCard(
                    modifier = Modifier.weight(1f),
                    label = "Total gasto",
                    value = formatMoney(profileStats.totalSpent),
                    valueTestTag = "client_stat_total_spent"
                )
                StatCard(
                    modifier = Modifier.weight(1f),
                    label = "Atendimentos",
                    value = "${profileStats.finalizedCount}",
                    valueTestTag = "client_stat_attendances"
                )
                StatCard(
                    modifier = Modifier.weight(1f),
                    label = "Média",
                    value = formatMoney(profileStats.averageTicket),
                    valueTestTag = "client_stat_average"
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Parabenizar no WhatsApp (se aniversário hoje)
            if (isBirthdayToday && client.phone.isNotBlank()) {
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
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp),
                    shape = RoundedCornerShape(10.dp),
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = Color(0xFF25D366))
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("🎂 Parabenizar no WhatsApp", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }

            // Call on WhatsApp button
            if (client.phone.isNotBlank()) {
                OutlinedButton(
                    onClick = {
                        val cleanPhone = client.phone.replace("\\D".toRegex(), "")
                        if (cleanPhone.isEmpty()) {
                            Toast.makeText(context, "Número de WhatsApp inválido", Toast.LENGTH_SHORT).show()
                        } else {
                            try {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/55$cleanPhone"))
                                context.startActivity(intent)
                            } catch (_: Exception) {
                                Toast.makeText(context, "Não foi possível abrir o WhatsApp", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp),
                    shape = RoundedCornerShape(10.dp),
                    border = androidx.compose.foundation.BorderStroke(1.5.dp, Color(0xFF25D366))
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(imageVector = Icons.Default.Send, contentDescription = null, tint = Color(0xFF168B45), modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("📱 Chamar no WhatsApp", color = Color(0xFF168B45), fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
            }

            // Edit button
            OutlinedButton(
                onClick = {
                    onDismiss()
                    onEditClient(client)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp),
                shape = RoundedCornerShape(10.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, AppBorder)
            ) {
                Text("Editar dados do cliente", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }

            if (!client.archived && onArchiveClient != null) {
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { showArchiveConfirm = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .testTag("archive_client_button"),
                    shape = RoundedCornerShape(10.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, OrangePrimary.copy(alpha = 0.6f))
                ) {
                    Text(
                        text = "Arquivar cliente",
                        color = OrangeDeep,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                }
            }

            if (client.archived && onRestoreClient != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = {
                        onRestoreClient(client.id)
                        onDismiss()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                        .testTag("restore_client_detail_button"),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = OrangePrimary)
                ) {
                    Text(
                        text = "Restaurar cliente",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.5.sp
                    )
                }
            }

            if (client.archived && onPermanentDeleteClient != null) {
                Spacer(modifier = Modifier.height(4.dp))
                TextButton(
                    onClick = {
                        scope.launch {
                            val impact = onInspectDeletion?.invoke(client.id) ?: ClientDeletionImpact(
                                totalAppointments = appointments.count { it.clientId == client.id },
                                activeAppointments = appointments.count {
                                    it.clientId == client.id && it.status != Appointment.STATUS_CANCELLED
                                },
                                transactionsCount = transactions.count { it.clientId == client.id }
                            )
                            deletionImpact = impact
                            showPermanentDeleteConfirm = true
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("permanent_delete_client_button")
                ) {
                    Text(
                        text = "Excluir definitivamente",
                        color = RedDanger,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp
                    )
                }
            }

            if (client.notes.isNotBlank()) {
                Spacer(modifier = Modifier.height(14.dp))
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFF9F9FB))
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text("Observações:", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TextSoft)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(client.notes, fontSize = 13.sp, color = TextPrimary)
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // History of Appointments
            Text("Histórico de atendimentos", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
            Spacer(modifier = Modifier.height(8.dp))

            if (clientAppts.isEmpty()) {
                Text("Nenhum atendimento registrado ainda.", fontSize = 13.sp, color = TextSoft, modifier = Modifier.padding(vertical = 12.dp))
            } else {
                clientAppts.forEachIndexed { index, appt ->
                    val isFinalized = ClientVisitUtils.isFinalizedAppointment(appt)
                    val isFuture = !isFinalized && ClientVisitUtils.isFutureAppointment(appt)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onDismiss()
                                onAppointmentClick(appt)
                            }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(if (isFinalized) GreenSuccess else OrangePrimary)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            val entriesCount = appt.resolvedServices().size
                            Text(
                                text = appt.service,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.5.sp,
                                color = TextPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            val meta = if (entriesCount > 1) {
                                "${formatDateDisplay(appt.date)} · ${appt.time} · $entriesCount serviços"
                            } else {
                                "${formatDateDisplay(appt.date)} · ${appt.time}"
                            }
                            Text(meta, fontSize = 11.5.sp, color = TextSoft)
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(horizontalAlignment = Alignment.End) {
                            Text(formatMoney(appt.value), fontWeight = FontWeight.Bold, fontSize = 13.sp, color = TextPrimary)
                            Spacer(modifier = Modifier.height(3.dp))
                            Box(modifier = Modifier.testTag("client_history_status_${appt.id}")) {
                                when {
                                    isFinalized -> BadgeText(
                                        text = "Concluído",
                                        bgColor = GreenSoft,
                                        textColor = GreenSuccess
                                    )
                                    isFuture -> BadgeText(
                                        text = "Agendamento futuro",
                                        bgColor = OrangeSoft,
                                        textColor = OrangeDeep
                                    )
                                    else -> BadgeText(
                                        text = "Agendamento pendente",
                                        bgColor = Color(0xFFF0F0F4),
                                        textColor = TextSoft
                                    )
                                }
                            }
                        }
                    }
                    if (index < clientAppts.size - 1) {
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

    if (showArchiveConfirm && onArchiveClient != null) {
        AlertDialog(
            onDismissRequest = { showArchiveConfirm = false },
            modifier = Modifier.testTag("confirm_archive_client_dialog"),
            title = { Text("Arquivar cliente?", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "${client.name} sairá da lista principal e não poderá ser selecionado em novos agendamentos. Todos os agendamentos e histórico financeiro existentes serão preservados e poderão ser restaurados a qualquer momento."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showArchiveConfirm = false
                        onArchiveClient(client.id)
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = OrangePrimary),
                    modifier = Modifier.testTag("confirm_archive_client_button")
                ) {
                    Text("Arquivar", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showArchiveConfirm = false }) {
                    Text("Cancelar", color = TextSoft)
                }
            }
        )
    }

    if (showPermanentDeleteConfirm && onPermanentDeleteClient != null) {
        val impact = deletionImpact ?: ClientDeletionImpact(0, 0, 0)
        AlertDialog(
            onDismissRequest = { showPermanentDeleteConfirm = false },
            modifier = Modifier.testTag("confirm_permanent_delete_dialog"),
            title = { Text("Excluir cliente definitivamente?", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    buildString {
                        if (impact.totalAppointments > 0 || impact.transactionsCount > 0) {
                            append(
                                "Atenção: ${client.name} possui ${impact.totalAppointments} agendamento(s) vinculado(s) (${impact.activeAppointments} não cancelado(s)) e ${impact.transactionsCount} lançamento(s) financeiro(s).\n\n"
                            )
                            append(
                                "Os agendamentos e lançamentos financeiros NÃO serão apagados e continuarão exibindo o nome \"${client.name}\", mas o cadastro do cliente não poderá mais ser restaurado."
                            )
                        } else {
                            append(
                                "Esta ação removerá permanentemente o cadastro de ${client.name} e não poderá ser desfeita."
                            )
                        }
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showPermanentDeleteConfirm = false
                        onPermanentDeleteClient(client.id)
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RedDanger),
                    modifier = Modifier.testTag("confirm_permanent_delete_button")
                ) {
                    Text("Excluir definitivamente", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showPermanentDeleteConfirm = false }) {
                    Text("Voltar", color = TextSoft)
                }
            }
        )
    }
}

@Composable
private fun StatCard(
    modifier: Modifier = Modifier,
    label: String,
    value: String,
    valueTestTag: String? = null
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFFF5F5F6))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 15.sp,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = if (valueTestTag != null) Modifier.testTag(valueTestTag) else Modifier
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(label, fontSize = 11.sp, color = TextPrimary, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
