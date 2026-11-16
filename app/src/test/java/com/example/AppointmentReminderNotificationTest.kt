package com.example

import android.Manifest
import android.app.AlarmManager
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.model.AppSettings
import com.example.data.model.Appointment
import com.example.data.model.Client
import com.example.data.repository.AppRepository
import com.example.notifications.NotificationHelper
import com.example.ui.dialogs.NotificationSettingsDialog
import com.example.ui.theme.PainelClientesTheme
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.LocalDateTime
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppointmentReminderNotificationTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var app: Application
    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var repository: AppRepository
    private lateinit var alarmManager: AlarmManager
    private lateinit var notificationManager: NotificationManager

    private val uidA = "user_account_a"
    private val uidB = "user_account_b"

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        context = app
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        context.getSharedPreferences("marqei_reminder_dispatch_ledger", Context.MODE_PRIVATE)
            .edit().clear().commit()

        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = AppRepository(db.appDao())
        alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun epochAt(dateTime: LocalDateTime): Long {
        return dateTime.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    }

    @Test
    fun appointmentAt1500_schedulesExact30MinReminderAt1430_withRealClientData(): Unit = runBlocking {
        repository.setActiveUser(uidA)
        val client = Client(id = "cli_ana", name = "Ana Carolina", phone = "31998765432")
        val appt = Appointment(
            id = "appt_1500",
            clientId = client.id,
            service = "Escova Modeladora",
            date = "2026-11-20",
            time = "15:00",
            duration = 60,
            value = 95.0,
            status = Appointment.STATUS_SCHEDULED,
            clientNameSnapshot = client.name
        )
        repository.insertClient(client)
        repository.insertAppointment(appt)

        val now = LocalDateTime.of(2026, 11, 20, 12, 0)
        val scheduled = NotificationHelper.scheduleAppointmentReminder(
            context = context,
            appointment = appt,
            clientName = client.name,
            clientPhone = client.phone,
            minutesBefore = 30,
            userId = uidA,
            nowMillis = epochAt(now)
        )
        assertTrue(scheduled)

        val shadowAlarm = shadowOf(alarmManager)
        val alarms = shadowAlarm.scheduledAlarms
        assertEquals(1, alarms.size)

        val expectedTriggerMillis = epochAt(LocalDateTime.of(2026, 11, 20, 14, 30))
        assertEquals(expectedTriggerMillis, alarms[0].triggerAtTime)

        val scheduledIntent = shadowOf(alarms[0].operation).savedIntent
        assertEquals(appt.id, scheduledIntent.getStringExtra(NotificationHelper.EXTRA_APPT_ID))
        assertEquals("Ana Carolina", scheduledIntent.getStringExtra(NotificationHelper.EXTRA_CLIENT_NAME))
        assertEquals("Escova Modeladora", scheduledIntent.getStringExtra(NotificationHelper.EXTRA_SERVICE_NAME))
        assertEquals("15:00", scheduledIntent.getStringExtra(NotificationHelper.EXTRA_APPT_TIME))
        assertEquals(uidA, scheduledIntent.getStringExtra(NotificationHelper.EXTRA_USER_UID))

        // Deliver the scheduled broadcast and verify the posted Android notification uses real data
        val delivered = NotificationHelper.processScheduledReminderBroadcast(
            context = context,
            intent = scheduledIntent,
            daoOverride = db.appDao(),
            activeUidOverride = uidA
        )
        assertTrue(delivered)

        val posted = shadowOf(notificationManager).allNotifications
        assertEquals(1, posted.size)
        val title = posted[0].extras.getString(Notification.EXTRA_TITLE).orEmpty()
        val text = posted[0].extras.getString(Notification.EXTRA_TEXT).orEmpty()
        assertTrue(title.contains("Ana Carolina"))
        assertTrue(text.contains("Escova Modeladora"))
        assertTrue(text.contains("15:00"))
        assertTrue(text.contains("14:30"))
    }

    @Test
    fun editTime_reschedulesAlarm_andCancelOrFinalize_cancelsAndBlocksLateReminder(): Unit = runBlocking {
        repository.setActiveUser(uidA)
        val client = Client(id = "cli_pat", name = "Patrícia Souza", phone = "31991112222")
        val original = Appointment(
            id = "appt_edit_1",
            clientId = client.id,
            service = "Manicure Gel",
            date = "2026-11-20",
            time = "15:00",
            duration = 60,
            value = 80.0,
            status = Appointment.STATUS_SCHEDULED,
            clientNameSnapshot = client.name
        )
        repository.insertClient(client)
        repository.insertAppointment(original)

        val nowMillis = epochAt(LocalDateTime.of(2026, 11, 20, 12, 0))
        assertTrue(
            NotificationHelper.scheduleAppointmentReminder(
                context = context,
                appointment = original,
                clientName = client.name,
                clientPhone = client.phone,
                minutesBefore = 30,
                userId = uidA,
                nowMillis = nowMillis
            )
        )

        // 1. Edit time from 15:00 to 17:00 -> must replace 14:30 alarm with 16:30 alarm (still only 1 alarm)
        val edited = original.copy(time = "17:00")
        repository.updateAppointment(edited)
        assertTrue(
            NotificationHelper.scheduleAppointmentReminder(
                context = context,
                appointment = edited,
                clientName = client.name,
                clientPhone = client.phone,
                minutesBefore = 30,
                userId = uidA,
                nowMillis = nowMillis
            )
        )

        val alarmsAfterEdit = shadowOf(alarmManager).scheduledAlarms
        assertEquals(1, alarmsAfterEdit.size)
        assertEquals(epochAt(LocalDateTime.of(2026, 11, 20, 16, 30)), alarmsAfterEdit[0].triggerAtTime)
        val editedIntent = shadowOf(alarmsAfterEdit[0].operation).savedIntent

        // Old 15:00 intent must be rejected if somehow fired
        val staleIntent = NotificationHelper.buildReminderIntent(context, original.id, uidA).apply {
            putExtra(NotificationHelper.EXTRA_APPT_ID, original.id)
            putExtra(NotificationHelper.EXTRA_APPT_DATE, original.date)
            putExtra(NotificationHelper.EXTRA_APPT_TIME, "15:00")
            putExtra(NotificationHelper.EXTRA_USER_UID, uidA)
        }
        assertFalse(
            NotificationHelper.processScheduledReminderBroadcast(
                context = context,
                intent = staleIntent,
                daoOverride = db.appDao(),
                activeUidOverride = uidA
            )
        )

        // 2. Finalize appointment -> alarm cancelled AND late reminder blocked
        repository.updateAppointment(edited.copy(status = Appointment.STATUS_COMPLETED))
        NotificationHelper.cancelAppointmentReminder(context, edited.id, uidA)
        assertEquals(0, shadowOf(alarmManager).scheduledAlarms.size)
        assertFalse(
            NotificationHelper.processScheduledReminderBroadcast(
                context = context,
                intent = editedIntent,
                daoOverride = db.appDao(),
                activeUidOverride = uidA
            )
        )
        assertEquals(0, shadowOf(notificationManager).allNotifications.size)

        // 3. Reopen & then Cancel appointment -> cancelled appointment also cancels alarm and blocks delivery
        val cancelled = edited.copy(status = Appointment.STATUS_CANCELLED)
        repository.updateAppointment(cancelled)
        assertFalse(
            NotificationHelper.scheduleAppointmentReminder(
                context = context,
                appointment = cancelled,
                clientName = client.name,
                clientPhone = client.phone,
                minutesBefore = 30,
                userId = uidA,
                nowMillis = nowMillis
            )
        )
        assertEquals(0, shadowOf(alarmManager).scheduledAlarms.size)
        assertFalse(
            NotificationHelper.processScheduledReminderBroadcast(
                context = context,
                intent = editedIntent,
                daoOverride = db.appDao(),
                activeUidOverride = uidA
            )
        )
    }

    @Test
    fun duplicateBroadcasts_areSuppressed_whileTestPreviewDoesNotSuppressRealReminder(): Unit = runBlocking {
        repository.setActiveUser(uidA)
        val client = Client(id = "cli_dup", name = "Fernanda Lima", phone = "31995554444")
        val appt = Appointment(
            id = "appt_dup",
            clientId = client.id,
            service = "Design de Sobrancelha",
            date = "2026-11-20",
            time = "15:00",
            duration = 30,
            value = 60.0,
            status = Appointment.STATUS_SCHEDULED,
            clientNameSnapshot = client.name
        )
        repository.insertClient(client)
        repository.insertAppointment(appt)

        val now = LocalDateTime.of(2026, 11, 20, 12, 0)
        // Running manual test first must NOT prevent the real 14:30 alarm from firing
        val testRes = NotificationHelper.testUpcomingAppointmentReminder(
            context = context,
            appointments = listOf(appt),
            clients = listOf(client),
            minutesBefore = 30,
            userId = uidA,
            now = now
        )
        assertTrue(testRes.success)
        assertEquals("14:30", testRes.reminderTimeFormatted)
        assertEquals(1, shadowOf(notificationManager).allNotifications.size)

        val scheduledIntent = shadowOf(shadowOf(alarmManager).scheduledAlarms[0].operation).savedIntent

        // First real alarm fires
        assertTrue(
            NotificationHelper.processScheduledReminderBroadcast(
                context = context,
                intent = scheduledIntent,
                daoOverride = db.appDao(),
                activeUidOverride = uidA
            )
        )
        assertEquals(2, shadowOf(notificationManager).allNotifications.size)

        // Second identical broadcast must be deduplicated
        assertFalse(
            NotificationHelper.processScheduledReminderBroadcast(
                context = context,
                intent = scheduledIntent,
                daoOverride = db.appDao(),
                activeUidOverride = uidA
            )
        )
        assertEquals(2, shadowOf(notificationManager).allNotifications.size)
    }

    @Test
    fun syncAfterAppRestartAndAccountSwitch_isolatesAccountsAndIgnoresCompletedOrCancelled(): Unit = runBlocking {
        val nowMillis = epochAt(LocalDateTime.of(2026, 11, 20, 12, 0))

        // Account A has 1 active (15:00), 1 completed (16:00), 1 cancelled (18:00)
        repository.setActiveUser(uidA)
        val cliA = Client(id = "cli_shared", name = "Cliente Conta A", phone = "11911111111")
        val apptAActive = Appointment(
            id = "shared_appt_id",
            clientId = cliA.id,
            service = "Serviço A",
            date = "2026-11-20",
            time = "15:00",
            status = Appointment.STATUS_SCHEDULED,
            clientNameSnapshot = cliA.name
        )
        val apptACompleted = Appointment(
            id = "appt_a_done",
            clientId = cliA.id,
            service = "Serviço Finalizado",
            date = "2026-11-20",
            time = "16:00",
            status = Appointment.STATUS_COMPLETED,
            clientNameSnapshot = cliA.name
        )
        val apptACancelled = Appointment(
            id = "appt_a_cancel",
            clientId = cliA.id,
            service = "Serviço Cancelado",
            date = "2026-11-20",
            time = "18:00",
            status = Appointment.STATUS_CANCELLED,
            clientNameSnapshot = cliA.name
        )
        repository.insertClient(cliA)
        repository.insertAppointments(listOf(apptAActive, apptACompleted, apptACancelled))

        // Account B has its own active appointment even with the SAME appointment id!
        repository.setActiveUser(uidB)
        val cliB = Client(id = "cli_shared", name = "Cliente Conta B", phone = "21922222222")
        val apptBActive = Appointment(
            id = "shared_appt_id",
            clientId = cliB.id,
            service = "Serviço B",
            date = "2026-11-20",
            time = "17:00",
            status = Appointment.STATUS_SCHEDULED,
            clientNameSnapshot = cliB.name
        )
        repository.insertClient(cliB)
        repository.insertAppointment(apptBActive)

        // Simulate app restart / sync for Account A
        NotificationHelper.syncRemindersForUser(context, db.appDao(), uidA, nowMillis)
        val alarmsA = shadowOf(alarmManager).scheduledAlarms
        assertEquals(1, alarmsA.size)
        val intentA = shadowOf(alarmsA[0].operation).savedIntent
        assertEquals(uidA, intentA.getStringExtra(NotificationHelper.EXTRA_USER_UID))
        assertEquals("Cliente Conta A", intentA.getStringExtra(NotificationHelper.EXTRA_CLIENT_NAME))

        // Account A broadcast MUST NOT fire while Account B is logged in or when logged out
        assertFalse(
            NotificationHelper.processScheduledReminderBroadcast(
                context = context,
                intent = intentA,
                daoOverride = db.appDao(),
                activeUidOverride = uidB
            )
        )
        assertFalse(
            NotificationHelper.processScheduledReminderBroadcast(
                context = context,
                intent = intentA,
                daoOverride = db.appDao(),
                activeUidOverride = null
            )
        )
        assertEquals(0, shadowOf(notificationManager).allNotifications.size)

        // Switching to Account B cancels A's alarms and syncs B's alarms cleanly
        NotificationHelper.cancelAllRemindersForUser(context, db.appDao(), uidA)
        NotificationHelper.syncRemindersForUser(context, db.appDao(), uidB, nowMillis)
        val alarmsB = shadowOf(alarmManager).scheduledAlarms
        assertEquals(1, alarmsB.size)
        val intentB = shadowOf(alarmsB[0].operation).savedIntent
        assertEquals(uidB, intentB.getStringExtra(NotificationHelper.EXTRA_USER_UID))
        assertEquals("Cliente Conta B", intentB.getStringExtra(NotificationHelper.EXTRA_CLIENT_NAME))
    }

    @Test
    fun testReminderWithoutFutureAppointments_usesNoDemoClients_andPromptsUserToRegisterAppointment() {
        val pastOrDoneAppointments = listOf(
            Appointment(
                id = "done_1",
                clientId = "c1",
                service = "Corte",
                date = "2026-11-20",
                time = "10:00",
                status = Appointment.STATUS_COMPLETED,
                clientNameSnapshot = "Cliente Passado"
            ),
            Appointment(
                id = "cancel_1",
                clientId = "c1",
                service = "Escova",
                date = "2026-11-21",
                time = "15:00",
                status = Appointment.STATUS_CANCELLED,
                clientNameSnapshot = "Cliente Cancelado"
            )
        )
        val now = LocalDateTime.of(2026, 11, 20, 12, 0)

        val emptyResult = NotificationHelper.testUpcomingAppointmentReminder(
            context = context,
            appointments = emptyList(),
            clients = emptyList(),
            minutesBefore = 30,
            userId = uidA,
            now = now
        )
        assertFalse(emptyResult.success)
        assertFalse(emptyResult.hasUpcomingAppointment)
        assertTrue(emptyResult.message.contains("Cadastre um agendamento", ignoreCase = true))
        assertEquals(0, shadowOf(notificationManager).allNotifications.size)

        val onlyPastResult = NotificationHelper.triggerCategoryTest(
            context = context,
            categoryName = "Lembrete de agendamento próximo",
            appointments = pastOrDoneAppointments,
            clients = emptyList(),
            minutesBefore = 30,
            userId = uidA,
            now = now
        )
        assertFalse(onlyPastResult.success)
        assertFalse(onlyPastResult.hasUpcomingAppointment)
        assertTrue(onlyPastResult.message.contains("Cadastre um agendamento", ignoreCase = true))
        assertEquals(0, shadowOf(notificationManager).allNotifications.size)
    }

    @Test
    fun notificationSettingsDialog_withoutPermission_showsPermissionPromptAndTestFeedback() {
        shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        assertFalse(NotificationHelper.canPostNotifications(context))

        var feedbackState = ""
        composeRule.setContent {
            PainelClientesTheme {
                NotificationSettingsDialog(
                    settings = AppSettings(notificationsEnabled = true, reminderMinutesBefore = 30),
                    onDismiss = {},
                    onSaveAllSettings = { _, _, _, _, _, _, _, _ -> },
                    onTestCategoryNotification = {
                        val res = NotificationHelper.triggerCategoryTest(
                            context = context,
                            categoryName = it,
                            appointments = emptyList(),
                            clients = emptyList(),
                            minutesBefore = 30,
                            userId = uidA
                        )
                        feedbackState = res.message
                    },
                    testFeedbackMessage = "Nenhum agendamento futuro disponível para teste. Cadastre um agendamento antes de testar o lembrete de 30 minutos."
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Permissão necessária").assertIsDisplayed()
        composeRule.onNodeWithTag("notification_test_feedback").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("test_upcoming_reminder_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertTrue(feedbackState.contains("Cadastre um agendamento", ignoreCase = true))
    }
}

@RunWith(RobolectricTestRunner::class)
class AppointmentReminderMultiDeviceTest {

    private fun epochAt(dateTime: LocalDateTime): Long {
        return dateTime.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    }

    @Test
    @Config(sdk = [29])
    fun android10Device_schedulesExact30MinReminderSuccessfully() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val appt = Appointment(
            id = "appt_sdk29",
            clientId = "cli_29",
            service = "Escova",
            date = "2026-11-20",
            time = "15:00",
            status = Appointment.STATUS_SCHEDULED,
            clientNameSnapshot = "Luciana Real"
        )
        val scheduled = NotificationHelper.scheduleAppointmentReminder(
            context = context,
            appointment = appt,
            clientName = "Luciana Real",
            clientPhone = "31988887777",
            minutesBefore = 30,
            userId = "uid_sdk29",
            nowMillis = epochAt(LocalDateTime.of(2026, 11, 20, 12, 0))
        )
        assertTrue(scheduled)
        val alarms = shadowOf(alarmManager).scheduledAlarms
        assertEquals(1, alarms.size)
        assertEquals(epochAt(LocalDateTime.of(2026, 11, 20, 14, 30)), alarms[0].triggerAtTime)
    }

    @Test
    @Config(sdk = [33])
    fun android13Device_exactAlarmOrFallbackSchedules30MinReminderWithoutCrashing() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val alarmManager = app.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val appt = Appointment(
            id = "appt_sdk33",
            clientId = "cli_33",
            service = "Hidratação",
            date = "2026-11-20",
            time = "15:00",
            status = Appointment.STATUS_SCHEDULED,
            clientNameSnapshot = "Camila Real"
        )
        val scheduled = NotificationHelper.scheduleAppointmentReminder(
            context = app,
            appointment = appt,
            clientName = "Camila Real",
            clientPhone = "31999998888",
            minutesBefore = 30,
            userId = "uid_sdk33",
            nowMillis = epochAt(LocalDateTime.of(2026, 11, 20, 12, 0))
        )
        assertTrue(scheduled)
        val alarms = shadowOf(alarmManager).scheduledAlarms
        assertEquals(1, alarms.size)
        assertNotNull(alarms[0].operation)
        assertEquals(epochAt(LocalDateTime.of(2026, 11, 20, 14, 30)), alarms[0].triggerAtTime)
    }
}
