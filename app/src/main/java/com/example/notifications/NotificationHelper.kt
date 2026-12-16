package com.example.notifications

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.local.AppDao
import com.example.data.local.AppDatabase
import com.example.data.model.Appointment
import com.example.data.model.Client
import com.google.firebase.auth.FirebaseAuth
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

data class ReminderTestResult(
    val success: Boolean,
    val hasUpcomingAppointment: Boolean,
    val message: String,
    val appointmentId: String? = null,
    val reminderTimeFormatted: String? = null,
    val triggerEpochMillis: Long? = null
)

object NotificationHelper {

    // Unique channel ID to ensure notification sound and high priority are registered cleanly
    const val CHANNEL_ID = "appointments_reminder_channel_v4"
    const val CHANNEL_NAME = "Lembretes e Avisos de Agendamentos"
    const val ACTION_APPOINTMENT_REMINDER = "com.example.ACTION_APPOINTMENT_REMINDER"

    const val EXTRA_APPT_ID = "extra_appt_id"
    const val EXTRA_APPT_DATE = "extra_appt_date"
    const val EXTRA_CLIENT_NAME = "extra_client_name"
    const val EXTRA_CLIENT_PHONE = "extra_client_phone"
    const val EXTRA_SERVICE_NAME = "extra_service_name"
    const val EXTRA_APPT_TIME = "extra_appt_time"
    const val EXTRA_MINUTES_BEFORE = "extra_minutes_before"
    const val EXTRA_USER_UID = "extra_user_uid"
    const val EXTRA_REMINDER_TRIGGER_AT = "extra_reminder_trigger_at"
    const val EXTRA_IS_TEST = "extra_is_test"
    const val EXTRA_OPEN_ONLINE_BOOKING_REQUESTS = "target_online_booking_requests"

    private const val PREF_DISPATCH_LEDGER = "marqei_reminder_dispatch_ledger"
    private const val PREF_ONLINE_REQUEST_LEDGER = "marqei_online_booking_notify_ledger"
    private val DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE
    private val TIME_FORMATTER_FLEX: DateTimeFormatter = DateTimeFormatter.ofPattern("H:mm")
    private val TIME_DISPLAY_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
    private val DATE_DISPLAY_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM")

