package com.example.util

import com.example.data.model.Appointment
import com.example.data.model.Client
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

data class ClientProfileStats(
    val finalizedCount: Int,
    val totalSpent: Double,
    val averageTicket: Double,
    val lastVisitIsoDate: String?
)

object ClientVisitUtils {

    private val ISO_FORMATTER = DateTimeFormatter.ISO_LOCAL_DATE
    private val META_DISPLAY_FORMATTER = DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.forLanguageTag("pt-BR"))

    /**
     * Returns true iff [appointment] has been explicitly finalized (status == "concluido").
     * Pending, confirmed, scheduled, and cancelled appointments return false.
     */
    fun isFinalizedAppointment(appointment: Appointment): Boolean {
        return appointment.status.equals(Appointment.STATUS_COMPLETED, ignoreCase = true)
    }

    /**
     * Returns true iff [appointment] is scheduled for a future date relative to [referenceDate]
     * and has not been cancelled.
     */
    fun isFutureAppointment(
        appointment: Appointment,
        referenceDate: LocalDate = LocalDate.now()
    ): Boolean {
        if (appointment.status.equals(Appointment.STATUS_CANCELLED, ignoreCase = true)) {
            return false
        }
        val parsedDate = parseIsoDateOrNull(appointment.date) ?: return false
        return parsedDate.isAfter(referenceDate)
    }

    /**
     * Computes consistent client profile indicators strictly from finalized appointments
     * for [clientId], deduplicating by appointment id so edits/syncs never double-count
     * and multi-service appointments count exactly once.
     */
    fun calculateClientProfileStats(
        clientId: String,
        appointments: List<Appointment>,
        referenceDate: LocalDate = LocalDate.now()
    ): ClientProfileStats {
        if (clientId.isBlank()) {
            return ClientProfileStats(
                finalizedCount = 0,
                totalSpent = 0.0,
                averageTicket = 0.0,
                lastVisitIsoDate = null
            )
        }

        val clientAppts = appointments
            .asSequence()
            .filter { it.clientId == clientId }
            .distinctBy { it.id }
            .toList()

        val finalized = clientAppts.filter { isFinalizedAppointment(it) }
        val finalizedCount = finalized.size
        val totalSpent = finalized.sumOf { appt ->
            if (appt.value.isFinite()) appt.value.coerceAtLeast(0.0) else 0.0
        }
        val averageTicket = if (finalizedCount > 0) totalSpent / finalizedCount else 0.0
        val lastVisitIsoDate = calculateLastVisitDate(clientId, clientAppts, referenceDate)

        return ClientProfileStats(
            finalizedCount = finalizedCount,
            totalSpent = totalSpent,
            averageTicket = averageTicket,
            lastVisitIsoDate = lastVisitIsoDate
        )
    }

    /**
     * Automatically classifies a client from real finalized attendance history:
     * - 0 or 1 finalized attendances -> "novo"
     * - 2 or more finalized attendances -> "recorrente"
     * Pending, confirmed, scheduled, future unfinalized, and cancelled appointments are ignored,
     * and duplicate appointment IDs / multi-service appointments count at most once.
     */
    fun resolveClientClassificationType(
        clientId: String,
        appointments: List<Appointment>
    ): String {
        val finalizedCount = calculateClientProfileStats(clientId, appointments).finalizedCount
        return if (finalizedCount >= 2) Client.TYPE_RECURRING else Client.TYPE_NEW
    }

    /**
     * Resolves a client's classification TAG using live [appointments] when available,
     * or safely falls back to persisted [Client.type] when appointments are omitted.
     */
    fun resolveClientClassificationType(
        client: Client,
        appointments: List<Appointment>?
    ): String {
        if (appointments != null) {
            return resolveClientClassificationType(client.id, appointments)
        }
        return if (client.type.equals(Client.TYPE_RECURRING, ignoreCase = true)) {
            Client.TYPE_RECURRING
        } else {
            Client.TYPE_NEW
        }
    }

    /**
     * Computes the most recent finalized (status == "concluido") non-future appointment date
     * for [clientId] using existing appointment history.
     * Excludes future appointments, cancelled appointments, and pending/confirmed appointments.
     */
    fun calculateLastVisitDate(
        clientId: String,
        appointments: List<Appointment>,
        referenceDate: LocalDate = LocalDate.now()
    ): String? {
        if (clientId.isBlank()) return null
        return appointments
            .asSequence()
            .filter { it.clientId == clientId }
            .distinctBy { it.id }
            .filter { isFinalizedAppointment(it) }
            .mapNotNull { appt ->
                val parsedDate = parseIsoDateOrNull(appt.date) ?: return@mapNotNull null
                if (parsedDate.isAfter(referenceDate)) return@mapNotNull null
                Triple(appt.date.trim(), parsedDate, parseTimeMinutes(appt.time))
            }
            .maxWithOrNull(compareBy<Triple<String, LocalDate, Int>> { it.second }.thenBy { it.third })
            ?.first
    }

    /**
     * Resolves the client's registration date: uses explicit [Client.customSince] if valid,
     * otherwise converts [Client.createdAt] to the local ISO date without fabricating dates.
     */
    fun resolveClientSinceDate(
        client: Client?,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String? {
        if (client == null) return null
        val custom = client.customSince?.trim()?.takeIf { it.isNotEmpty() }
        if (custom != null) {
            return parseIsoDateOrNull(custom)?.format(ISO_FORMATTER) ?: custom
        }
        if (client.createdAt > 0L) {
            return try {
                Instant.ofEpochMilli(client.createdAt)
                    .atZone(zoneId)
                    .toLocalDate()
                    .format(ISO_FORMATTER)
            } catch (_: Exception) {
                null
            }
        }
        return null
    }

    /**
     * Formats an ISO YYYY-MM-DD date as e.g. "25 jul. 2026" matching MARQEI's visual style.
     */
    fun formatClientMetaDate(isoDate: String?): String {
        if (isoDate.isNullOrBlank()) return ""
        val parsed = parseIsoDateOrNull(isoDate) ?: return isoDate
        return parsed.format(META_DISPLAY_FORMATTER)
    }

    private fun parseIsoDateOrNull(isoDate: String?): LocalDate? {
        if (isoDate.isNullOrBlank()) return null
        return try {
            LocalDate.parse(isoDate.trim(), ISO_FORMATTER)
        } catch (_: Exception) {
            null
        }
    }

    private fun parseTimeMinutes(time: String?): Int {
        if (time.isNullOrBlank()) return 0
        val parts = time.trim().split(":")
        val h = parts.getOrNull(0)?.trim()?.toIntOrNull()?.coerceIn(0, 23) ?: 0
        val m = parts.getOrNull(1)?.trim()?.toIntOrNull()?.coerceIn(0, 59) ?: 0
        return h * 60 + m
    }
}
