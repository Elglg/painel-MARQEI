package com.example.data.model

import kotlinx.serialization.Serializable

@Serializable
data class FullBackupData(
    val exportDate: Long = System.currentTimeMillis(),
    val version: Int = 1,
    val settings: AppSettings? = null,
    val clients: List<Client> = emptyList(),
    val services: List<ServiceItem> = emptyList(),
    val appointments: List<Appointment> = emptyList(),
    val blockedTimes: List<BlockedTime> = emptyList(),
    val products: List<Product> = emptyList(),
    val transactions: List<Transaction> = emptyList(),
    val onlineBookingRequests: List<OnlineBookingRequest> = emptyList(),
    val professionals: List<Professional> = emptyList()
)
