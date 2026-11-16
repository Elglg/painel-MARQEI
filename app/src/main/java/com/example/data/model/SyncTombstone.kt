package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Serializable
@Entity(tableName = "sync_tombstones", primaryKeys = ["ownerUid", "entityId"])
data class SyncTombstone(
    val entityId: String,
    val entityType: String,
    val deletedAt: Long = System.currentTimeMillis(),
    val ownerUid: String = ""
)
