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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.components.StaffAvatar
import com.example.ui.theme.AppBorder
import com.example.ui.theme.GreenSoft
import com.example.ui.theme.GreenSuccess
import com.example.ui.theme.OrangeDeep
import com.example.ui.theme.OrangeOnSoft
import com.example.ui.theme.OrangePrimary
import com.example.ui.theme.OrangeSoft
import com.example.ui.theme.RedDanger
import com.example.ui.theme.RedSoft
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSoft
import com.example.ui.theme.TextSoft2
import com.example.util.BusinessStatsUtils
import com.example.util.DateUtils
import com.example.util.FinanceAnalyticsUtils
import com.example.util.FinancePeriodAnalytics
import com.example.util.FinancePeriodPreset
import com.example.util.FinancePeriodSelection
import com.example.util.PaymentMethodBreakdown
import com.example.util.ProfessionalPerformanceStat
import com.example.util.safeShowDatePicker
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

@Composable
internal fun FinanceHeaderBar(
    periodDescription: String,
    onExportClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = buildAnnotatedString {
                withStyle(
                    SpanStyle(
                        fontSize = 19.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = TextPrimary
                    )
                ) {
                    append("Financeiro")
                }
                withStyle(
                    SpanStyle(
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = OrangeDeep
                    )
                ) {
                    append(" · $periodDescription")
                }
            },
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.width(8.dp))
        OutlinedButton(
            onClick = onExportClick,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("financeiro_export_button"),
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, AppBorder),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = Color.White,
                contentColor = TextPrimary
            )
        ) {
            Icon(
                imageVector = Icons.Default.FileDownload,
                contentDescription = "Exportar relatório financeiro",
                tint = OrangeDeep,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = "Exportar",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
internal fun FinancePeriodSelectorBar(
    selection: FinancePeriodSelection,
    onSelectPreset: (FinancePeriodPreset) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        FinancePeriodPreset.entries.forEach { preset ->
            val selected = selection.preset == preset
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(18.dp))
                    .background(if (selected) OrangePrimary else Color.White)
                    .border(
                        width = 1.dp,
                        color = if (selected) OrangePrimary else AppBorder,
                        shape = RoundedCornerShape(18.dp)
                    )
                    .clickable { onSelectPreset(preset) }
                    .padding(horizontal = 12.dp, vertical = 7.dp)
                    .testTag("financeiro_period_${preset.id}"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = preset.label,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (selected) Color.White else TextPrimary,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
internal fun FinanceHeroCashflowCard(
    analytics: FinancePeriodAnalytics
) {
    val isPositive = analytics.saldoLiquido >= 0.0
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("financeiro_hero_card"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, AppBorder)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .background(
                        brush = Brush.horizontalGradient(
                            colors = listOf(OrangePrimary, OrangeDeep)
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        brush = Brush.verticalGradient(
                            colors = listOf(Color(0xFFFFFAF5), Color.White)
                        )
                    )
                    .padding(horizontal = 14.dp, vertical = 11.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = buildAnnotatedString {
                            withStyle(
                                SpanStyle(
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TextSoft,
                                    letterSpacing = 0.6.sp
                                )
                            ) {
                                append("RESULTADO DO PERÍODO\n")
                            }
                            withStyle(
                                SpanStyle(
                                    fontSize = 23.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (isPositive) GreenSuccess else RedDanger
                                )
                            ) {
                                append(formatMoney(analytics.saldoLiquido))
                            }
                        },
                        modifier = Modifier.weight(1f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(OrangeSoft)
                            .border(1.dp, OrangePrimary.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                            .padding(horizontal = 9.dp, vertical = 5.dp)
                    ) {
                        val clientsLabel = if (analytics.uniqueClientsServed == 1) "1 cliente" else "${analytics.uniqueClientsServed} clientes"
                        Text(
                            text = "$clientsLabel · ${analytics.filteredTransactions.size} mov.",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = OrangeDeep
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    HeroStatPill(
                        modifier = Modifier.weight(1f),
                        label = "Entrou",
                        value = formatMoney(analytics.entradas),
                        bgColor = GreenSoft,
                        borderColor = GreenSuccess.copy(alpha = 0.25f),
                        accent = GreenSuccess
                    )
                    HeroStatPill(
                        modifier = Modifier.weight(1f),
                        label = "Saiu",
                        value = formatMoney(analytics.saidas),
                        bgColor = RedSoft,
                        borderColor = RedDanger.copy(alpha = 0.22f),
                        accent = RedDanger
                    )
                    HeroStatPill(
                        modifier = Modifier.weight(1f),
                        label = "A receber",
                        value = formatMoney(analytics.aReceber),
                        bgColor = OrangeSoft,
                        borderColor = OrangePrimary.copy(alpha = 0.3f),
                        accent = OrangeDeep
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroStatPill(
    modifier: Modifier = Modifier,
    label: String,
    value: String,
    bgColor: Color,
    borderColor: Color,
    accent: Color
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(bgColor)
            .border(1.dp, borderColor, RoundedCornerShape(12.dp))
            .padding(horizontal = 8.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(accent)
        )
        Text(
            text = buildAnnotatedString {
                withStyle(
                    SpanStyle(
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TextSoft
                    )
                ) {
                    append("$label\n")
                }
                withStyle(
                    SpanStyle(
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = accent
                    )
                ) {
                    append(value)
                }
            },
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
internal fun FinanceAttendanceKpiSection(
    analytics: FinancePeriodAnalytics
) {
    val clientsSub = when (analytics.uniqueClientsServed) {
        0 -> "nenhum atendido"
        1 -> "cliente atendido"
        else -> "clientes distintos"
    }
    val completedSub = if (analytics.totalNonCancelledCount > 0) {
        "de ${analytics.totalNonCancelledCount} (${analytics.completionRatePercent}%)"
    } else {
        "sem marcados"
    }
    val cancelledSub = if (analytics.cancelledLostValue > 0.0) {
        "${formatMoney(analytics.cancelledLostValue)} perd."
    } else {
        "horários livres"
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, AppBorder)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp)
        ) {
            val isWide = maxWidth >= 560.dp
            if (isWide) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AttendanceMetricTile(
                        modifier = Modifier
                            .weight(1f)
                            .testTag("financeiro_kpi_clients_served"),
                        icon = Icons.Default.People,
                        label = "Clientes atendidos",
                        value = analytics.uniqueClientsServed.toString(),
                        sub = clientsSub,
                        highlighted = true,
                        iconTint = OrangeDeep,
                        iconBg = Color.White
                    )
                    AttendanceMetricTile(
                        modifier = Modifier
                            .weight(1f)
                            .testTag("financeiro_kpi_ticket_medio"),
                        icon = Icons.AutoMirrored.Filled.TrendingUp,
                        label = "Ticket médio",
                        value = formatMoney(analytics.ticketMedio),
                        sub = "por atendimento",
                        highlighted = false,
                        iconTint = GreenSuccess,
                        iconBg = GreenSoft
                    )
                    AttendanceMetricTile(
                        modifier = Modifier
                            .weight(1f)
                            .testTag("financeiro_kpi_completed"),
                        icon = Icons.Default.CheckCircle,
                        label = "Concluídos",
                        value = analytics.completedCount.toString(),
                        sub = completedSub,
                        highlighted = false,
                        iconTint = GreenSuccess,
                        iconBg = GreenSoft
                    )
                    AttendanceMetricTile(
                        modifier = Modifier
                            .weight(1f)
                            .testTag("financeiro_kpi_cancelled"),
                        icon = Icons.Default.EventBusy,
                        label = "Cancelados",
                        value = analytics.cancelledCount.toString(),
                        sub = cancelledSub,
                        highlighted = false,
                        iconTint = RedDanger,
                        iconBg = RedSoft
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AttendanceMetricTile(
                            modifier = Modifier
                                .weight(1f)
                                .testTag("financeiro_kpi_clients_served"),
                            icon = Icons.Default.People,
                            label = "Clientes atendidos",
                            value = analytics.uniqueClientsServed.toString(),
                            sub = clientsSub,
                            highlighted = true,
                            iconTint = OrangeDeep,
                            iconBg = Color.White
                        )
                        AttendanceMetricTile(
                            modifier = Modifier
                                .weight(1f)
                                .testTag("financeiro_kpi_ticket_medio"),
                            icon = Icons.AutoMirrored.Filled.TrendingUp,
                            label = "Ticket médio",
                            value = formatMoney(analytics.ticketMedio),
                            sub = "por atendimento",
                            highlighted = false,
                            iconTint = GreenSuccess,
                            iconBg = GreenSoft
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AttendanceMetricTile(
                            modifier = Modifier
                                .weight(1f)
                                .testTag("financeiro_kpi_completed"),
                            icon = Icons.Default.CheckCircle,
                            label = "Concluídos",
                            value = analytics.completedCount.toString(),
                            sub = completedSub,
                            highlighted = false,
                            iconTint = GreenSuccess,
                            iconBg = GreenSoft
                        )
                        AttendanceMetricTile(
                            modifier = Modifier
                                .weight(1f)
                                .testTag("financeiro_kpi_cancelled"),
                            icon = Icons.Default.EventBusy,
                            label = "Cancelados",
                            value = analytics.cancelledCount.toString(),
                            sub = cancelledSub,
                            highlighted = false,
                            iconTint = RedDanger,
                            iconBg = RedSoft
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AttendanceMetricTile(
    modifier: Modifier = Modifier,
    icon: ImageVector,
    label: String,
    value: String,
    sub: String,
    highlighted: Boolean,
    iconTint: Color,
    iconBg: Color
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (highlighted) OrangeSoft else Color(0xFFF9FAFB))
            .border(
                width = 1.dp,
                color = if (highlighted) OrangePrimary.copy(alpha = 0.45f) else AppBorder.copy(alpha = 0.7f),
                shape = RoundedCornerShape(10.dp)
            )
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(iconBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(14.dp)
            )
        }
        Text(
            text = buildAnnotatedString {
                withStyle(
                    SpanStyle(
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (highlighted) OrangeOnSoft else TextSoft
                    )
                ) {
                    append("$label\n")
                }
                withStyle(
                    SpanStyle(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = TextPrimary
                    )
                ) {
                    append(value)
                }
                withStyle(
                    SpanStyle(
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (highlighted) OrangeDeep else TextSoft2
                    )
                ) {
                    append(" $sub")
                }
            },
            modifier = Modifier.weight(1f),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
internal fun ProfessionalContributionCard(
    analytics: FinancePeriodAnalytics,
    activePreset: FinancePeriodPreset,
    onSelectMonthPreset: () -> Unit,
    onSelectAllPreset: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("financeiro_business_commissions_card"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, AppBorder)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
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
                            .size(30.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(OrangeSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Groups,
                            contentDescription = null,
                            tint = OrangeDeep,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Equipe & Faturamento",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (activePreset == FinancePeriodPreset.THIS_MONTH) OrangePrimary else Color(0xFFF3F4F6))
                            .clickable { onSelectMonthPreset() }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                            .testTag("commission_period_month"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Mês",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (activePreset == FinancePeriodPreset.THIS_MONTH) Color.White else TextPrimary
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (activePreset == FinancePeriodPreset.ALL) OrangePrimary else Color(0xFFF3F4F6))
                            .clickable { onSelectAllPreset() }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                            .testTag("commission_period_all"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Tudo",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (activePreset == FinancePeriodPreset.ALL) Color.White else TextPrimary
                        )
                    }
                }
            }

            if (analytics.professionalStats.isEmpty()) {
                Text(
                    text = "Nenhum atendimento concluído vinculado à equipe neste período.",
                    fontSize = 12.sp,
                    color = TextSoft
                )
            } else {
                Text(
                    text = "Trouxe: ${formatMoney(analytics.teamTotalGross)} · Comissões: ${formatMoney(analytics.teamTotalCommission)} · Salão: ${formatMoney(analytics.teamTotalSalonNet)}",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TextSoft,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFFF6F6F8))
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                analytics.professionalStats.forEach { item ->
                    ProfessionalStatRow(item = item)
                }
            }
        }
    }
}

@Composable
private fun ProfessionalStatRow(item: ProfessionalPerformanceStat) {
    val dotColor = BusinessStatsUtils.parseColorSafe(item.colorHex)
    val sharePct = (item.shareRatio * 100f).roundToInt()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFFF9FAFB))
            .border(1.dp, AppBorder, RoundedCornerShape(12.dp))
            .padding(12.dp)
            .testTag("commission_summary_row_${item.professionalId}"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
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
                if (item.isUnassigned) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(dotColor)
                    )
                } else {
                    StaffAvatar(
                        name = item.professionalName,
                        colorHex = item.colorHex,
                        photoBase64 = item.photoBase64,
                        size = 28.dp,
                        borderWidth = 1.5.dp
                    )
                }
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
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "${item.uniqueClientsServed} clientes · ${item.finalizedCount} atend.",
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = TextSoft
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(6.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color(0xFFE5E7EB))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(item.shareRatio.coerceAtLeast(0.03f))
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(4.dp))
                        .background(dotColor)
                )
            }
            Text(
                text = "$sharePct%",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = TextPrimary
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text("Trouxe (Bruto)", fontSize = 10.5.sp, color = TextSoft)
                Text(
                    text = formatMoney(item.grossRevenue),
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = TextPrimary
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Comissão", fontSize = 10.5.sp, color = TextSoft)
                Text(
                    text = formatMoney(item.commissionDue),
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = OrangeDeep
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("Líquido Salão", fontSize = 10.5.sp, color = TextSoft)
                Text(
                    text = formatMoney(item.salonNet),
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = GreenSuccess
                )
            }
        }
    }
}

@Composable
internal fun PaymentMethodBreakdownCard(
    paymentMethods: List<PaymentMethodBreakdown>
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("financeiro_payment_methods_card"),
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
                        .size(30.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(GreenSoft),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Payments,
                        contentDescription = null,
                        tint = GreenSuccess,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Formas de pagamento (Entradas)",
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
            }

            paymentMethods.forEach { pm ->
                val pct = (pm.shareRatio * 100f).roundToInt()
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${pm.method} (${pm.count}x)",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = TextPrimary
                        )
                        Text(
                            text = "${formatMoney(pm.amount)} · $pct%",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = GreenSuccess
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color(0xFFECEEF2))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(pm.shareRatio.coerceAtLeast(0.03f))
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(4.dp))
                                .background(GreenSuccess)
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun CustomPeriodRangeDialog(
    initialStartIso: String,
    initialEndIso: String,
    onDismiss: () -> Unit,
    onApply: (startIso: String, endIso: String) -> Unit
) {
    val context = LocalContext.current
    val today = remember { LocalDate.now() }
    val defaultStart = remember(initialStartIso) {
        FinanceAnalyticsUtils.parseIsoDateOrNull(initialStartIso) ?: today.withDayOfMonth(1)
    }
    val defaultEnd = remember(initialEndIso) {
        FinanceAnalyticsUtils.parseIsoDateOrNull(initialEndIso) ?: today
    }

    var startBr by remember { mutableStateOf(DateUtils.formatIsoToBr(defaultStart.format(DateTimeFormatter.ISO_LOCAL_DATE))) }
    var endBr by remember { mutableStateOf(DateUtils.formatIsoToBr(defaultEnd.format(DateTimeFormatter.ISO_LOCAL_DATE))) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("Período personalizado", fontWeight = FontWeight.Bold, fontSize = 17.sp)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Escolha as datas inicial e final ou toque no calendário.",
                    fontSize = 12.5.sp,
                    color = TextSoft
                )
                OutlinedTextField(
                    value = startBr,
                    onValueChange = {
                        startBr = it
                        errorMsg = null
                    },
                    label = { Text("Data inicial (DD/MM/AAAA)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_period_start_input"),
                    trailingIcon = {
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clickable {
                                    val base = FinanceAnalyticsUtils.parseIsoDateOrNull(DateUtils.formatBrToIso(startBr)) ?: defaultStart
                                    context.safeShowDatePicker(base.year, base.monthValue - 1, base.dayOfMonth) { y, m, d ->
                                        val picked = LocalDate.of(y, m + 1, d)
                                        startBr = DateUtils.formatIsoToBr(picked.format(DateTimeFormatter.ISO_LOCAL_DATE))
                                        errorMsg = null
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.CalendarMonth, contentDescription = "Selecionar data inicial", tint = OrangeDeep)
                        }
                    }
                )
                OutlinedTextField(
                    value = endBr,
                    onValueChange = {
                        endBr = it
                        errorMsg = null
                    },
                    label = { Text("Data final (DD/MM/AAAA)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_period_end_input"),
                    trailingIcon = {
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clickable {
                                    val base = FinanceAnalyticsUtils.parseIsoDateOrNull(DateUtils.formatBrToIso(endBr)) ?: defaultEnd
                                    context.safeShowDatePicker(base.year, base.monthValue - 1, base.dayOfMonth) { y, m, d ->
                                        val picked = LocalDate.of(y, m + 1, d)
                                        endBr = DateUtils.formatIsoToBr(picked.format(DateTimeFormatter.ISO_LOCAL_DATE))
                                        errorMsg = null
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.CalendarMonth, contentDescription = "Selecionar data final", tint = OrangeDeep)
                        }
                    }
                )
                if (!errorMsg.isNullOrBlank()) {
                    Text(errorMsg!!, color = RedDanger, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val startIso = DateUtils.formatBrToIso(startBr)
                    val endIso = DateUtils.formatBrToIso(endBr)
                    val validStart = FinanceAnalyticsUtils.parseIsoDateOrNull(startIso)
                    val validEnd = FinanceAnalyticsUtils.parseIsoDateOrNull(endIso)
                    if (validStart == null || validEnd == null) {
                        errorMsg = "Informe datas válidas no formato DD/MM/AAAA."
                    } else {
                        onApply(
                            validStart.format(DateTimeFormatter.ISO_LOCAL_DATE),
                            validEnd.format(DateTimeFormatter.ISO_LOCAL_DATE)
                        )
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = OrangePrimary),
                modifier = Modifier.testTag("custom_period_apply_button")
            ) {
                Text("Aplicar", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar", color = TextSoft)
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FinanceExportSheet(
    periodDescription: String,
    onDismiss: () -> Unit,
    onSaveCsv: () -> Unit,
    onShareSummary: () -> Unit,
    onCopySummary: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color.White
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Exportar relatório financeiro",
                fontSize = 17.sp,
                fontWeight = FontWeight.ExtraBold,
                color = TextPrimary
            )
            Text(
                text = "Período selecionado: $periodDescription",
                fontSize = 12.5.sp,
                color = TextSoft
            )
            Spacer(modifier = Modifier.height(4.dp))

            Button(
                onClick = onSaveCsv,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("export_csv_option"),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = OrangePrimary)
            ) {
                Icon(Icons.Default.FileDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Baixar planilha (.csv)", fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
            }

            OutlinedButton(
                onClick = onShareSummary,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("export_share_summary_option"),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, AppBorder)
            ) {
                Icon(Icons.Default.Share, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Compartilhar resumo (WhatsApp / Texto)", fontWeight = FontWeight.SemiBold, color = TextPrimary, fontSize = 13.5.sp)
            }

            OutlinedButton(
                onClick = onCopySummary,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("export_copy_summary_option"),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, AppBorder)
            ) {
                Icon(Icons.Default.ContentCopy, contentDescription = null, tint = TextSoft, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Copiar resumo", fontWeight = FontWeight.SemiBold, color = TextPrimary, fontSize = 13.5.sp)
            }
        }
    }
}
