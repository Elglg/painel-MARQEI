package com.example.ui.dialogs

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Appointment
import com.example.data.model.Client
import com.example.data.model.Product
import com.example.data.model.Professional
import com.example.ui.components.StaffAvatar
import com.example.ui.screens.BadgeText
import com.example.ui.screens.formatDateDisplay
import com.example.ui.screens.formatMoney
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
import com.example.util.BusinessStatsUtils
import com.example.util.ClientVisitUtils
import com.example.util.parseFiniteDoubleOrDefault
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppointmentDetailSheet(
    appointment: Appointment,
    allAppointments: List<Appointment>,
    client: Client?,
    products: List<Product>,
    businessName: String,
    onDismiss: () -> Unit,
    onEditAppointment: (Appointment) -> Unit,
    onCancelAppointment: (String) -> Unit,
    onFinishAppointment: (String) -> Unit,
    onCloseAccount: (appointmentId: String, method: String) -> Unit,
    onRegisterPartialPayment: (appointmentId: String, amount: Double, method: String) -> Unit,
    onRegisterProductUse: (productId: String, qty: Int) -> Unit,
    onViewClientProfile: (Client) -> Unit,
    onOpenPixPayment: ((amount: Double, clientName: String?, clientPhone: String?, serviceName: String?) -> Unit)? = null,
    onReopenAppointment: ((String) -> Unit)? = null,
    professionals: List<Professional> = emptyList(),
    isBusinessPlan: Boolean = false
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val sameDayAppts = allAppointments.filter {
        it.clientId == appointment.clientId && it.date == appointment.date && it.status != "cancelado"
    }
    val totalDay = sameDayAppts.sumOf { it.value }
    val paidDay = sameDayAppts.sumOf { it.paidValue }
    val dueDay = (totalDay - paidDay).coerceAtLeast(0.0)

    var showPartialPaymentDialog by remember { mutableStateOf(false) }
    var partialAmountStr by remember(appointment.id, dueDay) {
        mutableStateOf(String.format(Locale.US, "%.2f", dueDay))
    }
    var partialMethod by remember { mutableStateOf("Pix") }

    var showProductUseDialog by remember { mutableStateOf(false) }
    var selectedProductId by remember(appointment.id) { mutableStateOf(products.firstOrNull()?.id ?: "") }
    var productUseQty by remember { mutableStateOf("1") }

    LaunchedEffect(products) {
        if (selectedProductId.isBlank() || products.none { it.id == selectedProductId }) {
            selectedProductId = products.firstOrNull()?.id ?: ""
        }
    }

    var closeAccountMethod by remember { mutableStateOf("Pix") }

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
                .testTag("appointment_detail_sheet")
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Visualizar agendamento", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                IconButton(onClick = onDismiss) {
                    Icon(imageVector = Icons.Default.Close, contentDescription = "Fechar")
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Client Name & WhatsApp button
            val resolvedClientName = client?.name?.takeIf { it.isNotBlank() }
                ?: appointment.clientNameSnapshot.ifBlank { "Cliente" }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = resolvedClientName,
                    fontSize = 21.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (client?.archived == true) {
                    Spacer(modifier = Modifier.width(8.dp))
                    BadgeText(
                        text = "arquivado",
                        bgColor = Color(0xFFECECEE),
                        textColor = TextSoft
                    )
                }
            }

            val clientPhone = client?.phone.orEmpty()
            if (clientPhone.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF25D366))
                            .clickable {
                                val cleanPhone = clientPhone.replace("\\D".toRegex(), "")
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
                            }
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(imageVector = Icons.Default.Send, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("WhatsApp", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                    }

                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = clientPhone,
                        fontSize = 13.5.sp,
                        color = TextPrimary,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFFF6F6F8))
                            .padding(horizontal = 10.dp, vertical = 7.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Client Metadata Cards (Cliente desde & Última visita)
            val sinceIso = ClientVisitUtils.resolveClientSinceDate(client)
            val sinceDisplay = if (sinceIso != null) {
                ClientVisitUtils.formatClientMetaDate(sinceIso)
            } else {
                "Não informada"
            }
            val lastVisitIso = ClientVisitUtils.calculateLastVisitDate(appointment.clientId, allAppointments)
            val lastVisitDisplay = if (lastVisitIso != null) {
                ClientVisitUtils.formatClientMetaDate(lastVisitIso)
            } else {
                "Nenhuma visita registrada"
            }

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("appt_detail_client_meta_card"),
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
                        Text("Cliente desde", fontSize = 13.sp, color = TextSoft)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = sinceDisplay,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.testTag("appt_detail_client_since_value")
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
                        Text("Última visita", fontSize = 13.sp, color = TextSoft)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = lastVisitDisplay,
                            fontSize = if (lastVisitIso != null) 15.sp else 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (lastVisitIso != null) TextPrimary else TextSoft,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.testTag("appt_detail_last_visit_value")
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // 📱 WHATSAPP REMINDER BUTTON
            OutlinedButton(
                onClick = {
                    val cleanPhone = client?.phone?.replace("\\D".toRegex(), "") ?: ""
                    if (cleanPhone.isEmpty()) {
                        Toast.makeText(context, "Cliente sem telefone/WhatsApp cadastrado", Toast.LENGTH_SHORT).show()
                    } else {
                        try {
                            val greetingName = resolvedClientName.takeIf { it != "Cliente" } ?: "tudo bem"
                            val msg = "Olá, $greetingName! 💅 Passando para lembrar do seu horário no dia ${formatDateDisplay(appointment.date)} às ${appointment.time} para ${appointment.service}. Te esperamos! ❤️"
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/55$cleanPhone?text=${Uri.encode(msg)}"))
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
                Text("📱 Enviar lembrete pelo WhatsApp", color = Color(0xFF168B45), fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Secondary action buttons (Reagendar, Ver cliente)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onEditAppointment(appointment)
                    },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, AppBorder)
                ) {
                    Text(
                        text = "🔄 Reagendar",
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (client != null) {
                    OutlinedButton(
                        onClick = {
                            onDismiss()
                            onViewClientProfile(client)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 44.dp),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, AppBorder)
                    ) {
                        Text(
                            text = "👤 Ver cliente",
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Same Day Appointments List
            Text("Agendamentos no dia", fontSize = 14.sp, color = TextPrimary, fontWeight = FontWeight.Bold)
            Text(formatDateDisplay(appointment.date), fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = TextPrimary)
            Spacer(modifier = Modifier.height(8.dp))

            sameDayAppts.forEach { apptItem ->
                val isPaid = (apptItem.value > 0 && apptItem.paidValue >= apptItem.value - 0.01) ||
                    apptItem.paymentStatus.equals("pago", ignoreCase = true)
                val isFinalized = apptItem.status.equals("concluido", ignoreCase = true)
                val isGreen = isPaid || isFinalized
                val statusText = when {
                    apptItem.status == "cancelado" -> "Cancelado"
                    isGreen -> "Pago"
                    apptItem.paymentStatus.equals("parcial", ignoreCase = true) -> "Parcial"
                    else -> "Confirmado"
                }

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = androidx.compose.foundation.BorderStroke(1.dp, AppBorder)
                ) {
                    Column {
                        // Status banner
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    when {
                                        isGreen -> GreenSuccess
                                        apptItem.status == "cancelado" -> RedDanger
                                        else -> OrangePrimary
                                    }
                                )
                                .padding(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Text(statusText, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                        }

                        // Body
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${apptItem.time} (${apptItem.duration} min)",
                                    fontSize = 13.sp,
                                    color = TextSoft
                                )
                                IconButton(
                                    onClick = {
                                        onDismiss()
                                        onEditAppointment(apptItem)
                                    },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(imageVector = Icons.Default.Edit, contentDescription = "Editar", tint = TextSoft, modifier = Modifier.size(18.dp))
                                }
                            }

                            val resolvedServices = apptItem.resolvedServices()
                            Text(apptItem.service, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = TextPrimary)
                            Text(businessName, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = TextSoft)

                            val assignedProf = apptItem.professionalId?.let { pid -> professionals.find { it.id == pid } }
                            val profDisplayName = assignedProf?.name?.takeIf { it.isNotBlank() }
                                ?: apptItem.professionalNameSnapshot.takeIf { it.isNotBlank() }
                            if (profDisplayName != null && isBusinessPlan) {
                                val effPct = BusinessStatsUtils.effectiveCommissionPercent(apptItem, assignedProf)
                                val effComm = BusinessStatsUtils.calculateCommissionAmount(apptItem, assignedProf)
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color(0xFFF3F4F6))
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                        .testTag("detail_professional_chip_${apptItem.id}"),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    StaffAvatar(
                                        name = profDisplayName,
                                        colorHex = assignedProf?.colorHex,
                                        photoBase64 = assignedProf?.photoBase64.orEmpty(),
                                        size = 20.dp,
                                        borderWidth = 1.5.dp
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    val commInfo = if (effPct > 0.0) {
                                        " · Comissão ${String.format(Locale.getDefault(), "%.0f%%", effPct)} (${formatMoney(effComm)})"
                                    } else ""
                                    Text(
                                        text = "$profDisplayName$commInfo",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = TextPrimary
                                    )
                                }
                            }

                            val resolvedProducts = apptItem.resolvedProducts()
                            if (resolvedServices.size > 1 || resolvedProducts.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color(0xFFF9F9FB))
                                        .border(1.dp, AppBorder, RoundedCornerShape(10.dp))
                                        .padding(horizontal = 10.dp, vertical = 8.dp)
                                        .testTag("detail_services_list_${apptItem.id}"),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (resolvedServices.isNotEmpty()) {
                                        Text(
                                            text = "Serviços incluídos (${resolvedServices.size})",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = TextSoft
                                        )
                                        resolvedServices.forEachIndexed { idx, entry ->
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .testTag("detail_service_item_${apptItem.id}_$idx"),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                                    Text(
                                                        text = entry.name,
                                                        fontSize = 13.5.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = TextPrimary
                                                    )
                                                    Text(
                                                        text = "${entry.durationMinutes} min",
                                                        fontSize = 11.5.sp,
                                                        color = TextSoft
                                                    )
                                                }
                                                Text(
                                                    text = formatMoney(entry.price),
                                                    fontSize = 13.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = TextPrimary
                                                )
                                            }
                                        }
                                    }

                                    if (resolvedProducts.isNotEmpty()) {
                                        if (resolvedServices.isNotEmpty()) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(1.dp)
                                                    .background(AppBorder)
                                            )
                                        }
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("detail_products_list_${apptItem.id}"),
                                            verticalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = "Produtos (${resolvedProducts.sumOf { it.qty }} un)",
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = TextSoft
                                                )
                                                BadgeText(
                                                    text = if (apptItem.stockDeducted) "Estoque baixado" else "Estoque pendente",
                                                    bgColor = if (apptItem.stockDeducted) GreenSoft else OrangeSoft,
                                                    textColor = if (apptItem.stockDeducted) GreenSuccess else OrangeDeep
                                                )
                                            }
                                            resolvedProducts.forEachIndexed { idx, pEntry ->
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .testTag("detail_product_item_${apptItem.id}_$idx"),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(
                                                        text = "${pEntry.qty}x ${pEntry.name}",
                                                        fontSize = 13.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = TextPrimary,
                                                        modifier = Modifier.weight(1f).padding(end = 8.dp),
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Text(
                                                        text = formatMoney(pEntry.lineTotal),
                                                        fontSize = 13.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = TextPrimary
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(1.dp)
                                            .background(AppBorder)
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Total do agendamento",
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = TextPrimary
                                        )
                                        Text(
                                            text = formatMoney(apptItem.value),
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = OrangeDeep
                                        )
                                    }
                                }
                            } else {
                                Text(formatMoney(apptItem.value), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                            }

                            if (apptItem.paidValue > 0 && !isPaid) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color(0xFFFFF8EF))
                                        .border(1.dp, Color(0xFFF3D6B7), RoundedCornerShape(8.dp))
                                        .padding(10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text("Já pago: ${formatMoney(apptItem.paidValue)}", fontSize = 12.5.sp, color = TextSoft)
                                        Text("Falta: ${formatMoney(apptItem.value - apptItem.paidValue)}", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = OrangeDeep)
                                    }
                                }
                            }
                        }

                        // Bottom Actions for this appt
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xFFFAFAFC))
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Cancelar",
                                color = RedDanger,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.5.sp,
                                modifier = Modifier
                                    .clickable { onCancelAppointment(apptItem.id) }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                            if (!isPaid && apptItem.status != "concluido" && apptItem.status != "cancelado") {
                                Spacer(modifier = Modifier.width(16.dp))
                                Text(
                                    text = "Finalizar",
                                    color = OrangeDeep,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.5.sp,
                                    modifier = Modifier
                                        .clickable { onFinishAppointment(apptItem.id) }
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            } else if (apptItem.status.equals(Appointment.STATUS_COMPLETED, ignoreCase = true) && onReopenAppointment != null) {
                                Spacer(modifier = Modifier.width(16.dp))
                                Text(
                                    text = "Reabrir",
                                    color = OrangeDeep,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.5.sp,
                                    modifier = Modifier
                                        .clickable { onReopenAppointment(apptItem.id) }
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                        .testTag("reopen_appointment_button_${apptItem.id}")
                                )
                            }
                        }
                    }
                }
            }

            // Register product used button
            OutlinedButton(
                onClick = { showProductUseDialog = !showProductUseDialog },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, AppBorder)
            ) {
                Text("📦 Registrar produto usado do estoque", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }

            if (showProductUseDialog) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFF9F9FB))
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text("Baixar produto do estoque", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = TextPrimary)
                        Spacer(modifier = Modifier.height(8.dp))
                        if (products.isEmpty()) {
                            Text("Nenhum produto cadastrado no estoque", fontSize = 12.sp, color = TextSoft)
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                // Product selection chips
                                Column(modifier = Modifier.weight(1f)) {
                                    products.take(4).forEach { prod ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { selectedProductId = prod.id }
                                                .padding(vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(10.dp)
                                                    .clip(RoundedCornerShape(5.dp))
                                                    .background(if (selectedProductId == prod.id) OrangePrimary else Color.LightGray)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text("${prod.name} (${prod.qty} un)", fontSize = 12.sp, color = TextPrimary, fontWeight = FontWeight.Medium)
                                        }
                                    }
                                }

                                Column(modifier = Modifier.width(90.dp)) {
                                    OutlinedTextField(
                                        value = productUseQty,
                                        onValueChange = { productUseQty = it },
                                        label = { Text("Qtd", color = TextSoft) },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth(),
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedContainerColor = Color.White,
                                            unfocusedContainerColor = Color.White,
                                            focusedTextColor = TextPrimary,
                                            unfocusedTextColor = TextPrimary,
                                            focusedLabelColor = OrangePrimary,
                                            unfocusedLabelColor = TextSoft,
                                            focusedBorderColor = OrangePrimary,
                                            unfocusedBorderColor = AppBorder
                                        )
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Button(
                                        onClick = {
                                            val q = productUseQty.toIntOrNull() ?: 0
                                            if (selectedProductId.isBlank()) {
                                                Toast.makeText(context, "Selecione um produto", Toast.LENGTH_SHORT).show()
                                            } else if (q <= 0) {
                                                Toast.makeText(context, "Informe uma quantidade válida", Toast.LENGTH_SHORT).show()
                                            } else {
                                                onRegisterProductUse(selectedProductId, q)
                                                showProductUseDialog = false
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = OrangePrimary),
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text("Baixar", fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Totals Summary
            val sameDayProductsTotal = sameDayAppts.sumOf { it.effectiveProductsTotal() }
            val sameDayServicesTotal = (totalDay - sameDayProductsTotal).coerceAtLeast(0.0)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp)
            ) {
                if (sameDayProductsTotal > 0.009) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Serviços", fontSize = 14.sp, color = TextSoft)
                        Text(formatMoney(sameDayServicesTotal), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Produtos", fontSize = 14.sp, color = TextSoft)
                        Text(formatMoney(sameDayProductsTotal), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Total geral", fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                        Text(formatMoney(totalDay), fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Total dos serviços", fontSize = 14.5.sp, color = TextSoft)
                        Text(formatMoney(totalDay), fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Já recebido", fontSize = 14.5.sp, color = TextSoft)
                    Text(formatMoney(paidDay), fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = GreenSuccess)
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Total a pagar", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                    Text(
                        text = formatMoney(dueDay),
                        fontSize = 24.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (dueDay > 0) OrangeDeep else GreenSuccess
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Partial payment or Full Close Account
            if (dueDay > 0.009) {
                // Payment Method Selector (Pix, Dinheiro, Cartão)
                Text("Forma de pagamento:", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = TextSoft)
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("Pix", "Dinheiro", "Cartão").forEach { method ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .background(if (closeAccountMethod == method) OrangePrimary else Color(0xFFF0F0F4))
                                .clickable { closeAccountMethod = method }
                                .padding(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Text(
                                method,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.5.sp,
                                color = if (closeAccountMethod == method) Color.White else TextPrimary
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                if (closeAccountMethod == "Pix" && onOpenPixPayment != null) {
                    OutlinedButton(
                        onClick = {
                            onOpenPixPayment(
                                dueDay,
                                resolvedClientName.takeIf { it != "Cliente" },
                                client?.phone,
                                appointment.service
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                            .testTag("open_pix_payment_button"),
                        shape = RoundedCornerShape(11.dp),
                        border = androidx.compose.foundation.BorderStroke(1.2.dp, Color(0xFF00BFA5))
                    ) {
                        Text(
                            text = "⚡ Gerar Pix sem Taxa (0%) · Copia e Cola",
                            color = Color(0xFF00796B),
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.5.sp
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }

                Button(
                    onClick = {
                        onCloseAccount(appointment.id, closeAccountMethod)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("close_account_button"),
                    shape = RoundedCornerShape(11.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = OrangePrimary)
                ) {
                    Text("Fechar conta · ${formatMoney(dueDay)}", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                }

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedButton(
                    onClick = { showPartialPaymentDialog = !showPartialPaymentDialog },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, AppBorder)
                ) {
                    Text("💳 Registrar pagamento parcial", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }

                if (showPartialPaymentDialog) {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF9F2))
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text("Informar pagamento parcial", fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = TextPrimary)
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedTextField(
                                value = partialAmountStr,
                                onValueChange = { partialAmountStr = it },
                                label = { Text("Valor recebido (R$)", color = TextSoft) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = Color.White,
                                    unfocusedContainerColor = Color.White,
                                    focusedTextColor = TextPrimary,
                                    unfocusedTextColor = TextPrimary,
                                    focusedLabelColor = OrangePrimary,
                                    unfocusedLabelColor = TextSoft,
                                    focusedBorderColor = OrangePrimary,
                                    unfocusedBorderColor = AppBorder
                                )
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Button(
                                onClick = {
                                    val amount = partialAmountStr.parseFiniteDoubleOrDefault(0.0).coerceAtLeast(0.0)
                                    onRegisterPartialPayment(appointment.id, amount, closeAccountMethod)
                                    showPartialPaymentDialog = false
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = OrangePrimary),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Confirmar pagamento parcial", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(GreenSoft)
                        .padding(14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("✓ Conta fechada e lançada no financeiro.", color = GreenSuccess, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                }
            }
        }
    }
}
