package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
@Entity(tableName = "transactions", primaryKeys = ["ownerUid", "id"])
data class Transaction(
    val id: String = UUID.randomUUID().toString(),
    val type: String, // "entrada" or "saida"
    val desc: String,
    val value: Double,
    val date: String, // YYYY-MM-DD
    val clientId: String? = null,
    val paymentMethod: String? = null, // "Pix", "Dinheiro", "Cartão"
    val appointmentId: String? = null,
    val auto: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val ownerUid: String = "",
    val clientNameSnapshot: String = ""
)
