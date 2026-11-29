package com.example.data.model

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.ceil

/**
 * Representa a assinatura e o status de acesso do usuário no app.
 *
 * Status possíveis:
 * - "trial": Período de demonstração gratuita (7 dias)
 * - "active": Assinatura ativa (paga via Pix)
 * - "expired": Período de demonstração expirado
 * - "suspended": Acesso cancelado/bloqueado pelo administrador (sem excluir dados!)
 */
data class UserSubscription(
    val userId: String = "",
    val userEmail: String = "",
    val userName: String = "",
    val status: String = "trial",
    val trialStartDate: Long = System.currentTimeMillis(),
    val trialEndDate: Long = System.currentTimeMillis() + (7L * 24 * 60 * 60 * 1000), // 7 dias
    val validUntil: Long = 0L, // 0 = vitalício quando ativo, ou timestamp em ms
    val planType: String = "trial", // "trial", "mensal", "anual", "vitalicio", "business_mensal", "business_anual", "business_vitalicio"
    val paymentReported: Boolean = false,
    val paymentReportedAt: Long = 0L,
    val notes: String = "",
    val updatedAt: Long = System.currentTimeMillis()
) {
    /**
     * Verifica se o usuário tem permissão para acessar os recursos do app.
     * Os administradores sempre têm acesso liberado.
     */
    fun isAccessAllowed(isAdmin: Boolean = false): Boolean {
        if (isAdmin) return true

        val now = System.currentTimeMillis()
        return when (status.lowercase(Locale.ROOT)) {
            "active" -> {
                // Se validUntil for 0 ou menor, é vitalício; senão checa a data de validade
                validUntil <= 0L || now <= validUntil
            }
            "trial" -> {
                now <= trialEndDate
            }
            "suspended", "blocked" -> false
            "expired" -> false
            else -> false
        }
    }

    fun isBusinessPlan(): Boolean {
        return planType.trim().lowercase(Locale.ROOT).startsWith("business")
    }

    /**
     * Recursos do Plano Business (Agendamento por Link, Solicitações Online, Equipe & Comissões)
     * ficam restritos a contas Business ativas (ou Admin). Contas individuais e trial padrão não acessam.
     */
    fun hasBusinessAccess(isAdmin: Boolean = false): Boolean {
        if (isAdmin) return true
        return isActive() && isBusinessPlan()
    }

    fun formattedPlanName(): String {
        return when (planType.trim().lowercase(Locale.ROOT)) {
            "business_mensal" -> "Business Mensal"
            "business_anual" -> "Business Anual"
            "business_vitalicio" -> "Business Vitalício"
            "mensal" -> "Individual Mensal"
            "anual" -> "Individual Anual"
            "vitalicio" -> "Individual Vitalício"
            "trial" -> "Teste Grátis"
            else -> planType.ifBlank { "Individual" }
        }
    }

    /**
     * Retorna a quantidade de dias restantes de teste grátis (0 se expirado).
     */
    fun remainingTrialDays(): Int {
        val diff = trialEndDate - System.currentTimeMillis()
        if (diff <= 0) return 0
        return ceil(diff.toDouble() / (24 * 60 * 60 * 1000)).toInt()
    }

    /**
     * Retorna a quantidade de dias restantes de assinatura ativa.
     * Retorna 9999 se for vitalício.
     */
    fun remainingActiveDays(): Int {
        if (validUntil <= 0L) return 9999
        val diff = validUntil - System.currentTimeMillis()
        if (diff <= 0) return 0
        return ceil(diff.toDouble() / (24 * 60 * 60 * 1000)).toInt()
    }

    fun isTrialActive(): Boolean = status == "trial" && System.currentTimeMillis() <= trialEndDate

    fun isExpired(): Boolean = (status == "trial" && System.currentTimeMillis() > trialEndDate) || status == "expired"

    fun isSuspended(): Boolean = status == "suspended" || status == "blocked"

    fun isActive(): Boolean = status == "active" && (validUntil <= 0L || System.currentTimeMillis() <= validUntil)

    fun formattedExpiration(): String {
        val targetDate = if (status == "active") {
            if (validUntil <= 0L) return "Vitalício (Sem vencimento)"
            validUntil
        } else {
            trialEndDate
        }
        val sdf = SimpleDateFormat("dd/MM/yyyy", Locale("pt", "BR"))
        return sdf.format(Date(targetDate))
    }
}

/**
 * Configurações globais de pagamento via Pix definidas pelo proprietário do app.
 */
data class PixConfig(
    val pixKey: String = "becca2julia@gmail.com",
    val pixKeyType: String = "E-mail", // "E-mail", "Telefone", "CPF", "CNPJ", "Chave Aleatória"
    val beneficiaryName: String = "MARQEI",
    val beneficiaryCity: String = "SAO PAULO",
    val monthlyPrice: Double = 29.90,
    val yearlyPrice: Double = 197.00,
    val businessMonthlyPrice: Double = 49.90,
    val businessYearlyPrice: Double = 397.00,
    val supportWhatsApp: String = "5511999999999",
    val trialDays: Int = 7,
    val instructions: String = "Após fazer a transferência Pix pelo app do seu banco, envie o comprovante no WhatsApp para ativação rápida do seu acesso.",
    val updatedAt: Long = System.currentTimeMillis()
)
