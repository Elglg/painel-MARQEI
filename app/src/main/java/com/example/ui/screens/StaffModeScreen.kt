package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.AttachMoney
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExitToApp
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Percent
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.AppSettings
import com.example.data.model.Appointment
import com.example.data.model.BlockedTime
import com.example.data.model.Professional
import com.example.data.model.StaffWorkspaceLink
import com.example.ui.theme.AppBorder
import com.example.ui.theme.GreenSoft
import com.example.ui.theme.GreenSuccess
import com.example.ui.theme.OrangeDeep
import com.example.ui.theme.OrangePrimary
import com.example.ui.theme.OrangeSoft
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSoft
import com.example.util.BookingLinkUtils
import com.example.util.BusinessLogoUtils
import com.example.util.BusinessStatsUtils
import com.example.util.ClientVisitUtils
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class StaffTab {
    AGENDA,
    COMISSOES
}

@Composable
fun StaffModeScreen(
    activeWorkspace: StaffWorkspaceLink,
    allWorkspaces: List<StaffWorkspaceLink>,
    appointments: List<Appointment>,
    blockedTimes: List<BlockedTime>,
    settings: AppSettings?,
    professional: Professional?,
    userEmail: String?,
    isSyncing: Boolean,
    currentTab: StaffTab,
    agendaDate: String,
    commissionsPeriod: String,
    selectedAppointmentDetail: Appointment?,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    onTabSelected: (StaffTab) -> Unit,
    onAgendaDateChange: (String) -> Unit,
    onShiftAgendaDay: (Long) -> Unit,
    onCommissionsPeriodChange: (String) -> Unit,
    onAppointmentClick: (Appointment) -> Unit,
    onDismissAppointmentDetail: () -> Unit,
    onSelectWorkspace: (StaffWorkspaceLink) -> Unit,
    onExitToPersonalAccount: () -> Unit,
    onSignOut: () -> Unit
) {
    val resolvedBusinessName = settings?.businessName?.takeIf { it.isNotBlank() }
        ?: activeWorkspace.businessName.ifBlank { "Salão Parceiro" }
    val resolvedProfName = professional?.name?.takeIf { it.isNotBlank() }
        ?: activeWorkspace.professionalName.ifBlank { "Profissional" }
    val resolvedColorHex = professional?.colorHex?.takeIf { it.isNotBlank() }
        ?: activeWorkspace.colorHex
    val resolvedDefaultPct = professional?.commissionPercent ?: activeWorkspace.commissionPercent

    BackHandler(enabled = currentTab != StaffTab.AGENDA) {
        onTabSelected(StaffTab.AGENDA)
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .testTag("staff_mode_screen"),
        containerColor = Color(0xFFF6F6F8),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            StaffTopBar(
                businessName = resolvedBusinessName,
                professionalName = resolvedProfName,
                colorHex = resolvedColorHex,
                businessLogoBase64 = settings?.businessLogoBase64.orEmpty(),
                userEmail = userEmail,
                isSyncing = isSyncing,
                activeWorkspace = activeWorkspace,
                allWorkspaces = allWorkspaces,
                onSelectWorkspace = onSelectWorkspace,
                onExitToPersonalAccount = onExitToPersonalAccount,
                onSignOut = onSignOut
            )
        },
        bottomBar = {
            StaffBottomNavBar(
                selectedTab = currentTab,
                onTabSelected = onTabSelected
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Crossfade(
                targetState = currentTab,
                label = "staff_tab_crossfade",
                modifier = Modifier
                    .fillMaxHeight()
                    .widthIn(max = 840.dp)
                    .fillMaxWidth()
            ) { tab ->
                when (tab) {
                    StaffTab.AGENDA -> {
                        AgendaScreen(
                            currentDate = agendaDate,
                            clients = emptyList(),
                            appointments = appointments,
                            blockedTimes = blockedTimes,
                            onDateChange = onAgendaDateChange,
                            onShiftDay = onShiftAgendaDay,
                            onAppointmentClick = onAppointmentClick,
                            onBlockedTimeClick = {},
                            onAddAppointmentClick = {},
                            isBusinessPlan = false,
                            isReadOnly = true
                        )
                    }

                    StaffTab.COMISSOES -> {
                        StaffCommissionsContent(
                            professionalName = resolvedProfName,
                            colorHex = resolvedColorHex,
                            defaultCommissionPercent = resolvedDefaultPct,
                            professional = professional,
                            appointments = appointments,
                            selectedPeriod = commissionsPeriod,
                            onPeriodChange = onCommissionsPeriodChange,
                            onAppointmentClick = onAppointmentClick
                        )
                    }
                }
            }
        }
    }

    selectedAppointmentDetail?.let { appt ->
        val liveAppt = appointments.find { it.id == appt.id } ?: appt
        StaffAppointmentDetailSheet(
            appointment = liveAppt,
            professional = professional ?: Professional(
                id = activeWorkspace.professionalId,
                name = resolvedProfName,
                colorHex = resolvedColorHex,
                commissionPercent = resolvedDefaultPct
            ),
            onDismiss = onDismissAppointmentDetail
        )
    }
}

