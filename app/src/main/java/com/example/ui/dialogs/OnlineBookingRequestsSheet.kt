package com.example.ui.dialogs

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import com.example.data.model.OnlineBookingRequest
import com.example.data.model.Professional
import com.example.ui.components.StaffAvatar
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
import com.example.util.BookingLinkUtils
import java.text.NumberFormat
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OnlineBookingRequestsSheet(
    requests: List<OnlineBookingRequest>,
    businessName: String,
    onlineBookingEnabled: Boolean,
    onDismiss: () -> Unit,
    onOpenLinkSettings: () -> Unit,
    onCheckConflict: (date: String, time: String, durationMinutes: Int, professionalId: String?) -> String?,
    onApproveRequest: (requestId: String) -> Unit,
    onRejectRequest: (requestId: String, reason: String?) -> Unit,
    autoConfirmEnabled: Boolean = false,
    professionals: List<Professional> = emptyList(),
    onApproveRequestWithAdvance: ((requestId: String, markAdvanceAsPaid: Boolean) -> Unit)? = null
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val currencyFormat = remember { NumberFormat.getCurrencyInstance(Locale("pt", "BR")) }

    val pendingRequests = remember(requests) { requests.filter { it.isPending } }
    val historyRequests = remember(requests) { requests.filterNot { it.isPending } }

    var selectedTab by remember { mutableStateOf("pending") } // "pending" or "history"
    var rejectTarget by remember { mutableStateOf<OnlineBookingRequest?>(null) }
    var rejectReason by remember { mutableStateOf("") }
    var pendingPixApproveTarget by remember { mutableStateOf<OnlineBookingRequest?>(null) }

    val visibleList = if (selectedTab == "pending") pendingRequests else historyRequests

    fun openWhatsApp(url: String?) {
        if (url.isNullOrBlank()) {
            Toast.makeText(context, "Número de WhatsApp inválido", Toast.LENGTH_SHORT).show()
            return
        }
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (_: Throwable) {
            Toast.makeText(context, "Não foi possível abrir o WhatsApp", Toast.LENGTH_SHORT).show()
        }
    }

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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 28.dp)
                .testTag("online_booking_requests_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(OrangeSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.NotificationsActive,
                            contentDescription = "Solicitações online",
                            tint = OrangeDeep
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "Solicitações Online",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                        Text(
                            text = when {
                                !onlineBookingEnabled -> "Link público desativado"
                                autoConfirmEnabled -> "Link ativo · confirmação automática na agenda"
                                else -> "Link público ativo"
                            },
                            fontSize = 12.sp,
                            color = if (onlineBookingEnabled) GreenSuccess else TextSoft
                        )
                    }
                }
                IconButton(
                    onClick = {
                        onDismiss()
                        onOpenLinkSettings()
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("requests_open_link_settings_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = "Configurar link",
                        tint = OrangeDeep
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Fechar",
                        tint = TextSoft
                    )
                }
            }

            // Tab selector: Pendentes / Histórico
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TabPillButton(
                    label = "Pendentes (${pendingRequests.size})",
                    selected = selectedTab == "pending",
                    onClick = { selectedTab = "pending" },
                    testTag = "requests_tab_pending",
                    modifier = Modifier.weight(1f)
                )
                TabPillButton(
                    label = "Histórico (${historyRequests.size})",
                    selected = selectedTab == "history",
                    onClick = { selectedTab = "history" },
                    testTag = "requests_tab_history",
                    modifier = Modifier.weight(1f)
                )
            }

            if (visibleList.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 28.dp, horizontal = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Inbox,
                        contentDescription = null,
                        tint = OrangePrimary,
                        modifier = Modifier.size(36.dp)
                    )
                    Text(
                        text = if (selectedTab == "pending") {
                            "Nenhuma solicitação pendente"
                        } else {
                            "Nenhum histórico de solicitações"
                        },
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                    Text(
                        text = when {
                            !onlineBookingEnabled ->
                                "Ative o Agendamento por Link quando quiser receber pedidos de horário por link."
                            autoConfirmEnabled && selectedTab == "pending" ->
                                "Com a confirmação automática ativada, novos agendamentos caem direto na agenda e ficam registrados em Histórico."
                            autoConfirmEnabled ->
                                "Agendamentos confirmados automaticamente pelo link aparecerão aqui."
                            else ->
                                "Quando clientes pedirem horários pelo seu link, eles aparecerão aqui para você aprovar."
                        },
                        fontSize = 12.5.sp,
                        color = TextSoft
                    )
                }
            } else {
                visibleList.forEach { req ->
                    val requestServices = remember(
                        req.id,
                        req.servicesJson,
                        req.serviceName,
                        req.servicePrice,
                        req.durationMinutes,
                        req.requestType
                    ) {
                        req.resolvedServices()
                    }
                    val requestProducts = remember(req.id, req.productsJson) {
                        req.resolvedProducts()
                    }
                    val isProductOrder = req.isProductOrder
                    val hasProducts = requestProducts.isNotEmpty()
                    val resolvedDuration = remember(req.id, requestServices, req.durationMinutes) {
                        if (requestServices.isNotEmpty()) {
                            requestServices.sumOf { it.durationMinutes }.coerceIn(5, 720)
                        } else {
                            req.durationMinutes.coerceIn(5, 720)
                        }
                    }
                    val resolvedTitle = remember(req.id, req.serviceName, requestServices, requestProducts, isProductOrder) {
                        if (isProductOrder) {
                            Appointment.joinProductLabels(requestProducts)
                                .ifBlank { req.serviceName.trim() }
                                .ifBlank { "Pedido de Produto" }
                        } else {
                            req.serviceName.trim()
                                .ifBlank { Appointment.joinServiceNames(requestServices) }
                                .ifBlank { "Serviço" }
                        }
                    }
                    val totalAmount = remember(req.id, req.servicePrice, req.productsJson, req.productsTotal, req.requestType) {
                        req.totalAmount()
                    }
                    val conflictMsg = if (req.isPending && !isProductOrder) {
                        onCheckConflict(req.date, req.time, resolvedDuration, req.professionalId)
                    } else {
                        null
                    }
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("booking_request_card_${req.id}"),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        border = BorderStroke(
                            1.dp,
                            when {
                                req.isPending && conflictMsg != null -> RedDanger.copy(alpha = 0.55f)
                                req.isPending -> OrangePrimary.copy(alpha = 0.6f)
                                else -> AppBorder
                            }
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                    Text(
                                        text = req.clientName.ifBlank { "Cliente" },
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Default.Phone,
                                            contentDescription = null,
                                            tint = TextSoft,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = req.clientPhone.ifBlank { "Sem telefone" },
                                            fontSize = 12.sp,
                                            color = TextSoft
                                        )
                                    }
                                }

                                val isAutoApproved = req.isApproved && (
                                    req.autoConfirmed ||
                                        req.appointmentId?.startsWith("auto_") == true
                                    )
                                val (badgeText, badgeBg, badgeFg) = when {
                                    isAutoApproved -> Triple("Confirmado auto", GreenSoft, GreenSuccess)
                                    req.isApproved -> Triple("Confirmado", GreenSoft, GreenSuccess)
                                    req.isRejected -> Triple("Recusado", RedSoft, RedDanger)
                                    else -> Triple("Pendente", OrangeSoft, OrangeDeep)
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(20.dp))
                                        .background(badgeBg)
                                        .padding(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = badgeText.uppercase(),
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = badgeFg
                                    )
                                }
                            }

                            if (isProductOrder || hasProducts) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    if (isProductOrder) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(OrangeSoft)
                                                .padding(horizontal = 8.dp, vertical = 3.dp)
                                                .testTag("product_order_badge_${req.id}")
                                        ) {
                                            Text(
                                                text = "Pedido de Produto",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = OrangeDeep
                                            )
                                        }
                                    } else {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(OrangeSoft)
                                                .padding(horizontal = 8.dp, vertical = 3.dp)
                                                .testTag("hybrid_order_badge_${req.id}")
                                        ) {
                                            Text(
                                                text = "Agendamento + Produtos",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = OrangeDeep
                                            )
                                        }
                                    }
                                }
                            }

                            // Requested slot & service/product summary
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0xFFF6F6F8))
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (isProductOrder) Icons.Default.ShoppingBag else Icons.Default.CalendarToday,
                                            contentDescription = null,
                                            tint = OrangeDeep,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Column {
                                            Text(
                                                text = resolvedTitle,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = TextPrimary,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = if (isProductOrder) {
                                                    "Retirada avulsa (sem horário)"
                                                } else {
                                                    "${BookingLinkUtils.formatIsoDateShort(req.date)} às ${req.time} · $resolvedDuration min"
                                                },
                                                fontSize = 12.sp,
                                                color = TextSoft
                                            )
                                        }
                                    }
                                    Text(
                                        text = currencyFormat.format(totalAmount),
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = OrangeDeep
                                    )
                                }

                                if (!isProductOrder && (requestServices.size > 1 || (requestServices.isNotEmpty() && hasProducts))) {
                                    HorizontalDivider(
                                        thickness = 0.75.dp,
                                        color = AppBorder.copy(alpha = 0.8f)
                                    )
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("request_services_list_${req.id}"),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = if (requestServices.size > 1) "${requestServices.size} serviços selecionados" else "Serviço selecionado",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = OrangeDeep
                                        )
                                        requestServices.forEach { srv ->
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = "• ${srv.name}",
                                                    fontSize = 11.5.sp,
                                                    color = TextPrimary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                                                )
                                                Text(
                                                    text = "${srv.durationMinutes} min · ${currencyFormat.format(srv.price)}",
                                                    fontSize = 11.sp,
                                                    color = TextSoft,
                                                    fontWeight = FontWeight.Medium
                                                )
                                            }
                                        }
                                    }
                                }

                                if (hasProducts) {
                                    HorizontalDivider(
                                        thickness = 0.75.dp,
                                        color = AppBorder.copy(alpha = 0.8f)
                                    )
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("request_products_list_${req.id}"),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = "Produtos (${requestProducts.sumOf { it.qty }} un)",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = OrangeDeep
                                        )
                                        requestProducts.forEach { prod ->
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = "• ${prod.qty}x ${prod.name}",
                                                    fontSize = 11.5.sp,
                                                    color = TextPrimary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                                                )
                                                Text(
                                                    text = currencyFormat.format(prod.lineTotal),
                                                    fontSize = 11.sp,
                                                    color = TextSoft,
                                                    fontWeight = FontWeight.Medium
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            if (req.hasAdvanceDeposit) {
                                val remainingBalance = (totalAmount - req.advanceAmount).coerceAtLeast(0.0)
                                val pixPaid = req.isPixPaid
                                val modeText = if (req.pixMode.equals(OnlineBookingRequest.PIX_MODE_MERCADOPAGO, ignoreCase = true)) {
                                    "Mercado Pago"
                                } else {
                                    "PIX Manual"
                                }
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (pixPaid) GreenSoft.copy(alpha = 0.7f) else OrangeSoft.copy(alpha = 0.65f))
                                        .border(
                                            1.dp,
                                            if (pixPaid) GreenSuccess.copy(alpha = 0.45f) else OrangePrimary.copy(alpha = 0.45f),
                                            RoundedCornerShape(10.dp)
                                        )
                                        .padding(horizontal = 10.dp, vertical = 8.dp)
                                        .testTag("request_advance_pix_box_${req.id}"),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "Sinal PIX: ${currencyFormat.format(req.advanceAmount)} · $modeText",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (pixPaid) GreenSuccess else OrangeDeep
                                        )
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(999.dp))
                                                .background(if (pixPaid) GreenSuccess else OrangeDeep)
                                                .padding(horizontal = 8.dp, vertical = 2.dp)
                                                .testTag("request_pix_status_badge_${req.id}")
                                        ) {
                                            Text(
                                                text = if (pixPaid) "PIX PAGO" else "AGUARDANDO PIX",
                                                fontSize = 9.5.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = Color.White
                                            )
                                        }
                                    }
                                    if (remainingBalance > 0.01) {
                                        Text(
                                            text = "Restante no atendimento: ${currencyFormat.format(remainingBalance)}",
                                            fontSize = 11.sp,
                                            color = TextSoft
                                        )
                                    }
                                }
                            }

                            if (!isProductOrder && req.professionalName.isNotBlank()) {
                                val matchedProf = professionals.find {
                                    (!req.professionalId.isNullOrBlank() && it.id == req.professionalId) ||
                                        it.name.equals(req.professionalName, ignoreCase = true)
                                }
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color(0xFFEFF6FF))
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                        .testTag("request_professional_badge_${req.id}"),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    StaffAvatar(
                                        name = matchedProf?.name ?: req.professionalName,
                                        colorHex = matchedProf?.colorHex,
                                        photoBase64 = matchedProf?.photoBase64.orEmpty(),
                                        size = 20.dp,
                                        borderWidth = 1.5.dp
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Profissional: ${req.professionalName}",
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF1D4ED8)
                                    )
                                }
                            }

                            if (req.notes.isNotBlank()) {
                                Text(
                                    text = "Obs.: ${req.notes}",
                                    fontSize = 12.sp,
                                    color = TextSoft
                                )
                            }

                            if (!req.rejectionReason.isNullOrBlank()) {
                                Text(
                                    text = "Motivo: ${req.rejectionReason}",
                                    fontSize = 12.sp,
                                    color = RedDanger,
                                    fontWeight = FontWeight.Medium
                                )
                            }

                            if (conflictMsg != null) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(RedSoft)
                                        .padding(10.dp)
                                        .testTag("booking_request_conflict_${req.id}"),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Warning,
                                        contentDescription = "Conflito",
                                        tint = RedDanger,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = conflictMsg,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = RedDanger
                                    )
                                }
                            }

                            if (req.isPending) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        onClick = {
                                            if (req.hasAdvanceDeposit && req.isAwaitingPix && onApproveRequestWithAdvance != null) {
                                                pendingPixApproveTarget = req
                                            } else {
                                                onApproveRequest(req.id)
                                            }
                                        },
                                        enabled = conflictMsg == null,
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("approve_request_button_${req.id}"),
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = GreenSuccess,
                                            disabledContainerColor = AppBorder
                                        ),
                                        contentPadding = PaddingValues(horizontal = 10.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.CheckCircle,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                            tint = Color.White
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "Aprovar",
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White
                                        )
                                    }

                                    OutlinedButton(
                                        onClick = {
                                            rejectReason = ""
                                            rejectTarget = req
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("reject_request_button_${req.id}"),
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, RedDanger),
                                        contentPadding = PaddingValues(horizontal = 10.dp)
                                    ) {
                                        Text(
                                            text = "Recusar",
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = RedDanger
                                        )
                                    }

                                    OutlinedButton(
                                        onClick = {
                                            openWhatsApp(
                                                BookingLinkUtils.buildApprovalWhatsAppUrl(req, businessName)
                                            )
                                        },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("whatsapp_request_button_${req.id}"),
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, Color(0xFF25D366)),
                                        contentPadding = PaddingValues(horizontal = 10.dp)
                                    ) {
                                        Text(
                                            text = "WhatsApp",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF178847)
                                        )
                                    }
                                }
                            } else {
                                val waUrl = if (req.isApproved) {
                                    BookingLinkUtils.buildApprovalWhatsAppUrl(req, businessName)
                                } else {
                                    BookingLinkUtils.buildRejectionWhatsAppUrl(req, businessName, req.rejectionReason)
                                }
                                if (waUrl != null) {
                                    OutlinedButton(
                                        onClick = { openWhatsApp(waUrl) },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .testTag("whatsapp_decision_button_${req.id}"),
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, Color(0xFF25D366))
                                    ) {
                                        Text(
                                            text = "Avisar cliente no WhatsApp",
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF178847)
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

    rejectTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { rejectTarget = null },
            containerColor = Color.White,
            title = {
                Text(
                    text = "Recusar solicitação",
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (target.isProductOrder) {
                            "Deseja recusar o pedido de produtos de ${target.clientName}?"
                        } else {
                            "Deseja recusar o pedido de ${target.clientName} para ${BookingLinkUtils.formatIsoDateShort(target.date)} às ${target.time}?"
                        },
                        fontSize = 13.sp,
                        color = TextSoft
                    )
                    OutlinedTextField(
                        value = rejectReason,
                        onValueChange = { rejectReason = it.take(240) },
                        label = { Text("Motivo (opcional)") },
                        placeholder = { Text("Ex: Horário já ocupado, escolha outro") },
                        singleLine = false,
                        maxLines = 3,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("reject_reason_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRejectRequest(target.id, rejectReason.ifBlank { null })
                        rejectTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RedDanger),
                    modifier = Modifier.testTag("confirm_reject_button")
                ) {
                    Text("Confirmar recusa", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { rejectTarget = null }) {
                    Text("Cancelar", color = TextSoft)
                }
            }
        )
    }

    pendingPixApproveTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingPixApproveTarget = null },
            containerColor = Color.White,
            title = {
                Text(
                    text = "Confirmar sinal PIX",
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
            },
            text = {
                Text(
                    text = "Este pedido prevê um sinal de ${currencyFormat.format(target.advanceAmount)}. Você já recebeu o comprovante ou valor do PIX?",
                    fontSize = 13.5.sp,
                    color = TextSoft,
                    lineHeight = 19.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onApproveRequestWithAdvance?.invoke(target.id, true)
                        pendingPixApproveTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = GreenSuccess),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("approve_confirm_pix_paid_button")
                ) {
                    Text("PIX recebido · Aprovar", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        onApproveRequestWithAdvance?.invoke(target.id, false)
                        pendingPixApproveTarget = null
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("approve_without_pix_paid_button")
                ) {
                    Text("Aprovar sem marcar pago", color = OrangeDeep, fontWeight = FontWeight.Bold)
                }
            }
        )
    }
}

@Composable
private fun TabPillButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) OrangePrimary else Color(0xFFF6F6F8))
            .border(1.dp, if (selected) OrangePrimary else AppBorder, RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = if (selected) Color.White else TextPrimary,
            maxLines = 1
        )
    }
}
