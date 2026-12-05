package com.example.data.model

import androidx.room.Entity
import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
@Entity(tableName = "professionals", primaryKeys = ["ownerUid", "id"])
data class Professional(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val specialty: String = "",
    val phone: String = "",
    val email: String = "",
    val colorHex: String = "#FF6B00",
    val commissionPercent: Double = 0.0,
    val active: Boolean = true,
    val availableOnline: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = createdAt,
    val ownerUid: String = "",
    val photoBase64: String = ""
)
