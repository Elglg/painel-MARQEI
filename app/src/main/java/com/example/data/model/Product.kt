package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
@Entity(tableName = "products", primaryKeys = ["ownerUid", "id"])
data class Product(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val qty: Int = 0,
    val minQty: Int = 1,
    val cost: Double = 0.0,
    val price: Double = 0.0,
    val ownerUid: String = "",
    val forSale: Boolean = false,
    val category: String = "",
    val description: String = "",
    val showInBooking: Boolean = true,
    val photoBase64: String = "",
    val updatedAt: Long = System.currentTimeMillis(),
    val promoEnabled: Boolean = false,
    val promoPrice: Double = 0.0,
    val advanceEnabled: Boolean = false,
    val advanceType: String = ADVANCE_TYPE_FIXED,
    val advanceValue: Double = 0.0
) {
    fun hasActivePromo(): Boolean {
        return promoEnabled &&
            promoPrice.isFinite() &&
            price.isFinite() &&
            promoPrice > 0.0 &&
            promoPrice < price
    }

    fun effectivePrice(): Double {
        val safeRegular = if (price.isFinite()) price.coerceAtLeast(0.0) else 0.0
        return if (hasActivePromo()) promoPrice.coerceAtLeast(0.0) else safeRegular
    }

    fun computeAdvanceDeposit(basePrice: Double = effectivePrice()): Double {
        if (!advanceEnabled) return 0.0
        val safeBase = if (basePrice.isFinite()) basePrice.coerceAtLeast(0.0) else 0.0
        val safeVal = if (advanceValue.isFinite()) advanceValue.coerceAtLeast(0.0) else 0.0
        if (safeBase <= 0.0 || safeVal <= 0.0) return 0.0
        val raw = if (advanceType.equals(ADVANCE_TYPE_PERCENT, ignoreCase = true)) {
            val pct = safeVal.coerceIn(0.0, 100.0)
            safeBase * (pct / 100.0)
        } else {
            safeVal.coerceAtMost(safeBase)
        }
        return kotlin.math.round(raw * 100.0) / 100.0
    }

    fun formatAdvanceLabel(): String {
        if (!advanceEnabled) return ""
        val deposit = computeAdvanceDeposit()
        if (deposit <= 0.0) return ""
        val formattedCurrency = String.format(java.util.Locale("pt", "BR"), "R$ %.2f", deposit)
        return if (advanceType.equals(ADVANCE_TYPE_PERCENT, ignoreCase = true)) {
            val pct = advanceValue.coerceIn(0.0, 100.0)
            val pctStr = if (pct % 1.0 == 0.0) "${pct.toInt()}%" else String.format(java.util.Locale("pt", "BR"), "%.1f%%", pct)
            "Sinal PIX: $pctStr ($formattedCurrency)"
        } else {
            "Sinal PIX: $formattedCurrency"
        }
    }

    companion object {
        const val ADVANCE_TYPE_FIXED = "fixed"
        const val ADVANCE_TYPE_PERCENT = "percent"
    }
}

