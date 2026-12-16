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
    val updatedAt: Long = System.currentTimeMillis()
)

