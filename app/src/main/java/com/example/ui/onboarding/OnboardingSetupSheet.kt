package com.example.ui.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AppSettings
import com.example.data.model.Professional
import com.example.data.model.ServiceItem
import com.example.ui.theme.AppBackground
import com.example.ui.theme.AppBorder
import com.example.ui.theme.GreenSoft
import com.example.ui.theme.GreenSuccess
import com.example.ui.theme.OrangeDeep
import com.example.ui.theme.OrangePrimary
import com.example.ui.theme.OrangeSoft
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSoft
import com.example.ui.theme.TextSoft2
import com.example.util.BookingLinkUtils
import java.text.NumberFormat
import java.util.Locale

@Composable
fun OnboardingSetupSheet(
    hasBusinessAccess: Boolean,
    steps: List<OnboardingStepId>,
    currentStepIndex: Int,
    settings: AppSettings,
    services: List<ServiceItem>,
    professionals: List<Professional>,
    onStepChange: (Int) -> Unit,
    onAddOrEditService: (ServiceItem?) -> Unit,
    onAddOrEditProfessional: (Professional?) -> Unit,
    onOpenBusinessProfileEditor: () -> Unit,
    onOpenBookingLinkConfigurator: () -> Unit,
    onOpenBusinessUpgrade: (String) -> Unit,
    onDefer: () -> Unit,
    onComplete: () -> Unit
) {
    val safeSteps = steps.ifEmpty { OnboardingStepId.stepsForPlan(hasBusinessAccess) }
    val safeIndex = currentStepIndex.coerceIn(0, (safeSteps.size - 1).coerceAtLeast(0))
    val currentStep = safeSteps[safeIndex]

    BackHandler {
        if (safeIndex > 0) {
            onStepChange(safeIndex - 1)
        } else {
            onDefer()
        }
    }

    val animatedProgress by animateFloatAsState(
        targetValue = (safeIndex + 1).toFloat() / safeSteps.size.coerceAtLeast(1).toFloat(),
        label = "onboarding_progress"
    )
    val currencyFormatter = NumberFormat.getCurrencyInstance(Locale("pt", "BR"))

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .testTag("onboarding_setup_sheet"),
        color = AppBackground
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .imePadding(),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxSize()
            ) {
                // Header
                Surface(
                    color = Color.White,
                    shadowElevation = 2.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Etapa ${safeIndex + 1} de ${safeSteps.size}",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = OrangeDeep,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(OrangeSoft)
                                        .padding(horizontal = 10.dp, vertical = 4.dp)
                                        .testTag("onboarding_step_counter")
                                )
                                Text(
                                    text = if (hasBusinessAccess) "Business" else "Individual",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (hasBusinessAccess) Color(0xFF1D4ED8) else TextSoft,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(
                                            if (hasBusinessAccess) Color(0xFFDBEAFE)
                                            else Color(0xFFEDEDF2)
                                        )
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                        .testTag("onboarding_plan_chip")
                                )
                            }

                            TextButton(
                                onClick = onDefer,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("onboarding_wizard_defer_button")
                            ) {
                                Text(
                                    text = "Fazer depois",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = TextSoft2
                                )
                            }
                        }

                        LinearProgressIndicator(
                            progress = { animatedProgress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = OrangePrimary,
                            trackColor = Color(0xFFECECF1),
                            strokeCap = StrokeCap.Round
                        )
                    }
                }

                // Step Content
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text(
                        text = currentStep.title,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = TextPrimary,
                        modifier = Modifier.testTag("onboarding_step_title")
                    )
                    Text(
                        text = currentStep.subtitle,
                        fontSize = 14.5.sp,
                        lineHeight = 20.sp,
                        color = TextSoft
                    )

                    when (currentStep) {
                        OnboardingStepId.SERVICES -> {
                            ServicesSetupStep(
                                services = services,
                                currencyFormatter = currencyFormatter,
                                hasBusinessAccess = hasBusinessAccess,
                                onAddOrEditService = onAddOrEditService,
                                onOpenBusinessUpgrade = onOpenBusinessUpgrade
                            )
                        }
                        OnboardingStepId.PROFESSIONALS -> {
                            ProfessionalsSetupStep(
                                professionals = professionals,
                                onAddOrEditProfessional = onAddOrEditProfessional
                            )
                        }
                        OnboardingStepId.BUSINESS_INFO -> {
                            BusinessInfoSetupStep(
                                settings = settings,
                                hasBusinessAccess = hasBusinessAccess,
                                onEditBusinessInfo = onOpenBusinessProfileEditor,
                                onOpenBusinessUpgrade = onOpenBusinessUpgrade
                            )
                        }
                        OnboardingStepId.BOOKING_LINK -> {
                            BookingLinkSetupStep(
                                settings = settings,
                                onOpenBookingLinkConfigurator = onOpenBookingLinkConfigurator
                            )
                        }
                        OnboardingStepId.FINISH -> {
                            FinishSetupStep(
                                hasBusinessAccess = hasBusinessAccess,
                                settings = settings,
                                services = services,
                                professionals = professionals,
                                onJumpToStep = { stepId ->
                                    val idx = safeSteps.indexOf(stepId)
                                    if (idx >= 0) onStepChange(idx)
                                },
                                onOpenBusinessUpgrade = onOpenBusinessUpgrade
                            )
                        }
                    }
                }

                // Bottom Action Bar
                Surface(
                    color = Color.White,
                    shadowElevation = 6.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (safeIndex > 0) {
                            OutlinedButton(
                                onClick = { onStepChange(safeIndex - 1) },
                                modifier = Modifier
                                    .weight(0.42f)
                                    .heightIn(min = 50.dp)
                                    .testTag("onboarding_back_button"),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, AppBorder)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = null,
                                    tint = TextPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Voltar", color = TextPrimary, fontWeight = FontWeight.Bold)
                            }
                        }

                        val isLastStep = safeIndex == safeSteps.lastIndex
                        Button(
                            onClick = {
                                if (isLastStep) onComplete() else onStepChange(safeIndex + 1)
                            },
                            modifier = Modifier
                                .weight(if (safeIndex > 0) 0.58f else 1f)
                                .heightIn(min = 52.dp)
                                .testTag(
                                    if (isLastStep) "onboarding_complete_button"
                                    else "onboarding_next_button"
                                ),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = OrangePrimary)
                        ) {
                            Text(
                                text = if (isLastStep) "Concluir configuração" else "Próximo passo",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = if (isLastStep) Icons.Default.Check else Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ServicesSetupStep(
    services: List<ServiceItem>,
    currencyFormatter: NumberFormat,
    hasBusinessAccess: Boolean,
    onAddOrEditService: (ServiceItem?) -> Unit,
    onOpenBusinessUpgrade: (String) -> Unit
) {
    if (services.isEmpty()) {
        EmptyWizardStateCard(
            icon = Icons.Default.ContentCut,
            title = "Nenhum serviço cadastrado ainda",
            description = "Comece adicionando seus atendimentos reais com preço e duração. Eles ficarão disponíveis na sua agenda.",
            buttonText = "Cadastrar primeiro serviço",
            buttonTag = "onboarding_add_first_service_button",
            onClick = { onAddOrEditService(null) }
        )
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            services.forEach { service ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onAddOrEditService(service) },
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, AppBorder)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = service.name,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${service.durationMinutes} min • ${currencyFormatter.format(service.price)}",
                                fontSize = 13.sp,
                                color = TextSoft
                            )
                        }
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "Editar serviço ${service.name}",
                            tint = OrangeDeep,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            OutlinedButton(
                onClick = { onAddOrEditService(null) },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .testTag("onboarding_add_more_service_button"),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.2.dp, OrangePrimary)
            ) {
                Icon(Icons.Default.Add, contentDescription = null, tint = OrangeDeep, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Adicionar outro serviço", color = OrangeDeep, fontWeight = FontWeight.Bold)
            }
        }
    }

    if (!hasBusinessAccess) {
        BusinessTeaserBanner(
            title = "Agendamento online e equipe no Plano Business",
            description = "No Plano Individual você gerencia seus serviços, agenda, clientes e financeiro. Para liberar link público e equipe, conheça o Plano Business.",
            onUpgradeClick = { onOpenBusinessUpgrade("Agendamento por Link") }
        )
    }
}