@Composable
private fun StaffTopBar(
    businessName: String,
    professionalName: String,
    colorHex: String,
    businessLogoBase64: String,
    userEmail: String?,
    isSyncing: Boolean,
    activeWorkspace: StaffWorkspaceLink,
    allWorkspaces: List<StaffWorkspaceLink>,
    onSelectWorkspace: (StaffWorkspaceLink) -> Unit,
    onExitToPersonalAccount: () -> Unit,
    onSignOut: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val avatarBitmap = remember(businessLogoBase64) {
        BusinessLogoUtils.decodeBase64ToImageBitmap(businessLogoBase64)
    }
    val dotColor = remember(colorHex) { BusinessStatsUtils.parseColorSafe(colorHex) }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("staff_top_bar"),
        color = Color.White,
        shadowElevation = 1.dp
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
        ) {
            val isNarrow = maxWidth < 360.dp
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = if (isNarrow) 12.dp else 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(if (isNarrow) 38.dp else 42.dp)
                        .clip(CircleShape)
                        .background(OrangeSoft),
                    contentAlignment = Alignment.Center
                ) {
                    if (avatarBitmap != null) {
                        Image(
                            bitmap = avatarBitmap,
                            contentDescription = "Logotipo do salão",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Image(
                            painter = painterResource(id = R.drawable.ic_marqei_logo_light),
                            contentDescription = "Logo MARQEI",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }

                Spacer(modifier = Modifier.width(if (isNarrow) 8.dp else 12.dp))

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 6.dp)
                ) {
                    Text(
                        text = businessName,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = if (isNarrow) 15.sp else 16.5.sp,
                            color = TextPrimary
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(dotColor)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = professionalName,
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = TextSoft,
                                fontSize = if (isNarrow) 11.5.sp else 12.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color(0xFFDBEAFE))
                        .padding(horizontal = 8.dp, vertical = 5.dp)
                        .testTag("staff_mode_badge"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (isSyncing) "SINCR..." else "EQUIPE",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF1D4ED8),
                        maxLines = 1,
                        softWrap = false
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Box {
                    IconButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFFF6F6F8))
                            .testTag("staff_account_menu_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.AccountCircle,
                            contentDescription = "Conta e troca de espaço",
                            tint = TextPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                        containerColor = Color.White
                    ) {
                        if (!userEmail.isNullOrBlank()) {
                            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                                Text(
                                    text = "Modo Equipe",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF1D4ED8)
                                )
                                Text(
                                    text = userEmail,
                                    fontSize = 12.sp,
                                    color = TextSoft,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            HorizontalDivider(color = AppBorder)
                        }

                        if (allWorkspaces.size > 1) {
                            allWorkspaces.forEach { link ->
                                val isCurrent = link.docId == activeWorkspace.docId
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = if (isCurrent) "✓ ${link.businessName} (${link.professionalName})" else "${link.businessName} (${link.professionalName})",
                                            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                                            fontSize = 13.sp,
                                            color = if (isCurrent) Color(0xFF1D4ED8) else TextPrimary
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.Groups,
                                            contentDescription = null,
                                            tint = if (isCurrent) Color(0xFF1D4ED8) else TextSoft,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    },
                                    onClick = {
                                        menuExpanded = false
                                        onSelectWorkspace(link)
                                    },
                                    modifier = Modifier.testTag("staff_workspace_item_${link.docId}")
                                )
                            }
                            HorizontalDivider(color = AppBorder)
                        }

                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = "Usar minha conta pessoal",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = TextPrimary
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.SwapHoriz,
                                    contentDescription = null,
                                    tint = OrangeDeep,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onExitToPersonalAccount()
                            },
                            modifier = Modifier.testTag("staff_switch_personal_menu_item")
                        )

                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = "Sair da conta",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color(0xFFDC2626)
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.ExitToApp,
                                    contentDescription = null,
                                    tint = Color(0xFFDC2626),
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onSignOut()
                            },
                            modifier = Modifier.testTag("staff_sign_out_menu_item")
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StaffBottomNavBar(
    selectedTab: StaffTab,
    onTabSelected: (StaffTab) -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("staff_bottom_nav_bar"),
        color = Color.White,
        shadowElevation = 8.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .height(64.dp)
                .padding(horizontal = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            StaffNavItem(
                label = "Minha Agenda",
                icon = Icons.Default.CalendarMonth,
                selected = selectedTab == StaffTab.AGENDA,
                onClick = { onTabSelected(StaffTab.AGENDA) },
                testTag = "staff_nav_agenda",
                modifier = Modifier.weight(1f)
            )
            StaffNavItem(
                label = "Minhas Comissões",
                icon = Icons.Default.AttachMoney,
                selected = selectedTab == StaffTab.COMISSOES,
                onClick = { onTabSelected(StaffTab.COMISSOES) },
                testTag = "staff_nav_commissions",
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun StaffNavItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val activeColor = OrangePrimary
    val inactiveColor = TextSoft

    Column(
        modifier = modifier
            .fillMaxHeight()
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp)
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (selected) activeColor else inactiveColor,
            modifier = Modifier.size(24.dp)
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = label,
            fontSize = 11.5.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) activeColor else inactiveColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun StaffCommissionsContent(
    professionalName: String,
    colorHex: String,
    defaultCommissionPercent: Double,
    professional: Professional?,
    appointments: List<Appointment>,
    selectedPeriod: String,
    onPeriodChange: (String) -> Unit,
    onAppointmentClick: (Appointment) -> Unit
) {
    val dotColor = remember(colorHex) { BusinessStatsUtils.parseColorSafe(colorHex) }
    val monthPrefix = remember { YearMonth.now().format(DateTimeFormatter.ofPattern("yyyy-MM", Locale.US)) }

    val finalizedInPeriod = remember(appointments, selectedPeriod, monthPrefix) {
        appointments
            .distinctBy { it.id }
            .filter { ClientVisitUtils.isFinalizedAppointment(it) }
            .filter { appt ->
                if (selectedPeriod == "month") appt.date.startsWith(monthPrefix) else true
            }
            .sortedWith(compareByDescending<Appointment> { it.date }.thenByDescending { it.time })
    }

    val upcomingCount = remember(appointments) {
        appointments.count { !ClientVisitUtils.isFinalizedAppointment(it) && it.status != Appointment.STATUS_CANCELLED }
    }

    val effectiveProf = professional ?: Professional(
        name = professionalName,
        colorHex = colorHex,
        commissionPercent = defaultCommissionPercent
    )

    val totalGross = remember(finalizedInPeriod) {
        finalizedInPeriod.sumOf { if (it.value.isFinite()) it.value.coerceAtLeast(0.0) else 0.0 }
    }
    val totalCommission = remember(finalizedInPeriod, effectiveProf) {
        finalizedInPeriod.sumOf { BusinessStatsUtils.calculateCommissionAmount(it, effectiveProf) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag("staff_commissions_screen"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Minhas Comissões",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = TextPrimary
            )

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val isMonth = selectedPeriod == "month"
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isMonth) OrangePrimary else Color.White)
                        .border(1.dp, if (isMonth) OrangePrimary else AppBorder, RoundedCornerShape(10.dp))
                        .clickable { onPeriodChange("month") }
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                        .testTag("staff_comm_period_month")
                ) {
                    Text(
                        text = "Este mês",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isMonth) Color.White else TextSoft
                    )
                }

                val isAll = selectedPeriod == "all"
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isAll) OrangePrimary else Color.White)
                        .border(1.dp, if (isAll) OrangePrimary else AppBorder, RoundedCornerShape(10.dp))
                        .clickable { onPeriodChange("all") }
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                        .testTag("staff_comm_period_all")
                ) {
                    Text(
                        text = "Tudo",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isAll) Color.White else TextSoft
                    )
                }
            }
        }

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("staff_commissions_summary_card"),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(1.dp, AppBorder)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(dotColor.copy(alpha = 0.16f))
                            .border(2.dp, dotColor, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = professionalName.trim().firstOrNull()?.uppercase() ?: "P",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 14.sp,
                            color = dotColor
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = professionalName,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = TextPrimary
                        )
                        Text(
                            text = String.format(Locale("pt", "BR"), "Comissão padrão: %.0f%%", defaultCommissionPercent),
                            fontSize = 12.sp,
                            color = TextSoft
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(OrangeSoft)
                        .padding(14.dp)
                ) {
                    Column {
                        Text(
                            text = if (selectedPeriod == "month") "Sua comissão neste mês" else "Sua comissão acumulada",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = OrangeDeep
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = formatMoney(totalCommission),
                            fontSize = 24.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = OrangeDeep,
                            modifier = Modifier.testTag("staff_total_commission_text")
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StaffMiniStatBox(
                        label = "Concluídos",
                        value = "${finalizedInPeriod.size}",
                        modifier = Modifier.weight(1f)
                    )
                    StaffMiniStatBox(
                        label = "Produzido",
                        value = formatMoney(totalGross),
                        modifier = Modifier.weight(1f)
                    )
                    StaffMiniStatBox(
                        label = "Próximos",
                        value = "$upcomingCount",
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        Text(
            text = "Detalhamento por atendimento",
            fontSize = 14.5.sp,
            fontWeight = FontWeight.Bold,
            color = TextPrimary
        )

        if (finalizedInPeriod.isEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, AppBorder)
            ) {
                Text(
                    text = if (selectedPeriod == "month") {
                        "Nenhum atendimento concluído registrado neste mês ainda."
                    } else {
                        "Nenhum atendimento concluído registrado até o momento."
                    },
                    fontSize = 13.sp,
                    color = TextSoft,
                    modifier = Modifier.padding(18.dp)
                )
            }
        } else {
            finalizedInPeriod.forEach { appt ->
                val pct = BusinessStatsUtils.effectiveCommissionPercent(appt, effectiveProf)
                val earned = BusinessStatsUtils.calculateCommissionAmount(appt, effectiveProf)
                val clientDisplay = appt.clientNameSnapshot.ifBlank { "Cliente" }

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onAppointmentClick(appt) }
                        .testTag("staff_commission_row_${appt.id}"),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, AppBorder)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = clientDisplay,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = appt.service,
                                fontSize = 12.5.sp,
                                color = TextSoft,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${BookingLinkUtils.formatIsoDateShort(appt.date)} às ${appt.time} · Serviço ${formatMoney(appt.value)}",
                                fontSize = 11.5.sp,
                                color = TextSoft
                            )
                        }

                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = formatMoney(earned),
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 14.5.sp,
                                color = GreenSuccess
                            )
                            Text(
                                text = String.format(Locale("pt", "BR"), "%.0f%%", pct),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = OrangeDeep
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun StaffMiniStatBox(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFFF8FAFC))
            .border(1.dp, AppBorder, RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            color = TextSoft,
            maxLines = 1
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Bold,
            color = TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StaffAppointmentDetailSheet(
    appointment: Appointment,
    professional: Professional,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val clientDisplay = appointment.clientNameSnapshot.ifBlank { "Cliente" }
    val isDone = ClientVisitUtils.isFinalizedAppointment(appointment)
    val pct = BusinessStatsUtils.effectiveCommissionPercent(appointment, professional)
    val commissionAmount = BusinessStatsUtils.calculateCommissionAmount(appointment, professional)
    val parsedServices = remember(appointment.servicesJson, appointment.service) {
        Appointment.decodeServices(appointment.servicesJson)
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
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
                .testTag("staff_appointment_detail_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isDone) GreenSoft else OrangeSoft)
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = if (isDone) "Concluído" else "Agendado",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isDone) GreenSuccess else OrangeDeep
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = clientDisplay,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                }

                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("staff_detail_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Fechar detalhes",
                        tint = TextSoft
                    )
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFF8FAFC)),
                border = BorderStroke(1.dp, AppBorder)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Schedule,
                            contentDescription = null,
                            tint = OrangePrimary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "${BookingLinkUtils.formatIsoDateShort(appointment.date)} às ${appointment.time} (${appointment.durationMinutes} min)",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = TextPrimary
                        )
                    }

                    HorizontalDivider(color = AppBorder)

                    if (parsedServices.isNotEmpty()) {
                        parsedServices.forEach { item ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = item.name,
                                    fontSize = 13.5.sp,
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = formatMoney(item.price),
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TextPrimary
                                )
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = appointment.service,
                                fontSize = 13.5.sp,
                                color = TextPrimary,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = formatMoney(appointment.value),
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary
                            )
                        }
                    }
                }
            }

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("staff_detail_commission_card"),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = OrangeSoft),
                border = BorderStroke(1.dp, OrangePrimary.copy(alpha = 0.35f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Percent,
                            contentDescription = null,
                            tint = OrangeDeep,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "Sua comissão",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = OrangeDeep
                            )
                            Text(
                                text = String.format(Locale("pt", "BR"), "%.0f%% sobre %s", pct, formatMoney(appointment.value)),
                                fontSize = 11.5.sp,
                                color = TextPrimary
                            )
                        }
                    }
                    Text(
                        text = formatMoney(commissionAmount),
                        fontSize = 17.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = OrangeDeep
                    )
                }
            }

            if (appointment.notes.isNotBlank()) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, AppBorder)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = "Observações",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextSoft
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = appointment.notes,
                            fontSize = 13.sp,
                            color = TextPrimary
                        )
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color(0xFFF8FAFC),
                border = BorderStroke(1.dp, AppBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Visualização exclusiva do Modo Equipe. Alterações e lançamentos financeiros são realizados pelo salão.",
                    fontSize = 11.5.sp,
                    color = TextSoft,
                    lineHeight = 15.sp,
                    modifier = Modifier.padding(10.dp)
                )
            }
        }
    }
}
