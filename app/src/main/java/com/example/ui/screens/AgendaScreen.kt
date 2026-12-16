package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Today
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Appointment
import com.example.data.model.BlockedTime
import com.example.data.model.Client
import com.example.data.model.Professional
import com.example.ui.components.StaffAvatar
import com.example.ui.theme.AppBorder
import com.example.ui.theme.GreenSuccess
import com.example.ui.theme.OrangeDeep
import com.example.ui.theme.OrangePrimary
import com.example.ui.theme.OrangeSoft
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSoft
import com.example.util.BusinessStatsUtils
import com.example.util.safeShowDatePicker
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun AgendaScreen(
    currentDate: String,
    clients: List<Client>,
    appointments: List<Appointment>,
    blockedTimes: List<BlockedTime>,
    onDateChange: (String) -> Unit,
    onShiftDay: (Long) -> Unit,
    onAppointmentClick: (Appointment) -> Unit,
    onBlockedTimeClick: (BlockedTime) -> Unit,
    onAddAppointmentClick: (String?) -> Unit,
    modifier: Modifier = Modifier,
    pendingOnlineRequestsCount: Int = 0,
    onOpenOnlineBookingRequests: () -> Unit = {},
    isBusinessPlan: Boolean = false,
    professionals: List<Professional> = emptyList(),
    selectedProfessionalId: String? = null,
    onSelectProfessional: (String?) -> Unit = {},
    isReadOnly: Boolean = false
) {
    val context = LocalContext.current
    val isoDateFormat = remember { SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()) }
    val displayTitleFormat = remember { SimpleDateFormat("dd 'de' MMM., yyyy", Locale("pt", "BR")) }
    val dayOfWeekFormat = remember { SimpleDateFormat("EEEE", Locale("pt", "BR")) }

    val parsedDate = remember(currentDate) {
        try {
            isoDateFormat.parse(currentDate) ?: Date()
        } catch (_: Exception) {
            Date()
        }
    }

    val dateTitle = remember(parsedDate) {
        displayTitleFormat.format(parsedDate)
    }

    val dayOfWeek = remember(parsedDate) {
        dayOfWeekFormat.format(parsedDate).replaceFirstChar { it.uppercase() }
    }

    val openDatePicker = {
        val cal = Calendar.getInstance()
        cal.time = parsedDate
        context.safeShowDatePicker(
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH)
        ) { year, month, dayOfMonth ->
            val newCal = Calendar.getInstance()
            newCal.set(year, month, dayOfMonth)
            onDateChange(isoDateFormat.format(newCal.time))
        }
        Unit
    }

    val jumpToToday = {
        val todayStr = isoDateFormat.format(Date())
        onDateChange(todayStr)
    }

    val activeProfessionals = remember(professionals) {
        professionals.filter { it.active }.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name.trim() })
    }
    val professionalsById = remember(professionals) {
        professionals.associateBy { it.id }
    }
    val showProfessionalFilter = !isReadOnly && isBusinessPlan && activeProfessionals.isNotEmpty()

    // Daily appointments & blocked times
    val dayAppts = remember(appointments, currentDate, showProfessionalFilter, selectedProfessionalId) {
        appointments.filter { appt ->
            appt.date == currentDate &&
                appt.status != "cancelado" &&
                (!showProfessionalFilter || selectedProfessionalId.isNullOrBlank() || appt.professionalId == selectedProfessionalId)
        }
    }
    val dayBlocks = remember(blockedTimes, currentDate) {
        blockedTimes.filter { it.date == currentDate }
    }

    val clientsMap = remember(clients) {
        clients.associateBy { it.id }
    }

    val slotHeight = 68.dp
    val totalHeight = slotHeight * 24
    val scrollState = rememberScrollState()
    val density = LocalDensity.current

    // Auto-scroll to earliest appointment of the day or 08:00
    LaunchedEffect(currentDate, dayAppts) {
        val earliestHour = dayAppts.minOfOrNull {
            it.time.split(":").firstOrNull()?.toIntOrNull() ?: 8
        } ?: 8
        val targetScrollDp = ((earliestHour - 1).coerceAtLeast(0) * slotHeight.value)
        val targetScrollPx = with(density) { targetScrollDp.dp.roundToPx() }
        scrollState.animateScrollTo(targetScrollPx)
    }

    fun parseMinutes(t: String): Int {
        val parts = t.trim().split(":")
        val h = (parts.getOrNull(0)?.trim()?.toIntOrNull() ?: 0).coerceIn(0, 23)
        val m = (parts.getOrNull(1)?.trim()?.toIntOrNull() ?: 0).coerceIn(0, 59)
        return h * 60 + m
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFFF6F6F8))
            .testTag("agenda_screen")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 10.dp)
        ) {
            // Header Row: "Visualização Diária" + 2 calendar icons
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Visualização Diária",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = jumpToToday,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Today,
                            contentDescription = "Ir para hoje",
                            tint = OrangePrimary,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(4.dp))

                    IconButton(
                        onClick = openDatePicker,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.CalendarMonth,
                            contentDescription = "Abrir calendário",
                            tint = TextPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Date Navigation Card: < Date / DayOfWeek >
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .clickable { openDatePicker() }
                    .testTag("agenda_date_nav_card"),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, AppBorder),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(
                        onClick = { onShiftDay(-1L) },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ChevronLeft,
                            contentDescription = "Dia anterior",
                            tint = OrangePrimary,
                            modifier = Modifier.size(26.dp)
                        )
                    }

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 6.dp)
                    ) {
                        Text(
                            text = dateTitle,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                color = TextPrimary
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = dayOfWeek,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = TextSoft,
                                fontSize = 13.sp
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    IconButton(
                        onClick = { onShiftDay(1L) },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ChevronRight,
                            contentDescription = "Próximo dia",
                            tint = OrangePrimary,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (showProfessionalFilter) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp)
                        .testTag("agenda_prof_filter_row"),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val isAll = selectedProfessionalId.isNullOrBlank()
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(if (isAll) OrangePrimary else Color.White)
                            .border(1.dp, if (isAll) OrangePrimary else AppBorder, RoundedCornerShape(20.dp))
                            .clickable { onSelectProfessional(null) }
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                            .testTag("agenda_prof_chip_all")
                    ) {
                        Text(
                            text = "Todos",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isAll) Color.White else TextPrimary
                        )
                    }

                    activeProfessionals.forEach { prof ->
                        val isSel = selectedProfessionalId == prof.id
                        val dotColor = BusinessStatsUtils.parseColorSafe(prof.colorHex)
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .background(if (isSel) dotColor else Color.White)
                                .border(1.dp, if (isSel) dotColor else AppBorder, RoundedCornerShape(20.dp))
                                .clickable { onSelectProfessional(prof.id) }
                                .padding(start = 6.dp, end = 12.dp, top = 6.dp, bottom = 6.dp)
                                .testTag("agenda_prof_chip_${prof.id}"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StaffAvatar(
                                name = prof.name,
                                colorHex = prof.colorHex,
                                photoBase64 = prof.photoBase64,
                                size = 24.dp,
                                borderWidth = 1.5.dp,
                                borderColorOverride = if (isSel) Color.White else dotColor
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = prof.name,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isSel) Color.White else TextPrimary,
                                maxLines = 1
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            }

            if (!isReadOnly && pendingOnlineRequestsCount > 0) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .clickable { onOpenOnlineBookingRequests() }
                        .testTag("agenda_pending_online_requests_banner"),
                    shape = RoundedCornerShape(12.dp),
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
                            text = "$pendingOnlineRequestsCount solicitação(ões) pelo link",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = OrangeDeep,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "Revisar",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = OrangeDeep
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            }

            // Daily Grid Schedule Container Card (Screenshot 1)
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .weight(1f)
                    .testTag("agenda_schedule_grid"),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, AppBorder),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(scrollState)
                ) {
                    // Left Column: 00:00 to 23:00 labels
                    Column(
                        modifier = Modifier
                            .width(66.dp)
                            .height(totalHeight)
                    ) {
                        for (hour in 0..23) {
                            val hourTime = String.format(Locale.US, "%02d:00", hour)
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(slotHeight)
                                    .then(
                                        if (isReadOnly) Modifier else Modifier.clickable { onAddAppointmentClick(hourTime) }
                                    )
                                    .padding(start = 14.dp, top = 8.dp)
                                    .testTag("agenda_hour_label_$hour")
                            ) {
                                Text(
                                    text = hourTime,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        color = TextSoft,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Normal
                                    )
                                )
                            }
                        }
                    }

                    // Vertical Divider Line
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(totalHeight)
                            .background(AppBorder)
                    )

                    // Right Area: Grid lines + Solid Orange Appointment blocks
                    BoxWithConstraints(
                        modifier = Modifier
                            .weight(1f)
                            .height(totalHeight)
                    ) {
                        // Horizontal divider lines for all 24 hours & empty slot tap areas
                        for (hour in 0..23) {
                            val yPos = slotHeight * hour
                            val hourTime = String.format(Locale.US, "%02d:00", hour)
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(slotHeight)
                                    .offset(y = yPos)
                            ) {
                                // Clickable empty space to add appointment at this exact hour (disabled in read-only mode)
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .then(
                                            if (isReadOnly) Modifier else Modifier.clickable { onAddAppointmentClick(hourTime) }
                                        )
                                        .testTag("agenda_slot_$hour")
                                )

                                // Horizontal divider at bottom of each hour
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(1.dp)
                                        .align(Alignment.BottomCenter)
                                        .background(AppBorder.copy(alpha = 0.6f))
                                )
                            }
                        }

                        // Blocked Times Layer
                        dayBlocks.forEach { block ->
                            val startMin = parseMinutes(block.startTime)
                            val endMin = parseMinutes(block.endTime)
                            val duration = (endMin - startMin).coerceAtLeast(30)
                            val yOffset = slotHeight * (startMin / 60f)
                            val maxAvailableHeight = (totalHeight - yOffset - 4.dp).coerceAtLeast(30.dp)
                            val cardH = (slotHeight * (duration / 60f) - 6.dp)
                                .coerceAtLeast(slotHeight - 6.dp)
                                .coerceAtMost(maxAvailableHeight)

                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 6.dp, end = 10.dp)
                                    .offset(y = yOffset)
                                    .height(cardH)
                                    .then(
                                        if (isReadOnly) Modifier else Modifier.clickable { onBlockedTimeClick(block) }
                                    )
                                    .testTag("blocked_time_grid_card_${block.id}"),
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF7ED)),
                                border = BorderStroke(1.dp, Color(0xFFFED7AA))
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Lock,
                                        contentDescription = null,
                                        tint = OrangeDeep,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Bloqueado: ${block.reason}",
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                fontWeight = FontWeight.Bold,
                                                color = OrangeDeep,
                                                fontSize = 13.5.sp
                                            ),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = "${block.startTime} às ${block.endTime}",
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                color = OrangeDeep.copy(alpha = 0.85f),
                                                fontSize = 11.5.sp
                                            )
                                        )
                                    }
                                }
                            }
                        }

                        // Compute parallel horizontal lanes when overlapping appointments occur (multi-professional mode)
                        val positionedAppts = remember(dayAppts) {
                            computeAppointmentLanes(dayAppts) { t -> parseMinutes(t) }
                        }
                        val timelineWidth = maxWidth

                        // Appointments Layer: Orange when pending, Green when paid or finalized
                        positionedAppts.forEach { placed ->
                            val appt = placed.appointment
                            val startMin = placed.startMin
                            val duration = (placed.endMin - placed.startMin).coerceAtLeast(30)
                            val yOffset = slotHeight * (startMin / 60f)
                            val maxAvailableHeight = (totalHeight - yOffset - 4.dp).coerceAtLeast(30.dp)
                            val cardH = (slotHeight * (duration / 60f) - 6.dp)
                                .coerceAtLeast(slotHeight - 6.dp)
                                .coerceAtMost(maxAvailableHeight)

                            val availableWidth = (timelineWidth - 16.dp).coerceAtLeast(120.dp)
                            val laneGap = if (placed.totalLanes > 1) 4.dp else 0.dp
                            val laneWidth = ((availableWidth - laneGap * (placed.totalLanes - 1)) / placed.totalLanes)
                                .coerceAtLeast(64.dp)
                            val xOffset = 6.dp + (laneWidth + laneGap) * placed.laneIndex

                            val clientName = clientsMap[appt.clientId]?.name?.takeIf { it.isNotBlank() }
                                ?: appt.clientNameSnapshot.ifBlank { "Cliente" }

                            val isFinishedOrPaid = appt.paymentStatus.equals("pago", ignoreCase = true) ||
                                appt.status.equals("concluido", ignoreCase = true) ||
                                (appt.value > 0 && appt.paidValue >= appt.value)

                            val statusLabel = when {
                                isFinishedOrPaid -> "Pago"
                                appt.paymentStatus.equals("parcial", ignoreCase = true) -> "Parcial"
                                else -> "Pendente"
                            }

                            val cardColor = if (isFinishedOrPaid) GreenSuccess else OrangePrimary
                            val assignedProf = appt.professionalId?.let { professionalsById[it] }
                            val profLabel = if (isBusinessPlan) {
                                assignedProf?.name?.takeIf { it.isNotBlank() }
                                    ?: appt.professionalNameSnapshot.takeIf { it.isNotBlank() }
                            } else null

                            Card(
                                modifier = Modifier
                                    .width(laneWidth)
                                    .offset(x = xOffset, y = yOffset)
                                    .height(cardH)
                                    .clickable { onAppointmentClick(appt) }
                                    .testTag("appointment_grid_card_${appt.id}"),
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = cardColor),
                                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = if (placed.totalLanes > 1) 8.dp else 12.dp, vertical = 8.dp),
                                    verticalArrangement = Arrangement.Top
                                ) {
                                    if (profLabel != null) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(Color.White.copy(alpha = 0.22f))
                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                        ) {
                                            StaffAvatar(
                                                name = profLabel,
                                                colorHex = assignedProf?.colorHex,
                                                photoBase64 = assignedProf?.photoBase64.orEmpty(),
                                                size = 16.dp,
                                                borderWidth = 1.dp,
                                                borderColorOverride = Color.White
                                            )
                                            Spacer(modifier = Modifier.width(5.dp))
                                            Text(
                                                text = profLabel,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = Color.White,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(3.dp))
                                    }

                                    // Line 1: Kássia · Manicure + Pedicure
                                    Text(
                                        text = "$clientName · ${appt.service}",
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White,
                                            fontSize = if (placed.totalLanes > 1) 12.5.sp else 14.sp
                                        ),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )

                                    Spacer(modifier = Modifier.height(2.dp))

                                    // Line 2: 14:00 (120 min) · R$ 35,00 · Pendente
                                    Text(
                                        text = "${appt.time} (${appt.durationMinutes} min) · R$ ${String.format(Locale.getDefault(), "%.2f", appt.value)} · $statusLabel",
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            color = Color.White.copy(alpha = 0.95f),
                                            fontSize = if (placed.totalLanes > 1) 10.5.sp else 12.sp,
                                            fontWeight = FontWeight.Normal
                                        ),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
        }

        // Circular Orange Floating Action Button with + icon (owner mode only)
        if (!isReadOnly) {
            FloatingActionButton(
                onClick = { onAddAppointmentClick(null) },
                containerColor = OrangePrimary,
                contentColor = Color.White,
                shape = CircleShape,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 20.dp, bottom = 20.dp)
                    .testTag("add_appointment_fab")
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = "Novo agendamento",
                    modifier = Modifier.size(28.dp)
                )
            }
        }
    }
}