@Composable
private fun ProfessionalsSetupStep(
    professionals: List<Professional>,
    onAddOrEditProfessional: (Professional?) -> Unit
) {
    if (professionals.isEmpty()) {
        EmptyWizardStateCard(
            icon = Icons.Default.Groups,
            title = "Nenhum profissional na equipe ainda",
            description = "Cadastre os profissionais do seu estabelecimento, comissões e e-mail de acesso (opcional). Se você atende sozinho, pode avançar normalmente.",
            buttonText = "Adicionar profissional",
            buttonTag = "onboarding_add_first_professional_button",
            onClick = { onAddOrEditProfessional(null) }
        )
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            professionals.forEach { prof ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onAddOrEditProfessional(prof) },
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, AppBorder)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = prof.name,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val detail = buildString {
                                if (prof.specialty.isNotBlank()) append(prof.specialty).append(" • ")
                                append("Comissão ${prof.commissionPercent.toInt()}%")
                                if (prof.email.isNotBlank()) append(" • Login ativo")
                            }
                            Text(
                                text = detail,
                                fontSize = 12.5.sp,
                                color = TextSoft,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "Editar ${prof.name}",
                            tint = OrangeDeep,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            OutlinedButton(
                onClick = { onAddOrEditProfessional(null) },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .testTag("onboarding_add_more_professional_button"),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.2.dp, OrangePrimary)
            ) {
                Icon(Icons.Default.Add, contentDescription = null, tint = OrangeDeep, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Adicionar outro profissional", color = OrangeDeep, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun BusinessInfoSetupStep(
    settings: AppSettings,
    hasBusinessAccess: Boolean,
    onEditBusinessInfo: () -> Unit,
    onOpenBusinessUpgrade: (String) -> Unit
) {
    val customized = DashboardChecklistEngine.hasCustomizedBusinessInfo(settings)
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, if (customized) GreenSuccess.copy(alpha = 0.5f) else AppBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (customized) GreenSoft else OrangeSoft),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Storefront,
                        contentDescription = null,
                        tint = if (customized) GreenSuccess else OrangeDeep
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = settings.businessName.ifBlank { "Meu Negócio" },
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                    Text(
                        text = settings.businessSubtitle.ifBlank { "Sem frase de apresentação" },
                        fontSize = 13.sp,
                        color = TextSoft,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Button(
                onClick = onEditBusinessInfo,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .testTag("onboarding_edit_business_info_button"),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = OrangePrimary)
            ) {
                Icon(Icons.Default.Edit, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (customized) "Alterar nome, subtítulo ou logotipo" else "Personalizar estabelecimento",
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }

    if (!hasBusinessAccess) {
        BusinessTeaserBanner(
            title = "Quer atender com equipe e link próprio?",
            description = "Desbloqueie link público personalizado, horários online e login para funcionários no Plano Business.",
            onUpgradeClick = { onOpenBusinessUpgrade("Equipe e Comissões") }
        )
    }
}

@Composable
private fun BookingLinkSetupStep(
    settings: AppSettings,
    onOpenBookingLinkConfigurator: () -> Unit
) {
    val activeAndValid = settings.onlineBookingEnabled && BookingLinkUtils.isValidSlug(settings.bookingSlug)
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, if (activeAndValid) GreenSuccess.copy(alpha = 0.5f) else AppBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (activeAndValid) GreenSoft else OrangeSoft),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Link,
                        contentDescription = null,
                        tint = if (activeAndValid) GreenSuccess else OrangeDeep
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (activeAndValid) "Link público ativo" else "Link público ainda desativado",
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (activeAndValid) GreenSuccess else TextPrimary
                    )
                    Text(
                        text = if (activeAndValid) {
                            val summary = BookingLinkUtils.formatWeeklyScheduleSummary(
                                BookingLinkUtils.parseWorkingDays(settings.bookingWorkingDays),
                                settings.bookingStartHour,
                                settings.bookingEndHour,
                                settings.bookingDayHoursJson
                            )
                            "${BookingLinkUtils.buildBookingUrl(settings.bookingSlug, settings.bookingBaseUrl)} • $summary"
                        } else {
                            "Configure os dias, horário de abertura/fechamento e publique seu link."
                        },
                        fontSize = 12.5.sp,
                        color = TextSoft,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Button(
                onClick = onOpenBookingLinkConfigurator,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .testTag("onboarding_open_booking_link_button"),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = OrangePrimary)
            ) {
                Icon(Icons.Default.Link, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (activeAndValid) "Editar horários e link público" else "Configurar horários e link público",
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun FinishSetupStep(
    hasBusinessAccess: Boolean,
    settings: AppSettings,
    services: List<ServiceItem>,
    professionals: List<Professional>,
    onJumpToStep: (OnboardingStepId) -> Unit,
    onOpenBusinessUpgrade: (String) -> Unit
) {
    val checklist = DashboardChecklistEngine.compute(
        settings = settings,
        services = services,
        professionals = professionals,
        onlineBookingRequests = emptyList(),
        hasBusinessAccess = hasBusinessAccess
    )

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, AppBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Resumo da configuração",
                fontSize = 15.5.sp,
                fontWeight = FontWeight.ExtraBold,
                color = TextPrimary
            )

            checklist.items
                .filter { it.id != ChecklistItemId.SHARE_BOOKING_LINK }
                .forEach { item ->
                    val targetStep = when (item.id) {
                        ChecklistItemId.SERVICES -> OnboardingStepId.SERVICES
                        ChecklistItemId.PROFESSIONALS -> OnboardingStepId.PROFESSIONALS
                        ChecklistItemId.BOOKING_LINK_AND_HOURS -> OnboardingStepId.BOOKING_LINK
                        ChecklistItemId.BUSINESS_INFO -> OnboardingStepId.BUSINESS_INFO
                        ChecklistItemId.SHARE_BOOKING_LINK -> OnboardingStepId.BOOKING_LINK
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (item.completed) GreenSoft.copy(alpha = 0.55f) else Color(0xFFF6F6F8))
                            .clickable { onJumpToStep(targetStep) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (item.completed) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                            contentDescription = null,
                            tint = if (item.completed) GreenSuccess else TextSoft2,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.title,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary
                            )
                            Text(
                                text = item.description,
                                fontSize = 12.sp,
                                color = TextSoft
                            )
                        }
                    }
                }
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = OrangeSoft.copy(alpha = 0.7f)),
        border = BorderStroke(1.dp, OrangePrimary.copy(alpha = 0.3f))
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Default.RocketLaunch,
                contentDescription = null,
                tint = OrangeDeep,
                modifier = Modifier.size(22.dp)
            )
            Text(
                text = "Ao concluir, você verá um guia interativo rápido destacando os principais recursos do seu plano.",
                fontSize = 12.5.sp,
                lineHeight = 18.sp,
                color = TextPrimary,
                fontWeight = FontWeight.Medium
            )
        }
    }

    if (!hasBusinessAccess) {
        BusinessTeaserBanner(
            title = "Precisa de link público e equipe?",
            description = "Você pode evoluir para o Plano Business quando quiser sem perder nenhum dado nem refazer esta configuração.",
            onUpgradeClick = { onOpenBusinessUpgrade("Agendamento por Link") }
        )
    }
}

@Composable
private fun EmptyWizardStateCard(
    icon: ImageVector,
    title: String,
    description: String,
    buttonText: String,
    buttonTag: String,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, AppBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(OrangeSoft),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = OrangeDeep, modifier = Modifier.size(26.dp))
            }
            Text(
                text = title,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = TextPrimary
            )
            Text(
                text = description,
                fontSize = 13.sp,
                lineHeight = 19.sp,
                color = TextSoft
            )
            Button(
                onClick = onClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .testTag(buttonTag),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = OrangePrimary)
            ) {
                Icon(Icons.Default.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(buttonText, color = Color.White, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun BusinessTeaserBanner(
    title: String,
    description: String,
    onUpgradeClick: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFFEFF6FF)),
        border = BorderStroke(1.dp, Color(0xFFBFDBFE))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = "Plano Business",
                    tint = Color(0xFF1D4ED8),
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = title,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF1E3A8A)
                )
            }
            Text(
                text = description,
                fontSize = 12.sp,
                lineHeight = 17.sp,
                color = Color(0xFF1E40AF)
            )
            OutlinedButton(
                onClick = onUpgradeClick,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("onboarding_business_teaser_button"),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, Color(0xFF2563EB))
            ) {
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
