package com.example.util

import androidx.compose.ui.graphics.Color
import com.example.data.model.Appointment
import com.example.data.model.Professional
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

data class ProfessionalCommissionSummary(
    val professionalId: String,
    val professionalName: String,
    val colorHex: String,
    val isDeletedSnapshot: Boolean,
    val finalizedCount: Int,
    val grossRevenue: Double,
    val commissionDue: Double,
    val salonNet: Double
)

object BusinessStatsUtils {

    val PALETTE_HEX = listOf(
        "#FF6B00",
        "#0284C7",
        "#059669",
        "#7C3AED",
        "#DB2777",
        "#D97706",
        "#0D9488",
        "#4F46E5"
    )

    fun parseColorSafe(hex: String?, fallback: Color = Color(0xFFFF6B00)): Color {
        if (hex.isNullOrBlank()) return fallback
        val normalized = hex.trim().removePrefix("#")
        return try {
            val argb = when (normalized.length) {
                6 -> 0xFF000000L or normalized.toLong(16)
                8 -> normalized.toLong(16)
                else -> return fallback
            }
            Color(argb.toInt())
        } catch (_: Throwable) {
            fallback
        }
    }

    /**
     * Resolves commission percentage giving priority to explicit per-appointment override,
     * falling back to the professional's default commissionPercent.
     */
    fun effectiveCommissionPercent(
        appointment: Appointment,
        professional: Professional?
    ): Double {
        val raw = appointment.commissionPercent ?: professional?.commissionPercent ?: 0.0
        if (!raw.isFinite()) return 0.0
        return raw.coerceIn(0.0, 100.0)
    }

    fun calculateCommissionAmount(
        appointment: Appointment,
        professional: Professional?
    ): Double {
        val servicesGross = appointment.servicesOnlyValue()
        val gross = if (servicesGross.isFinite()) servicesGross.coerceAtLeast(0.0) else 0.0
        val pct = effectiveCommissionPercent(appointment, professional)
        return (gross * pct) / 100.0
    }

    /**
     * Aggregates revenue, commissions owed, and salon net ONLY over finalized ("concluido")
     * appointments, optionally filtered to the current calendar month ("month") or all history ("all").
     */
    fun summarizeByProfessional(
        appointments: List<Appointment>,
        professionals: List<Professional>,
        periodFilter: String = "month", // "month" or "all"
        referenceYearMonth: YearMonth = YearMonth.now()
    ): List<ProfessionalCommissionSummary> {
        val profById = professionals.associateBy { it.id }
        val monthPrefix = referenceYearMonth.format(DateTimeFormatter.ofPattern("yyyy-MM", Locale.US))

        val finalized = appointments
            .asSequence()
            .distinctBy { it.id }
            .filter { ClientVisitUtils.isFinalizedAppointment(it) }
            .filter { appt ->
                if (periodFilter == "month") appt.date.startsWith(monthPrefix) else true
            }
            .filter { appt ->
                !appt.professionalId.isNullOrBlank() || appt.professionalNameSnapshot.isNotBlank()
            }
            .toList()

        if (finalized.isEmpty()) return emptyList()

        data class Accumulator(
            val id: String,
            var name: String,
            var colorHex: String,
            var isDeleted: Boolean,
            var count: Int = 0,
            var gross: Double = 0.0,
            var commission: Double = 0.0
        )

        val buckets = linkedMapOf<String, Accumulator>()

        for (appt in finalized) {
            val profId = appt.professionalId?.trim().orEmpty()
            val prof = if (profId.isNotEmpty()) profById[profId] else null
            val bucketKey = profId.ifEmpty { "snapshot:${appt.professionalNameSnapshot.trim()}" }
            val resolvedName = prof?.name?.takeIf { it.isNotBlank() }
                ?: appt.professionalNameSnapshot.takeIf { it.isNotBlank() }
                ?: "Profissional"
            val resolvedColor = prof?.colorHex?.takeIf { it.isNotBlank() } ?: "#64748B"

            val acc = buckets.getOrPut(bucketKey) {
                Accumulator(
                    id = profId.ifEmpty { bucketKey },
                    name = resolvedName,
                    colorHex = resolvedColor,
                    isDeleted = prof == null
                )
            }
            val gross = if (appt.value.isFinite()) appt.value.coerceAtLeast(0.0) else 0.0
            val commission = calculateCommissionAmount(appt, prof)
            acc.count += 1
            acc.gross += gross
            acc.commission += commission
        }

        return buckets.values
            .map { acc ->
                ProfessionalCommissionSummary(
                    professionalId = acc.id,
                    professionalName = acc.name,
                    colorHex = acc.colorHex,
                    isDeletedSnapshot = acc.isDeleted,
                    finalizedCount = acc.count,
                    grossRevenue = acc.gross,
                    commissionDue = acc.commission,
                    salonNet = (acc.gross - acc.commission).coerceAtLeast(0.0)
                )
            }
            .sortedByDescending { it.grossRevenue }
    }
}
