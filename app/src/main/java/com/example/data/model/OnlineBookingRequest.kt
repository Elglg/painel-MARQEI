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
    val autoConfirmed: Boolean = false,
    val requestType: String = TYPE_SERVICE_BOOKING, // "service_booking" | "product_order"
    val productsJson: String = "",
    val productsTotal: Double = 0.0,
    val stockDeducted: Boolean = false,
    val advanceAmount: Double = 0.0,
    val pixMode: String = "",
    val pixStatus: String = "",
    val pixPaidAmount: Double = 0.0,
    val mpPaymentId: String? = null,
    val pixPaidAt: Long? = null
) {
    val isPending: Boolean
        get() = status.equals(STATUS_PENDING, ignoreCase = true)

    val isApproved: Boolean
        get() = status.equals(STATUS_APPROVED, ignoreCase = true)

    val isRejected: Boolean
        get() = status.equals(STATUS_REJECTED, ignoreCase = true)

    val isProductOrder: Boolean
        get() = requestType.equals(TYPE_PRODUCT_ORDER, ignoreCase = true)

    val hasAdvanceDeposit: Boolean
        get() = advanceAmount.isFinite() && advanceAmount > 0.0

    val isPixPaid: Boolean
        get() = pixStatus.equals(PIX_STATUS_PAID, ignoreCase = true)

    val isAwaitingPix: Boolean
        get() = hasAdvanceDeposit && !isPixPaid &&
            (pixStatus.isBlank() || pixStatus.equals(PIX_STATUS_AWAITING, ignoreCase = true))

    fun resolvedServices(): List<AppointmentServiceEntry> {
        if (isProductOrder) return emptyList()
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

    fun resolvedProducts(): List<AppointmentProductEntry> = Appointment.decodeProducts(productsJson)

    fun effectiveProductsTotal(): Double {
        val decoded = resolvedProducts()
        return if (decoded.isNotEmpty()) {
            decoded.sumOf { it.lineTotal }
        } else {
            productsTotal.coerceAtLeast(0.0)
        }
    }

    fun totalAmount(): Double {
        val servicesPart = if (isProductOrder) 0.0 else servicePrice.coerceAtLeast(0.0)
        return servicesPart + effectiveProductsTotal()
    }

    companion object {
        const val STATUS_PENDING = "pendente"
        const val STATUS_APPROVED = "aprovado"
        const val STATUS_REJECTED = "recusado"
        const val SOURCE_WEB_LINK = "web_link"
        const val TYPE_SERVICE_BOOKING = "service_booking"
        const val TYPE_PRODUCT_ORDER = "product_order"
        const val PIX_STATUS_AWAITING = "awaiting_payment"
        const val PIX_STATUS_PAID = "paid"
        const val PIX_MODE_MANUAL = "manual"
        const val PIX_MODE_MERCADOPAGO = "mercadopago"
    }
}

