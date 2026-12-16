package com.example.util

import com.example.data.model.Appointment
import com.example.data.model.Client
import com.example.data.model.Professional
import com.example.data.model.Transaction
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

enum class FinancePeriodPreset(val id: String, val label: String) {
    TODAY("today", "Hoje"),
    LAST_7_DAYS("7d", "7 dias"),
    LAST_30_DAYS("30d", "30 dias"),
    THIS_MONTH("month", "Este mês"),
    ALL("all", "Tudo"),
    CUSTOM("custom", "Personalizado")
}

data class FinancePeriodSelection(
    val preset: FinancePeriodPreset = FinancePeriodPreset.THIS_MONTH,
    val customStartIso: String = "",
    val customEndIso: String = ""
)

data class PaymentMethodBreakdown(
    val method: String,
    val amount: Double,
    val count: Int,
    val shareRatio: Float
)

data class ProfessionalPerformanceStat(
    val professionalId: String,
    val professionalName: String,
    val colorHex: String,
    val isDeletedSnapshot: Boolean,
    val isUnassigned: Boolean,
    val finalizedCount: Int,
    val uniqueClientsServed: Int,
    val grossRevenue: Double,
    val commissionDue: Double,
    val salonNet: Double,
    val shareRatio: Float,
    val photoBase64: String = ""
)

data class FinancePeriodAnalytics(
    val periodDescription: String,
    val entradas: Double,
    val saidas: Double,
    val saldoLiquido: Double,
    val aReceber: Double,
    val openAccountsCount: Int,
    val uniqueClientsServed: Int,
    val completedCount: Int,
    val scheduledCount: Int,
    val cancelledCount: Int,
    val cancelledLostValue: Double,
    val totalNonCancelledCount: Int,
    val completionRatePercent: Int,
    val completedGrossRevenue: Double,
    val ticketMedio: Double,
    val filteredTransactions: List<Transaction>,
    val paymentMethods: List<PaymentMethodBreakdown>,
    val professionalStats: List<ProfessionalPerformanceStat>,
    val teamTotalGross: Double,
    val teamTotalCommission: Double,
    val teamTotalSalonNet: Double
)

object FinanceAnalyticsUtils {