private data class PositionedAppointment(
    val appointment: Appointment,
    val startMin: Int,
    val endMin: Int,
    val laneIndex: Int,
    val totalLanes: Int
)

private fun computeAppointmentLanes(
    appts: List<Appointment>,
    parseMin: (String) -> Int
): List<PositionedAppointment> {
    if (appts.isEmpty()) return emptyList()
    val items = appts
        .map { appt ->
            val s = parseMin(appt.time)
            val dur = appt.durationMinutes.coerceAtLeast(30)
            Triple(appt, s, s + dur)
        }
        .sortedWith(compareBy<Triple<Appointment, Int, Int>> { it.second }.thenBy { it.third })

    // Partition into connected overlap clusters
    val result = mutableListOf<PositionedAppointment>()
    var cluster = mutableListOf<Triple<Appointment, Int, Int>>()
    var clusterMaxEnd = -1

    fun flushCluster() {
        if (cluster.isEmpty()) return
        val laneEnds = mutableListOf<Int>()
        val assigned = mutableListOf<Pair<Triple<Appointment, Int, Int>, Int>>()
        for (item in cluster) {
            val idx = laneEnds.indexOfFirst { it <= item.second }
            if (idx >= 0) {
                laneEnds[idx] = item.third
                assigned.add(item to idx)
            } else {
                laneEnds.add(item.third)
                assigned.add(item to (laneEnds.size - 1))
            }
        }
        val total = laneEnds.size.coerceAtLeast(1)
        for ((triple, lane) in assigned) {
            result.add(PositionedAppointment(triple.first, triple.second, triple.third, lane, total))
        }
        cluster = mutableListOf()
        clusterMaxEnd = -1
    }

    for (item in items) {
        if (cluster.isEmpty()) {
            cluster.add(item)
            clusterMaxEnd = item.third
        } else if (item.second < clusterMaxEnd) {
            cluster.add(item)
            if (item.third > clusterMaxEnd) clusterMaxEnd = item.third
        } else {
            flushCluster()
            cluster.add(item)
            clusterMaxEnd = item.third
        }
    }
    flushCluster()
    return result
}
