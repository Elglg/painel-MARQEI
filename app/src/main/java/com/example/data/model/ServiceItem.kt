package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
@Entity(tableName = "services", primaryKeys = ["ownerUid", "id"])
data class ServiceItem(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val price: Double = 0.0,
    val durationMinutes: Int = 30,
    val ownerUid: String = "",
    val description: String = "",
    val category: String = "",
    val photoBase64: String = ""
) {
    val createdAt: Long get() = 0L
    val updatedAt: Long get() = 0L
}
