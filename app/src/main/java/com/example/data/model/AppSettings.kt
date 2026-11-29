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
    val ownerUid: String = "",
    // Agendamento por link (opt-in, desativado por padrão)
    val onlineBookingEnabled: Boolean = false,
    val bookingSlug: String = "",
    val bookingWorkingDays: String = "1,2,3,4,5,6",
    val bookingStartHour: String = "08:00",
    val bookingEndHour: String = "19:00",
    val bookingSlotStepMinutes: Int = 30,
    val bookingMinAdvanceHours: Int = 2,
    val bookingMaxDaysAhead: Int = 30,
    val bookingBaseUrl: String = ""
) {
    val companyName: String get() = businessName
    val subtitle: String get() = businessSubtitle
    val businessStartHour: String get() = bookingStartHour
    val businessEndHour: String get() = bookingEndHour
    val workingDays: String get() = bookingWorkingDays

    companion object {
        const val DEFAULT_ID = 1
    }
}
