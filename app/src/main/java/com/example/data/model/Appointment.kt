package com.example.data.model

import androidx.room.Entity
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

@Serializable
data class AppointmentServiceEntry(
    val serviceId: String = "",
    val name: String = "",
    val price: Double = 0.0,
    val durationMinutes: Int = 30
)

@Serializable
@Entity(tableName = "appointments", primaryKeys = ["ownerUid", "id"])
data class Appointment(
    val id: String = UUID.randomUUID().toString(),
    val clientId: String,
    val service: String,
    val date: String, // YYYY-MM-DD
    val time: String, // HH:mm
    val duration: Int = 60, // in minutes
    val value: Double = 0.0,
    val paidValue: Double = 0.0,
    val status: String = "agendado", // "agendado", "concluido", "cancelado"
    val paymentStatus: String = "pendente", // "pendente", "parcial", "pago"
    val notes: String = "",
    val transId: String? = null,
    val paidAt: Long? = null,
    val recurringFrom: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val ownerUid: String = "",
    val servicesJson: String = "",
    val clientNameSnapshot: String = "",
    val updatedAt: Long = createdAt,
    val professionalId: String? = null,
    val professionalNameSnapshot: String = "",
    val commissionPercent: Double? = null
) {
    val durationMinutes: Int get() = duration
    val price: Double get() = value
    val serviceName: String get() = service
    val clientName: String get() = clientNameSnapshot

    /**
     * Resolves all associated services for this appointment.
     * Falls back seamlessly to a single entry for legacy single-service appointments.
     */
    fun resolvedServices(): List<AppointmentServiceEntry> {
        val decoded = decodeServices(servicesJson)
        if (decoded.isNotEmpty()) {
            return decoded
        }
        val trimmed = service.trim()
        if (trimmed.isNotEmpty()) {
            return listOf(
                AppointmentServiceEntry(
                    serviceId = "",
                    name = trimmed,
                    price = value,
                    durationMinutes = duration.coerceAtLeast(5)
                )
            )
        }
        return emptyList()
    }

    companion object {
        const val STATUS_SCHEDULED = "agendado"
        const val STATUS_COMPLETED = "concluido"
        const val STATUS_CANCELLED = "cancelado"

        private val servicesJsonCodec = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }

        fun encodeServices(entries: List<AppointmentServiceEntry>): String {
            val cleaned = entries.filter { it.name.isNotBlank() }
            if (cleaned.isEmpty()) return ""
            return try {
                servicesJsonCodec.encodeToString(cleaned)
            } catch (_: Throwable) {
                ""
            }
        }

        fun decodeServices(json: String): List<AppointmentServiceEntry> {
            if (json.isBlank()) return emptyList()
            return try {
                servicesJsonCodec.decodeFromString<List<AppointmentServiceEntry>>(json)
                    .filter { it.name.isNotBlank() }
            } catch (_: Throwable) {
                emptyList()
            }
        }

        fun joinServiceNames(entries: List<AppointmentServiceEntry>): String {
            return entries.mapNotNull { it.name.trim().takeIf(String::isNotEmpty) }
                .joinToString(" + ")
        }
    }
}