    private val ISO_FORMATTER: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE
    private val BR_DATE_FORMATTER: DateTimeFormatter =
        DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.forLanguageTag("pt-BR"))
    private val MONTH_YEAR_FORMATTER: DateTimeFormatter =
        DateTimeFormatter.ofPattern("MMMM 'de' yyyy", Locale.forLanguageTag("pt-BR"))

    fun sanitizeMoney(value: Double): Double {
        return if (value.isFinite()) value.coerceAtLeast(0.0) else 0.0
    }

    fun parseIsoDateOrNull(isoDate: String?): LocalDate? {
        if (isoDate.isNullOrBlank()) return null
        return try {
            LocalDate.parse(isoDate.trim(), ISO_FORMATTER)
        } catch (_: Throwable) {
            null
        }
    }

    fun isDateInPeriod(
        isoDate: String?,
        selection: FinancePeriodSelection,
        referenceDate: LocalDate = LocalDate.now()
    ): Boolean {
        if (selection.preset == FinancePeriodPreset.ALL) return true
        val parsed = parseIsoDateOrNull(isoDate) ?: return false
        return when (selection.preset) {
            FinancePeriodPreset.TODAY -> parsed == referenceDate
            FinancePeriodPreset.LAST_7_DAYS -> {
                val start = referenceDate.minusDays(6)
                !parsed.isBefore(start) && !parsed.isAfter(referenceDate)
            }
            FinancePeriodPreset.LAST_30_DAYS -> {
                val start = referenceDate.minusDays(29)
                !parsed.isBefore(start) && !parsed.isAfter(referenceDate)
            }
            FinancePeriodPreset.THIS_MONTH -> {
                parsed.year == referenceDate.year && parsed.monthValue == referenceDate.monthValue
            }
            FinancePeriodPreset.CUSTOM -> {
                val startRaw = parseIsoDateOrNull(selection.customStartIso)
                val endRaw = parseIsoDateOrNull(selection.customEndIso)
                when {
                    startRaw != null && endRaw != null -> {
                        val (minDate, maxDate) = if (startRaw.isAfter(endRaw)) {
                            endRaw to startRaw
                        } else {
                            startRaw to endRaw
                        }
                        !parsed.isBefore(minDate) && !parsed.isAfter(maxDate)
                    }
                    startRaw != null -> !parsed.isBefore(startRaw)
                    endRaw != null -> !parsed.isAfter(endRaw)
                    else -> true
                }
            }
            FinancePeriodPreset.ALL -> true
        }
    }

    fun describePeriod(
        selection: FinancePeriodSelection,
        referenceDate: LocalDate = LocalDate.now()
    ): String {
        return when (selection.preset) {
            FinancePeriodPreset.TODAY -> "Hoje · ${referenceDate.format(BR_DATE_FORMATTER)}"
            FinancePeriodPreset.LAST_7_DAYS -> {
                val start = referenceDate.minusDays(6)
                "${start.format(BR_DATE_FORMATTER)} a ${referenceDate.format(BR_DATE_FORMATTER)}"
            }
            FinancePeriodPreset.LAST_30_DAYS -> {
                val start = referenceDate.minusDays(29)
                "${start.format(BR_DATE_FORMATTER)} a ${referenceDate.format(BR_DATE_FORMATTER)}"
            }
            FinancePeriodPreset.THIS_MONTH -> {
                val formatted = referenceDate.format(MONTH_YEAR_FORMATTER)
                formatted.replaceFirstChar { it.titlecase(Locale.forLanguageTag("pt-BR")) }
            }
            FinancePeriodPreset.ALL -> "Todo o histórico"
            FinancePeriodPreset.CUSTOM -> {
                val start = parseIsoDateOrNull(selection.customStartIso)
                val end = parseIsoDateOrNull(selection.customEndIso)
                when {
                    start != null && end != null -> {
                        val (minDate, maxDate) = if (start.isAfter(end)) end to start else start to end
                        "${minDate.format(BR_DATE_FORMATTER)} a ${maxDate.format(BR_DATE_FORMATTER)}"
                    }
                    start != null -> "A partir de ${start.format(BR_DATE_FORMATTER)}"
                    end != null -> "Até ${end.format(BR_DATE_FORMATTER)}"
                    else -> "Período personalizado"
                }
            }
        }
    }

    fun normalizePaymentMethod(rawMethod: String?): String {
        val cleaned = rawMethod?.trim().orEmpty()
        if (cleaned.isEmpty()) return "Não informado"
        return when (cleaned.lowercase(Locale.ROOT)) {
            "pix" -> "Pix"
            "dinheiro", "cash", "especie", "espécie" -> "Dinheiro"
            "cartao", "cartão", "credito", "crédito", "debito", "débito", "card" -> "Cartão"
            else -> cleaned
        }
    }

    fun resolveClientIdentityKey(appointment: Appointment): String {
        val id = appointment.clientId.trim()
        if (id.isNotEmpty()) return "id:$id"
        val snapshot = appointment.clientNameSnapshot.trim().lowercase(Locale.ROOT)
        if (snapshot.isNotEmpty()) return "name:$snapshot"
        return "appt:${appointment.id}"
    }

    fun computeAnalytics(
        transactions: List<Transaction>,
        appointments: List<Appointment>,
        professionals: List<Professional>,
        selection: FinancePeriodSelection = FinancePeriodSelection(),
        referenceDate: LocalDate = LocalDate.now()
    ): FinancePeriodAnalytics {
        val uniqueTx = transactions.distinctBy { it.id }
        val uniqueAppts = appointments.distinctBy { it.id }

        val periodTx = uniqueTx
            .filter { isDateInPeriod(it.date, selection, referenceDate) }
            .sortedWith(compareByDescending<Transaction> { it.date }.thenByDescending { it.createdAt })

        val entradasTx = periodTx.filter { it.type == "entrada" }
        val saidasTx = periodTx.filter { it.type == "saida" }

        val entradas = entradasTx.sumOf { sanitizeMoney(it.value) }
        val saidas = saidasTx.sumOf { sanitizeMoney(it.value) }
        val saldoLiquido = entradas - saidas

        val periodAppts = uniqueAppts.filter { isDateInPeriod(it.date, selection, referenceDate) }

        val openAccounts = periodAppts.filter { appt ->
            !appt.status.equals(Appointment.STATUS_CANCELLED, ignoreCase = true) &&
                sanitizeMoney(appt.value) > 0.0 &&
                (sanitizeMoney(appt.value) - sanitizeMoney(appt.paidValue)) > 0.009
        }
        val aReceber = openAccounts.sumOf {
            (sanitizeMoney(it.value) - sanitizeMoney(it.paidValue)).coerceAtLeast(0.0)
        }

        val completedAppts = periodAppts.filter { ClientVisitUtils.isFinalizedAppointment(it) }
        val scheduledCount = periodAppts.count {
            it.status.equals(Appointment.STATUS_SCHEDULED, ignoreCase = true)
        }
        val cancelledAppts = periodAppts.filter {
            it.status.equals(Appointment.STATUS_CANCELLED, ignoreCase = true)
        }
        val cancelledCount = cancelledAppts.size
        val cancelledLostValue = cancelledAppts.sumOf { sanitizeMoney(it.value) }

        val completedCount = completedAppts.size
        val totalNonCancelledCount = completedCount + scheduledCount
        val completionRatePercent = if (totalNonCancelledCount > 0) {
            ((completedCount.toDouble() / totalNonCancelledCount.toDouble()) * 100.0).roundToInt()
                .coerceIn(0, 100)
        } else {
            0
        }

        val uniqueClientsServed = completedAppts
            .map { resolveClientIdentityKey(it) }
            .toSet()
            .size

        val completedGrossRevenue = completedAppts.sumOf { sanitizeMoney(it.value) }
        val ticketMedio = if (completedCount > 0) completedGrossRevenue / completedCount else 0.0

        val paymentMethods = summarizePaymentMethods(entradasTx, entradas)
        val professionalStats = summarizeProfessionalPerformance(
            completedAppointments = completedAppts,
            professionals = professionals,
            includeUnassignedIfTeamPresent = true
        )

        val teamTotalGross = professionalStats.sumOf { it.grossRevenue }
        val teamTotalCommission = professionalStats.sumOf { it.commissionDue }
        val teamTotalSalonNet = professionalStats.sumOf { it.salonNet }

        return FinancePeriodAnalytics(
            periodDescription = describePeriod(selection, referenceDate),
            entradas = entradas,
            saidas = saidas,
            saldoLiquido = saldoLiquido,
            aReceber = aReceber,
            openAccountsCount = openAccounts.size,
            uniqueClientsServed = uniqueClientsServed,
            completedCount = completedCount,
            scheduledCount = scheduledCount,
            cancelledCount = cancelledCount,
            cancelledLostValue = cancelledLostValue,
            totalNonCancelledCount = totalNonCancelledCount,
            completionRatePercent = completionRatePercent,
            completedGrossRevenue = completedGrossRevenue,
            ticketMedio = ticketMedio,
            filteredTransactions = periodTx,
            paymentMethods = paymentMethods,
            professionalStats = professionalStats,
            teamTotalGross = teamTotalGross,
            teamTotalCommission = teamTotalCommission,
            teamTotalSalonNet = teamTotalSalonNet
        )
    }

    private fun summarizePaymentMethods(
        entradasTx: List<Transaction>,
        totalEntrada: Double
    ): List<PaymentMethodBreakdown> {
        if (entradasTx.isEmpty()) return emptyList()
        data class Acc(var amount: Double = 0.0, var count: Int = 0)
        val map = linkedMapOf<String, Acc>()
        for (tx in entradasTx) {
            val label = normalizePaymentMethod(tx.paymentMethod)
            val acc = map.getOrPut(label) { Acc() }
            acc.amount += sanitizeMoney(tx.value)
            acc.count += 1
        }
        return map.entries
            .map { (method, acc) ->
                val ratio = if (totalEntrada > 0.0) {
                    (acc.amount / totalEntrada).toFloat().coerceIn(0f, 1f)
                } else {
                    0f
                }
                PaymentMethodBreakdown(
                    method = method,
                    amount = acc.amount,
                    count = acc.count,
                    shareRatio = ratio
                )
            }
            .sortedByDescending { it.amount }
    }

    fun summarizeProfessionalPerformance(
        completedAppointments: List<Appointment>,
        professionals: List<Professional>,
        includeUnassignedIfTeamPresent: Boolean = true
    ): List<ProfessionalPerformanceStat> {
        if (completedAppointments.isEmpty()) return emptyList()
        val profById = professionals.associateBy { it.id }

        val hasAssigned = completedAppointments.any {
            !it.professionalId.isNullOrBlank() || it.professionalNameSnapshot.isNotBlank()
        }
        if (!hasAssigned && professionals.isEmpty()) return emptyList()

        data class Acc(
            val id: String,
            val name: String,
            val colorHex: String,
            val photoBase64: String,
            val isDeleted: Boolean,
            val isUnassigned: Boolean,
            var count: Int = 0,
            val clientKeys: MutableSet<String> = mutableSetOf(),
            var gross: Double = 0.0,
            var commission: Double = 0.0
        )

        val buckets = linkedMapOf<String, Acc>()

        for (appt in completedAppointments) {
            val profId = appt.professionalId?.trim().orEmpty()
            val snapshotName = appt.professionalNameSnapshot.trim()
            val isUnassigned = profId.isEmpty() && snapshotName.isEmpty()

            if (isUnassigned && !includeUnassignedIfTeamPresent) continue
            if (isUnassigned && !hasAssigned && professionals.isEmpty()) continue

            val prof = if (profId.isNotEmpty()) profById[profId] else null
            val bucketKey = when {
                isUnassigned -> "__unassigned__"
                profId.isNotEmpty() -> profId
                else -> "snapshot:$snapshotName"
            }
            val resolvedName = when {
                isUnassigned -> "Sem profissional vinculado"
                !prof?.name.isNullOrBlank() -> prof!!.name
                snapshotName.isNotEmpty() -> snapshotName
                else -> "Profissional"
            }
            val resolvedColor = when {
                isUnassigned -> "#64748B"
                !prof?.colorHex.isNullOrBlank() -> prof!!.colorHex
                else -> "#64748B"
            }

            val acc = buckets.getOrPut(bucketKey) {
                Acc(
                    id = if (isUnassigned) "unassigned" else profId.ifEmpty { bucketKey },
                    name = resolvedName,
                    colorHex = resolvedColor,
                    photoBase64 = if (isUnassigned) "" else prof?.photoBase64.orEmpty(),
                    isDeleted = !isUnassigned && prof == null,
                    isUnassigned = isUnassigned
                )
            }

            val gross = sanitizeMoney(appt.value)
            val commission = if (isUnassigned) {
                0.0
            } else {
                BusinessStatsUtils.calculateCommissionAmount(appt, prof)
            }
            acc.count += 1
            acc.clientKeys.add(resolveClientIdentityKey(appt))
            acc.gross += gross
            acc.commission += commission
        }

        val totalGrossAll = buckets.values.sumOf { it.gross }

        return buckets.values
            .map { acc ->
                val ratio = if (totalGrossAll > 0.0) {
                    (acc.gross / totalGrossAll).toFloat().coerceIn(0f, 1f)
                } else {
                    0f
                }
                ProfessionalPerformanceStat(
                    professionalId = acc.id,
                    professionalName = acc.name,
                    colorHex = acc.colorHex,
                    isDeletedSnapshot = acc.isDeleted,
                    isUnassigned = acc.isUnassigned,
                    finalizedCount = acc.count,
                    uniqueClientsServed = acc.clientKeys.size,
                    grossRevenue = acc.gross,
                    commissionDue = acc.commission,
                    salonNet = (acc.gross - acc.commission).coerceAtLeast(0.0),
                    shareRatio = ratio,
                    photoBase64 = acc.photoBase64
                )
            }
            .sortedWith(compareBy<ProfessionalPerformanceStat> { it.isUnassigned }.thenByDescending { it.grossRevenue })
    }

    fun formatBrl(value: Double): String {
        val format = NumberFormat.getCurrencyInstance(Locale.forLanguageTag("pt-BR"))
        return format.format(if (value.isFinite()) value else 0.0)
    }

    fun sanitizeCsvCell(raw: String): String {
        val normalized = raw.replace("\r\n", " ").replace("\n", " ").replace("\r", " ").trim()
        val safe = if (normalized.isNotEmpty() && normalized[0] in charArrayOf('=', '+', '-', '@', '\t')) {
            "'$normalized"
        } else {
            normalized
        }
        val escaped = safe.replace("\"", "\"\"")
        return "\"$escaped\""
    }

    fun buildFinancialCsvReport(
        analytics: FinancePeriodAnalytics,
        clients: List<Client>,
        isBusinessPlan: Boolean,
        includeBom: Boolean = true
    ): String {
        val clientById = clients.associateBy { it.id }
        val sb = StringBuilder()
        if (includeBom) sb.append('\uFEFF')

        fun row(vararg cells: String) {
            sb.append(cells.joinToString(";") { sanitizeCsvCell(it) }).append("\r\n")
        }

        row("RELATÓRIO FINANCEIRO MARQEI", analytics.periodDescription)
        row("Indicador", "Valor")
        row("Entradas", formatBrl(analytics.entradas))
        row("Saídas", formatBrl(analytics.saidas))
        row("Resultado Líquido", formatBrl(analytics.saldoLiquido))
        row("A Receber", formatBrl(analytics.aReceber))
        row("Clientes Atendidos", analytics.uniqueClientsServed.toString())
        row("Atendimentos Concluídos", analytics.completedCount.toString())
        row("Atendimentos Agendados", analytics.scheduledCount.toString())
        row("Cancelados", analytics.cancelledCount.toString())
        row("Ticket Médio", formatBrl(analytics.ticketMedio))

        if (isBusinessPlan && analytics.professionalStats.isNotEmpty()) {
            sb.append("\r\n")
            row("FATURAMENTO POR PROFISSIONAL")
            row("Profissional", "Clientes Atendidos", "Atendimentos", "Trouxe (Bruto)", "Participação %", "Comissão", "Líquido Salão")
            analytics.professionalStats.forEach { stat ->
                row(
                    stat.professionalName,
                    stat.uniqueClientsServed.toString(),
                    stat.finalizedCount.toString(),
                    formatBrl(stat.grossRevenue),
                    "${(stat.shareRatio * 100f).roundToInt()}%",
                    formatBrl(stat.commissionDue),
                    formatBrl(stat.salonNet)
                )
            }
        }

        if (analytics.paymentMethods.isNotEmpty()) {
            sb.append("\r\n")
            row("FORMAS DE PAGAMENTO (ENTRADAS)")
            row("Forma", "Lançamentos", "Total", "Participação %")
            analytics.paymentMethods.forEach { pm ->
                row(
                    pm.method,
                    pm.count.toString(),
                    formatBrl(pm.amount),
                    "${(pm.shareRatio * 100f).roundToInt()}%"
                )
            }
        }

        sb.append("\r\n")
        row("LANÇAMENTOS DO PERÍODO")
        row("Data", "Tipo", "Descrição", "Cliente", "Pagamento", "Valor")
        analytics.filteredTransactions.forEach { tx ->
            val clientName = tx.clientId?.let { clientById[it]?.name }?.takeIf { it.isNotBlank() }
                ?: tx.clientNameSnapshot.ifBlank { "Sem cliente vinculado" }
            val signedValue = if (tx.type == "entrada") sanitizeMoney(tx.value) else -sanitizeMoney(tx.value)
            row(
                DateUtils.formatIsoToBr(tx.date).ifBlank { tx.date },
                if (tx.type == "entrada") "Entrada" else "Saída",
                tx.desc,
                clientName,
                normalizePaymentMethod(tx.paymentMethod),
                formatBrl(signedValue)
            )
        }

        return sb.toString()
    }

    fun buildFinancialShareSummary(
        analytics: FinancePeriodAnalytics,
        isBusinessPlan: Boolean
    ): String {
        val sb = StringBuilder()
        sb.append("Resumo Financeiro — ${analytics.periodDescription}\n")
        sb.append("Entradas: ${formatBrl(analytics.entradas)}\n")
        sb.append("Saídas: ${formatBrl(analytics.saidas)}\n")
        sb.append("Saldo líquido: ${formatBrl(analytics.saldoLiquido)}\n")
        if (analytics.aReceber > 0.0) {
            sb.append("A receber: ${formatBrl(analytics.aReceber)} (${analytics.openAccountsCount} em aberto)\n")
        }
        sb.append("\nAtendimentos:\n")
        sb.append("• Clientes atendidos: ${analytics.uniqueClientsServed}\n")
        sb.append("• Concluídos: ${analytics.completedCount}")
        if (analytics.totalNonCancelledCount > 0) {
            sb.append(" de ${analytics.totalNonCancelledCount} (${analytics.completionRatePercent}%)")
        }
        sb.append("\n")
        sb.append("• Ticket médio: ${formatBrl(analytics.ticketMedio)}\n")
        if (analytics.cancelledCount > 0) {
            sb.append("• Cancelados: ${analytics.cancelledCount} (${formatBrl(analytics.cancelledLostValue)})\n")
        }

        if (isBusinessPlan && analytics.professionalStats.isNotEmpty()) {
            sb.append("\nQuanto cada profissional trouxe:\n")
            analytics.professionalStats.forEach { stat ->
                val pct = (stat.shareRatio * 100f).roundToInt()
                sb.append(
                    "• ${stat.professionalName}: ${formatBrl(stat.grossRevenue)} ($pct%) · " +
                        "${stat.uniqueClientsServed} clientes / ${stat.finalizedCount} atend. · " +
                        "Comissão ${formatBrl(stat.commissionDue)} · Salão ${formatBrl(stat.salonNet)}\n"
                )
            }
        }

        if (analytics.paymentMethods.isNotEmpty()) {
            sb.append("\nFormas de pagamento:\n")
            analytics.paymentMethods.forEach { pm ->
                sb.append("• ${pm.method}: ${formatBrl(pm.amount)} (${pm.count}x)\n")
            }
        }
        return sb.toString().trimEnd()
    }
}
