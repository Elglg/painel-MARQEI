package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Serializable
@Entity(tableName = "app_settings", primaryKeys = ["ownerUid", "id"])
data class AppSettings(
    val id: Int = 1,
    val businessName: String = "Meu Negócio",
    val businessSubtitle: String = "Você está no seu painel de clientes",
    val notificationsEnabled: Boolean = true,
    val reminderMinutesBefore: Int = 30, // Antecedência em minutos para lembrete
    // Opções da tela de notificações do usuário:
    val notifyCancelledAppointments: Boolean = true, // Agendamento cancelado
    val notifyClientBirthday: Boolean = true,        // Cliente aniversariante
    val notifyClientArrived: Boolean = true,         // Cliente chegou
    val notifyNewClient: Boolean = true,             // Cliente novo
    val notifyOnlineBookingRequest: Boolean = true,  // Solicitação de agendamento online
    val notifyUpcomingReminder: Boolean = true,      // Lembrete de agendamento próximo
    val businessLogoBase64: String = "",             // Logotipo / foto otimizada em Base64
    val updatedAt: Long = 0L,
    val ownerUid: String = ""
) {
    val companyName: String get() = businessName
    val subtitle: String get() = businessSubtitle
    val businessStartHour: String get() = "08:00"
    val businessEndHour: String get() = "19:00"
    val workingDays: String get() = "1,2,3,4,5,6"

    companion object {
        const val DEFAULT_ID = 1
    }
}
