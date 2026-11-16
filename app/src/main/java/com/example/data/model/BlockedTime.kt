package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
@Entity(tableName = "blocked_times", primaryKeys = ["ownerUid", "id"])
data class BlockedTime(
    val id: String = UUID.randomUUID().toString(),
    val date: String, // YYYY-MM-DD
    val startTime: String, // HH:mm
    val endTime: String, // HH:mm
    val reason: String = "Horário bloqueado",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val ownerUid: String = ""
) {
    // Backwards-compatibility accessors
    val start: String get() = startTime
    val end: String get() = endTime
}
