package com.example.data.model

import androidx.room.Entity
import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
@Entity(tableName = "online_booking_requests", primaryKeys = ["ownerUid", "id"])
data class OnlineBookingRequest(
    val id: String = UUID.randomUUID().toString(),
    val slug: String = "",
    val ownerUid: String = "",
    val clientName: String = "",
    val clientPhone: String = "",
    val serviceId: String = "",
    val serviceName: String = "",
    val servicePrice: Double = 0.0,
    val durationMinutes: Int = 30,
    val date: String = "", // YYYY-MM-DD
    val time: String = "", // HH:mm
    val notes: String = "",
    val status: String = STATUS_PENDING, // "pendente", "aprovado", "recusado"
    val appointmentId: String? = null,
    val clientId: String? = null,
    val rejectionReason: String? = null,
    val source: String = SOURCE_WEB_LINK,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = createdAt,
    val professionalId: String? = null,
    val professionalName: String = "",
    val servicesJson: String = "",
    val autoConfirmed: Boolean = false
) {
    val isPending: Boolean
        get() = status.equals(STATUS_PENDING, ignoreCase = true)

    val isApproved: Boolean
        get() = status.equals(STATUS_APPROVED, ignoreCase = true)

    val isRejected: Boolean
        get() = status.equals(STATUS_REJECTED, ignoreCase = true)

    fun resolvedServices(): List<AppointmentServiceEntry> {
        val decoded = Appointment.decodeServices(servicesJson)
        if (decoded.isNotEmpty()) {
            return decoded
        }
        val trimmed = serviceName.trim()
        if (trimmed.isNotEmpty()) {
            return listOf(
                AppointmentServiceEntry(
                    serviceId = serviceId.trim(),
                    name = trimmed,
                    price = servicePrice.coerceAtLeast(0.0),
                    durationMinutes = durationMinutes.coerceIn(5, 720)
                )
            )
        }
        return emptyList()
    }

    companion object {
        const val STATUS_PENDING = "pendente"
        const val STATUS_APPROVED = "aprovado"
        const val STATUS_REJECTED = "recusado"
        const val SOURCE_WEB_LINK = "web_link"
    }
}
