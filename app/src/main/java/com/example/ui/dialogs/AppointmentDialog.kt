package com.example.ui.dialogs

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Appointment
import com.example.data.model.AppointmentProductEntry
import com.example.data.model.AppointmentServiceEntry
import com.example.data.model.Client
import com.example.data.model.Product
import com.example.data.model.Professional
import com.example.data.model.ServiceItem
import com.example.ui.components.PromoBadgePill
import com.example.ui.components.StaffAvatar
import com.example.ui.theme.AppBorder
import com.example.ui.theme.GreenSuccess
import com.example.ui.theme.OrangeDeep
import com.example.ui.theme.OrangePrimary
import com.example.ui.theme.OrangeSoft
import com.example.ui.theme.RedDanger
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSoft
import com.example.ui.theme.TextSoft2
import com.example.util.BusinessStatsUtils
import com.example.util.parseFiniteDoubleOrDefault
import com.example.util.safeShowDatePicker
import com.example.util.safeShowTimePicker
import java.util.Calendar
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppointmentDialog(
    appointment: Appointment? = null,
    clients: List<Client>,
    services: List<ServiceItem>,
    defaultDate: String,
    defaultTime: String = "14:00",
    onDismiss: () -> Unit,
    onSave: (
        id: String?,
        clientId: String,
        service: String,
        date: String,
        time: String,
        duration: Int,
        value: Double,
        notes: String,
        repeat: Boolean,
        repeatFreqDays: Int,
        repeatCount: Int
    ) -> Unit = { _, _, _, _, _, _, _, _, _, _, _ -> },
    onSaveWithServices: ((
        id: String?,
        clientId: String,
        service: String,
        servicesJson: String,
        date: String,
        time: String,
        duration: Int,
        value: Double,
        notes: String,
        repeat: Boolean,
        repeatFreqDays: Int,
        repeatCount: Int
    ) -> Unit)? = null,
    onDelete: ((String) -> Unit)? = null,
    onQuickAddClient: (() -> Unit)? = null,
    onManageServices: (() -> Unit)? = null,
    onCheckConflict: ((date: String, time: String, duration: Int, ignoreId: String?) -> String?)? = null,
    lookupClients: List<Client> = clients,
    appointments: List<Appointment>? = null,
    isBusinessPlan: Boolean = false,
    professionals: List<Professional> = emptyList(),
    onCheckConflictWithProfessional: ((date: String, time: String, duration: Int, ignoreId: String?, professionalId: String?) -> String?)? = null,
    onSaveWithBusinessDetails: ((
        id: String?,
        clientId: String,
        service: String,
        servicesJson: String,
        date: String,
        time: String,
        duration: Int,
        value: Double,
        notes: String,
        repeat: Boolean,
        repeatFreqDays: Int,
        repeatCount: Int,
        professionalId: String?,
        professionalNameSnapshot: String,
        commissionPercent: Double?
    ) -> Boolean)? = null,
    products: List<Product> = emptyList(),
    onSaveWithProductsAndBusinessDetails: ((
        id: String?,
        clientId: String,
        service: String,
        servicesJson: String,
        productsJson: String,
        date: String,
        time: String,
        duration: Int,
        value: Double,
        notes: String,
        repeat: Boolean,
        repeatFreqDays: Int,
        repeatCount: Int,
        professionalId: String?,
        professionalNameSnapshot: String,
        commissionPercent: Double?
    ) -> Boolean)? = null
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    // Alphabetical ACTIVE client list (archived clients cannot be picked for new appointments)
    val sortedClients = remember(clients) {
        clients
            .filter { !it.archived }
            .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name.trim() })
    }
    // Alphabetical service list
    val sortedServices = remember(services) {
        services.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name.trim() })
    }

    var selectedClient by remember(appointment?.id) {
        mutableStateOf(
            lookupClients.find { it.id == appointment?.clientId }
                ?: sortedClients.find { it.id == appointment?.clientId }
        )
    }

    LaunchedEffect(appointment?.id, sortedClients, lookupClients) {
        if (selectedClient == null && appointment != null) {
            selectedClient = lookupClients.find { it.id == appointment.clientId }
                ?: sortedClients.find { it.id == appointment.clientId }
        } else if (selectedClient != null) {
            selectedClient = lookupClients.find { it.id == selectedClient?.id }
                ?: sortedClients.find { it.id == selectedClient?.id }
                ?: selectedClient
        }
    }

    var selectedServices by remember(appointment?.id) {
        mutableStateOf(appointment?.resolvedServices() ?: emptyList())
    }
    var pendingDuplicateService by remember { mutableStateOf<ServiceItem?>(null) }

    val availableRetailProducts = remember(products) {
        products.filter { it.forSale }
            .sortedWith(
                compareByDescending<Product> { it.qty > 0 }
                    .thenBy(String.CASE_INSENSITIVE_ORDER) { it.name.trim() }
            )
    }
    val initialDeductedByProductId = remember(appointment?.id) {
        if (appointment?.stockDeducted == true) {
            appointment.resolvedProducts()
                .groupBy { it.productId }
                .mapValues { (_, items) -> items.sumOf { it.qty.coerceAtLeast(0) } }
        } else {
            emptyMap()
        }
    }
    var selectedProducts by remember(appointment?.id) {
        mutableStateOf(appointment?.resolvedProducts() ?: emptyList())
    }

    var date by remember(appointment?.id, defaultDate) { mutableStateOf(appointment?.date ?: defaultDate) }
    val normalizedInitialTime = remember(appointment?.id, defaultTime) {
        val raw = (appointment?.time ?: defaultTime).trim()
        val parts = raw.split(":")
        val h = parts.getOrNull(0)?.trim()?.toIntOrNull()?.coerceIn(0, 23) ?: 14
        val m = parts.getOrNull(1)?.trim()?.toIntOrNull()?.coerceIn(0, 59) ?: 0
        String.format(Locale.US, "%02d:%02d", h, m)
    }
    var time by remember(appointment?.id, defaultTime) { mutableStateOf(normalizedInitialTime) }

    val initialDuration = appointment?.duration ?: 60
    var durationHours by remember(appointment?.id) { mutableStateOf((initialDuration / 60).toString()) }
    var durationMinutes by remember(appointment?.id) { mutableStateOf((initialDuration % 60).toString()) }

    var priceText by remember(appointment?.id) {
        mutableStateOf(
            appointment?.value?.let { String.format(Locale.US, "%.2f", it) } ?: ""
        )
    }
    var notes by remember(appointment?.id) { mutableStateOf(appointment?.notes ?: "") }
    var repeat by remember(appointment?.id) { mutableStateOf(appointment?.recurringFrom != null) }
    var repeatFreqText by remember(appointment?.id) { mutableStateOf("7") }
    var repeatCountText by remember(appointment?.id) { mutableStateOf("4") }

    val applyServicesList: (List<AppointmentServiceEntry>) -> Unit = { updatedList ->
        selectedServices = updatedList
        val productsSum = selectedProducts.sumOf { it.lineTotal }
        if (updatedList.isNotEmpty()) {
            val totalValue = updatedList.sumOf { it.price.coerceAtLeast(0.0) } + productsSum
            val totalMins = updatedList.sumOf { it.durationMinutes.coerceAtLeast(5) }.coerceAtLeast(5)
            priceText = String.format(Locale.US, "%.2f", totalValue)
            durationHours = (totalMins / 60).toString()
            durationMinutes = (totalMins % 60).toString()
        } else {
            priceText = if (productsSum > 0.0) String.format(Locale.US, "%.2f", productsSum) else ""
            durationHours = "1"
            durationMinutes = "0"
        }
    }

    val applyProductsList: (List<AppointmentProductEntry>) -> Unit = { updatedProducts ->
        val oldProductsTotal = selectedProducts.sumOf { it.lineTotal }
        val newProductsTotal = updatedProducts.sumOf { it.lineTotal }
        selectedProducts = updatedProducts
        val currentPrice = priceText.parseFiniteDoubleOrDefault(0.0).coerceAtLeast(0.0)
        val servicesBase = if (selectedServices.isNotEmpty()) {
            selectedServices.sumOf { it.price.coerceAtLeast(0.0) }
        } else {
            (currentPrice - oldProductsTotal).coerceAtLeast(0.0)
        }
        val nextTotal = (servicesBase + newProductsTotal).coerceAtLeast(0.0)
        priceText = if (nextTotal > 0.0 || selectedServices.isNotEmpty() || updatedProducts.isNotEmpty()) {
            String.format(Locale.US, "%.2f", nextTotal)
        } else ""
    }

    var clientMenuExpanded by remember { mutableStateOf(false) }
    var serviceMenuExpanded by remember { mutableStateOf(false) }
    var productMenuExpanded by remember { mutableStateOf(false) }
    var clientSearchQuery by remember { mutableStateOf("") }

    val clientMenuScrollState = rememberScrollState()
    val serviceMenuScrollState = rememberScrollState()
    val productMenuScrollState = rememberScrollState()

    val filteredClients = remember(sortedClients, clientSearchQuery) {
        val q = clientSearchQuery.trim()
        if (q.isBlank()) sortedClients
        else sortedClients.filter {
            it.name.contains(q, ignoreCase = true) || it.phone.contains(q)
        }
    }

    var selectedProfessionalId by remember(appointment?.id) {
        mutableStateOf(appointment?.professionalId?.trim()?.takeIf { it.isNotEmpty() })
    }
    val selectedProfessional = remember(professionals, selectedProfessionalId) {
        selectedProfessionalId?.let { id -> professionals.find { it.id == id } }
    }
    var commissionText by remember(appointment?.id) {
        val initialPct = appointment?.commissionPercent
            ?: selectedProfessionalId?.let { id -> professionals.find { it.id == id }?.commissionPercent }
        mutableStateOf(
            if (initialPct != null && initialPct > 0.0) {
                if (initialPct % 1.0 == 0.0) initialPct.toInt().toString()
                else String.format(Locale.US, "%.1f", initialPct)
            } else ""
        )
    }

    val selectableProfessionals = remember(professionals, selectedProfessionalId) {
        professionals
            .filter { it.active || it.id == selectedProfessionalId }
            .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name.trim() })
    }

    // Calculated total duration
    val totalDurationMinutes = remember(durationHours, durationMinutes) {
        val h = durationHours.toIntOrNull() ?: 0
        val m = durationMinutes.toIntOrNull() ?: 0
        (h * 60 + m).coerceAtLeast(5)
    }

    // Check for scheduling conflict
    val conflictMessage = remember(
        date, time, totalDurationMinutes, appointment, selectedProfessionalId,
        onCheckConflictWithProfessional, onCheckConflict
    ) {
        if (onCheckConflictWithProfessional != null) {
            onCheckConflictWithProfessional(date, time, totalDurationMinutes, appointment?.id, selectedProfessionalId)
        } else {
            onCheckConflict?.invoke(date, time, totalDurationMinutes, appointment?.id)
        }
    }

    // Formatted date string (DD/MM/YYYY)
    val formattedDisplayDate = remember(date) {
        try {
            val parts = date.split("-")
            if (parts.size == 3) "${parts[2]}/${parts[1]}/${parts[0]}" else date
        } catch (_: Exception) {
            date
        }
    }

    val openDatePicker = {
        val cal = Calendar.getInstance()
        try {
            val parts = date.split("-")
            if (parts.size == 3) {
                cal.set(parts[0].toInt(), parts[1].toInt() - 1, parts[2].toInt())
            }
        } catch (_: Exception) {}

        context.safeShowDatePicker(
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH)
        ) { year, month, dayOfMonth ->
            date = String.format(Locale.US, "%04d-%02d-%02d", year, month + 1, dayOfMonth)
        }
        Unit
    }

    val openTimePicker = {
        val parts = time.split(":")
        val h = (parts.getOrNull(0)?.toIntOrNull() ?: 14).coerceIn(0, 23)
        val m = (parts.getOrNull(1)?.toIntOrNull() ?: 0).coerceIn(0, 59)
        context.safeShowTimePicker(h, m, true) { hourOfDay, minute ->
            time = String.format(Locale.US, "%02d:%02d", hourOfDay, minute)
        }
        Unit
    }

    val allDayHours = remember {
        (0..23).map { String.format(Locale.US, "%02d:00", it) }
    }

    val quickDurations = listOf(
        30 to "30 min",
        45 to "45 min",
        60 to "1 hora",
        90 to "1h 30 min",
        120 to "2 horas",
        150 to "2h 30 min"
    )

    val hoursListState = rememberLazyListState()
    val selectedHour = remember(time) {
        time.trim().split(":").firstOrNull()?.trim()?.toIntOrNull()?.coerceIn(0, 23)
    }

    LaunchedEffect(appointment?.id, defaultTime) {
        val initialHour = normalizedInitialTime.split(":").firstOrNull()?.toIntOrNull()?.coerceIn(0, 23) ?: 0
        hoursListState.scrollToItem((initialHour - 1).coerceAtLeast(0))
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color.White,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 36.dp)
                .testTag("appointment_bottom_sheet_form")
        ) {
            // Drag Handle
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .width(40.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFD6D6DC))
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Title
            Text(
                text = if (appointment == null) "Novo agendamento" else "Editar agendamento",
                style = MaterialTheme.typography.titleLarge.copy(
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Conflict Warning Card (Screenshot 2)
            if (conflictMessage != null) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp)
                        .testTag("conflict_warning_card"),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.5.dp, Color(0xFFEF4444)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = "Aviso de conflito",
                            tint = Color(0xFFEF4444),
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "Este horário já está ocupado. Selecione outro horário para continuar.",
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFFB91C1C),
                                    fontSize = 13.5.sp
                                )
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = conflictMessage,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = Color(0xFFB91C1C),
                                    fontSize = 12.sp
                                )
                            )
                        }
                    }
                }
            }

            // Cliente Section
            Text(
                text = "Cliente",
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimary
                )
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .border(1.dp, AppBorder, RoundedCornerShape(12.dp))
                            .background(Color.White)
                            .clickable {
                                clientMenuExpanded = true
                            }
                            .padding(horizontal = 14.dp, vertical = 14.dp)
                            .testTag("appointment_client_selector")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            val selectedLabel = when {
                                selectedClient != null && selectedClient!!.archived ->
                                    "${selectedClient!!.name} (arquivado)"
                                selectedClient != null -> selectedClient!!.name
                                else -> "Selecione um cliente"
                            }
                            Text(
                                text = selectedLabel,
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    color = if (selectedClient != null) TextPrimary else TextSoft,
                                    fontWeight = if (selectedClient != null) FontWeight.Medium else FontWeight.Normal
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(
                                imageVector = Icons.Default.KeyboardArrowDown,
                                contentDescription = "Selecionar cliente",
                                tint = TextSoft,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(10.dp))

                // Plus button to quickly add client
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFF3F4F6))
                        .clickable {
                            clientMenuExpanded = false
                            onQuickAddClient?.invoke()
                        }
                        .testTag("quick_add_client_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "Novo cliente",
                        tint = TextPrimary,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            // Seleção de cliente em tela inteira com rolagem em ordem alfabética (A-Z)
            if (clientMenuExpanded) {
                FullScreenClientSelectorDialog(
                    clients = sortedClients,
                    selectedClient = selectedClient,
                    onClientSelected = { client ->
                        selectedClient = client
                        clientMenuExpanded = false
                    },
                    onDismiss = { clientMenuExpanded = false },
                    onAddNewClient = {
                        clientMenuExpanded = false
                        onQuickAddClient?.invoke()
                    },
                    appointments = appointments
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Serviços do agendamento card (suporte a múltiplos serviços)
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, AppBorder),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp)
                        ) {
                            Text(
                                text = "Serviços do agendamento",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = TextPrimary
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (selectedServices.isNotEmpty()) {
                                Spacer(modifier = Modifier.width(8.dp))
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(OrangeSoft)
                                        .padding(horizontal = 8.dp, vertical = 2.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "${selectedServices.size}",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = FontWeight.Bold,
                                            color = OrangeDeep,
                                            fontSize = 12.sp
                                        ),
                                        modifier = Modifier.testTag("selected_services_count_badge")
                                    )
                                }
                            }
                        }
                        Text(
                            text = "⚙ Gerenciar serviços",
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontWeight = FontWeight.SemiBold,
                                color = OrangeDeep
                            ),
                            maxLines = 1,
                            modifier = Modifier.clickable { onManageServices?.invoke() }
                        )
                    }

                    if (selectedServices.isEmpty()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Selecione um ou mais serviços (toque abaixo para adicionar)",
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = TextSoft,
                                fontSize = 12.5.sp
                            )
                        )
                    } else {
                        Spacer(modifier = Modifier.height(12.dp))
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("selected_services_list"),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            selectedServices.forEachIndexed { index, entry ->
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("selected_service_card_$index"),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = CardDefaults.cardColors(containerColor = Color.White),
                                    border = BorderStroke(1.dp, AppBorder),
                                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .weight(1f)
                                                .padding(end = 8.dp)
                                        ) {
                                            Text(
                                                text = entry.name,
                                                style = MaterialTheme.typography.bodyLarge.copy(
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = TextPrimary,
                                                    fontSize = 14.5.sp
                                                ),
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Text(
                                                text = "R$ ${String.format(Locale.getDefault(), "%.2f", entry.price)} · ${entry.durationMinutes} min",
                                                style = MaterialTheme.typography.bodySmall.copy(
                                                    color = TextSoft,
                                                    fontSize = 12.5.sp
                                                )
                                            )
                                        }
                                        IconButton(
                                            onClick = {
                                                val updated = selectedServices.filterIndexed { i, _ -> i != index }
                                                applyServicesList(updated)
                                            },
                                            modifier = Modifier.testTag("remove_service_button_$index")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Close,
                                                contentDescription = "Remover ${entry.name}",
                                                tint = RedDanger,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Box(modifier = Modifier.fillMaxWidth()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .border(1.5.dp, OrangePrimary, RoundedCornerShape(12.dp))
                                .background(Color.White)
                                .clickable { serviceMenuExpanded = true }
                                .padding(horizontal = 14.dp, vertical = 12.dp)
                                .testTag("add_service_dropdown_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            val buttonLabel = if (selectedServices.isEmpty()) {
                                "+ Selecionar serviço"
                            } else {
                                "+ Adicionar mais um serviço"
                            }
                            Text(
                                text = buttonLabel,
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = OrangeDeep,
                                    fontSize = 14.5.sp
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        DropdownMenu(
                            expanded = serviceMenuExpanded,
                            onDismissRequest = { serviceMenuExpanded = false },
                            scrollState = serviceMenuScrollState,
                            modifier = Modifier
                                .fillMaxWidth(0.85f)
                                .heightIn(max = 280.dp)
                        ) {
                            if (sortedServices.isEmpty()) {
                                DropdownMenuItem(
                                    text = { Text("Nenhum serviço cadastrado", color = TextSoft) },
                                    onClick = {
                                        serviceMenuExpanded = false
                                        onManageServices?.invoke()
                                    }
                                )
                            } else {
                                sortedServices.forEach { s ->
                                    val alreadyAdded = selectedServices.any {
                                        (it.serviceId.isNotBlank() && it.serviceId == s.id) ||
                                            it.name.equals(s.name, ignoreCase = true)
                                    }
                                    DropdownMenuItem(
                                        modifier = Modifier.testTag("service_dropdown_item_${s.id}"),
                                        text = {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                    ) {
                                                        Text(
                                                            s.name,
                                                            fontWeight = FontWeight.Medium,
                                                            color = TextPrimary,
                                                            modifier = Modifier.weight(1f, fill = false),
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        if (s.hasActivePromo()) {
                                                            PromoBadgePill()
                                                        }
                                                    }
                                                    val durInfo = if (alreadyAdded) {
                                                        "${s.durationMinutes} min · já adicionado"
                                                    } else {
                                                        "${s.durationMinutes} min"
                                                    }
                                                    Text(durInfo, fontSize = 11.5.sp, color = TextSoft)
                                                }
                                                Column(horizontalAlignment = Alignment.End) {
                                                    if (s.hasActivePromo()) {
                                                        Text(
                                                            "R$ ${String.format(Locale.getDefault(), "%.2f", s.price)}",
                                                            fontSize = 11.sp,
                                                            color = TextSoft,
                                                            textDecoration = TextDecoration.LineThrough
                                                        )
                                                    }
                                                    Text(
                                                        "R$ ${String.format(Locale.getDefault(), "%.2f", s.effectivePrice())}",
                                                        fontWeight = FontWeight.Bold,
                                                        color = if (s.hasActivePromo()) GreenSuccess else OrangeDeep
                                                    )
                                                }
                                            }
                                        },
                                        onClick = {
                                            serviceMenuExpanded = false
                                            if (alreadyAdded) {
                                                pendingDuplicateService = s
                                            } else {
                                                val entry = AppointmentServiceEntry(
                                                    serviceId = s.id,
                                                    name = s.name,
                                                    price = s.effectivePrice(),
                                                    durationMinutes = s.durationMinutes.coerceAtLeast(5)
                                                )
                                                applyServicesList(selectedServices + entry)
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            pendingDuplicateService?.let { duplicateCandidate ->
                AlertDialog(
                    onDismissRequest = { pendingDuplicateService = null },
                    modifier = Modifier.testTag("duplicate_service_dialog"),
                    containerColor = Color.White,
                    title = {
                        Text(
                            text = "Serviço já adicionado",
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                    },
                    text = {
                        Text(
                            text = "O serviço \"${duplicateCandidate.name}\" já foi selecionado neste agendamento. Deseja adicioná-lo novamente?",
                            color = TextSoft
                        )
                    },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                val entry = AppointmentServiceEntry(
                                    serviceId = duplicateCandidate.id,
                                    name = duplicateCandidate.name,
                                    price = duplicateCandidate.effectivePrice(),
                                    durationMinutes = duplicateCandidate.durationMinutes.coerceAtLeast(5)
                                )
                                applyServicesList(selectedServices + entry)
                                pendingDuplicateService = null
                            },
                            modifier = Modifier.testTag("confirm_duplicate_service_button")
                        ) {
                            Text("Adicionar mesmo assim", color = OrangeDeep, fontWeight = FontWeight.Bold)
                        }
                    },
                    dismissButton = {
                        TextButton(
                            onClick = { pendingDuplicateService = null },
                            modifier = Modifier.testTag("cancel_duplicate_service_button")
                        ) {
                            Text("Cancelar", color = TextSoft, fontWeight = FontWeight.SemiBold)
                        }
                    }
                )
            }

            if (availableRetailProducts.isNotEmpty() || selectedProducts.isNotEmpty()) {
                Spacer(modifier = Modifier.height(16.dp))

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("appointment_products_section"),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, AppBorder),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.ShoppingBag,
                                    contentDescription = null,
                                    tint = OrangeDeep,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Produtos adicionais",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = TextPrimary
                                    )
                                )
                                if (selectedProducts.isNotEmpty()) {
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(OrangeSoft)
                                            .padding(horizontal = 8.dp, vertical = 2.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "${selectedProducts.sumOf { it.qty }}",
                                            fontWeight = FontWeight.Bold,
                                            color = OrangeDeep,
                                            fontSize = 12.sp
                                        )
                                    }
                                }
                            }
                            if (selectedProducts.isNotEmpty()) {
                                Text(
                                    text = "R$ ${String.format(Locale.getDefault(), "%.2f", selectedProducts.sumOf { it.lineTotal })}",
                                    fontWeight = FontWeight.ExtraBold,
                                    color = OrangeDeep,
                                    fontSize = 13.5.sp
                                )
                            }
                        }

                        if (selectedProducts.isEmpty()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Anexe produtos de venda sem alterar a duração do horário",
                                fontSize = 12.sp,
                                color = TextSoft
                            )
                        } else {
                            Spacer(modifier = Modifier.height(10.dp))
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("selected_products_list"),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                selectedProducts.forEachIndexed { index, entry ->
                                    val catalogProduct = products.find { it.id == entry.productId }
                                    val maxQty = if (catalogProduct != null) {
                                        (catalogProduct.qty + (initialDeductedByProductId[entry.productId] ?: 0)).coerceAtLeast(entry.qty)
                                    } else {
                                        entry.qty
                                    }
                                    Card(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("selected_product_card_$index"),
                                        shape = RoundedCornerShape(12.dp),
                                        colors = CardDefaults.cardColors(containerColor = Color.White),
                                        border = BorderStroke(1.dp, AppBorder),
                                        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                                Text(
                                                    text = entry.name,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = TextPrimary,
                                                    fontSize = 14.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = "R$ ${String.format(Locale.getDefault(), "%.2f", entry.unitPrice)} un · Subtotal R$ ${String.format(Locale.getDefault(), "%.2f", entry.lineTotal)}",
                                                    fontSize = 12.sp,
                                                    color = TextSoft
                                                )
                                            }
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Box(
                                                    modifier = Modifier
                                                        .minimumInteractiveComponentSize()
                                                        .size(32.dp)
                                                        .clip(CircleShape)
                                                        .background(OrangeSoft)
                                                        .clickable {
                                                            val next = entry.qty - 1
                                                            val updated = if (next <= 0) {
                                                                selectedProducts.filterIndexed { i, _ -> i != index }
                                                            } else {
                                                                selectedProducts.mapIndexed { i, item ->
                                                                    if (i == index) item.copy(qty = next) else item
                                                                }
                                                            }
                                                            applyProductsList(updated)
                                                        }
                                                        .testTag("appt_product_dec_$index"),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.Remove,
                                                        contentDescription = "Diminuir ${entry.name}",
                                                        tint = OrangeDeep,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }

                                                Text(
                                                    text = "${entry.qty}",
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 14.sp,
                                                    color = TextPrimary,
                                                    modifier = Modifier.padding(horizontal = 8.dp)
                                                )

                                                val canIncrement = entry.qty < maxQty
                                                Box(
                                                    modifier = Modifier
                                                        .minimumInteractiveComponentSize()
                                                        .size(32.dp)
                                                        .clip(CircleShape)
                                                        .background(if (canIncrement) OrangePrimary else Color(0xFFF3F4F6))
                                                        .clickable(enabled = canIncrement) {
                                                            val updated = selectedProducts.mapIndexed { i, item ->
                                                                if (i == index) item.copy(qty = (item.qty + 1).coerceAtMost(maxQty)) else item
                                                            }
                                                            applyProductsList(updated)
                                                        }
                                                        .testTag("appt_product_inc_$index"),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.Add,
                                                        contentDescription = "Aumentar ${entry.name}",
                                                        tint = if (canIncrement) Color.White else TextSoft,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Box(modifier = Modifier.fillMaxWidth()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .border(1.2.dp, OrangePrimary, RoundedCornerShape(12.dp))
                                    .background(Color.White)
                                    .clickable { productMenuExpanded = true }
                                    .padding(horizontal = 14.dp, vertical = 12.dp)
                                    .testTag("add_product_dropdown_button"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (selectedProducts.isEmpty()) "+ Adicionar produto" else "+ Adicionar outro produto",
                                    fontWeight = FontWeight.Bold,
                                    color = OrangeDeep,
                                    fontSize = 14.sp
                                )
                            }

                            DropdownMenu(
                                expanded = productMenuExpanded,
                                onDismissRequest = { productMenuExpanded = false },
                                scrollState = productMenuScrollState,
                                modifier = Modifier
                                    .fillMaxWidth(0.85f)
                                    .heightIn(max = 260.dp)
                            ) {
                                if (availableRetailProducts.isEmpty()) {
                                    DropdownMenuItem(
                                        text = { Text("Nenhum produto de venda cadastrado", color = TextSoft) },
                                        onClick = { productMenuExpanded = false }
                                    )
                                } else {
                                    availableRetailProducts.forEach { prod ->
                                        val existingIdx = selectedProducts.indexOfFirst { it.productId == prod.id }
                                        val currentSelectedQty = if (existingIdx >= 0) selectedProducts[existingIdx].qty else 0
                                        val maxAllowed = prod.qty + (initialDeductedByProductId[prod.id] ?: 0)
                                        val canAdd = currentSelectedQty < maxAllowed && maxAllowed > 0
                                        DropdownMenuItem(
                                            modifier = Modifier.testTag("product_dropdown_item_${prod.id}"),
                                            enabled = canAdd,
                                            text = {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                                        Row(
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                        ) {
                                                            Text(
                                                                text = prod.name,
                                                                fontWeight = FontWeight.Medium,
                                                                color = if (canAdd) TextPrimary else TextSoft,
                                                                modifier = Modifier.weight(1f, fill = false),
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                            if (prod.hasActivePromo()) {
                                                                PromoBadgePill()
                                                            }
                                                        }
                                                        Text(
                                                            text = if (maxAllowed <= 0) "Esgotado" else "Disponível: $maxAllowed un",
                                                            fontSize = 11.5.sp,
                                                            color = if (maxAllowed <= 0) RedDanger else TextSoft
                                                        )
                                                    }
                                                    Column(horizontalAlignment = Alignment.End) {
                                                        if (prod.hasActivePromo()) {
                                                            Text(
                                                                text = "R$ ${String.format(Locale.getDefault(), "%.2f", prod.price)}",
                                                                fontSize = 11.sp,
                                                                color = TextSoft,
                                                                textDecoration = TextDecoration.LineThrough
                                                            )
                                                        }
                                                        Text(
                                                            text = "R$ ${String.format(Locale.getDefault(), "%.2f", prod.effectivePrice())}",
                                                            fontWeight = FontWeight.Bold,
                                                            color = if (!canAdd) TextSoft else if (prod.hasActivePromo()) GreenSuccess else OrangeDeep
                                                        )
                                                    }
                                                }
                                            },
                                            onClick = {
                                                productMenuExpanded = false
                                                if (canAdd) {
                                                    val updated = if (existingIdx >= 0) {
                                                        selectedProducts.mapIndexed { idx, item ->
                                                            if (idx == existingIdx) item.copy(qty = (item.qty + 1).coerceAtMost(maxAllowed))
                                                            else item
                                                        }
                                                    } else {
                                                        selectedProducts + AppointmentProductEntry(
                                                            productId = prod.id,
                                                            name = prod.name.trim(),
                                                            unitPrice = prod.effectivePrice(),
                                                            qty = 1
                                                        )
                                                    }
                                                    applyProductsList(updated)
                                                }
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Quando será o serviço?
            Text(
                text = "Quando será o serviço?",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
            )

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Data Card
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .border(1.dp, AppBorder, RoundedCornerShape(12.dp))
                        .background(Color.White)
                        .clickable { openDatePicker() }
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Column {
                        Text(
                            text = "Data (DIA/MÊS/ANO)",
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = TextSoft,
                                fontSize = 11.5.sp
                            )
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.CalendarMonth,
                                contentDescription = null,
                                tint = OrangePrimary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = formattedDisplayDate,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = TextPrimary
                                )
                            )
                        }
                    }
                }

                // Hora Card with Conflict state (Screenshot 2)
                val isConflict = conflictMessage != null
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .border(
                            width = if (isConflict) 1.5.dp else 1.dp,
                            color = if (isConflict) Color(0xFFEF4444) else AppBorder,
                            shape = RoundedCornerShape(12.dp)
                        )
                        .background(if (isConflict) Color(0xFFFFF5F5) else Color.White)
                        .clickable { openTimePicker() }
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Column {
                        Text(
                            text = if (isConflict) "Hora (Conflito!)" else "Hora (24h)",
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = if (isConflict) Color(0xFFEF4444) else TextSoft,
                                fontWeight = if (isConflict) FontWeight.Bold else FontWeight.Normal,
                                fontSize = 11.5.sp
                            )
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Schedule,
                                contentDescription = null,
                                tint = if (isConflict) Color(0xFFEF4444) else OrangePrimary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = time,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = if (isConflict) Color(0xFFEF4444) else TextPrimary
                                ),
                                modifier = Modifier.testTag("appointment_selected_time_text")
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Horários do dia (00h às 23h)
            Text(
                text = "Horários do dia (00h às 23h):",
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = FontWeight.Medium,
                    color = TextPrimary
                )
            )

            Spacer(modifier = Modifier.height(8.dp))

            LazyRow(
                state = hoursListState,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("appointment_hours_row"),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(allDayHours) { hourIndex, hStr ->
                    val isSelected = selectedHour == hourIndex
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isSelected) OrangePrimary else Color(0xFFF3F4F6))
                            .clickable { time = hStr }
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                            .testTag("appointment_hour_chip_$hourIndex")
                    ) {
                        Text(
                            text = hStr,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) Color.White else TextPrimary,
                                fontSize = 13.sp
                            )
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Duração do serviço
            Text(
                text = "Duração do serviço",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
            )

            Spacer(modifier = Modifier.height(8.dp))

            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(quickDurations) { (mins, label) ->
                    val isSelected = totalDurationMinutes == mins
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isSelected) OrangePrimary else Color(0xFFF3F4F6))
                            .clickable {
                                durationHours = (mins / 60).toString()
                                durationMinutes = (mins % 60).toString()
                            }
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) Color.White else TextPrimary,
                                fontSize = 13.sp
                            )
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = durationHours,
                    onValueChange = { durationHours = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Horas (h)") },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = OrangePrimary,
                        unfocusedBorderColor = AppBorder
                    )
                )

                OutlinedTextField(
                    value = durationMinutes,
                    onValueChange = { durationMinutes = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Minutos (min)") },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = OrangePrimary,
                        unfocusedBorderColor = AppBorder
                    )
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            val formattedDurationText = if (totalDurationMinutes >= 60) {
                val h = totalDurationMinutes / 60
                val m = totalDurationMinutes % 60
                if (m > 0) "Tempo total: $h hora(s) e $m min ($totalDurationMinutes min)"
                else "Tempo total: $h hora(s) ($totalDurationMinutes min)"
            } else {
                "Tempo total: $totalDurationMinutes min"
            }
            Text(
                text = formattedDurationText,
                style = MaterialTheme.typography.bodySmall.copy(
                    color = OrangeDeep,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp
                )
            )

            Spacer(modifier = Modifier.height(18.dp))

            if (isBusinessPlan && (selectableProfessionals.isNotEmpty() || selectedProfessionalId != null || !appointment?.professionalNameSnapshot.isNullOrBlank())) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .border(1.dp, AppBorder, RoundedCornerShape(14.dp))
                        .background(Color(0xFFF8FAFC))
                        .padding(14.dp)
                        .testTag("appointment_business_section"),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Profissional e Comissão",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                    )

                    LazyRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("appointment_professionals_row"),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        item {
                            val isNoneSelected = selectedProfessionalId == null
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isNoneSelected) OrangePrimary else Color.White)
                                    .border(1.dp, if (isNoneSelected) OrangePrimary else AppBorder, RoundedCornerShape(10.dp))
                                    .clickable {
                                        selectedProfessionalId = null
                                        commissionText = ""
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                                    .testTag("prof_chip_none")
                            ) {
                                Text(
                                    text = "Sem definir",
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isNoneSelected) Color.White else TextPrimary
                                )
                            }
                        }

                        items(selectableProfessionals, key = { it.id }) { prof ->
                            val isSelected = selectedProfessionalId == prof.id
                            val dotColor = BusinessStatsUtils.parseColorSafe(prof.colorHex)
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isSelected) dotColor else Color.White)
                                    .border(1.dp, if (isSelected) dotColor else AppBorder, RoundedCornerShape(10.dp))
                                    .clickable {
                                        selectedProfessionalId = prof.id
                                        commissionText = if (prof.commissionPercent > 0.0) {
                                            if (prof.commissionPercent % 1.0 == 0.0) prof.commissionPercent.toInt().toString()
                                            else String.format(Locale.US, "%.1f", prof.commissionPercent)
                                        } else ""
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                                    .testTag("prof_chip_${prof.id}"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                StaffAvatar(
                                    name = prof.name,
                                    colorHex = prof.colorHex,
                                    photoBase64 = prof.photoBase64,
                                    size = 22.dp,
                                    borderWidth = 1.5.dp,
                                    borderColorOverride = if (isSelected) Color.White else null
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = prof.name,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isSelected) Color.White else TextPrimary
                                )
                            }
                        }
                    }

                    if (selectedProfessionalId != null || commissionText.isNotBlank()) {
                        val productsSum = selectedProducts.sumOf { it.lineTotal }
                        val previewGross = (priceText.parseFiniteDoubleOrDefault(0.0) - productsSum).coerceAtLeast(0.0)
                        val previewPct = commissionText.parseFiniteDoubleOrDefault(
                            selectedProfessional?.commissionPercent ?: 0.0
                        ).coerceIn(0.0, 100.0)
                        val previewCommission = (previewGross * previewPct) / 100.0

                        OutlinedTextField(
                            value = commissionText,
                            onValueChange = { input ->
                                commissionText = input.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' }.take(5)
                            },
                            label = { Text("Comissão deste atendimento (%)") },
                            placeholder = {
                                val defPct = selectedProfessional?.commissionPercent ?: 0.0
                                Text("Padrão: ${String.format(Locale.getDefault(), "%.0f", defPct)}%")
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("appointment_commission_input"),
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = Color.White,
                                unfocusedContainerColor = Color.White,
                                focusedBorderColor = OrangePrimary,
                                unfocusedBorderColor = AppBorder
                            )
                        )
                        Text(
                            text = if (productsSum > 0.0) {
                                "Comissão estimada: R$ ${String.format(Locale.getDefault(), "%.2f", previewCommission)} (sobre R$ ${String.format(Locale.getDefault(), "%.2f", previewGross)} de serviços)"
                            } else {
                                "Comissão estimada: R$ ${String.format(Locale.getDefault(), "%.2f", previewCommission)}"
                            },
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = OrangeDeep,
                            modifier = Modifier.testTag("appointment_commission_preview")
                        )
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))
            }

            // Valor Total (R$)
            OutlinedTextField(
                value = priceText,
                onValueChange = { priceText = it },
                label = { Text("Valor Total (R$)") },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = OrangePrimary,
                    unfocusedBorderColor = AppBorder
                )
            )

            Spacer(modifier = Modifier.height(18.dp))

            // Repetir este agendamento
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Repetir este agendamento",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary,
                            fontSize = 15.sp
                        )
                    )
                    Text(
                        text = "Cria os próximos horários automaticamente",
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = TextSoft,
                            fontSize = 12.sp
                        )
                    )
                }

                Switch(
                    checked = repeat,
                    onCheckedChange = { repeat = it },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = OrangePrimary
                    )
                )
            }

            if (repeat) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedTextField(
                        value = repeatFreqText,
                        onValueChange = { input -> repeatFreqText = input.filter { ch -> ch.isDigit() }.take(3) },
                        label = { Text("A cada (dias)") },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                    OutlinedTextField(
                        value = repeatCountText,
                        onValueChange = { input -> repeatCountText = input.filter { ch -> ch.isDigit() }.take(2) },
                        label = { Text("Repetições") },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Observações
            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("Observações (opcional)") },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = OrangePrimary,
                    unfocusedBorderColor = AppBorder
                )
            )

            Spacer(modifier = Modifier.height(24.dp))

            // Salvar Button
            Button(
                onClick = {
                    val client = selectedClient
                    if (client == null) {
                        Toast.makeText(context, "Selecione um cliente", Toast.LENGTH_SHORT).show()
                        return@Button
                    }
                    if (date.isBlank() || time.isBlank()) {
                        Toast.makeText(context, "Informe data e horário", Toast.LENGTH_SHORT).show()
                        return@Button
                    }
                    if (conflictMessage != null) {
                        Toast.makeText(context, conflictMessage, Toast.LENGTH_LONG).show()
                        return@Button
                    }
                    val serviceName = if (selectedServices.isNotEmpty()) {
                        Appointment.joinServiceNames(selectedServices)
                    } else {
                        appointment?.service?.takeIf { it.isNotBlank() } ?: "Serviço"
                    }
                    val encodedServicesJson = if (selectedServices.isNotEmpty()) {
                        Appointment.encodeServices(selectedServices)
                    } else {
                        ""
                    }
                    val parsedPrice = priceText.parseFiniteDoubleOrDefault(0.0).coerceAtLeast(0.0)
                    val repeatFreqDays = repeatFreqText.toIntOrNull()?.coerceIn(1, 365) ?: 7
                    val repeatCount = repeatCountText.toIntOrNull()?.coerceIn(1, 52) ?: 4

                    val resolvedProfName = if (selectedProfessionalId != null) {
                        selectedProfessional?.name?.takeIf { it.isNotBlank() }
                            ?: appointment?.professionalNameSnapshot.orEmpty()
                    } else ""
                    val resolvedCommissionPercent = if (selectedProfessionalId != null || commissionText.isNotBlank()) {
                        commissionText.trim().takeIf { it.isNotEmpty() }
                            ?.parseFiniteDoubleOrDefault(selectedProfessional?.commissionPercent ?: 0.0)
                            ?.coerceIn(0.0, 100.0)
                            ?: selectedProfessional?.commissionPercent
                    } else null

                    val encodedProductsJson = Appointment.encodeProducts(selectedProducts)

                    if (onSaveWithProductsAndBusinessDetails != null) {
                        val saved = onSaveWithProductsAndBusinessDetails(
                            appointment?.id,
                            client.id,
                            serviceName,
                            encodedServicesJson,
                            encodedProductsJson,
                            date,
                            time,
                            totalDurationMinutes,
                            parsedPrice,
                            notes,
                            repeat,
                            repeatFreqDays,
                            repeatCount,
                            selectedProfessionalId,
                            resolvedProfName,
                            resolvedCommissionPercent
                        )
                        if (saved) onDismiss()
                    } else if (onSaveWithBusinessDetails != null) {
                        val saved = onSaveWithBusinessDetails(
                            appointment?.id,
                            client.id,
                            serviceName,
                            encodedServicesJson,
                            date,
                            time,
                            totalDurationMinutes,
                            parsedPrice,
                            notes,
                            repeat,
                            repeatFreqDays,
                            repeatCount,
                            selectedProfessionalId,
                            resolvedProfName,
                            resolvedCommissionPercent
                        )
                        if (saved) onDismiss()
                    } else if (onSaveWithServices != null) {
                        onSaveWithServices(
                            appointment?.id,
                            client.id,
                            serviceName,
                            encodedServicesJson,
                            date,
                            time,
                            totalDurationMinutes,
                            parsedPrice,
                            notes,
                            repeat,
                            repeatFreqDays,
                            repeatCount
                        )
                        onDismiss()
                    } else {
                        onSave(
                            appointment?.id,
                            client.id,
                            serviceName,
                            date,
                            time,
                            totalDurationMinutes,
                            parsedPrice,
                            notes,
                            repeat,
                            repeatFreqDays,
                            repeatCount
                        )
                        onDismiss()
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("save_appointment_button"),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = OrangePrimary,
                    contentColor = Color.White
                )
            ) {
                Text(
                    text = if (appointment == null) "Salvar agendamento" else "Atualizar agendamento",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            if (appointment != null && onDelete != null) {
                Spacer(modifier = Modifier.height(8.dp))
                TextButton(
                    onClick = {
                        onDelete(appointment.id)
                        onDismiss()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Excluir agendamento",
                        color = RedDanger,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}
