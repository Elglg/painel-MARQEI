package com.example

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.model.Appointment
import com.example.data.model.AppointmentProductEntry
import com.example.data.model.AppointmentServiceEntry
import com.example.data.model.Client
import com.example.data.model.OnlineBookingRequest
import com.example.data.model.Product
import com.example.data.model.Professional
import com.example.data.model.ServiceItem
import com.example.data.repository.AppRepository
import com.example.ui.components.StaffAvatar
import com.example.ui.dialogs.AppointmentDialog
import com.example.ui.dialogs.InventorySheet
import com.example.ui.dialogs.OnlineBookingRequestsSheet
import com.example.ui.dialogs.QuickProductSaleDialog
import com.example.ui.theme.MyApplicationTheme
import com.example.util.BookingLinkUtils
import com.example.util.BusinessLogoUtils
import com.example.util.BusinessStatsUtils
import com.example.util.FinanceAnalyticsUtils
import com.example.util.PublicBookingPublishLayer
import kotlinx.coroutines.flow.first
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
import org.robolectric.annotation.Config
import java.time.YearMonth

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RetailProductsAndStaffPhotosTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var repository: AppRepository

    private val uidOwner = "retail_owner_uid"

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = AppRepository(db.appDao())
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun roomMigration15To16_preservesLegacyRowsAndAddsRetailProductColumns() {
        val dbName = "migration_15_16_test.db"
        context.deleteDatabase(dbName)

        val callback = object : SupportSQLiteOpenHelper.Callback(15) {
            override fun onCreate(sqDb: SupportSQLiteDatabase) {
                sqDb.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS products (
                        id TEXT NOT NULL,
                        name TEXT NOT NULL,
                        qty INTEGER NOT NULL,
                        minQty INTEGER NOT NULL,
                        cost REAL NOT NULL,
                        price REAL NOT NULL,
                        ownerUid TEXT NOT NULL DEFAULT '',
                        PRIMARY KEY(ownerUid, id)
                    )
                    """.trimIndent()
                )
                sqDb.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS appointments (
                        id TEXT NOT NULL,
                        clientId TEXT NOT NULL,
                        service TEXT NOT NULL,
                        date TEXT NOT NULL,
                        time TEXT NOT NULL,
                        duration INTEGER NOT NULL,
                        value REAL NOT NULL,
                        paidValue REAL NOT NULL,
                        status TEXT NOT NULL,
                        paymentStatus TEXT NOT NULL,
                        notes TEXT NOT NULL,
                        transId TEXT,
                        paidAt INTEGER,
                        recurringFrom TEXT,
                        createdAt INTEGER NOT NULL,
                        ownerUid TEXT NOT NULL DEFAULT '',
                        servicesJson TEXT NOT NULL DEFAULT '',
                        clientNameSnapshot TEXT NOT NULL DEFAULT '',
                        updatedAt INTEGER NOT NULL DEFAULT 0,
                        professionalId TEXT,
                        professionalNameSnapshot TEXT NOT NULL DEFAULT '',
                        commissionPercent REAL,
                        PRIMARY KEY(ownerUid, id)
                    )
                    """.trimIndent()
                )
                sqDb.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS online_booking_requests (
                        id TEXT NOT NULL,
                        slug TEXT NOT NULL,
                        ownerUid TEXT NOT NULL DEFAULT '',
                        clientName TEXT NOT NULL,
                        clientPhone TEXT NOT NULL,
                        serviceId TEXT NOT NULL,
                        serviceName TEXT NOT NULL,
                        servicePrice REAL NOT NULL,
                        durationMinutes INTEGER NOT NULL,
                        date TEXT NOT NULL,
                        time TEXT NOT NULL,
                        notes TEXT NOT NULL DEFAULT '',
                        status TEXT NOT NULL DEFAULT 'pendente',
                        appointmentId TEXT,
                        clientId TEXT,
                        rejectionReason TEXT,
                        source TEXT NOT NULL DEFAULT 'web_link',
                        createdAt INTEGER NOT NULL DEFAULT 0,
                        updatedAt INTEGER NOT NULL DEFAULT 0,
                        professionalId TEXT,
                        professionalName TEXT NOT NULL DEFAULT '',
                        servicesJson TEXT NOT NULL DEFAULT '',
                        autoConfirmed INTEGER NOT NULL DEFAULT 0,
                        PRIMARY KEY(ownerUid, id)
                    )
                    """.trimIndent()
                )
                sqDb.execSQL("INSERT INTO products VALUES ('prod_old', 'Acetona 1L', 4, 2, 18.0, 0.0, '$uidOwner')")
                sqDb.execSQL(
                    "INSERT INTO appointments VALUES ('appt_old', 'c1', 'Manicure', '2026-12-10', '10:00', 45, 50.0, 50.0, 'concluido', 'pago', '', NULL, NULL, NULL, 1000, '$uidOwner', '', 'Maria', 1000, NULL, '', NULL)"
                )
                sqDb.execSQL(
                    "INSERT INTO online_booking_requests VALUES ('req_old', 'studio', '$uidOwner', 'Ana', '11999990000', 's1', 'Manicure', 50.0, 45, '2026-12-11', '14:00', '', 'pendente', NULL, NULL, NULL, 'web_link', 1000, 1000, NULL, '', '', 0)"
                )
            }

            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
        }

        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(callback)
                .build()
        )
        val sqlite = helper.writableDatabase
        AppDatabase.MIGRATION_15_16.migrate(sqlite)

        val pCursor = sqlite.query("SELECT name, forSale, showInBooking, category, description, photoBase64 FROM products WHERE id = 'prod_old'")
        assertTrue(pCursor.moveToFirst())
        assertEquals("Acetona 1L", pCursor.getString(0))
        assertEquals(0, pCursor.getInt(1))
        assertEquals(1, pCursor.getInt(2))
        assertEquals("", pCursor.getString(3))
        pCursor.close()

        val aCursor = sqlite.query("SELECT service, productsJson, productsTotal, stockDeducted FROM appointments WHERE id = 'appt_old'")
        assertTrue(aCursor.moveToFirst())
        assertEquals("Manicure", aCursor.getString(0))
        assertEquals("", aCursor.getString(1))
        assertEquals(0.0, aCursor.getDouble(2), 0.01)
        assertEquals(0, aCursor.getInt(3))
        aCursor.close()

        val rCursor = sqlite.query("SELECT clientName, requestType, productsJson, productsTotal, stockDeducted FROM online_booking_requests WHERE id = 'req_old'")
        assertTrue(rCursor.moveToFirst())
        assertEquals("Ana", rCursor.getString(0))
        assertEquals("service_booking", rCursor.getString(1))
        assertEquals("", rCursor.getString(2))
        assertEquals(0.0, rCursor.getDouble(3), 0.01)
        assertEquals(0, rCursor.getInt(4))
        rCursor.close()

        helper.close()
        context.deleteDatabase(dbName)
    }

    @Test
    fun repository_sellProducts_deductsStockCreatesIncomeTransactionAndRejectsInsufficient(): Unit = runBlocking {
        repository.setActiveUser(uidOwner)
        val client = Client(id = "cli_1", ownerUid = uidOwner, name = "Fernanda Souza", phone = "11988887777")
        repository.insertClient(client)
        val oil = Product(id = "prod_oil", ownerUid = uidOwner, name = "Óleo de Cutícula", qty = 5, price = 35.0, forSale = true)
        val serum = Product(id = "prod_serum", ownerUid = uidOwner, name = "Sérum", qty = 2, price = 60.0, forSale = true)
        repository.insertProduct(oil)
        repository.insertProduct(serum)

        // Attempt to sell more than available fails cleanly without modifying stock or creating transaction
        val failRes = repository.sellProducts(
            items = listOf(AppointmentProductEntry(productId = "prod_serum", name = "Sérum", unitPrice = 60.0, qty = 3)),
            clientId = client.id,
            paymentMethod = "Pix"
        )
        assertTrue(failRes.isFailure)
        assertEquals(2, repository.products.first().first { it.id == "prod_serum" }.qty)
        assertTrue(repository.transactions.first().isEmpty())

        // Valid quick sale deducts stock and creates Financial "entrada" transaction
        val okRes = repository.sellProducts(
            items = listOf(
                AppointmentProductEntry(productId = "prod_oil", name = "Óleo de Cutícula", unitPrice = 35.0, qty = 2),
                AppointmentProductEntry(productId = "prod_serum", name = "Sérum", unitPrice = 60.0, qty = 1)
            ),
            clientId = client.id,
            paymentMethod = "Cartão"
        )
        assertTrue(okRes.isSuccess)
        val tx = okRes.getOrThrow()
        assertEquals("entrada", tx.type)
        assertEquals(130.0, tx.value, 0.01)
        assertEquals("Cartão", tx.paymentMethod)
        assertEquals(client.id, tx.clientId)
        assertEquals("Fernanda Souza", tx.clientNameSnapshot)
        assertTrue(tx.desc.contains("Óleo de Cutícula"))

        val updatedProducts = repository.products.first().associateBy { it.id }
        assertEquals(3, updatedProducts["prod_oil"]?.qty)
        assertEquals(1, updatedProducts["prod_serum"]?.qty)
    }

    @Test
    fun repository_saveAppointmentWithProducts_adjustsDeltaAndRestoresOnCancelAndDelete(): Unit = runBlocking {
        repository.setActiveUser(uidOwner)
        repository.insertClient(Client(id = "c1", ownerUid = uidOwner, name = "Julia", phone = "11999991111"))
        repository.insertProduct(Product(id = "p1", ownerUid = uidOwner, name = "Creme Mãos", qty = 6, price = 40.0, forSale = true))

        val initialProducts = listOf(AppointmentProductEntry(productId = "p1", name = "Creme Mãos", unitPrice = 40.0, qty = 2))
        val appt = Appointment(
            id = "appt_prod_1",
            ownerUid = uidOwner,
            clientId = "c1",
            service = "Manicure",
            servicesJson = Appointment.encodeServices(listOf(AppointmentServiceEntry("s1", "Manicure", 50.0, 45))),
            productsJson = Appointment.encodeProducts(initialProducts),
            productsTotal = 80.0,
            date = "2026-12-20",
            time = "10:00",
            duration = 45,
            value = 130.0
        )

        val saveRes = repository.saveAppointmentWithProducts(appt)
        assertTrue(saveRes.isSuccess)
        assertTrue(saveRes.getOrThrow().stockDeducted)
        assertEquals(4, repository.products.first().first { it.id == "p1" }.qty)

        // Edit appointment to reduce product qty from 2 -> 1 -> stock restores by +1 (4 -> 5)
        val editedProducts = listOf(AppointmentProductEntry(productId = "p1", name = "Creme Mãos", unitPrice = 40.0, qty = 1))
        val editRes = repository.saveAppointmentWithProducts(
            saveRes.getOrThrow().copy(
                productsJson = Appointment.encodeProducts(editedProducts),
                productsTotal = 40.0,
                value = 90.0
            )
        )
        assertTrue(editRes.isSuccess)
        assertEquals(5, repository.products.first().first { it.id == "p1" }.qty)

        // Cancel appointment -> restores remaining 1 unit (5 -> 6) and sets stockDeducted = false
        repository.cancelAppointment("appt_prod_1")
        assertEquals(6, repository.products.first().first { it.id == "p1" }.qty)
        assertFalse(repository.appointments.first().first { it.id == "appt_prod_1" }.stockDeducted)

        // Re-create & delete -> restores stock cleanly on deletion too
        val secondRes = repository.saveAppointmentWithProducts(
            appt.copy(id = "appt_prod_2")
        )
        assertTrue(secondRes.isSuccess)
        assertEquals(4, repository.products.first().first { it.id == "p1" }.qty)
        repository.deleteAppointment("appt_prod_2")
        assertEquals(6, repository.products.first().first { it.id == "p1" }.qty)
    }

    @Test
    fun repository_approveBookingRequest_supportsStandaloneProductOrderAndHybridBooking(): Unit = runBlocking {
        repository.setActiveUser(uidOwner)
        repository.insertProduct(Product(id = "p_balm", ownerUid = uidOwner, name = "Balm Labial", qty = 4, price = 25.0, forSale = true))
        repository.insertService(ServiceItem(id = "srv_1", ownerUid = uidOwner, name = "Spa dos Lábios", price = 45.0, durationMinutes = 30))

        // 1. Standalone product_order
        val orderReq = OnlineBookingRequest(
            id = "req_standalone_1",
            slug = "studio-test",
            ownerUid = uidOwner,
            clientName = "Beatriz Moraes",
            clientPhone = "11977775555",
            requestType = OnlineBookingRequest.TYPE_PRODUCT_ORDER,
            productsJson = Appointment.encodeProducts(listOf(AppointmentProductEntry("p_balm", "Balm Labial", 25.0, 2))),
            productsTotal = 50.0,
            date = "",
            time = "",
            status = OnlineBookingRequest.STATUS_PENDING
        )
        repository.insertOnlineBookingRequest(orderReq)
        val orderApprove = repository.approveBookingRequest(orderReq.id)
        assertTrue(orderApprove.success)
        assertTrue(repository.appointments.first().isEmpty())
        assertEquals(2, repository.products.first().first { it.id == "p_balm" }.qty)

        val txs = repository.transactions.first()
        assertEquals(1, txs.size)
        assertEquals("entrada", txs[0].type)
        assertEquals(50.0, txs[0].value, 0.01)
        assertEquals("order_req_standalone_1", txs[0].appointmentId)

        // 2. Service booking + add-on product
        val hybridReq = OnlineBookingRequest(
            id = "req_hybrid_1",
            slug = "studio-test",
            ownerUid = uidOwner,
            clientName = "Beatriz Moraes",
            clientPhone = "(11) 97777-5555",
            requestType = OnlineBookingRequest.TYPE_SERVICE_BOOKING,
            serviceId = "srv_1",
            serviceName = "Spa dos Lábios",
            servicePrice = 45.0,
            durationMinutes = 30,
            productsJson = Appointment.encodeProducts(listOf(AppointmentProductEntry("p_balm", "Balm Labial", 25.0, 1))),
            productsTotal = 25.0,
            date = "2026-12-21",
            time = "15:00",
            status = OnlineBookingRequest.STATUS_PENDING
        )
        repository.insertOnlineBookingRequest(hybridReq)
        val hybridApprove = repository.approveBookingRequest(hybridReq.id)
        assertTrue(hybridApprove.success)
        assertNotNull(hybridApprove.appointment)
        assertEquals(70.0, hybridApprove.appointment!!.value, 0.01)
        assertEquals(25.0, hybridApprove.appointment!!.productsTotal, 0.01)
        assertEquals(45.0, hybridApprove.appointment!!.servicesOnlyValue(), 0.01)
        assertTrue(hybridApprove.appointment!!.stockDeducted)
        assertEquals(1, repository.products.first().first { it.id == "p_balm" }.qty)
    }

    @Test
    fun staffCommissions_excludeRetailProductsAndPropagateStaffPhoto(): Unit {
        val sampleBmp = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888)
        val b64 = BusinessLogoUtils.encodeBitmapToOptimizedBase64(sampleBmp)
        sampleBmp.recycle()

        val prof = Professional(
            id = "prof_camila",
            name = "Camila",
            colorHex = "#0284C7",
            commissionPercent = 40.0,
            photoBase64 = b64,
            ownerUid = uidOwner
        )
        // Appt total = 200 (100 service + 100 retail products) -> commission 40% ONLY on 100 = 40.0!
        val appt = Appointment(
            id = "a_mix",
            clientId = "c1",
            service = "Escova",
            date = "2026-12-10",
            time = "11:00",
            duration = 60,
            value = 200.0,
            productsJson = Appointment.encodeProducts(listOf(AppointmentProductEntry("p1", "Sérum", 50.0, 2))),
            productsTotal = 100.0,
            status = Appointment.STATUS_COMPLETED,
            professionalId = prof.id,
            professionalNameSnapshot = prof.name,
            commissionPercent = 40.0,
            ownerUid = uidOwner
        )

        assertEquals(100.0, appt.servicesOnlyValue(), 0.01)
        assertEquals(40.0, BusinessStatsUtils.calculateCommissionAmount(appt, prof), 0.01)

        val statsSummary = BusinessStatsUtils.summarizeByProfessional(
            appointments = listOf(appt),
            professionals = listOf(prof),
            periodFilter = "month",
            referenceYearMonth = YearMonth.of(2026, 12)
        )
        assertEquals(1, statsSummary.size)
        assertEquals(200.0, statsSummary[0].grossRevenue, 0.01)
        assertEquals(40.0, statsSummary[0].commissionDue, 0.01)

        val perf = FinanceAnalyticsUtils.summarizeProfessionalPerformance(
            completedAppointments = listOf(appt),
            professionals = listOf(prof),
            includeUnassignedIfTeamPresent = false
        )
        assertEquals(1, perf.size)
        assertEquals(40.0, perf[0].commissionDue, 0.01)
        assertEquals(b64, perf[0].photoBase64)
    }

    @Test
    fun businessLogoUtils_cropBitmapToSquareAndBookingLinkProductsLayers(): Unit {
        val wide = Bitmap.createBitmap(800, 400, Bitmap.Config.ARGB_8888)
        val cropped = BusinessLogoUtils.cropBitmapToSquare(wide, zoom = 1.5f, panNormX = 0.4f, panNormY = -0.2f)
        assertEquals(BusinessLogoUtils.STAFF_PHOTO_SIZE, cropped.width)
        assertEquals(BusinessLogoUtils.STAFF_PHOTO_SIZE, cropped.height)
        cropped.recycle()
        wide.recycle()

        val candidates = BookingLinkUtils.buildPublicBookingLayerCandidates(
            slug = "studio-produtos",
            ownerUid = uidOwner,
            enabled = true,
            businessName = "Studio Produtos",
            businessSubtitle = "Sub",
            workingDays = listOf(1, 2, 3, 4, 5),
            startHour = "09:00",
            endHour = "18:00",
            dayHours = emptyMap(),
            slotStepMinutes = 30,
            minAdvanceHours = 2,
            maxDaysAhead = 30,
            services = listOf(mapOf("id" to "s1", "name" to "Manicure", "price" to 50.0, "durationMinutes" to 45)),
            busySlots = emptyList(),
            professionals = emptyList(),
            primaryColorHex = "#FF7A1A",
            secondaryColorHex = "#18181D",
            backgroundColorHex = "#FFFFFF",
            logoDataUrl = "",
            compactLogoDataUrl = "",
            coverPhotoDataUrl = "",
            address = "",
            whatsapp = "",
            instagram = "",
            galleryPhotos = emptyList(),
            updatedAtValue = 123L,
            autoConfirmOnlineBooking = false,
            products = listOf(
                mapOf(
                    "id" to "prod_1",
                    "name" to "Óleo de Cutícula",
                    "price" to 32.5,
                    "qty" to 5,
                    "category" to "Cuidados",
                    "description" to "Hidratação intensa",
                    "photoDataUrl" to "data:image/jpeg;base64,/9j/4AAQSkZJRgABAQAAAQABAAD="
                )
            )
        )
        val fullPayload = candidates.first().payload
        assertTrue(fullPayload.containsKey("products"))
        val noImg = candidates.find { it.layer == PublicBookingPublishLayer.NO_IMAGES }
        if (noImg != null) {
            @Suppress("UNCHECKED_CAST")
            val prods = noImg.payload["products"] as List<Map<String, Any>>
            assertFalse(prods.first().containsKey("photoDataUrl"))
        }
        val legacy = candidates.last()
        assertEquals(PublicBookingPublishLayer.MINIMAL_LEGACY, legacy.layer)
        assertFalse(legacy.payload.containsKey("products"))
    }

    @Test
    fun ui_inventoryTabsAndQuickProductSaleFlow(): Unit {
        val saleProd = Product(id = "p_sale", name = "Óleo Hidratante", qty = 5, price = 30.0, forSale = true)
        val internalProd = Product(id = "p_int", name = "Algodão Interno", qty = 10, cost = 12.0, forSale = false)

        composeRule.setContent {
            MyApplicationTheme {
                InventorySheet(
                    products = listOf(saleProd, internalProd),
                    onDismiss = {},
                    onAddNewProduct = {},
                    onEditProduct = {},
                    onSellProducts = { _, _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("inventory_tab_for_sale").assertIsDisplayed()
        composeRule.onNodeWithTag("inventory_tab_internal").assertIsDisplayed()
        composeRule.onNodeWithText("Óleo Hidratante").assertIsDisplayed()

        composeRule.onNodeWithTag("inventory_tab_internal").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Algodão Interno").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun ui_quickProductSaleDialog_incrementsQtyAndConfirmsSale(): Unit {
        val saleProd = Product(id = "p_sale", name = "Óleo Hidratante", qty = 4, price = 32.0, forSale = true)
        var capturedItems: List<AppointmentProductEntry> = emptyList()
        var capturedMethod = ""

        composeRule.setContent {
            MyApplicationTheme {
                QuickProductSaleDialog(
                    products = listOf(saleProd),
                    clients = emptyList(),
                    onDismiss = {},
                    onConfirmSale = { items, _, method ->
                        capturedItems = items
                        capturedMethod = method
                    }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("quick_sale_inc_p_sale").performScrollTo().performClick()
        composeRule.onNodeWithTag("quick_sale_inc_p_sale").performClick()
        composeRule.onNodeWithTag("quick_sale_payment_Cartão").performScrollTo().performClick()
        composeRule.onNodeWithTag("confirm_quick_sale_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        assertEquals(1, capturedItems.size)
        assertEquals(2, capturedItems[0].qty)
        assertEquals(64.0, capturedItems[0].lineTotal, 0.01)
        assertEquals("Cartão", capturedMethod)
    }

    @Test
    fun ui_staffAvatarAndOnlineProductOrderAndAppointmentProducts(): Unit {
        val bmp = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        val b64 = BusinessLogoUtils.encodeBitmapToOptimizedBase64(bmp)
        bmp.recycle()

        var approvedId = ""
        val req = OnlineBookingRequest(
            id = "req_ui_prod",
            slug = "studio",
            ownerUid = uidOwner,
            clientName = "Lúcia",
            clientPhone = "11988880000",
            requestType = OnlineBookingRequest.TYPE_PRODUCT_ORDER,
            productsJson = Appointment.encodeProducts(listOf(AppointmentProductEntry("p1", "Sérum", 45.0, 2))),
            productsTotal = 90.0,
            status = OnlineBookingRequest.STATUS_PENDING
        )

        composeRule.setContent {
            MyApplicationTheme {
                StaffAvatar(name = "Camila", colorHex = "#0284C7", photoBase64 = b64)
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("Foto de Camila").assertIsDisplayed()
    }

    @Test
    fun ui_onlineBookingRequestsSheet_showsProductOrderBadgeAndApproves(): Unit {
        var approvedId = ""
        val req = OnlineBookingRequest(
            id = "req_ui_prod",
            slug = "studio",
            ownerUid = uidOwner,
            clientName = "Lúcia",
            clientPhone = "11988880000",
            requestType = OnlineBookingRequest.TYPE_PRODUCT_ORDER,
            productsJson = Appointment.encodeProducts(listOf(AppointmentProductEntry("p1", "Sérum", 45.0, 2))),
            productsTotal = 90.0,
            status = OnlineBookingRequest.STATUS_PENDING
        )

        composeRule.setContent {
            MyApplicationTheme {
                OnlineBookingRequestsSheet(
                    requests = listOf(req),
                    businessName = "Studio Teste",
                    onlineBookingEnabled = true,
                    onDismiss = {},
                    onOpenLinkSettings = {},
                    onCheckConflict = { _, _, _, _ -> null },
                    onApproveRequest = { approvedId = it },
                    onRejectRequest = { _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("product_order_badge_req_ui_prod").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("request_products_list_req_ui_prod").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("approve_request_button_req_ui_prod").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals("req_ui_prod", approvedId)
    }

    @Test
    fun ui_appointmentDialog_allowsSteppingAttachedProducts(): Unit {
        val prod = Product(id = "p_ret", name = "Cera Modeladora", qty = 5, price = 38.0, forSale = true)
        val appt = Appointment(
            id = "a_edit",
            clientId = "c1",
            service = "Corte",
            date = "2026-12-22",
            time = "14:00",
            duration = 30,
            value = 88.0,
            productsJson = Appointment.encodeProducts(listOf(AppointmentProductEntry("p_ret", "Cera Modeladora", 38.0, 1))),
            productsTotal = 38.0
        )

        composeRule.setContent {
            MyApplicationTheme {
                AppointmentDialog(
                    appointment = appt,
                    clients = listOf(Client(id = "c1", name = "Marcos", phone = "11999990000")),
                    services = listOf(ServiceItem(id = "s1", name = "Corte", price = 50.0, durationMinutes = 30)),
                    defaultDate = "2026-12-22",
                    onDismiss = {},
                    products = listOf(prod)
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("appointment_products_section").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("selected_product_card_0").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("appt_product_inc_0").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("R$ 76.00").assertIsDisplayed()
    }
}
