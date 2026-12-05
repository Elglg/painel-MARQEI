package com.example.ui.onboarding

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.AttachMoney
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Tune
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
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.AppBorder
import com.example.ui.theme.OrangeDeep
import com.example.ui.theme.OrangePrimary
import com.example.ui.theme.OrangeSoft
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSoft

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HelpCenterSheet(
    hasBusinessAccess: Boolean,
    checklistState: DashboardChecklistState,
    onDismiss: () -> Unit,
    onStartTour: () -> Unit,
    onOpenOnboardingWizard: () -> Unit,
    onOpenBusinessUpgrade: (String) -> Unit,
    isBusinessTrial: Boolean = false,
    trialDaysRemaining: Int? = null
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color.White,
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
        modifier = Modifier.testTag("help_center_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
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
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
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
                            imageVector = Icons.AutoMirrored.Filled.HelpOutline,
                            contentDescription = "Central de Ajuda e Guia",
                            tint = OrangeDeep,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "Central de Ajuda e Guia",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = TextPrimary
                        )
                        Text(
                            text = "Aprenda a usar os recursos do seu plano",
                            fontSize = 12.5.sp,
                            color = TextSoft
                        )
                    }
                }

                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("help_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Fechar Central de Ajuda",
                        tint = TextSoft
                    )
                }
            }

            // Current Plan Status Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (hasBusinessAccess) Color(0xFFEFF6FF) else Color(0xFFFFF7ED)
                ),
                border = BorderStroke(
                    1.dp,
                    if (hasBusinessAccess) Color(0xFFBFDBFE) else OrangePrimary.copy(alpha = 0.35f)
                )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = if (hasBusinessAccess) Color(0xFF1D4ED8) else OrangeDeep,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = when {
                                hasBusinessAccess && isBusinessTrial -> {
                                    val daysLabel = trialDaysRemaining?.let { " (${it}d)" } ?: ""
                                    "Teste Business$daysLabel"
                                }
                                hasBusinessAccess -> "Plano Business Ativo"
                                else -> "Plano Individual"
                            },
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (hasBusinessAccess) Color(0xFF1E3A8A) else OrangeDeep,
                            modifier = Modifier.testTag("help_plan_status_title")
                        )
                    }

                    Text(
                        text = when {
                            hasBusinessAccess && isBusinessTrial ->
                                "Você está testando o Plano Business liberado pelo Dono: Agenda, Serviços, Financeiro, Clientes, Equipe com comissões, Login de funcionários e Link Público de Agendamento."
                            hasBusinessAccess ->
                                "Você tem acesso completo a Agenda, Serviços, Financeiro, Clientes, Equipe com comissões, Login de funcionários e Link Público de Agendamento."
                            else ->
                                "Seu plano inclui Agenda, Serviços, Financeiro e Clientes. Recursos comerciais como Equipe e Link Público pertencem ao plano Business."
                        },
                        fontSize = 12.5.sp,
                        lineHeight = 18.sp,
                        color = TextSoft
                    )

                    if (!hasBusinessAccess) {
                        OutlinedButton(
                            onClick = { onOpenBusinessUpgrade("Link público e gestão de equipe") },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, Color(0xFF1D4ED8).copy(alpha = 0.45f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("help_business_upgrade_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Lock,
                                contentDescription = null,
                                tint = Color(0xFF1D4ED8),
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Conhecer plano Business",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF1D4ED8)
                            )
                        }
                    }
                }
            }

            // Primary Interactive Guide Triggers
            Button(
                onClick = onStartTour,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .testTag("help_start_tour_button"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = OrangePrimary)
            ) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Iniciar Tour Interativo",
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }

            OutlinedButton(
                onClick = onOpenOnboardingWizard,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("help_open_wizard_button"),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, AppBorder)
            ) {
                Icon(
                    imageVector = Icons.Default.Tune,
                    contentDescription = null,
                    tint = TextPrimary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                val progressLabel = if (checklistState.totalCount > 0) {
                    " (${checklistState.completedCount}/${checklistState.totalCount})"
                } else ""
                Text(
                    text = "Abrir assistente de configuração$progressLabel",
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimary
                )
            }

            Spacer(modifier = Modifier.height(2.dp))

            // Plan-filtered quick guide section
            Text(
                text = "Guia Rápido por Funcionalidade",
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
                color = TextPrimary
            )

            HelpGuideRow(
                icon = Icons.Default.ContentCut,
                title = "Serviços",
                description = "Cadastre nome, preço e duração de cada atendimento para preencher agendamentos automaticamente."
            )
            HelpGuideRow(
                icon = Icons.Default.CalendarMonth,
                title = "Agenda e Bloqueios",
                description = "Veja os horários do dia, confirme ou finalize atendimentos e evite choques de horário."
            )
            HelpGuideRow(
                icon = Icons.Default.AttachMoney,
                title = "Financeiro",
                description = "Acompanhe entradas, despesas e fechamentos de conta vinculados aos seus atendimentos."
            )
            HelpGuideRow(
                icon = Icons.Default.People,
                title = "Clientes",
                description = "Mantenha histórico completo, aniversariantes e contato rápido via WhatsApp."
            )

            if (hasBusinessAccess) {
                HelpGuideRow(
                    icon = Icons.Default.Groups,
                    title = "Equipe, Comissões e Login",
                    description = "Adicione profissionais, defina porcentagens de comissão e libere o Modo Equipe por e-mail Google."
                )
                HelpGuideRow(
                    icon = Icons.Default.Link,
                    title = "Link Público e Horários",
                    description = "Configure dias/horários de atendimento, ative seu link público e aprove solicitações de clientes."
                )
            }
        }
    }
}

@Composable
private fun HelpGuideRow(
    icon: ImageVector,
    title: String,
    description: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFFF8F9FA))
            .padding(12.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(OrangeSoft),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = OrangeDeep,
                modifier = Modifier.size(18.dp)
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
                color = TextPrimary
            )
            Text(
                text = description,
                fontSize = 12.sp,
                lineHeight = 17.sp,
                color = TextSoft
            )
        }
    }
}