    fun canPostNotifications(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun canScheduleExactAlarms(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false
        return try {
            alarmManager.canScheduleExactAlarms()
        } catch (_: Throwable) {
            false
        }
    }

    fun playAudibleSound(context: Context) {
        try {
            val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            val ringtone = RingtoneManager.getRingtone(context.applicationContext, soundUri)
            ringtone?.play()
        } catch (_: Throwable) {
        }
    }

    fun createNotificationChannel(context: Context) {
        try {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            val audioAttributes = AudioAttributes.Builder()
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .build()

            val channel = NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Notificações com som antes dos horários de agendamentos dos clientes"
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 350, 200, 350)
                setSound(soundUri, audioAttributes)
                setShowBadge(true)
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
            }
            manager.createNotificationChannel(channel)
        } catch (_: Throwable) {
        }
    }

    fun parseTimeFlexible(rawTime: String): LocalTime? {
        val trimmed = rawTime.trim()
        if (trimmed.isEmpty()) return null
        return try {
            LocalTime.parse(trimmed, TIME_FORMATTER_FLEX)
        } catch (_: Throwable) {
            try {
                LocalTime.parse(trimmed)
            } catch (_: Throwable) {
                null
            }
        }
    }

    fun parseAppointmentDateTime(appointment: Appointment): LocalDateTime? {
        return try {
            val date = LocalDate.parse(appointment.date.trim(), DATE_FORMATTER)
            val time = parseTimeFlexible(appointment.time) ?: return null
            LocalDateTime.of(date, time)
        } catch (_: Throwable) {
            null
        }
    }

    fun isEligibleForReminder(appointment: Appointment): Boolean {
        val status = appointment.status.trim()
        if (status.equals(Appointment.STATUS_CANCELLED, ignoreCase = true)) return false
        if (status.equals(Appointment.STATUS_COMPLETED, ignoreCase = true)) return false
        return parseAppointmentDateTime(appointment) != null
    }

    fun computeReminderTriggerEpochMillis(
        appointment: Appointment,
        minutesBefore: Int = 30,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long? {
        val apptDateTime = parseAppointmentDateTime(appointment) ?: return null
        val triggerDateTime = apptDateTime.minusMinutes(minutesBefore.coerceAtLeast(0).toLong())
        return triggerDateTime.atZone(zoneId).toInstant().toEpochMilli()
    }

    fun findNextEligibleUpcomingAppointment(
        appointments: List<Appointment>,
        now: LocalDateTime = LocalDateTime.now()
    ): Appointment? {
        return appointments
            .distinctBy { it.id }
            .asSequence()
            .mapNotNull { appt ->
                if (!isEligibleForReminder(appt)) return@mapNotNull null
                val dt = parseAppointmentDateTime(appt) ?: return@mapNotNull null
                if (!dt.isAfter(now)) return@mapNotNull null
                appt to dt
            }
            .sortedBy { it.second }
            .map { it.first }
            .firstOrNull()
    }

    private fun normalizeUidScope(userId: String?): String {
        return userId?.trim()?.takeIf { it.isNotEmpty() } ?: "local"
    }

    fun buildReminderIntent(
        context: Context,
        appointmentId: String,
        userId: String?
    ): Intent {
        val uidScope = normalizeUidScope(userId)
        return Intent(context, AppointmentNotificationReceiver::class.java).apply {
            action = ACTION_APPOINTMENT_REMINDER
            data = Uri.parse("marqei://reminder/$uidScope/$appointmentId")
        }
    }

    fun buildReminderRequestCode(appointmentId: String, userId: String?): Int {
        return "${normalizeUidScope(userId)}:$appointmentId".hashCode()
    }

    private fun dispatchLedgerKey(
        uid: String,
        appointmentId: String,
        date: String,
        time: String,
        minutesBefore: Int
    ): String {
        return "${normalizeUidScope(uid)}|$appointmentId|$date|$time|$minutesBefore"
    }

    fun hasReminderDispatched(
        context: Context,
        uid: String,
        appointmentId: String,
        date: String,
        time: String,
        minutesBefore: Int
    ): Boolean {
        return try {
            val prefs = context.applicationContext.getSharedPreferences(PREF_DISPATCH_LEDGER, Context.MODE_PRIVATE)
            prefs.getBoolean(dispatchLedgerKey(uid, appointmentId, date, time, minutesBefore), false)
        } catch (_: Throwable) {
            false
        }
    }

    fun markReminderDispatched(
        context: Context,
        uid: String,
        appointmentId: String,
        date: String,
        time: String,
        minutesBefore: Int
    ) {
        try {
            val prefs = context.applicationContext.getSharedPreferences(PREF_DISPATCH_LEDGER, Context.MODE_PRIVATE)
            prefs.edit().putBoolean(dispatchLedgerKey(uid, appointmentId, date, time, minutesBefore), true).apply()
        } catch (_: Throwable) {
        }
    }

    fun scheduleAppointmentReminder(
        context: Context,
        appointment: Appointment,
        clientName: String,
        clientPhone: String,
        minutesBefore: Int = 30,
        userId: String? = null,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        val resolvedUid = userId?.takeIf { it.isNotBlank() }
            ?: appointment.ownerUid.takeIf { it.isNotBlank() }

        // Always cancel any stale alarm for this appointment before evaluating/re-scheduling
        cancelAppointmentReminder(context, appointment.id, resolvedUid)

        if (!isEligibleForReminder(appointment)) {
            return false
        }

        return try {
            val triggerEpochMillis = computeReminderTriggerEpochMillis(appointment, minutesBefore)
                ?: return false

            if (triggerEpochMillis <= nowMillis) {
                return false
            }

            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false

            val resolvedClientName = clientName.trim().ifBlank {
                appointment.clientNameSnapshot.trim().ifBlank { "Cliente" }
            }
            val resolvedServiceName = appointment.service.trim().ifBlank { "Atendimento" }

            val intent = buildReminderIntent(context, appointment.id, resolvedUid).apply {
                putExtra(EXTRA_APPT_ID, appointment.id)
                putExtra(EXTRA_APPT_DATE, appointment.date)
                putExtra(EXTRA_CLIENT_NAME, resolvedClientName)
                putExtra(EXTRA_CLIENT_PHONE, clientPhone)
                putExtra(EXTRA_SERVICE_NAME, resolvedServiceName)
                putExtra(EXTRA_APPT_TIME, appointment.time)
                putExtra(EXTRA_MINUTES_BEFORE, minutesBefore)
                putExtra(EXTRA_USER_UID, resolvedUid ?: "")
                putExtra(EXTRA_REMINDER_TRIGGER_AT, triggerEpochMillis)
                putExtra(EXTRA_IS_TEST, false)
            }

            val requestCode = buildReminderRequestCode(appointment.id, resolvedUid)
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (canScheduleExactAlarms(context)) {
                    alarmManager.setExactAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        triggerEpochMillis,
                        pendingIntent
                    )
                } else {
                    alarmManager.setAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        triggerEpochMillis,
                        pendingIntent
                    )
                }
            } else {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerEpochMillis,
                    pendingIntent
                )
            }
            true
        } catch (_: Throwable) {
            false
        }
    }

    fun cancelAppointmentReminder(
        context: Context,
        appointmentId: String,
        userId: String? = null
    ) {
        try {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return

            // Cancel scoped PendingIntent (for explicit uid or "local")
            val scopesToCancel = buildSet {
                add(normalizeUidScope(userId))
                if (userId != null) add("local")
            }
            for (scope in scopesToCancel) {
                val scopedIntent = buildReminderIntent(context, appointmentId, scope)
                val scopedPi = PendingIntent.getBroadcast(
                    context,
                    buildReminderRequestCode(appointmentId, scope),
                    scopedIntent,
                    PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
                )
                if (scopedPi != null) {
                    alarmManager.cancel(scopedPi)
                    scopedPi.cancel()
                }
            }

            // Also cancel legacy unscoped PendingIntent if one was registered previously
            val legacyIntent = Intent(context, AppointmentNotificationReceiver::class.java)
            val legacyPi = PendingIntent.getBroadcast(
                context,
                appointmentId.hashCode(),
                legacyIntent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            if (legacyPi != null) {
                alarmManager.cancel(legacyPi)
                legacyPi.cancel()
            }
        } catch (_: Throwable) {
        }
    }

    suspend fun syncRemindersForUser(
        context: Context,
        dao: AppDao,
        userId: String,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        if (userId.isBlank()) return
        try {
            val settings = dao.getSettingsSync(userId)
            val remindersActive = (settings?.notificationsEnabled != false) &&
                (settings?.notifyUpcomingReminder != false)
            val minutesBefore = settings?.reminderMinutesBefore ?: 30

            val allAppointments = dao.getAllAppointmentsSync(userId).distinctBy { it.id }
            val clientsById = dao.getAllClientsSync(userId).associateBy { it.id }

            for (appt in allAppointments) {
                if (!remindersActive || !isEligibleForReminder(appt)) {
                    cancelAppointmentReminder(context, appt.id, userId)
                    continue
                }
                val client = clientsById[appt.clientId]
                val clientName = client?.name?.takeIf { it.isNotBlank() }
                    ?: appt.clientNameSnapshot.ifBlank { "Cliente" }
                val clientPhone = client?.phone ?: ""
                scheduleAppointmentReminder(
                    context = context,
                    appointment = appt,
                    clientName = clientName,
                    clientPhone = clientPhone,
                    minutesBefore = minutesBefore,
                    userId = userId,
                    nowMillis = nowMillis
                )
            }
        } catch (_: Throwable) {
        }
    }

    suspend fun cancelAllRemindersForUser(
        context: Context,
        dao: AppDao,
        userId: String
    ) {
        if (userId.isBlank()) return
        try {
            val allAppointments = dao.getAllAppointmentsSync(userId)
            for (appt in allAppointments) {
                cancelAppointmentReminder(context, appt.id, userId)
            }
        } catch (_: Throwable) {
        }
    }

    suspend fun processScheduledReminderBroadcast(
        context: Context,
        intent: Intent,
        daoOverride: AppDao? = null,
        activeUidOverride: String? = null
    ): Boolean {
        return try {
            val targetUid = intent.getStringExtra(EXTRA_USER_UID)?.trim().orEmpty()
            val currentUid = activeUidOverride ?: try {
                FirebaseAuth.getInstance().currentUser?.uid
            } catch (_: Throwable) {
                null
            }

            // Strict account isolation: only deliver if targetUid is present and matches active signed-in user
            if (targetUid.isEmpty() || currentUid != targetUid) {
                return false
            }

            val apptId = intent.getStringExtra(EXTRA_APPT_ID)?.trim().orEmpty()
            if (apptId.isEmpty()) return false

            val apptDateExtra = intent.getStringExtra(EXTRA_APPT_DATE)?.trim().orEmpty()
            val apptTimeExtra = intent.getStringExtra(EXTRA_APPT_TIME)?.trim().orEmpty()
            val minutesBefore = intent.getIntExtra(EXTRA_MINUTES_BEFORE, 30)
            val isTest = intent.getBooleanExtra(EXTRA_IS_TEST, false)
            val fallbackClientName = intent.getStringExtra(EXTRA_CLIENT_NAME) ?: "Cliente"
            val fallbackClientPhone = intent.getStringExtra(EXTRA_CLIENT_PHONE) ?: ""
            val fallbackServiceName = intent.getStringExtra(EXTRA_SERVICE_NAME) ?: "Atendimento"

            val dao = daoOverride ?: AppDatabase.getDatabase(context).appDao()
            val settings = dao.getSettingsSync(targetUid)
            if (!isTest && settings != null && (!settings.notificationsEnabled || !settings.notifyUpcomingReminder)) {
                return false
            }

            val appt = dao.getAppointmentById(apptId, targetUid) ?: return false
            if (!isEligibleForReminder(appt)) {
                return false
            }
            if (apptDateExtra.isNotEmpty() && appt.date != apptDateExtra) {
                return false
            }
            if (apptTimeExtra.isNotEmpty() && appt.time != apptTimeExtra) {
                return false
            }

            if (!isTest && hasReminderDispatched(context, targetUid, appt.id, appt.date, appt.time, minutesBefore)) {
                return false
            }

            val client = dao.getClientById(appt.clientId, targetUid)
            val resolvedClientName = client?.name?.takeIf { it.isNotBlank() }
                ?: appt.clientNameSnapshot.ifBlank { fallbackClientName }
            val resolvedClientPhone = client?.phone ?: fallbackClientPhone
            val resolvedServiceName = appt.service.ifBlank { fallbackServiceName }

            if (!isTest) {
                markReminderDispatched(context, targetUid, appt.id, appt.date, appt.time, minutesBefore)
            }

            createNotificationChannel(context)
            showNotification(
                context = context,
                appointmentId = appt.id,
                clientName = resolvedClientName,
                clientPhone = resolvedClientPhone,
                serviceName = resolvedServiceName,
                appointmentTime = appt.time,
                minutesBefore = minutesBefore,
                targetUserUid = targetUid,
                isTestPreview = isTest
            )
            true
        } catch (_: Throwable) {
            false
        }
    }

    fun showNotification(
        context: Context,
        appointmentId: String,
        clientName: String,
        clientPhone: String,
        serviceName: String,
        appointmentTime: String,
        minutesBefore: Int,
        targetUserUid: String? = null,
        isTestPreview: Boolean = false
    ) {
        try {
            if (!canPostNotifications(context)) return
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            createNotificationChannel(context)

            val openAppIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra("target_appointment_id", appointmentId)
                if (!targetUserUid.isNullOrBlank()) {
                    putExtra("target_user_uid", targetUserUid)
                }
            }
            val openPendingIntent = PendingIntent.getActivity(
                context,
                appointmentId.hashCode(),
                openAppIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val cleanPhone = clientPhone.replace("\\D".toRegex(), "")
            val reminderTimeLabel = parseTimeFlexible(appointmentTime)
                ?.minusMinutes(minutesBefore.coerceAtLeast(0).toLong())
                ?.format(TIME_DISPLAY_FORMATTER)

            val titlePrefix = if (isTestPreview) "🔔 Teste de Lembrete" else "🔔 Agendamento Próximo"
            val title = "$titlePrefix: $clientName"
            val subtitle = if (minutesBefore > 0) {
                if (reminderTimeLabel != null) {
                    "$serviceName às $appointmentTime (lembrete $minutesBefore min antes: $reminderTimeLabel)"
                } else {
                    "$serviceName às $appointmentTime (em ~$minutesBefore min)"
                }
            } else {
                "$serviceName marcado para às $appointmentTime"
            }
            val bigText = buildString {
                append("Cliente: $clientName\n")
                append("Serviço: $serviceName\n")
                append("Horário marcado: $appointmentTime\n")
                if (minutesBefore > 0 && reminderTimeLabel != null) {
                    append("Lembrete programado ($minutesBefore min antes): $reminderTimeLabel\n")
                }
                append("Prepare o espaço ou confirme a presença do cliente.")
            }

            val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

            val builder = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification_marqei)
                .setContentTitle(title)
                .setContentText(subtitle)
                .setStyle(NotificationCompat.BigTextStyle().bigText(bigText))
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setSound(soundUri)
                .setVibrate(longArrayOf(0, 350, 200, 350))
                .setDefaults(NotificationCompat.DEFAULT_ALL)
                .setAutoCancel(true)
                .setContentIntent(openPendingIntent)

            if (cleanPhone.isNotEmpty()) {
                val waText = "Olá, $clientName! Passando para lembrar do seu atendimento às $appointmentTime hoje. Tudo certo para nos vermos?"
                val waIntent = Intent(Intent.ACTION_VIEW).apply {
                    data = Uri.parse("https://wa.me/55$cleanPhone?text=${Uri.encode(waText)}")
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                val waPendingIntent = PendingIntent.getActivity(
                    context,
                    (appointmentId + "_wa").hashCode(),
                    waIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                builder.addAction(
                    android.R.drawable.ic_menu_send,
                    "WhatsApp",
                    waPendingIntent
                )
            }

            val notificationId = if (isTestPreview) {
                ("${targetUserUid.orEmpty()}:$appointmentId:test").hashCode()
            } else {
                ("${targetUserUid.orEmpty()}:$appointmentId").hashCode()
            }
            manager.notify(notificationId, builder.build())
            playAudibleSound(context)
        } catch (_: Throwable) {
        }
    }

    fun showCustomNotification(
        context: Context,
        id: String,
        title: String,
        message: String
    ) {
        try {
            if (!canPostNotifications(context)) return
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            createNotificationChannel(context)

            val openAppIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val openPendingIntent = PendingIntent.getActivity(
                context,
                id.hashCode(),
                openAppIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

            val builder = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification_marqei)
                .setContentTitle(title)
                .setContentText(message)
                .setStyle(NotificationCompat.BigTextStyle().bigText(message))
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setSound(soundUri)
                .setVibrate(longArrayOf(0, 350, 200, 350))
                .setDefaults(NotificationCompat.DEFAULT_ALL)
                .setAutoCancel(true)
                .setContentIntent(openPendingIntent)

            manager.notify(id.hashCode(), builder.build())
            playAudibleSound(context)
        } catch (_: Throwable) {
        }
    }

    fun showBirthdayNotification(
        context: Context,
        client: Client,
        targetUserUid: String? = null
    ) {
        try {
            if (!canPostNotifications(context)) return
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            createNotificationChannel(context)

            val openAppIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra("target_client_id", client.id)
                if (!targetUserUid.isNullOrBlank()) {
                    putExtra("target_user_uid", targetUserUid)
                }
            }
            val openPendingIntent = PendingIntent.getActivity(
                context,
                ("bday_" + client.id).hashCode(),
                openAppIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val cleanPhone = client.phone.replace("\\D".toRegex(), "")
            val title = "🎂 Hoje é Aniversário de ${client.name}!"
            val subtitle = "Demonstre carinho e envie os parabéns no WhatsApp!"
            val bigText = "Hoje é o aniversário de ${client.name}! 🎉🎂\nEnvie uma mensagem carinhosa ou ofereça um desconto especial para fidelizá-la."

            val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

            val builder = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification_marqei)
                .setContentTitle(title)
                .setContentText(subtitle)
                .setStyle(NotificationCompat.BigTextStyle().bigText(bigText))
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setSound(soundUri)
                .setVibrate(longArrayOf(0, 350, 200, 350))
                .setDefaults(NotificationCompat.DEFAULT_ALL)
                .setAutoCancel(true)
                .setContentIntent(openPendingIntent)

            if (cleanPhone.isNotEmpty()) {
                val waMsg = "Olá, ${client.name}! 🎂🎉 Desejo a você um Feliz Aniversário repleto de saúde, paz e muitas felicidades! Que seu dia seja maravilhoso!"
                val waIntent = Intent(Intent.ACTION_VIEW).apply {
                    data = Uri.parse("https://wa.me/55$cleanPhone?text=${Uri.encode(waMsg)}")
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                val waPendingIntent = PendingIntent.getActivity(
                    context,
                    ("bday_wa_" + client.id).hashCode(),
                    waIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                builder.addAction(
                    android.R.drawable.ic_menu_send,
                    "Parabenizar no WhatsApp",
                    waPendingIntent
                )
            }

            manager.notify(("bday_" + client.id).hashCode(), builder.build())
            playAudibleSound(context)
        } catch (_: Throwable) {
        }
    }

    fun showOnlineBookingRequestNotification(
        context: Context,
        requestId: String,
        clientName: String,
        serviceName: String,
        date: String,
        time: String,
        targetUserUid: String,
        isProductOrder: Boolean = false,
        productsSummary: String = ""
    ): Boolean {
        if (targetUserUid.isBlank() || requestId.isBlank()) return false
        return try {
            val prefs = context.applicationContext.getSharedPreferences(PREF_ONLINE_REQUEST_LEDGER, Context.MODE_PRIVATE)
            val ledgerKey = "$targetUserUid|$requestId"
            if (prefs.getBoolean(ledgerKey, false)) {
                return false
            }

            if (!canPostNotifications(context)) return false
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return false
            createNotificationChannel(context)

            val openAppIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_OPEN_ONLINE_BOOKING_REQUESTS, true)
                putExtra("target_user_uid", targetUserUid)
            }
            val openPendingIntent = PendingIntent.getActivity(
                context,
                ("online_req_" + ledgerKey).hashCode(),
                openAppIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val dateFormatted = com.example.util.BookingLinkUtils.formatIsoDateShort(date)
            val cleanProducts = productsSummary.trim()
            val title = if (isProductOrder) {
                "🛍️ Novo pedido de produto"
            } else {
                "📅 Nova solicitação de agendamento"
            }
            val subtitle = if (isProductOrder) {
                val itemsText = cleanProducts.ifBlank { serviceName.ifBlank { "Produtos selecionados" } }
                "$clientName pediu $itemsText (retirada)"
            } else if (cleanProducts.isNotEmpty()) {
                "$clientName pediu $serviceName + produtos em $dateFormatted às $time"
            } else {
                "$clientName pediu $serviceName em $dateFormatted às $time"
            }
            val bigText = if (isProductOrder) {
                val itemsText = cleanProducts.ifBlank { serviceName.ifBlank { "Produtos selecionados" } }
                "$clientName enviou um pedido avulso de produtos pelo seu link.\nItens: $itemsText\nToque para aprovar e dar baixa no estoque."
            } else {
                val prodLine = if (cleanProducts.isNotEmpty()) "\nProdutos: $cleanProducts" else ""
                "$clientName enviou uma solicitação pelo seu link de agendamento.\nServiço: $serviceName$prodLine\nHorário pedido: $dateFormatted às $time\nToque para aprovar ou recusar."
            }

            val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            val builder = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification_marqei)
                .setContentTitle(title)
                .setContentText(subtitle)
                .setStyle(NotificationCompat.BigTextStyle().bigText(bigText))
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setSound(soundUri)
                .setVibrate(longArrayOf(0, 350, 200, 350))
                .setDefaults(NotificationCompat.DEFAULT_ALL)
                .setAutoCancel(true)
                .setContentIntent(openPendingIntent)

            manager.notify(("online_req_" + ledgerKey).hashCode(), builder.build())
            prefs.edit().putBoolean(ledgerKey, true).apply()
            playAudibleSound(context)
            true
        } catch (_: Throwable) {
            false
        }
    }

    fun showAutoConfirmedBookingNotification(
        context: Context,
        requestId: String,
        appointmentId: String?,
        clientName: String,
        serviceName: String,
        date: String,
        time: String,
        targetUserUid: String,
        isProductOrder: Boolean = false,
        productsSummary: String = ""
    ): Boolean {
        if (targetUserUid.isBlank() || requestId.isBlank()) return false
        return try {
            val prefs = context.applicationContext.getSharedPreferences(PREF_ONLINE_REQUEST_LEDGER, Context.MODE_PRIVATE)
            val ledgerKey = "$targetUserUid|auto_$requestId"
            if (prefs.getBoolean(ledgerKey, false)) {
                return false
            }

            if (!canPostNotifications(context)) return false
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return false
            createNotificationChannel(context)

            val resolvedApptId = appointmentId?.takeIf { it.isNotBlank() } ?: "auto_$requestId"
            val openAppIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                if (isProductOrder) {
                    putExtra(EXTRA_OPEN_ONLINE_BOOKING_REQUESTS, true)
                } else {
                    putExtra("target_appointment_id", resolvedApptId)
                }
                putExtra("target_user_uid", targetUserUid)
            }
            val openPendingIntent = PendingIntent.getActivity(
                context,
                ("auto_booking_" + ledgerKey).hashCode(),
                openAppIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val dateFormatted = com.example.util.BookingLinkUtils.formatIsoDateShort(date)
            val cleanClient = clientName.ifBlank { "Cliente" }
            val cleanService = serviceName.ifBlank { "Atendimento" }
            val cleanProducts = productsSummary.trim()
            val title = if (isProductOrder) {
                "🛍️ Pedido confirmado pelo link"
            } else {
                "✅ Novo agendamento confirmado"
            }
            val subtitle = if (isProductOrder) {
                val itemsText = cleanProducts.ifBlank { "Produtos selecionados" }
                "$cleanClient comprou $itemsText (retirada)"
            } else if (cleanProducts.isNotEmpty()) {
                "$cleanClient agendou $cleanService + produtos em $dateFormatted às $time"
            } else {
                "$cleanClient agendou $cleanService em $dateFormatted às $time"
            }
            val bigText = if (isProductOrder) {
                val itemsText = cleanProducts.ifBlank { "Produtos selecionados" }
                "Pedido confirmado automaticamente pelo seu link.\nCliente: $cleanClient\nItens: $itemsText\nEstoque atualizado automaticamente."
            } else {
                val prodLine = if (cleanProducts.isNotEmpty()) "\nProdutos: $cleanProducts" else ""
                "Agendamento confirmado automaticamente pelo seu link.\nCliente: $cleanClient\nServiço: $cleanService$prodLine\nHorário: $dateFormatted às $time\nToque para abrir na agenda."
            }

            val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            val builder = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification_marqei)
                .setContentTitle(title)
                .setContentText(subtitle)
                .setStyle(NotificationCompat.BigTextStyle().bigText(bigText))
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setSound(soundUri)
                .setVibrate(longArrayOf(0, 350, 200, 350))
                .setDefaults(NotificationCompat.DEFAULT_ALL)
                .setAutoCancel(true)
                .setContentIntent(openPendingIntent)

            manager.notify(("auto_booking_" + ledgerKey).hashCode(), builder.build())
            prefs.edit().putBoolean(ledgerKey, true).apply()
            playAudibleSound(context)
            true
        } catch (_: Throwable) {
            false
        }
    }

    /**
     * Tests the real 30-minute (or configured minutesBefore) upcoming appointment reminder flow
     * using ONLY real appointments and linked real clients. Never creates or falls back to fake/demo data.
     */
    fun testUpcomingAppointmentReminder(
        context: Context,
        appointments: List<Appointment>,
        clients: List<Client>,
        minutesBefore: Int = 30,
        userId: String? = null,
        now: LocalDateTime = LocalDateTime.now()
    ): ReminderTestResult {
        return try {
            val nextAppt = findNextEligibleUpcomingAppointment(appointments, now)
                ?: return ReminderTestResult(
                    success = false,
                    hasUpcomingAppointment = false,
                    message = "Nenhum agendamento futuro disponível para teste. Cadastre um agendamento antes de testar o lembrete de $minutesBefore minutos."
                )

            val client = clients.find { it.id == nextAppt.clientId }
            val clientName = client?.name?.takeIf { it.isNotBlank() }
                ?: nextAppt.clientNameSnapshot.takeIf { it.isNotBlank() }
                ?: "Cliente"
            val clientPhone = client?.phone ?: ""
            val serviceName = nextAppt.service.ifBlank { "Atendimento" }

            val apptDateTime = parseAppointmentDateTime(nextAppt)
                ?: return ReminderTestResult(
                    success = false,
                    hasUpcomingAppointment = false,
                    message = "Não foi possível interpretar o horário do agendamento selecionado."
                )

            val reminderDateTime = apptDateTime.minusMinutes(minutesBefore.coerceAtLeast(0).toLong())
            val reminderTimeStr = reminderDateTime.format(TIME_DISPLAY_FORMATTER)
            val reminderDateStr = reminderDateTime.format(DATE_DISPLAY_FORMATTER)
            val triggerEpochMillis = reminderDateTime.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            val nowMillis = now.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

            // Ensure the real automatic alarm is scheduled/updated for this appointment
            scheduleAppointmentReminder(
                context = context,
                appointment = nextAppt,
                clientName = clientName,
                clientPhone = clientPhone,
                minutesBefore = minutesBefore,
                userId = userId,
                nowMillis = nowMillis
            )

            if (!canPostNotifications(context)) {
                return ReminderTestResult(
                    success = false,
                    hasUpcomingAppointment = true,
                    message = "Lembrete programado para $reminderDateStr às $reminderTimeStr ($minutesBefore min antes), mas falta conceder a permissão de notificações do Android.",
                    appointmentId = nextAppt.id,
                    reminderTimeFormatted = reminderTimeStr,
                    triggerEpochMillis = triggerEpochMillis
                )
            }

            createNotificationChannel(context)
            showNotification(
                context = context,
                appointmentId = nextAppt.id,
                clientName = clientName,
                clientPhone = clientPhone,
                serviceName = serviceName,
                appointmentTime = nextAppt.time,
                minutesBefore = minutesBefore,
                targetUserUid = userId,
                isTestPreview = true
            )

            ReminderTestResult(
                success = true,
                hasUpcomingAppointment = true,
                message = "Teste enviado com dados reais: $clientName ($serviceName às ${nextAppt.time}). Lembrete automático de $minutesBefore min antes programado para $reminderDateStr às $reminderTimeStr.",
                appointmentId = nextAppt.id,
                reminderTimeFormatted = reminderTimeStr,
                triggerEpochMillis = triggerEpochMillis
            )
        } catch (_: Throwable) {
            ReminderTestResult(
                success = false,
                hasUpcomingAppointment = false,
                message = "Não foi possível testar o lembrete de agendamento."
            )
        }
    }

    fun triggerCategoryTest(
        context: Context,
        categoryName: String,
        appointments: List<Appointment> = emptyList(),
        clients: List<Client> = emptyList(),
        minutesBefore: Int = 30,
        userId: String? = null,
        now: LocalDateTime = LocalDateTime.now()
    ): ReminderTestResult {
        return try {
            if (categoryName == "Lembrete de agendamento próximo") {
                return testUpcomingAppointmentReminder(
                    context = context,
                    appointments = appointments,
                    clients = clients,
                    minutesBefore = minutesBefore,
                    userId = userId,
                    now = now
                )
            }

            val activeClients = clients.filter { !it.archived }
            if (categoryName == "Cliente aniversariante") {
                val realClient = activeClients.firstOrNull { !it.birthday.isNullOrBlank() }
                    ?: activeClients.firstOrNull()
                    ?: return ReminderTestResult(
                        success = false,
                        hasUpcomingAppointment = false,
                        message = "Cadastre um cliente real para testar a notificação de aniversário."
                    )
                if (!canPostNotifications(context)) {
                    return ReminderTestResult(
                        success = false,
                        hasUpcomingAppointment = false,
                        message = "Conceda a permissão de notificações do Android para exibir o aviso."
                    )
                }
                showBirthdayNotification(context, realClient, targetUserUid = userId)
                return ReminderTestResult(
                    success = true,
                    hasUpcomingAppointment = false,
                    message = "Teste de aniversário enviado para ${realClient.name}."
                )
            }

            val nextAppt = findNextEligibleUpcomingAppointment(appointments, now)
                ?: appointments.firstOrNull()
            val realClient = nextAppt?.let { appt -> clients.find { it.id == appt.clientId } }
                ?: activeClients.firstOrNull()

            if (nextAppt == null && realClient == null) {
                return ReminderTestResult(
                    success = false,
                    hasUpcomingAppointment = false,
                    message = "Nenhum agendamento ou cliente real cadastrado. Cadastre um agendamento para testar as notificações."
                )
            }

            if (!canPostNotifications(context)) {
                return ReminderTestResult(
                    success = false,
                    hasUpcomingAppointment = nextAppt != null,
                    message = "Conceda a permissão de notificações do Android para exibir o aviso."
                )
            }

            val clientLabel = realClient?.name?.takeIf { it.isNotBlank() }
                ?: nextAppt?.clientNameSnapshot?.takeIf { it.isNotBlank() }
                ?: "Cliente"
            val timeLabel = nextAppt?.time?.ifBlank { "--:--" } ?: "--:--"
            val serviceLabel = nextAppt?.service?.ifBlank { "Atendimento" } ?: "Atendimento"

            val (title, text) = when (categoryName) {
                "Agendamento cancelado" -> {
                    if (nextAppt == null) {
                        return ReminderTestResult(
                            success = false,
                            hasUpcomingAppointment = false,
                            message = "Cadastre um agendamento real para testar esta notificação."
                        )
                    }
                    "🔔 Agendamento Cancelado" to "$clientLabel cancelou o atendimento de $serviceLabel das $timeLabel."
                }
                "Cliente chegou" -> "👋 Cliente Chegou" to "$clientLabel acabou de chegar para o atendimento ($serviceLabel)."
                "Cliente novo" -> "✨ Cliente Novo" to "$clientLabel cadastrado no painel com sucesso."
                "Solicitação de agendamento online" -> "📅 Solicitação Online" to "$clientLabel enviou uma solicitação de agendamento ($serviceLabel às $timeLabel)."
                else -> return testUpcomingAppointmentReminder(
                    context = context,
                    appointments = appointments,
                    clients = clients,
                    minutesBefore = minutesBefore,
                    userId = userId,
                    now = now
                )
            }

            showCustomNotification(context, "test_${System.currentTimeMillis()}", title, text)
            ReminderTestResult(
                success = true,
                hasUpcomingAppointment = nextAppt != null,
                message = "Teste enviado com dados reais: $clientLabel."
            )
        } catch (_: Throwable) {
            ReminderTestResult(
                success = false,
                hasUpcomingAppointment = false,
                message = "Não foi possível enviar a notificação de teste."
            )
        }
    }

    fun triggerTestNotification(
        context: Context,
        appointments: List<Appointment> = emptyList(),
        clients: List<Client> = emptyList(),
        minutesBefore: Int = 30,
        userId: String? = null
    ): ReminderTestResult {
        return testUpcomingAppointmentReminder(
            context = context,
            appointments = appointments,
            clients = clients,
            minutesBefore = minutesBefore,
            userId = userId
        )
    }
}
