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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Pix
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AppSettings
import com.example.ui.theme.AppBorder
import com.example.ui.theme.GreenSoft
import com.example.ui.theme.GreenSuccess
import com.example.ui.theme.OrangeDeep
import com.example.ui.theme.OrangePrimary
import com.example.ui.theme.OrangeSoft
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSoft
import com.example.util.BookingLinkUtils

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BookingLinkSheet(
    settings: AppSettings,
    userUid: String,
    servicesCount: Int,
    pendingRequestsCount: Int,
    onDismiss: () -> Unit,
    onOpenRequests: () -> Unit,
    onSaveConfig: (
        enabled: Boolean,
        slug: String,
        workingDays: List<Int>,
        startHour: String,
        endHour: String,
        slotStepMinutes: Int,
        minAdvanceHours: Int,
        maxDaysAhead: Int,
        baseUrl: String,
        closeOnSuccess: Boolean
    ) -> Unit,
    onRotateSlug: () -> Unit,
    onLinkShared: () -> Unit = {},
    onCustomizeStorefront: (() -> Unit)? = null,
    onSaveConfigWithSchedule: ((
        enabled: Boolean,
        slug: String,
        workingDays: List<Int>,
        startHour: String,
        endHour: String,
        dayHoursJson: String,
        slotStepMinutes: Int,
        minAdvanceHours: Int,
        maxDaysAhead: Int,
        baseUrl: String,
        closeOnSuccess: Boolean
    ) -> Unit)? = null,
    isSaving: Boolean = false,
    publishWarning: String? = null,
    onSaveConfigFull: ((
        enabled: Boolean,
        slug: String,
        workingDays: List<Int>,
        startHour: String,
        endHour: String,
        dayHoursJson: String,
        slotStepMinutes: Int,
        minAdvanceHours: Int,
        maxDaysAhead: Int,
        baseUrl: String,
        autoConfirmOnlineBooking: Boolean,
        closeOnSuccess: Boolean
    ) -> Unit)? = null,
    onSaveConfigWithPix: ((
        enabled: Boolean,
        slug: String,
        workingDays: List<Int>,
        startHour: String,
        endHour: String,
        dayHoursJson: String,
        slotStepMinutes: Int,
        minAdvanceHours: Int,
        maxDaysAhead: Int,
        baseUrl: String,
        autoConfirmOnlineBooking: Boolean,
        pixEnabled: Boolean,
        pixMode: String,
        pixKeyType: String,
        pixKey: String,
        pixRecipientName: String,
        pixCity: String,
        closeOnSuccess: Boolean
    ) -> Unit)? = null,
    onSaveMercadoPagoToken: ((accessToken: String, onComplete: (Boolean) -> Unit) -> Unit)? = null,
    onClearMercadoPagoToken: (((Boolean) -> Unit) -> Unit)? = null
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val initialSlug = remember(settings.bookingSlug, settings.businessName, userUid) {
        settings.bookingSlug.takeIf { BookingLinkUtils.isValidSlug(it) }
            ?: BookingLinkUtils.generateDefaultSlug(settings.businessName, userUid)
    }

    var enabled by remember(settings.onlineBookingEnabled) { mutableStateOf(settings.onlineBookingEnabled) }
    var autoConfirmOnlineBooking by remember(settings.autoConfirmOnlineBooking) {
        mutableStateOf(settings.autoConfirmOnlineBooking)
    }
    var slugText by remember(settings.bookingSlug) { mutableStateOf(initialSlug) }
    var workingDays by remember(settings.bookingWorkingDays) {
        mutableStateOf(BookingLinkUtils.parseWorkingDays(settings.bookingWorkingDays))
    }
    var startHour by remember(settings.bookingStartHour) { mutableStateOf(settings.bookingStartHour) }
    var endHour by remember(settings.bookingEndHour) { mutableStateOf(settings.bookingEndHour) }
    var dayDrafts by remember(settings.bookingDayHoursJson) {
        mutableStateOf(
            BookingLinkUtils.parseDayHoursJson(settings.bookingDayHoursJson)
                .mapValues { it.value.startHour to it.value.endHour }
        )
    }
    var expandedDay by remember { mutableStateOf<Int?>(null) }
    var slotStepMinutes by remember(settings.bookingSlotStepMinutes) { mutableIntStateOf(settings.bookingSlotStepMinutes) }
    var minAdvanceHours by remember(settings.bookingMinAdvanceHours) { mutableIntStateOf(settings.bookingMinAdvanceHours) }
    var maxDaysAhead by remember(settings.bookingMaxDaysAhead) { mutableIntStateOf(settings.bookingMaxDaysAhead) }
    var baseUrl by remember(settings.bookingBaseUrl) { mutableStateOf(settings.bookingBaseUrl) }
    var showAdvancedHost by remember { mutableStateOf(settings.bookingBaseUrl.isNotBlank()) }
    var pixEnabled by remember(settings.pixEnabled) { mutableStateOf(settings.pixEnabled) }
    var pixMode by remember(settings.pixMode) {
        mutableStateOf(
            if (settings.pixMode == AppSettings.PIX_MODE_MERCADOPAGO) {
                AppSettings.PIX_MODE_MERCADOPAGO
            } else {
                AppSettings.PIX_MODE_MANUAL
            }
        )
    }
    var pixKeyType by remember(settings.pixKeyType) {
        mutableStateOf(settings.pixKeyType.ifBlank { "cpf" })
    }
    var pixKey by remember(settings.pixKey) { mutableStateOf(settings.pixKey) }
    var pixRecipientName by remember(settings.pixRecipientName) { mutableStateOf(settings.pixRecipientName) }
    var pixCity by remember(settings.pixCity) { mutableStateOf(settings.pixCity) }
    var mpTokenInput by remember { mutableStateOf("") }
    var mpTokenVisible by remember { mutableStateOf(false) }

    val sanitizedPreviewSlug = remember(slugText) { BookingLinkUtils.sanitizeSlug(slugText) }
    val slugValid = remember(sanitizedPreviewSlug) { BookingLinkUtils.isValidSlug(sanitizedPreviewSlug) }
    val shareableUrl = remember(sanitizedPreviewSlug, baseUrl) {
        BookingLinkUtils.buildBookingUrl(sanitizedPreviewSlug, baseUrl)
    }
    val persistedSlug = remember(settings.bookingSlug) { BookingLinkUtils.sanitizeSlug(settings.bookingSlug) }
    val isPublishedAndReady = settings.onlineBookingEnabled &&
        BookingLinkUtils.isValidSlug(persistedSlug) &&
        enabled &&
        sanitizedPreviewSlug == persistedSlug &&
        !isSaving
    val hasPublishWarning = !publishWarning.isNullOrBlank()
    val publishStatusMessage = when {
        isSaving -> "Publicando link na nuvem..."
        isPublishedAndReady && hasPublishWarning ->
            "Link ativo com ajustes do servidor · Veja o aviso abaixo"
        isPublishedAndReady -> "Link publicado e ativo para clientes"
        !settings.onlineBookingEnabled || !BookingLinkUtils.isValidSlug(persistedSlug) ->
            "Prévia do link · Toque em \"Salvar e publicar link\" abaixo para ativar"
        !enabled -> "Link marcado para desativar · Salve abaixo para confirmar"
        sanitizedPreviewSlug != persistedSlug ->
            "Identificador alterado · Salve abaixo antes de compartilhar"
        else -> "Salve abaixo para publicar"
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = OrangePrimary,
        unfocusedBorderColor = AppBorder,
        focusedLabelColor = OrangeDeep,
        cursorColor = OrangePrimary,
        focusedTextColor = TextPrimary,
        unfocusedTextColor = TextPrimary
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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 28.dp)
                .testTag("booking_link_sheet"),
            verticalArrangement = Arrangement.spacedBy(14.dp)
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
                            imageVector = Icons.Default.Link,
                            contentDescription = "Agendamento por link",
                            tint = OrangeDeep
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "Agendamento por Link",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                        Text(
                            text = "Opcional · você decide quando ativar",
                            fontSize = 12.sp,
                            color = TextSoft
                        )
                    }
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

            // Shortcut for pending requests if any
            if (pendingRequestsCount > 0) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            onDismiss()
                            onOpenRequests()
                        }
                        .testTag("booking_link_pending_banner"),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = OrangeSoft),
                    border = BorderStroke(1.dp, OrangePrimary)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "$pendingRequestsCount solicitação(ões) aguardando aprovação",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = OrangeDeep,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "Ver fila",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = OrangeDeep
                        )
                    }
                }
            }

            // Master opt-in switch card
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (enabled) GreenSoft else Color(0xFFF6F6F8)
                ),
                border = BorderStroke(
                    width = 1.dp,
                    color = if (enabled) GreenSuccess.copy(alpha = 0.4f) else AppBorder
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                        Text(
                            text = if (enabled) "Link público ativado" else "Link público desativado",
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (enabled) GreenSuccess else TextPrimary
                        )
                        Text(
                            text = if (enabled) {
                                "Clientes podem enviar solicitações pelos horários livres."
                            } else {
                                "Nenhuma página pública responde enquanto estiver desativado."
                            },
                            fontSize = 12.sp,
                            color = TextSoft
                        )
                    }
                    Switch(
                        checked = enabled,
                        onCheckedChange = { newValue ->
                            enabled = newValue
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = GreenSuccess,
                            uncheckedThumbColor = Color.White,
                            uncheckedTrackColor = Color(0xFFB5B5C0)
                        ),
                        modifier = Modifier.testTag("booking_link_toggle")
                    )
                }
            }

            // Auto-confirm directly onto schedule opt-in switch card
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (autoConfirmOnlineBooking) OrangeSoft else Color(0xFFF6F6F8)
                ),
                border = BorderStroke(
                    width = 1.dp,
                    color = if (autoConfirmOnlineBooking) OrangePrimary.copy(alpha = 0.55f) else AppBorder
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                        Text(
                            text = "Confirmação automática na agenda",
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (autoConfirmOnlineBooking) OrangeDeep else TextPrimary
                        )
                        Text(
                            text = if (autoConfirmOnlineBooking) {
                                "Pedidos pelo link caem confirmados direto na sua agenda sem precisar aprovar."
                            } else {
                                "Desativado: você aprova ou recusa manualmente cada pedido antes de entrar na agenda."
                            },
                            fontSize = 12.sp,
                            color = TextSoft
                        )
                    }
                    Switch(
                        checked = autoConfirmOnlineBooking,
                        onCheckedChange = { newValue ->
                            autoConfirmOnlineBooking = newValue
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = OrangePrimary,
                            uncheckedThumbColor = Color.White,
                            uncheckedTrackColor = Color(0xFFB5B5C0)
                        ),
                        modifier = Modifier.testTag("booking_auto_confirm_toggle")
                    )
                }
            }

            // Security / privacy reassurance box
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFFF6F6F8))
                    .border(1.dp, AppBorder, RoundedCornerShape(12.dp))
                    .padding(12.dp),
                verticalAlignment = Alignment.Top
            ) {
                Icon(
                    imageVector = Icons.Default.Security,
                    contentDescription = "Segurança",
                    tint = GreenSuccess,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (autoConfirmOnlineBooking) {
                        "Proteção automática: seus clientes, telefones e valores financeiros nunca são publicados no link. Apenas serviços e intervalos ocupados ficam visíveis, e o servidor checa conflitos antes de confirmar na agenda."
                    } else {
                        "Proteção automática: seus clientes, telefones e valores financeiros nunca são publicados no link. Apenas serviços e intervalos ocupados ficam visíveis, e todo pedido passa pela sua aprovação."
                    },
                    fontSize = 11.5.sp,
                    color = TextSoft,
                    lineHeight = 16.sp
                )
            }

            // Pagamento Antecipado (PIX) Card
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("booking_pix_card"),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (pixEnabled) GreenSoft.copy(alpha = 0.55f) else Color(0xFFF6F6F8)
                ),
                border = BorderStroke(
                    width = 1.dp,
                    color = if (pixEnabled) GreenSuccess.copy(alpha = 0.45f) else AppBorder
                )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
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
                                imageVector = Icons.Default.Pix,
                                contentDescription = "Pagamento antecipado via PIX",
                                tint = if (pixEnabled) GreenSuccess else OrangeDeep,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = "Pagamento Antecipado (PIX)",
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (pixEnabled) GreenSuccess else TextPrimary
                                )
                                Text(
                                    text = "Sinal na reserva para reduzir faltas (sem taxa do app)",
                                    fontSize = 11.5.sp,
                                    color = TextSoft
                                )
                            }
                        }
                        Switch(
                            checked = pixEnabled,
                            onCheckedChange = { pixEnabled = it },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = GreenSuccess,
                                uncheckedThumbColor = Color.White,
                                uncheckedTrackColor = Color(0xFFB5B5C0)
                            ),
                            modifier = Modifier.testTag("booking_pix_enabled_toggle")
                        )
                    }

                    if (pixEnabled) {
                        Text(
                            text = "Você escolhe se o PIX vai direto para sua chave manual ou via Mercado Pago automático (usando seu próprio token, sem custos extras no app).",
                            fontSize = 11.5.sp,
                            color = TextSoft,
                            lineHeight = 16.sp
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SelectOptionChip(
                                label = "Manual (Chave PIX)",
                                selected = pixMode == AppSettings.PIX_MODE_MANUAL,
                                onClick = { pixMode = AppSettings.PIX_MODE_MANUAL },
                                testTag = "booking_pix_mode_manual",
                                modifier = Modifier.weight(1f)
                            )
                            SelectOptionChip(
                                label = "Automático (MP)",
                                selected = pixMode == AppSettings.PIX_MODE_MERCADOPAGO,
                                onClick = { pixMode = AppSettings.PIX_MODE_MERCADOPAGO },
                                testTag = "booking_pix_mode_mp",
                                modifier = Modifier.weight(1f)
                            )
                        }

                        if (pixMode == AppSettings.PIX_MODE_MANUAL) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = "Tipo da chave PIX",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TextPrimary
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    listOf(
                                        "cpf" to "CPF/CNPJ",
                                        "telefone" to "Celular",
                                        "email" to "E-mail",
                                        "aleatoria" to "Aleatória"
                                    ).forEach { (keyTypeVal, keyTypeLabel) ->
                                        SelectOptionChip(
                                            label = keyTypeLabel,
                                            selected = pixKeyType == keyTypeVal,
                                            onClick = { pixKeyType = keyTypeVal },
                                            testTag = "booking_pix_key_type_$keyTypeVal"
                                        )
                                    }
                                }
                                OutlinedTextField(
                                    value = pixKey,
                                    onValueChange = { pixKey = it.take(120) },
                                    label = { Text("Sua chave PIX") },
                                    placeholder = { Text("Ex: 000.000.000-00 ou e-mail") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = when (pixKeyType) {
                                            "telefone" -> KeyboardType.Phone
                                            "email" -> KeyboardType.Email
                                            else -> KeyboardType.Text
                                        }
                                    ),
                                    colors = fieldColors,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("booking_pix_key_input")
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedTextField(
                                        value = pixRecipientName,
                                        onValueChange = { pixRecipientName = it.take(40) },
                                        label = { Text("Nome recebedor") },
                                        placeholder = { Text(settings.businessName.take(25)) },
                                        singleLine = true,
                                        colors = fieldColors,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("booking_pix_recipient_input")
                                    )
                                    OutlinedTextField(
                                        value = pixCity,
                                        onValueChange = { pixCity = it.take(30) },
                                        label = { Text("Cidade") },
                                        placeholder = { Text("São Paulo") },
                                        singleLine = true,
                                        colors = fieldColors,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("booking_pix_city_input")
                                    )
                                }
                            }
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = "Cole seu Access Token de produção do Mercado Pago. O valor cai direto na sua conta e o agendamento é confirmado automaticamente após o pagamento.",
                                    fontSize = 11.5.sp,
                                    color = TextSoft,
                                    lineHeight = 16.sp
                                )
                                if (settings.pixAutoConfigured) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(Color.White)
                                            .border(1.dp, GreenSuccess.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                                            .padding(horizontal = 10.dp, vertical = 8.dp)
                                            .testTag("booking_mp_connected_badge"),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "Mercado Pago conectado",
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = GreenSuccess
                                        )
                                        if (onClearMercadoPagoToken != null) {
                                            TextButton(
                                                onClick = { onClearMercadoPagoToken {} },
                                                enabled = !isSaving,
                                                modifier = Modifier
                                                    .heightIn(min = 48.dp)
                                                    .testTag("booking_mp_clear_button")
                                            ) {
                                                Text(
                                                    text = "Desconectar",
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color(0xFFC62828)
                                                )
                                            }
                                        }
                                    }
                                }

                                OutlinedTextField(
                                    value = mpTokenInput,
                                    onValueChange = { mpTokenInput = it.trim().take(240) },
                                    label = {
                                        Text(
                                            if (settings.pixAutoConfigured) {
                                                "Substituir Access Token (opcional)"
                                            } else {
                                                "Access Token do Mercado Pago"
                                            }
                                        )
                                    },
                                    placeholder = { Text("APP_USR-...") },
                                    singleLine = true,
                                    visualTransformation = if (mpTokenVisible) {
                                        VisualTransformation.None
                                    } else {
                                        PasswordVisualTransformation()
                                    },
                                    trailingIcon = {
                                        IconButton(
                                            onClick = { mpTokenVisible = !mpTokenVisible },
                                            modifier = Modifier.size(48.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (mpTokenVisible) {
                                                    Icons.Default.VisibilityOff
                                                } else {
                                                    Icons.Default.Visibility
                                                },
                                                contentDescription = if (mpTokenVisible) "Ocultar token" else "Mostrar token",
                                                tint = TextSoft
                                            )
                                        }
                                    },
                                    colors = fieldColors,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("booking_mp_token_input")
                                )

                                if (onSaveMercadoPagoToken != null) {
                                    Button(
                                        onClick = {
                                            val cleanToken = mpTokenInput.trim()
                                            if (cleanToken.isBlank()) {
                                                Toast.makeText(
                                                    context,
                                                    "Cole o Access Token do Mercado Pago primeiro",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                                return@Button
                                            }
                                            onSaveMercadoPagoToken(cleanToken) { ok ->
                                                if (ok) {
                                                    mpTokenInput = ""
                                                }
                                            }
                                        },
                                        enabled = !isSaving && mpTokenInput.isNotBlank(),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .testTag("booking_mp_connect_button"),
                                        shape = RoundedCornerShape(10.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = GreenSuccess)
                                    ) {
                                        Text(
                                            text = if (settings.pixAutoConfigured) "Atualizar token" else "Conectar Mercado Pago",
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (onCustomizeStorefront != null) {
                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onCustomizeStorefront()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("booking_customize_storefront_button"),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, OrangePrimary)
                ) {
                    Text(
                        text = "Personalizar vitrine (capa, cores, fotos e contatos)",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = OrangeDeep
                    )
                }
            }

            if (servicesCount == 0) {
                Text(
                    text = "Dica: cadastre pelo menos 1 serviço em \"Gerenciar serviços\" para que apareça no seu link.",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = OrangeDeep
                )
            }

            // Slug editor & link sharing card
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Identificador do seu link",
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = slugText,
                        onValueChange = { slugText = BookingLinkUtils.sanitizeSlug(it) },
                        label = { Text("Slug exclusivo") },
                        singleLine = true,
                        colors = fieldColors,
                        isError = slugText.isNotBlank() && !slugValid,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("booking_slug_input")
                    )
                    OutlinedButton(
                        onClick = {
                            val next = BookingLinkUtils.generateRandomSlug(settings.businessName)
                            slugText = next
                            onRotateSlug()
                        },
                        modifier = Modifier
                            .heightIn(min = 52.dp)
                            .testTag("booking_slug_rotate_button"),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, OrangePrimary)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Gerar novo link",
                            tint = OrangeDeep,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Novo", color = OrangeDeep, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                    }
                }

                if (slugText.isNotBlank() && !slugValid) {
                    Text(
                        text = "Use de 4 a 40 caracteres (letras minúsculas, números ou hífen).",
                        fontSize = 11.5.sp,
                        color = Color(0xFFC62828)
                    )
                }

                if (shareableUrl.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (isPublishedAndReady) GreenSoft.copy(alpha = 0.7f)
                                else OrangeSoft.copy(alpha = 0.65f)
                            )
                            .border(
                                1.dp,
                                if (isPublishedAndReady) GreenSuccess.copy(alpha = 0.45f)
                                else OrangePrimary.copy(alpha = 0.4f),
                                RoundedCornerShape(12.dp)
                            )
                            .padding(12.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = publishStatusMessage,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isPublishedAndReady) GreenSuccess else OrangeDeep,
                                modifier = Modifier.testTag("booking_publish_status_badge")
                            )
                            Text(
                                text = shareableUrl,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isPublishedAndReady) TextPrimary else OrangeDeep,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("booking_shareable_url_text")
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        if (!isPublishedAndReady) {
                                            Toast.makeText(
                                                context,
                                                "Ative e toque em \"Salvar e publicar link\" abaixo antes de copiar.",
                                                Toast.LENGTH_LONG
                                            ).show()
                                            return@OutlinedButton
                                        }
                                        clipboardManager.setText(AnnotatedString(shareableUrl))
                                        Toast.makeText(context, "Link copiado!", Toast.LENGTH_SHORT).show()
                                        onLinkShared()
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("booking_copy_link_button"),
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp),
                                    border = BorderStroke(
                                        1.dp,
                                        if (isPublishedAndReady) OrangePrimary else AppBorder
                                    )
                                ) {
                                    Icon(
                                        Icons.Default.ContentCopy,
                                        contentDescription = "Copiar link",
                                        tint = if (isPublishedAndReady) OrangeDeep else TextSoft,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        "Copiar",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isPublishedAndReady) OrangeDeep else TextSoft
                                    )
                                }

                                OutlinedButton(
                                    onClick = {
                                        if (!isPublishedAndReady) {
                                            Toast.makeText(
                                                context,
                                                "Ative e toque em \"Salvar e publicar link\" abaixo antes de enviar aos clientes.",
                                                Toast.LENGTH_LONG
                                            ).show()
                                            return@OutlinedButton
                                        }
                                        val shareText = "Agende seu horário em ${settings.businessName} pelo link:\n$shareableUrl"
                                        val intent = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_TEXT, shareText)
                                        }
                                        context.startActivity(Intent.createChooser(intent, "Enviar link de agendamento"))
                                        onLinkShared()
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("booking_share_link_button"),
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp),
                                    border = BorderStroke(
                                        1.dp,
                                        if (isPublishedAndReady) OrangePrimary else AppBorder
                                    )
                                ) {
                                    Icon(
                                        Icons.Default.Share,
                                        contentDescription = "Enviar link",
                                        tint = if (isPublishedAndReady) OrangeDeep else TextSoft,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        "Enviar",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isPublishedAndReady) OrangeDeep else TextSoft
                                    )
                                }

                                OutlinedButton(
                                    onClick = {
                                        if (!isPublishedAndReady) {
                                            Toast.makeText(
                                                context,
                                                "Ative e toque em \"Salvar e publicar link\" abaixo antes de abrir.",
                                                Toast.LENGTH_LONG
                                            ).show()
                                            return@OutlinedButton
                                        }
                                        try {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(shareableUrl)))
                                        } catch (_: Throwable) {
                                            Toast.makeText(context, "Nenhum navegador encontrado", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("booking_preview_link_button"),
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp),
                                    border = BorderStroke(1.dp, AppBorder)
                                ) {
                                    Icon(
                                        Icons.Default.OpenInBrowser,
                                        contentDescription = "Abrir no navegador",
                                        tint = if (isPublishedAndReady) TextPrimary else TextSoft,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Working Days
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Dias de atendimento online",
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
                val dayLabels = listOf(
                    1 to "Seg",
                    2 to "Ter",
                    3 to "Qua",
                    4 to "Qui",
                    5 to "Sex",
                    6 to "Sáb",
                    7 to "Dom"
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    dayLabels.forEach { (dayNum, label) ->
                        val selected = dayNum in workingDays
                        Box(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selected) OrangePrimary else Color(0xFFF6F6F8))
                                .border(1.dp, if (selected) OrangePrimary else AppBorder, RoundedCornerShape(10.dp))
                                .clickable {
                                    workingDays = if (selected) {
                                        workingDays.filterNot { it == dayNum }
                                    } else {
                                        (workingDays + dayNum).distinct().sorted()
                                    }
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                                .testTag("booking_day_chip_$dayNum"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (selected) Color.White else TextPrimary
                            )
                        }
                    }
                }
            }

            // Working Hours (default fallback for days without override)
            Text(
                text = "Horário padrão dos dias ativos",
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
                color = TextPrimary
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = startHour,
                    onValueChange = { startHour = it.take(5) },
                    label = { Text("Abertura (HH:mm)") },
                    singleLine = true,
                    colors = fieldColors,
                    isError = !BookingLinkUtils.isValidHourMinute(startHour),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("booking_start_hour_input")
                )
                OutlinedTextField(
                    value = endHour,
                    onValueChange = { endHour = it.take(5) },
                    label = { Text("Fechamento (HH:mm)") },
                    singleLine = true,
                    colors = fieldColors,
                    isError = !BookingLinkUtils.isValidHourMinute(endHour),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("booking_end_hour_input")
                )
            }

            // Per-weekday schedule overrides (e.g., Domingo 08:00 - 14:00, Seg-Sex 08:00 - 20:00)
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("booking_weekly_hours_card"),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFFAFAFC)),
                border = BorderStroke(1.dp, AppBorder)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Horários por dia da semana",
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                    Text(
                        text = "Toque em um dia aberto para definir um horário diferente do padrão (ex: Domingo das 08:00 às 14:00).",
                        fontSize = 11.5.sp,
                        color = TextSoft,
                        lineHeight = 16.sp
                    )

                    listOf(7, 1, 2, 3, 4, 5, 6).forEach { dayNum ->
                        val isOpen = dayNum in workingDays
                        val customPair = dayDrafts[dayNum]
                        val effectiveStart = customPair?.first ?: startHour
                        val effectiveEnd = customPair?.second ?: endHour
                        val isCustomized = customPair != null && (customPair.first != startHour || customPair.second != endHour)
                        val isExpanded = isOpen && expandedDay == dayNum

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isExpanded) Color.White else Color.Transparent)
                                .border(
                                    width = if (isExpanded) 1.dp else 0.5.dp,
                                    color = if (isExpanded) OrangePrimary.copy(alpha = 0.5f) else AppBorder.copy(alpha = 0.7f),
                                    shape = RoundedCornerShape(10.dp)
                                )
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clickable(enabled = isOpen) {
                                        expandedDay = if (expandedDay == dayNum) null else dayNum
                                    }
                                    .testTag("booking_day_row_$dayNum"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = BookingLinkUtils.weekdayNamePt(dayNum),
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isOpen) TextPrimary else TextSoft
                                        )
                                        if (isOpen && isCustomized) {
                                            Text(
                                                text = "Personalizado",
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = OrangeDeep,
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(999.dp))
                                                    .background(OrangeSoft)
                                                    .padding(horizontal = 7.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = if (!isOpen) "Fechado" else "$effectiveStart – $effectiveEnd",
                                        fontSize = 12.sp,
                                        fontWeight = if (isOpen && isCustomized) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (!isOpen) TextSoft else if (isCustomized) OrangeDeep else TextSoft
                                    )
                                }
                                Switch(
                                    checked = isOpen,
                                    onCheckedChange = { checked ->
                                        workingDays = if (checked) {
                                            (workingDays + dayNum).distinct().sorted()
                                        } else {
                                            if (expandedDay == dayNum) expandedDay = null
                                            workingDays.filterNot { it == dayNum }
                                        }
                                    },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = Color.White,
                                        checkedTrackColor = OrangePrimary,
                                        uncheckedThumbColor = Color.White,
                                        uncheckedTrackColor = Color(0xFFB5B5C0)
                                    ),
                                    modifier = Modifier.testTag("booking_day_switch_$dayNum")
                                )
                            }

                            if (isExpanded) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedTextField(
                                        value = effectiveStart,
                                        onValueChange = { nextVal ->
                                            val clean = nextVal.take(5)
                                            dayDrafts = dayDrafts + (dayNum to (clean to effectiveEnd))
                                        },
                                        label = { Text("Abertura") },
                                        singleLine = true,
                                        colors = fieldColors,
                                        isError = !BookingLinkUtils.isValidHourMinute(effectiveStart),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("booking_day_start_$dayNum")
                                    )
                                    OutlinedTextField(
                                        value = effectiveEnd,
                                        onValueChange = { nextVal ->
                                            val clean = nextVal.take(5)
                                            dayDrafts = dayDrafts + (dayNum to (effectiveStart to clean))
                                        },
                                        label = { Text("Fechamento") },
                                        singleLine = true,
                                        colors = fieldColors,
                                        isError = !BookingLinkUtils.isValidHourMinute(effectiveEnd),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("booking_day_end_$dayNum")
                                    )
                                }
                                if (isCustomized) {
                                    TextButton(
                                        onClick = {
                                            dayDrafts = dayDrafts - dayNum
                                            expandedDay = null
                                        },
                                        modifier = Modifier
                                            .align(Alignment.End)
                                            .heightIn(min = 42.dp)
                                            .testTag("booking_day_reset_$dayNum")
                                    ) {
                                        Text(
                                            text = "Usar padrão ($startHour – $endHour)",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = OrangeDeep
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Interval, Min Advance, Max Days
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Intervalo dos horários exibidos",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(15, 30, 45, 60).forEach { step ->
                        SelectOptionChip(
                            label = "$step min",
                            selected = slotStepMinutes == step,
                            onClick = { slotStepMinutes = step },
                            testTag = "booking_step_$step",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Antecedência mínima para pedir horário",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(1 to "1h", 2 to "2h", 4 to "4h", 12 to "12h", 24 to "24h").forEach { (hrs, lbl) ->
                        SelectOptionChip(
                            label = lbl,
                            selected = minAdvanceHours == hrs,
                            onClick = { minAdvanceHours = hrs },
                            testTag = "booking_advance_$hrs",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Janela máxima da agenda online",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(7 to "7d", 15 to "15d", 30 to "30d", 60 to "60d").forEach { (days, lbl) ->
                        SelectOptionChip(
                            label = lbl,
                            selected = maxDaysAhead == days,
                            onClick = { maxDaysAhead = days },
                            testTag = "booking_max_days_$days",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Optional custom hosting domain
            TextButton(
                onClick = { showAdvancedHost = !showAdvancedHost },
                modifier = Modifier.align(Alignment.Start)
            ) {
                Text(
                    text = if (showAdvancedHost) "Ocultar URL personalizada" else "Usar URL personalizada (opcional)",
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = OrangeDeep
                )
            }

            if (showAdvancedHost) {
                OutlinedTextField(
                    value = baseUrl,
                    onValueChange = { baseUrl = it },
                    label = { Text("URL base da página web") },
                    placeholder = { Text(BookingLinkUtils.DEFAULT_HOSTING_BASE_URL) },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("booking_base_url_input")
                )
                Text(
                    text = "Padrão: ${BookingLinkUtils.DEFAULT_HOSTING_BASE_URL} · deixe em branco para usar a hospedagem padrão na Vercel.",
                    fontSize = 11.5.sp,
                    color = TextSoft
                )
            }

            if (!publishWarning.isNullOrBlank()) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("booking_publish_fallback_warning"),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF8E1)),
                    border = BorderStroke(1.dp, Color(0xFFF59E0B))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Default.WarningAmber,
                            contentDescription = "Aviso de publicação parcial",
                            tint = Color(0xFFB45309),
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = "Publicação com ajuste automático",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF92400E)
                            )
                            Text(
                                text = publishWarning,
                                fontSize = 12.sp,
                                color = Color(0xFF78350F),
                                lineHeight = 17.sp
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            Button(
                onClick = {
                    if (pixEnabled && pixMode == AppSettings.PIX_MODE_MANUAL && pixKey.trim().isEmpty()) {
                        Toast.makeText(
                            context,
                            "Informe sua chave PIX para ativar o pagamento antecipado manual.",
                            Toast.LENGTH_LONG
                        ).show()
                        return@Button
                    }
                    val customObj = org.json.JSONObject()
                    workingDays.filter { it in 1..7 }.sorted().forEach { dayNum ->
                        val pair = dayDrafts[dayNum]
                        if (pair != null && (pair.first.trim() != startHour.trim() || pair.second.trim() != endHour.trim())) {
                            val child = org.json.JSONObject().apply {
                                put("startHour", pair.first.trim())
                                put("endHour", pair.second.trim())
                            }
                            customObj.put(dayNum.toString(), child)
                        }
                    }
                    val encodedCustomDayHours = if (customObj.length() > 0) customObj.toString() else ""
                    if (onSaveConfigWithPix != null) {
                        onSaveConfigWithPix(
                            enabled,
                            slugText,
                            workingDays,
                            startHour,
                            endHour,
                            encodedCustomDayHours,
                            slotStepMinutes,
                            minAdvanceHours,
                            maxDaysAhead,
                            baseUrl,
                            autoConfirmOnlineBooking,
                            pixEnabled,
                            pixMode,
                            pixKeyType,
                            pixKey.trim(),
                            pixRecipientName.trim(),
                            pixCity.trim(),
                            true
                        )
                    } else if (onSaveConfigFull != null) {
                        onSaveConfigFull(
                            enabled,
                            slugText,
                            workingDays,
                            startHour,
                            endHour,
                            encodedCustomDayHours,
                            slotStepMinutes,
                            minAdvanceHours,
                            maxDaysAhead,
                            baseUrl,
                            autoConfirmOnlineBooking,
                            true
                        )
                    } else if (onSaveConfigWithSchedule != null) {
                        onSaveConfigWithSchedule(
                            enabled,
                            slugText,
                            workingDays,
                            startHour,
                            endHour,
                            encodedCustomDayHours,
                            slotStepMinutes,
                            minAdvanceHours,
                            maxDaysAhead,
                            baseUrl,
                            true
                        )
                    } else {
                        onSaveConfig(
                            enabled,
                            slugText,
                            workingDays,
                            startHour,
                            endHour,
                            slotStepMinutes,
                            minAdvanceHours,
                            maxDaysAhead,
                            baseUrl,
                            true
                        )
                    }
                },
                enabled = !isSaving,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag("booking_save_button"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = OrangePrimary)
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (enabled) "Publicando link..." else "Salvando...",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                } else {
                    Text(
                        text = if (enabled) "Salvar e publicar link" else "Salvar (manter link desativado)",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }
        }
    }
}

@Composable
private fun SelectOptionChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) OrangeSoft else Color(0xFFF6F6F8))
            .border(1.5.dp, if (selected) OrangePrimary else AppBorder, RoundedCornerShape(10.dp))
            .clickable { onClick() }
            .padding(horizontal = 8.dp, vertical = 10.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Bold,
            color = if (selected) OrangeDeep else TextPrimary,
            maxLines = 1
        )
    }
}
