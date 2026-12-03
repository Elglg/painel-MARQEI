package com.example.ui.onboarding

import com.example.data.model.AppSettings
import com.example.data.model.OnlineBookingRequest
import com.example.data.model.Professional
import com.example.data.model.ServiceItem
import com.example.ui.AppTab
import com.example.util.BookingLinkUtils

/**
 * Etapas do Onboarding Inteligente.
 * IMPORTANTE: Plano Individual não possui configuração de horários, equipe ou link público.
 */
enum class OnboardingStepId(
    val title: String,
    val subtitle: String
) {
    SERVICES(
        title = "Seus Serviços",
        subtitle = "Cadastre os atendimentos que você oferece para agilizar seus agendamentos."
    ),
    PROFESSIONALS(
        title = "Sua Equipe",
        subtitle = "Adicione profissionais adicionais e configure comissões e login individual."
    ),
    BOOKING_LINK(
        title = "Link Público e Horários",
        subtitle = "Configure seus horários de atendimento e ative o link público para seus clientes."
    ),
    BUSINESS_INFO(
        title = "Seu Estabelecimento",
        subtitle = "Personalize o nome e a apresentação do seu espaço no MARQEI."
    ),
    FINISH(
        title = "Tudo Pronto!",
        subtitle = "Confira o resumo da configuração real do seu espaço e comece a usar."
    );

    companion object {
        fun stepsForPlan(hasBusinessAccess: Boolean): List<OnboardingStepId> {
            return if (hasBusinessAccess) {
                listOf(SERVICES, PROFESSIONALS, BUSINESS_INFO, BOOKING_LINK, FINISH)
            } else {
                listOf(SERVICES, BUSINESS_INFO, FINISH)
            }
        }
    }
}

enum class ChecklistItemId {
    SERVICES,
    PROFESSIONALS,
    BOOKING_LINK_AND_HOURS,
    BUSINESS_INFO,
    SHARE_BOOKING_LINK
}

data class DashboardChecklistItem(
    val id: ChecklistItemId,
    val title: String,
    val description: String,
    val actionLabel: String,
    val completed: Boolean
)

data class DashboardChecklistState(
    val hasBusinessAccess: Boolean = false,
    val items: List<DashboardChecklistItem> = emptyList(),
    val completedCount: Int = 0,
    val totalCount: Int = 0,
    val allCompleted: Boolean = false,
    val dismissed: Boolean = false
)

object DashboardChecklistEngine {
    fun hasCustomizedBusinessInfo(settings: AppSettings): Boolean {
        val cleanName = settings.businessName.trim()
        val cleanSubtitle = settings.businessSubtitle.trim()
        return (cleanName.isNotEmpty() && !cleanName.equals("Meu Negócio", ignoreCase = true)) ||
            (cleanSubtitle.isNotEmpty() && cleanSubtitle != "Você está no seu painel de clientes") ||
            settings.businessLogoBase64.isNotBlank()
    }

    fun compute(
        settings: AppSettings,
        services: List<ServiceItem>,
        professionals: List<Professional>,
        onlineBookingRequests: List<OnlineBookingRequest>,
        hasBusinessAccess: Boolean
    ): DashboardChecklistState {
        val hasServices = services.isNotEmpty()
        val hasBusinessInfo = hasCustomizedBusinessInfo(settings)

        val items = if (hasBusinessAccess) {
            val hasProfessionals = professionals.isNotEmpty()
            val hasBookingConfigured = settings.onlineBookingEnabled && BookingLinkUtils.isValidSlug(settings.bookingSlug)
            val hasSharedLink = settings.bookingLinkShared || onlineBookingRequests.isNotEmpty()
            listOf(
                DashboardChecklistItem(
                    id = ChecklistItemId.SERVICES,
                    title = "Cadastrar serviços",
                    description = if (hasServices) {
                        "${services.size} serviço(s) cadastrado(s)"
                    } else {
                        "Adicione ao menos 1 serviço com valor e duração"
                    },
                    actionLabel = if (hasServices) "Gerenciar" else "Cadastrar",
                    completed = hasServices
                ),
                DashboardChecklistItem(
                    id = ChecklistItemId.PROFESSIONALS,
                    title = "Adicionar profissionais",
                    description = if (hasProfessionals) {
                        "${professionals.size} profissional(is) na equipe"
                    } else {
                        "Cadastre os membros da equipe e defina comissões"
                    },
                    actionLabel = if (hasProfessionals) "Equipe" else "Adicionar",
                    completed = hasProfessionals
                ),
                DashboardChecklistItem(
                    id = ChecklistItemId.BOOKING_LINK_AND_HOURS,
                    title = "Configurar horários e link público",
                    description = if (hasBookingConfigured) {
                        "Horários definidos e link /?p=${settings.bookingSlug} ativo"
                    } else {
                        "Defina os dias/horários e ative seu link público"
                    },
                    actionLabel = if (hasBookingConfigured) "Editar" else "Configurar",
                    completed = hasBookingConfigured
                ),
                DashboardChecklistItem(
                    id = ChecklistItemId.BUSINESS_INFO,
                    title = "Concluir informações do estabelecimento",
                    description = if (hasBusinessInfo) {
                        settings.businessName.trim().ifBlank { "Estabelecimento configurado" }
                    } else {
                        "Personalize o nome e a logo do seu estabelecimento"
                    },
                    actionLabel = if (hasBusinessInfo) "Editar" else "Personalizar",
                    completed = hasBusinessInfo
                ),
                DashboardChecklistItem(
                    id = ChecklistItemId.SHARE_BOOKING_LINK,
                    title = "Compartilhar link de agendamento",
                    description = if (hasSharedLink) {
                        "Link compartilhado com seus clientes"
                    } else {
                        "Copie ou envie seu link pelo WhatsApp"
                    },
                    actionLabel = if (hasSharedLink) "Enviar de novo" else "Compartilhar",
                    completed = hasSharedLink
                )
            )
        } else {
            // Plano Individual (inclui período de teste grátis): apenas Serviços e Informações do estabelecimento
            listOf(
                DashboardChecklistItem(
                    id = ChecklistItemId.SERVICES,
                    title = "Cadastrar serviços",
                    description = if (hasServices) {
                        "${services.size} serviço(s) cadastrado(s)"
                    } else {
                        "Adicione os serviços que você atende"
                    },
                    actionLabel = if (hasServices) "Gerenciar" else "Cadastrar",
                    completed = hasServices
                ),
                DashboardChecklistItem(
                    id = ChecklistItemId.BUSINESS_INFO,
                    title = "Concluir informações do estabelecimento",
                    description = if (hasBusinessInfo) {
                        settings.businessName.trim().ifBlank { "Estabelecimento configurado" }
                    } else {
                        "Personalize o nome e o perfil do seu espaço"
                    },
                    actionLabel = if (hasBusinessInfo) "Editar" else "Personalizar",
                    completed = hasBusinessInfo
                )
            )
        }

        val completedCount = items.count { it.completed }
        return DashboardChecklistState(
            hasBusinessAccess = hasBusinessAccess,
            items = items,
            completedCount = completedCount,
            totalCount = items.size,
            allCompleted = items.isNotEmpty() && completedCount == items.size,
            dismissed = settings.checklistDismissed
        )
    }
}

