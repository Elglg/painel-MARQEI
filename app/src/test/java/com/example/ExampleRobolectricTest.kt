package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDao
import com.example.data.local.AppDatabase
import com.example.data.model.Appointment
import com.example.data.model.AppSettings
import com.example.data.model.BlockedTime
import com.example.data.model.Client
import com.example.data.model.ServiceItem
import com.example.data.repository.AppRepository
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ExampleRobolectricTest {

    private lateinit var db: AppDatabase
    private lateinit var dao: AppDao
    private lateinit var repository: AppRepository
    private lateinit var context: Context

    private val testUid = "test_user_id"

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = db.appDao()
        repository = AppRepository(dao, initialUserId = testUid)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun testAppName() {
        val appName = context.getString(R.string.app_name)
        assertEquals("MARQEI", appName)
    }

    @Test
    fun testClientCrudOperations() = runBlocking {
        val client = Client(
            id = UUID.randomUUID().toString(),
            name = "Carlos Silva",
            phone = "11987654321",
            notes = "Cliente VIP"
        )
        repository.saveClient(client)

        val retrieved = repository.getClientById(client.id)
        assertNotNull(retrieved)
        assertEquals("Carlos Silva", retrieved?.name)
        assertEquals("11987654321", retrieved?.phone)

        // Update
        val updated = retrieved!!.copy(name = "Carlos Alberto Silva")
        repository.saveClient(updated)
        assertEquals("Carlos Alberto Silva", repository.getClientById(client.id)?.name)

        // Delete
        repository.deleteClient(client.id)
        assertNull(repository.getClientById(client.id))
    }

    @Test
    fun testDurationCalculationHoursAndMinutes() {
        assertEquals("30 min", repository.formatDuration(30))
        assertEquals("45 min", repository.formatDuration(45))
        assertEquals("1h", repository.formatDuration(60))
        assertEquals("1h 15min", repository.formatDuration(75))
        assertEquals("1h 30min", repository.formatDuration(90))
        assertEquals("2h", repository.formatDuration(120))
        assertEquals("2h 30min", repository.formatDuration(150))
    }

    @Test
    fun testAppointmentConflictDetection() = runBlocking {
        val appt1 = Appointment(
            id = UUID.randomUUID().toString(),
            clientId = "c1",
            service = "Corte",
            date = "2026-10-20",
            time = "10:00",
            duration = 60,
            value = 50.0
        )
        repository.saveAppointment(appt1)

        // Overlapping at 10:30 (during appt1 10:00-11:00)
        val conflict1 = repository.checkConflict("2026-10-20", "10:30", 30)
        assertTrue(conflict1.hasConflict)

        // Conflict starting at 09:30 for 45 min (ends 10:15)
        val conflict2 = repository.checkConflict("2026-10-20", "09:30", 45)
        assertTrue(conflict2.hasConflict)

        // No conflict at 11:00
        val noConflict = repository.checkConflict("2026-10-20", "11:00", 30)
        assertFalse(noConflict.hasConflict)

        // Blocked time conflict
        val blocked = BlockedTime(
            id = UUID.randomUUID().toString(),
            date = "2026-10-20",
            startTime = "12:00",
            endTime = "13:00",
            reason = "Almoço"
        )
        repository.saveBlockedTime(blocked)

        val conflictBlocked = repository.checkConflict("2026-10-20", "12:15", 30)
        assertTrue(conflictBlocked.hasConflict)
    }

    @Test
    fun testAppointmentCancellationFreesSchedule() = runBlocking {
        val appt = Appointment(
            id = UUID.randomUUID().toString(),
            clientId = "c1",
            service = "Barba",
            date = "2026-10-21",
            time = "14:00",
            duration = 30,
            value = 30.0
        )
        repository.saveAppointment(appt)

        // Has conflict before cancellation
        assertTrue(repository.checkConflict("2026-10-21", "14:00", 30).hasConflict)

        // Cancel appointment
        repository.cancelAppointment(appt.id)

        // Conflict check now reports free schedule!
        val checkAfterCancel = repository.checkConflict("2026-10-21", "14:00", 30)
        assertFalse(checkAfterCancel.hasConflict)

        // Check appointment status is CANCELADO
        val retrieved = repository.getAppointmentById(appt.id)
        assertEquals(Appointment.STATUS_CANCELLED, retrieved?.status)
    }

    @Test
    fun testFinancialCalculationsAndReports() = runBlocking {
        val appt1 = Appointment(
            id = UUID.randomUUID().toString(),
            clientId = "c1",
            service = "Serviço 1",
            date = "2026-10-22",
            time = "10:00",
            duration = 30,
            value = 40.0,
            status = Appointment.STATUS_COMPLETED
        )
        val appt2 = Appointment(
            id = UUID.randomUUID().toString(),
            clientId = "c2",
            service = "Serviço 2",
            date = "2026-10-22",
            time = "11:00",
            duration = 45,
            value = 60.0,
            status = Appointment.STATUS_COMPLETED
        )
        val apptCancelled = Appointment(
            id = UUID.randomUUID().toString(),
            clientId = "c3",
            service = "Serviço 3",
            date = "2026-10-22",
            time = "14:00",
            duration = 30,
            value = 50.0,
            status = Appointment.STATUS_CANCELLED
        )

        repository.saveAppointment(appt1)
        repository.saveAppointment(appt2)
        repository.saveAppointment(apptCancelled)

        val all = dao.getAllAppointmentsSync(testUid)
        val completed = all.filter { it.status == Appointment.STATUS_COMPLETED }
        val revenue = completed.sumOf { it.price }

        assertEquals(2, completed.size)
        assertEquals(100.0, revenue, 0.001)
    }

    @Test
    fun testFullBackupExportAndRestoreRoundTrip() = runBlocking {
        val client = Client(id = "c1", name = "Test Client", phone = "999")
        val service = ServiceItem(id = "s1", name = "Test Service", price = 45.0)
        val settings = AppSettings(businessName = "Minha Barbearia Top", businessSubtitle = "Atendimento VIP")

        repository.saveClient(client)
        repository.saveService(service)
        repository.saveSettings(settings)

        val exportedJson = repository.exportBackupJson()
        assertTrue(exportedJson.contains("Test Client"))
        assertTrue(exportedJson.contains("Test Service"))
        assertTrue(exportedJson.contains("Minha Barbearia Top"))

        // Wipe and restore
        dao.deleteAllClients(testUid)
        dao.deleteAllServices(testUid)
        assertNull(repository.getClientById("c1"))

        repository.restoreBackupJson(exportedJson, overwriteExisting = true)

        assertNotNull(repository.getClientById("c1"))
        assertEquals("Test Client", repository.getClientById("c1")?.name)
        assertEquals("Minha Barbearia Top", repository.getSettingsSync().companyName)
    }

    @Test
    fun testLegacyDemoInspectionDoesNotAutoDeleteAndKeepsRealDataIntact() = runBlocking {
        // Simulate pre-existing legacy demo and real rows
        val demoClient = Client(id = "${AppRepository.LEGACY_DEMO_PREFIX}client_0", name = "Ana Clara Souza", notes = "Cliente demonstração")
        val realClient = Client(id = "real_1", name = "Cliente Real", notes = "Atendimento normal")
        repository.saveClient(demoClient)
        repository.saveClient(realClient)

        // Inspection identifies demo candidate cleanly without deleting real or demo automatically
        val (realList, demoList) = repository.separateDemoAndRealClients()
        assertEquals(1, realList.size)
        assertEquals("real_1", realList[0].id)
        assertEquals(1, demoList.size)
        assertEquals("${AppRepository.LEGACY_DEMO_PREFIX}client_0", demoList[0].id)

        // Explicit removal removes ONLY demo candidate, keeping real client untouched
        val removed = repository.removeInspectedDemoRecords()
        assertEquals(1, removed)
        val remaining = dao.getAllClientsSync(testUid)
        assertEquals(1, remaining.size)
        assertEquals("real_1", remaining[0].id)

        // Wipe all data does not re-inject demo services or clients
        repository.wipeAllData(testUid)
        val clientsAfterWipe = dao.getAllClientsSync(testUid)
        val servicesAfterWipe = dao.getAllServicesSync(testUid)
        assertTrue(clientsAfterWipe.isEmpty())
        assertTrue(servicesAfterWipe.isEmpty())
    }
}
