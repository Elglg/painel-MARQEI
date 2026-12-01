package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.firestore.IgnoreExtraProperties
import kotlinx.serialization.Serializable

@Keep
@IgnoreExtraProperties
@Serializable
data class StaffWorkspaceLink(
    val ownerUid: String = "",
    val professionalId: String = "",
    val professionalName: String = "",
    val businessName: String = "",
    val staffEmail: String = "",
    val colorHex: String = "#FF6B00",
    val commissionPercent: Double = 0.0,
    val active: Boolean = true,
    val updatedAt: Long = System.currentTimeMillis()
) {
    val docId: String
        get() = if (ownerUid.isNotBlank() && professionalId.isNotBlank()) {
            "${ownerUid}__${professionalId}"
        } else {
            ""
        }
}