enum class TourTargetId {
    HOME_SUMMARY,
    CHECKLIST_CARD,
    NAV_AGENDA,
    QUICK_ADD_FAB,
    NAV_FINANCEIRO,
    NAV_CLIENTES,
    TOPBAR_SERVICES_OR_BUSINESS,
    TOPBAR_HELP
}

data class TourStepSpec(
    val id: String,
    val targetId: TourTargetId,
    val requiredTab: AppTab,
    val title: String,
    val description: String,
    val businessBadge: String? = null
)

object ProductTourEngine {
    fun stepsForPlan(
        hasBusinessAccess: Boolean,
        isChecklistVisible: Boolean
    ): List<TourStepSpec> {
        val list = mutableListOf<TourStepSpec>()
        list += TourStepSpec(
            id = "home_summary",
            targetId = TourTargetId.HOME_SUMMARY,
            requiredTab = AppTab.HOME,
            title = "Visão Geral do seu Espaço",
            description = "Aqui você acompanha faturamento, atendimentos do período e pendências reais em tempo real."
        )
        if (isChecklistVisible) {
            list += TourStepSpec(
                id = "checklist_card",
                targetId = TourTargetId.CHECKLIST_CARD,
                requiredTab = AppTab.HOME,
                title = "Checklist Inteligente",
                description = if (hasBusinessAccess) {
                    "Ele marca cada etapa automaticamente conforme serviços, equipe e link público são salvos no banco."
                } else {
                    "Ele acompanha seu progresso real conforme seus serviços e dados do estabelecimento são cadastrados."
                }
            )
        }
        list += TourStepSpec(
            id = "quick_add",
            targetId = TourTargetId.QUICK_ADD_FAB,
            requiredTab = AppTab.HOME,
            title = "Acesso Rápido (+)",
            description = if (hasBusinessAccess) {
                "Toque aqui a qualquer momento para criar agendamentos, gerenciar equipe ou abrir o link público."
            } else {
                "Toque aqui para criar novos agendamentos, clientes, lançamentos ou editar seus serviços."
            }
        )
        list += TourStepSpec(
            id = "agenda",
            targetId = TourTargetId.NAV_AGENDA,
            requiredTab = AppTab.AGENDA,
            title = "Agenda Inteligente",
            description = "Visualize horários do dia, confirme atendimentos e evite conflitos de horário facilmente."
        )
        list += TourStepSpec(
            id = "financeiro",
            targetId = TourTargetId.NAV_FINANCEIRO,
            requiredTab = AppTab.FINANCEIRO,
            title = "Controle Financeiro",
            description = if (hasBusinessAccess) {
                "Acompanhe entradas, despesas, saldo líquido e o repasse automático de comissões da sua equipe."
            } else {
                "Registre entradas, despesas e acompanhe seu faturamento real com clareza."
            }
        )
        list += TourStepSpec(
            id = "clientes",
            targetId = TourTargetId.NAV_CLIENTES,
            requiredTab = AppTab.CLIENTES,
            title = "Carteira de Clientes",
            description = "Consulte histórico de atendimentos, aniversariantes e contato direto pelo WhatsApp."
        )
        if (hasBusinessAccess) {
            list += TourStepSpec(
                id = "business_link",
                targetId = TourTargetId.TOPBAR_SERVICES_OR_BUSINESS,
                requiredTab = AppTab.HOME,
                title = "Recursos Business Liberados",
                description = "Use os atalhos do topo e o botão (+) para gerenciar sua equipe e compartilhar o link de agendamento.",
                businessBadge = "BUSINESS ATIVO"
            )
        }
        list += TourStepSpec(
            id = "help_center",
            targetId = TourTargetId.TOPBAR_HELP,
            requiredTab = AppTab.HOME,
            title = "Central de Ajuda e Guia",
            description = "Sempre que quiser rever este guia ou tirar dúvidas do seu plano, toque no ícone de ajuda no topo."
        )
        return list
    }
}
