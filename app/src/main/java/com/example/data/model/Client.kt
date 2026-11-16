package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
@Entity(tableName = "clients", primaryKeys = ["ownerUid", "id"])
data class Client(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val phone: String = "",
    val type: String = "novo", // "novo" or "recorrente"
    val notes: String = "",
    val customSince: String? = null, // YYYY-MM-DD
    val customLastVisit: String? = null, // YYYY-MM-DD
    val birthday: String? = null, // YYYY-MM-DD
    val createdAt: Long = System.currentTimeMillis(),
    val ownerUid: String = "",
    val archived: Boolean = false,
    val archivedAt: Long? = null,
    val updatedAt: Long = createdAt
) {
    companion object {
        const val TYPE_NEW = "novo"
        const val TYPE_RECURRING = "recorrente"
    }
}
