package com.example

import android.app.Application
import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.model.AppSettings
import com.example.data.model.Appointment
import com.example.data.model.AppointmentProductEntry
import com.example.data.model.AppointmentServiceEntry
import com.example.data.model.Client
import com.example.data.model.OnlineBookingRequest
import com.example.data.model.Product
import com.example.data.model.ServiceItem
import com.example.data.model.Transaction
import com.example.data.repository.AppRepository
import com.example.ui.MainViewModel
import com.example.ui.dialogs.BookingLinkSheet
import com.example.ui.dialogs.OnlineBookingRequestsSheet
import com.example.ui.dialogs.ProductDialog
import com.example.ui.dialogs.ServiceDialog
import com.example.ui.theme.MyApplicationTheme
import com.example.util.BookingLinkUtils
import com.example.util.PublicBookingPublishLayer
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PromoAndPixDepositTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var repository: AppRepository
    private val uidOwner = "promo_pix_owner_uid"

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
    fun modelHelpers_promoAndAdvanceDepositsWorkForServicesAndProducts(): Unit {
        val svc = ServiceItem(
            id = "s1",
            name = "Progressiva",
            price = 200.0,
            durationMinutes = 120,
            promoEnabled = true,
            promoPrice = 150.0,
            advanceEnabled = true,
            advanceType = ServiceItem.ADVANCE_TYPE_PERCENT,
            advanceValue = 30.0
        )
        assertTrue(svc.hasActivePromo())
        assertEquals(150.0, svc.effectivePrice(), 0.01)
        assertEquals(45.0, svc.computeAdvanceDeposit(), 0.01)
        assertTrue(svc.formatAdvanceLabel().contains("30%"))

        val invalidPromoSvc = svc.copy(promoPrice = 250.0)
        assertFalse(invalidPromoSvc.hasActivePromo())
        assertEquals(200.0, invalidPromoSvc.effectivePrice(), 0.01)

        val prod = Product(
            id = "p1",
            name = "Sérum Capilar",
            qty = 5,
            price = 80.0,
            forSale = true,
            promoEnabled = true,
            promoPrice = 60.0,
            advanceEnabled = true,
            advanceType = Product.ADVANCE_TYPE_FIXED,
            advanceValue = 25.0
        )
        assertTrue(prod.hasActivePromo())
        assertEquals(60.0, prod.effectivePrice(), 0.01)
        assertEquals(25.0, prod.computeAdvanceDeposit(), 0.01)

        val combinedDeposit = BookingLinkUtils.calculateTotalAdvanceDeposit(
            services = listOf(svc),
            products = listOf(prod to 2)
        )
        // 45.0 + (25.0 * 2) = 95.0
        assertEquals(95.0, combinedDeposit, 0.01)

        val brCode = BookingLinkUtils.generateAdvancePixBrCode(
            pixKey = "contato@studio.com.br",
            recipientName = "Studio Beleza",
            city = "São Paulo",
            amount = 95.0,
            txId = "REQ95"
        )
        assertTrue(brCode.startsWith("000201"))
        assertTrue(brCode.contains("br.gov.bcb.pix"))
        assertTrue(brCode.contains("540595.00"))

        val candidates = BookingLinkUtils.buildPublicBookingLayerCandidates(
            slug = "studio-pix",
            ownerUid = uidOwner,
            enabled = true,
            businessName = "Studio Beleza",
            businessSubtitle = "",
            workingDays = listOf(1, 2, 3, 4, 5),
            startHour = "09:00",
            endHour = "18:00",
            dayHours = emptyMap(),
            slotStepMinutes = 30,
            minAdvanceHours = 2,
            maxDaysAhead = 30,
            services = listOf(
                mapOf(
                    "id" to "s1",
                    "name" to "Progressiva",
                    "price" to 150.0,
                    "originalPrice" to 200.0,
                    "promoEnabled" to true,
                    "promoPrice" to 150.0,
                    "advanceEnabled" to true,
                    "advanceType" to "percent",
                    "advanceValue" to 30.0
                )
            ),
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
            updatedAtValue = 1L,
            pixEnabled = true,
            pixMode = AppSettings.PIX_MODE_MERCADOPAGO,
            pixAutoEnabled = true,
            pixKeyType = "email",
            pixKey = "contato@studio.com.br",
            pixRecipientName = "Studio Beleza",
            pixCity = "São Paulo"
        )
        val fullPayload = candidates.first().payload
        assertEquals(true, fullPayload["pixEnabled"])
        assertEquals(AppSettings.PIX_MODE_MERCADOPAGO, fullPayload["pixMode"])
        assertEquals(true, fullPayload["pixAutoEnabled"])
        assertFalse(fullPayload.containsKey("accessToken"))
        assertFalse(fullPayload.containsKey("mpAccessToken"))
    }

    @Test
    fun roomMigration16To17_preservesRowsAndAddsPromoAndPixColumns(): Unit {
        val dbName = "migration_16_17_test.db"
        context.deleteDatabase(dbName)

        val callback = object : SupportSQLiteOpenHelper.Callback(16) {
            override fun onCreate(sqDb: SupportSQLiteDatabase) {
                sqDb.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS services (
                        id TEXT NOT NULL,
                        name TEXT NOT NULL,
                        price REAL NOT NULL,
                        durationMinutes INTEGER NOT NULL,
                        ownerUid TEXT NOT NULL DEFAULT '',
                        description TEXT NOT NULL DEFAULT '',
                        category TEXT NOT NULL DEFAULT '',
                        photoBase64 TEXT NOT NULL DEFAULT '',
                        PRIMARY KEY(ownerUid, id)
                    )
                    """.trimIndent()
                )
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
                        forSale INTEGER NOT NULL DEFAULT 0,
                        category TEXT NOT NULL DEFAULT '',
                        description TEXT NOT NULL DEFAULT '',
                        showInBooking INTEGER NOT NULL DEFAULT 1,
                        photoBase64 TEXT NOT NULL DEFAULT '',
                        updatedAt INTEGER NOT NULL DEFAULT 0,
                        PRIMARY KEY(ownerUid, id)
                    )
                    """.trimIndent()
                )
                sqDb.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS app_settings (
                        id INTEGER NOT NULL,
                        businessName TEXT NOT NULL,
                        businessSubtitle TEXT NOT NULL,
                        notificationsEnabled INTEGER NOT NULL,
                        reminderMinutesBefore INTEGER NOT NULL,
                        notifyCancelledAppointments INTEGER NOT NULL,
                        notifyClientBirthday INTEGER NOT NULL,
                        notifyClientArrived INTEGER NOT NULL,
                        notifyNewClient INTEGER NOT NULL,
                        notifyOnlineBookingRequest INTEGER NOT NULL,
                        notifyUpcomingReminder INTEGER NOT NULL,
                        businessLogoBase64 TEXT NOT NULL,
                        updatedAt INTEGER NOT NULL,
                        ownerUid TEXT NOT NULL DEFAULT '',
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
                        requestType TEXT NOT NULL DEFAULT 'service_booking',
                        productsJson TEXT NOT NULL DEFAULT '',
                        productsTotal REAL NOT NULL DEFAULT 0.0,
                        stockDeducted INTEGER NOT NULL DEFAULT 0,
                        PRIMARY KEY(ownerUid, id)
                    )
                    """.trimIndent()
                )
                sqDb.execSQL("INSERT INTO services VALUES ('s_old', 'Manicure', 55.0, 45, '$uidOwner', '', '', '')")
                sqDb.execSQL("INSERT INTO products VALUES ('p_old', 'Óleo', 3, 1, 10.0, 35.0, '$uidOwner', 1, '', '', 1, '', 1000)")
                sqDb.execSQL("INSERT INTO app_settings VALUES (1, 'Studio', 'Sub', 1, 60, 1, 1, 1, 1, 1, 1, '', 1000, '$uidOwner')")
                sqDb.execSQL(
                    "INSERT INTO online_booking_requests VALUES ('r_old', 'slug', '$uidOwner', 'Ana', '11999990000', 's_old', 'Manicure', 55.0, 45, '2026-12-20', '10:00', '', 'pendente', NULL, NULL, NULL, 'web_link', 1000, 1000, NULL, '', '', 0, 'service_booking', '', 0.0, 0)"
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
        AppDatabase.MIGRATION_16_17.migrate(sqlite)

        val sCursor = sqlite.query("SELECT name, promoEnabled, promoPrice, advanceEnabled, advanceType, advanceValue FROM services WHERE id = 's_old'")
        assertTrue(sCursor.moveToFirst())
        assertEquals("Manicure", sCursor.getString(0))
        assertEquals(0, sCursor.getInt(1))
        assertEquals(0.0, sCursor.getDouble(2), 0.01)
        assertEquals(0, sCursor.getInt(3))
        assertEquals("fixed", sCursor.getString(4))
        assertEquals(0.0, sCursor.getDouble(5), 0.01)
        sCursor.close()

        val setCursor = sqlite.query("SELECT pixEnabled, pixMode, pixKeyType, pixAutoConfigured FROM app_settings WHERE ownerUid = '$uidOwner'")
        assertTrue(setCursor.moveToFirst())
        assertEquals(0, setCursor.getInt(0))
        assertEquals("manual", setCursor.getString(1))
        assertEquals("cpf", setCursor.getString(2))
        assertEquals(0, setCursor.getInt(3))
        setCursor.close()

        val reqCursor = sqlite.query("SELECT advanceAmount, pixMode, pixStatus, pixPaidAmount FROM online_booking_requests WHERE id = 'r_old'")
        assertTrue(reqCursor.moveToFirst())
        assertEquals(0.0, reqCursor.getDouble(0), 0.01)
        assertEquals("", reqCursor.getString(1))
        assertEquals("", reqCursor.getString(2))
        assertEquals(0.0, reqCursor.getDouble(3), 0.01)
        reqCursor.close()

        helper.close()
        context.deleteDatabase(dbName)
    }

    @Test
    fun repository_approveBookingRequestWithAdvanceRecordsAdvPixTxOnceAndSetsPartialStatus(): Unit = runBlocking {
        repository.setActiveUser(uidOwner)
        val svc = ServiceItem(
            id = "s_combo",
            ownerUid = uidOwner,
            name = "Combo Spa",
            price = 120.0,
            durationMinutes = 60,
            promoEnabled = true,
            promoPrice = 100.0,
            advanceEnabled = true,
            advanceType = ServiceItem.ADVANCE_TYPE_FIXED,
            advanceValue = 30.0
        )
        repository.insertService(svc)

        // Case 1: Manual PIX awaiting confirmation -> operator marks PIX as received on approval -> creates advpix_ tx + partial status
        val manualReq = OnlineBookingRequest(
            id = "req_manual_pix",
            slug = "studio",
            ownerUid = uidOwner,
            clientName = "Clara Silva",
            clientPhone = "11988887777",
            serviceId = "s_combo",
            serviceName = "Combo Spa",
            servicePrice = 100.0,
            durationMinutes = 60,
            date = "2026-12-23",
            time = "10:00",
            status = OnlineBookingRequest.STATUS_PENDING,
            advanceAmount = 30.0,
            pixMode = OnlineBookingRequest.PIX_MODE_MANUAL,
            pixStatus = OnlineBookingRequest.PIX_STATUS_AWAITING
        )
        repository.insertOnlineBookingRequest(manualReq)

        val res1 = repository.approveBookingRequest(manualReq.id, markAdvanceAsPaid = true)
        assertTrue(res1.success)
        assertNotNull(res1.appointment)
        assertEquals(100.0, res1.appointment!!.value, 0.01)
        assertEquals(30.0, res1.appointment!!.paidValue, 0.01)
        assertEquals("parcial", res1.appointment!!.paymentStatus)
        assertEquals(OnlineBookingRequest.PIX_STATUS_PAID, res1.updatedRequest!!.pixStatus)

        val txsAfterFirst = repository.transactions.first()
        assertEquals(1, txsAfterFirst.size)
        assertEquals("advpix_req_manual_pix", txsAfterFirst[0].id)
        assertEquals(30.0, txsAfterFirst[0].value, 0.01)

        // Case 2: Already pre-recorded advpix_ transaction (e.g., from server MP webhook) does NOT duplicate Financial transaction
        val mpReq = OnlineBookingRequest(
            id = "req_mp_paid",
            slug = "studio",
            ownerUid = uidOwner,
            clientName = "Bruna Costa",
            clientPhone = "11977776666",
            serviceId = "s_combo",
            serviceName = "Combo Spa",
            servicePrice = 100.0,
            durationMinutes = 60,
            date = "2026-12-23",
            time = "14:00",
            status = OnlineBookingRequest.STATUS_PENDING,
            advanceAmount = 30.0,
            pixMode = OnlineBookingRequest.PIX_MODE_MERCADOPAGO,
            pixStatus = OnlineBookingRequest.PIX_STATUS_PAID,
            pixPaidAmount = 30.0,
            pixPaidAt = System.currentTimeMillis()
        )
        repository.insertTransaction(
            Transaction(
                id = "advpix_req_mp_paid",
                type = "entrada",
                desc = "Sinal PIX online (Bruna Costa)",
                value = 30.0,
                date = "2026-12-23",
                appointmentId = "advpix_req_mp_paid",
                auto = true,
                ownerUid = uidOwner
            )
        )
        repository.insertOnlineBookingRequest(mpReq)

        val res2 = repository.approveBookingRequest(mpReq.id, markAdvanceAsPaid = true)
        assertTrue(res2.success)
        assertEquals(30.0, res2.appointment!!.paidValue, 0.01)
        val mpTxs = repository.transactions.first().filter { it.id == "advpix_req_mp_paid" || it.appointmentId == res2.appointment!!.id }
        assertEquals(1, mpTxs.size)

        // Case 3: Operator approves manual request WITHOUT marking PIX paid -> paidValue remains 0, status pendente
        val unpaidReq = OnlineBookingRequest(
            id = "req_unpaid_pix",
            slug = "studio",
            ownerUid = uidOwner,
            clientName = "Paula Dias",
            clientPhone = "11966665555",
            serviceId = "s_combo",
            serviceName = "Combo Spa",
            servicePrice = 100.0,
            durationMinutes = 60,
            date = "2026-12-23",
            time = "16:00",
            status = OnlineBookingRequest.STATUS_PENDING,
            advanceAmount = 30.0,
            pixMode = OnlineBookingRequest.PIX_MODE_MANUAL,
            pixStatus = OnlineBookingRequest.PIX_STATUS_AWAITING
        )
        repository.insertOnlineBookingRequest(unpaidReq)
        val res3 = repository.approveBookingRequest(unpaidReq.id, markAdvanceAsPaid = false)
        assertTrue(res3.success)
        assertEquals(0.0, res3.appointment!!.paidValue, 0.01)
        assertEquals("pendente", res3.appointment!!.paymentStatus)
    }

    @Test
    fun mainViewModel_validatesPromoAndAdvanceDepositOnServiceAndProduct(): Unit = runBlocking {
        val vm = MainViewModel(context.applicationContext as Application)
        val collectedToasts = mutableListOf<String>()
        val collectJob = launch(Dispatchers.Unconfined) {
            vm.toastEvents.collect { collectedToasts.add(it) }
        }
        // Reject invalid promoPrice >= price
        vm.saveService(
            id = null,
            name = "Corte Promo Inválida",
            price = 80.0,
            promoEnabled = true,
            promoPrice = 90.0
        )
        yield()
        assertTrue(
            "Expected promo toast, got: $collectedToasts",
            collectedToasts.any { it.contains("menor que o valor normal") }
        )

        // Reject fixed advance exceeding effective price
        vm.saveProduct(
            id = null,
            name = "Óleo Inválido",
            qty = 5,
            minQty = 1,
            cost = 10.0,
            forSale = true,
            price = 50.0,
            description = "",
            category = "",
            photoBase64 = "",
            showInBooking = true,
            promoEnabled = true,
            promoPrice = 40.0,
            advanceEnabled = true,
            advanceType = Product.ADVANCE_TYPE_FIXED,
            advanceValue = 45.0
        )
        yield()
        assertTrue(
            "Expected product advance toast, got: $collectedToasts",
            collectedToasts.any { it.contains("preço do produto") }
        )
        collectJob.cancel()
    }

    @Test
    fun ui_serviceDialogAndProductDialog_togglePromoAndAdvanceAndSaveFull(): Unit {
        var savedSvcPromo = false
        var savedSvcPromoPrice = 0.0
        var savedSvcAdv = false
        var savedSvcAdvType = ""
        var savedSvcAdvVal = 0.0

        composeRule.setContent {
            MyApplicationTheme {
                ServiceDialog(
                    service = ServiceItem(id = "s1", name = "Manicure", price = 60.0, durationMinutes = 45),
                    onDismiss = {},
                    onSave = { _, _, _, _ -> },
                    onSaveFull = { _, _, _, _, _, _, _, promoEnabled, promoPrice, advEnabled, advType, advVal ->
                        savedSvcPromo = promoEnabled
                        savedSvcPromoPrice = promoPrice
                        savedSvcAdv = advEnabled
                        savedSvcAdvType = advType
                        savedSvcAdvVal = advVal
                    }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("service_promo_switch").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("service_promo_price_input").performScrollTo().performTextInput("45")
        composeRule.onNodeWithTag("service_advance_switch").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("service_advance_type_percent").performScrollTo().performClick()
        composeRule.onNodeWithTag("service_advance_value_input").performScrollTo().performTextInput("25")
        composeRule.onNodeWithTag("save_service_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        assertTrue(savedSvcPromo)
        assertEquals(45.0, savedSvcPromoPrice, 0.01)
        assertTrue(savedSvcAdv)
        assertEquals(ServiceItem.ADVANCE_TYPE_PERCENT, savedSvcAdvType)
        assertEquals(25.0, savedSvcAdvVal, 0.01)
    }

    @Test
    fun ui_productDialog_savesPromoAndFixedAdvance(): Unit {
        var capturedPromo = false
        var capturedPromoPrice = 0.0
        var capturedAdv = false
        var capturedAdvVal = 0.0

        composeRule.setContent {
            MyApplicationTheme {
                ProductDialog(
                    product = Product(id = "p1", name = "Sérum", qty = 4, price = 80.0, forSale = true),
                    onDismiss = {},
                    onSave = { _, _, _, _, _ -> },
                    onDelete = {},
                    initialForSale = true,
                    onSaveWithPromoAndAdvance = { _, _, _, _, _, _, _, _, _, _, _, promoEn, promoP, advEn, _, advV ->
                        capturedPromo = promoEn
                        capturedPromoPrice = promoP
                        capturedAdv = advEn
                        capturedAdvVal = advV
                    }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("product_promo_switch").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("product_promo_price_input").performScrollTo().performTextInput("65")
        composeRule.onNodeWithTag("product_advance_switch").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("product_advance_value_input").performScrollTo().performTextInput("20")
        composeRule.onNodeWithTag("save_product_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        assertTrue(capturedPromo)
        assertEquals(65.0, capturedPromoPrice, 0.01)
        assertTrue(capturedAdv)
        assertEquals(20.0, capturedAdvVal, 0.01)
    }

    @Test
    fun ui_bookingLinkSheet_switchesManualAndMercadoPagoPixModes(): Unit {
        var capturedPixEnabled = false
        var capturedPixMode = ""
        var capturedPixKey = ""

        composeRule.setContent {
            MyApplicationTheme {
                BookingLinkSheet(
                    settings = AppSettings(
                        businessName = "Studio Teste",
                        bookingSlug = "studio-teste",
                        onlineBookingEnabled = true,
                        pixEnabled = false,
                        pixAutoConfigured = true
                    ),
                    userUid = uidOwner,
                    servicesCount = 2,
                    pendingRequestsCount = 0,
                    onDismiss = {},
                    onOpenRequests = {},
                    onSaveConfig = { _, _, _, _, _, _, _, _, _, _ -> },
                    onRotateSlug = {},
                    onSaveConfigWithPix = { _, _, _, _, _, _, _, _, _, _, _, pixEn, mode, _, key, _, _, _ ->
                        capturedPixEnabled = pixEn
                        capturedPixMode = mode
                        capturedPixKey = key
                    },
                    onSaveMercadoPagoToken = { _, cb -> cb(true) },
                    onClearMercadoPagoToken = { cb -> cb(true) }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("booking_pix_enabled_toggle").performScrollTo().performClick()
        composeRule.waitForIdle()

        // Manual fields shown by default
        composeRule.onNodeWithTag("booking_pix_key_input").performScrollTo().performTextReplacement("11999887766")
        // Switch to Mercado Pago -> connected badge and token input appear
        composeRule.onNodeWithTag("booking_pix_mode_mp").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("booking_mp_connected_badge").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("booking_mp_token_input").performScrollTo().assertIsDisplayed()

        // Switch back to manual and save
        composeRule.onNodeWithTag("booking_pix_mode_manual").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("booking_save_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        assertTrue(capturedPixEnabled)
        assertEquals(AppSettings.PIX_MODE_MANUAL, capturedPixMode)
        assertEquals("11999887766", capturedPixKey)
    }

    @Test
    fun ui_onlineBookingRequestsSheet_promptsManualPixConfirmationOnApproval(): Unit {
        var approvedId = ""
        var markPaidResult = false
        val awaitingReq = OnlineBookingRequest(
            id = "req_pix_1",
            slug = "studio",
            ownerUid = uidOwner,
            clientName = "Letícia",
            clientPhone = "11999887766",
            serviceId = "s1",
            serviceName = "Progressiva",
            servicePrice = 150.0,
            durationMinutes = 90,
            date = "2026-12-24",
            time = "11:00",
            status = OnlineBookingRequest.STATUS_PENDING,
            advanceAmount = 45.0,
            pixMode = OnlineBookingRequest.PIX_MODE_MANUAL,
            pixStatus = OnlineBookingRequest.PIX_STATUS_AWAITING
        )

        composeRule.setContent {
            MyApplicationTheme {
                OnlineBookingRequestsSheet(
                    requests = listOf(awaitingReq),
                    businessName = "Studio Teste",
                    onlineBookingEnabled = true,
                    onDismiss = {},
                    onOpenLinkSettings = {},
                    onCheckConflict = { _, _, _, _ -> null },
                    onApproveRequest = { approvedId = it },
                    onRejectRequest = { _, _ -> },
                    onApproveRequestWithAdvance = { reqId, paid ->
                        approvedId = reqId
                        markPaidResult = paid
                    }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("request_advance_pix_box_req_pix_1").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("request_pix_status_badge_req_pix_1").assertIsDisplayed()
        composeRule.onNodeWithText("AGUARDANDO PIX").assertIsDisplayed()

        composeRule.onNodeWithTag("approve_request_button_req_pix_1").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("approve_confirm_pix_paid_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        assertEquals("req_pix_1", approvedId)
        assertTrue(markPaidResult)
    }

    @Test
    fun ui_serviceDialog_reopenPromoAndEnableAdvance_preservesBoth(): Unit {
        var savedPromo = false
        var savedPromoPrice = 0.0
        var savedAdv = false
        var savedAdvType = ""
        var savedAdvVal = 0.0

        composeRule.setContent {
            MyApplicationTheme {
                ServiceDialog(
                    service = ServiceItem(
                        id = "s_edit",
                        name = "Corte",
                        price = 19.98,
                        durationMinutes = 50,
                        promoEnabled = true,
                        promoPrice = 15.0
                    ),
                    onDismiss = {},
                    onSave = { _, _, _, _ -> },
                    onSaveFull = { _, _, _, _, _, _, _, promoEnabled, promoPrice, advEnabled, advType, advVal ->
                        savedPromo = promoEnabled
                        savedPromoPrice = promoPrice
                        savedAdv = advEnabled
                        savedAdvType = advType
                        savedAdvVal = advVal
                    }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("service_advance_switch").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("service_advance_value_input").performScrollTo().performTextInput("5")
        composeRule.onNodeWithTag("save_service_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        assertTrue(savedPromo)
        assertEquals(15.0, savedPromoPrice, 0.01)
        assertTrue(savedAdv)
        assertEquals(ServiceItem.ADVANCE_TYPE_FIXED, savedAdvType)
        assertEquals(5.0, savedAdvVal, 0.01)
    }

    @Test
    fun ui_productDialog_reopenPromoAndEnableAdvance_preservesBoth(): Unit {
        var savedPromo = false
        var savedPromoPrice = 0.0
        var savedAdv = false
        var savedAdvType = ""
        var savedAdvVal = 0.0

        composeRule.setContent {
            MyApplicationTheme {
                ProductDialog(
                    product = Product(
                        id = "p_edit",
                        name = "Sérum",
                        qty = 5,
                        price = 50.0,
                        forSale = true,
                        promoEnabled = true,
                        promoPrice = 39.90
                    ),
                    onDismiss = {},
                    onSave = { _, _, _, _, _ -> },
                    onDelete = {},
                    initialForSale = true,
                    onSaveWithPromoAndAdvance = { _, _, _, _, _, _, _, _, _, _, _, promoEn, promoP, advEn, advType, advV ->
                        savedPromo = promoEn
                        savedPromoPrice = promoP
                        savedAdv = advEn
                        savedAdvType = advType
                        savedAdvVal = advV
                    }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("product_advance_switch").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("product_advance_type_percent").performScrollTo().performClick()
        composeRule.onNodeWithTag("product_advance_value_input").performScrollTo().performTextInput("20")
        composeRule.onNodeWithTag("save_product_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        assertTrue(savedPromo)
        assertEquals(39.90, savedPromoPrice, 0.01)
        assertTrue(savedAdv)
        assertEquals(Product.ADVANCE_TYPE_PERCENT, savedAdvType)
        assertEquals(20.0, savedAdvVal, 0.01)
    }

    @Test
    fun publicBookingLayers_preservePromoAndAdvanceAcrossLayers1To4(): Unit {
        val serviceMap = mapOf<String, Any>(
            "id" to "s_promo_adv",
            "name" to "Corte",
            "price" to 15.0,
            "originalPrice" to 19.98,
            "promoEnabled" to true,
            "promoPrice" to 15.0,
            "advanceEnabled" to true,
            "advanceType" to ServiceItem.ADVANCE_TYPE_FIXED,
            "advanceValue" to 5.0,
            "durationMinutes" to 50,
            "photoDataUrl" to "data:image/jpeg;base64,/9j/4AAQ"
        )
        val productMap = mapOf<String, Any>(
            "id" to "p_promo_adv",
            "name" to "Sérum",
            "price" to 39.90,
            "originalPrice" to 50.0,
            "promoEnabled" to true,
            "promoPrice" to 39.90,
            "advanceEnabled" to true,
            "advanceType" to Product.ADVANCE_TYPE_PERCENT,
            "advanceValue" to 20.0,
            "qty" to 5,
            "photoDataUrl" to "data:image/jpeg;base64,/9j/4AAQ"
        )
        val candidates = BookingLinkUtils.buildPublicBookingLayerCandidates(
            slug = "studio-promo-adv",
            ownerUid = uidOwner,
            enabled = true,
            businessName = "Studio Teste",
            businessSubtitle = "Beleza",
            workingDays = listOf(1, 2, 3, 4, 5),
            startHour = "08:00",
            endHour = "19:00",
            dayHours = mapOf("1" to mapOf("startHour" to "08:00", "endHour" to "18:00")),
            slotStepMinutes = 30,
            minAdvanceHours = 1,
            maxDaysAhead = 30,
            services = listOf(serviceMap),
            busySlots = emptyList(),
            professionals = emptyList(),
            primaryColorHex = "#123456",
            secondaryColorHex = "#654321",
            backgroundColorHex = "#FFFFFF",
            logoDataUrl = "data:image/jpeg;base64,/9j/4AAQSkZJRg==",
            compactLogoDataUrl = "data:image/jpeg;base64,/9j/4AAQ",
            coverPhotoDataUrl = "data:image/jpeg;base64,/9j/4AAQSkZJRgAB",
            address = "Rua A, 123",
            whatsapp = "11999990000",
            instagram = "@studio",
            galleryPhotos = listOf("data:image/jpeg;base64,/9j/4AAQ"),
            updatedAtValue = 1L,
            products = listOf(productMap),
            pixEnabled = true,
            pixMode = AppSettings.PIX_MODE_MANUAL,
            pixAutoEnabled = false,
            pixKeyType = "cpf",
            pixKey = "12345678901",
            pixRecipientName = "Studio Teste",
            pixCity = "São Paulo"
        )

        val expectedLayers = listOf(
            PublicBookingPublishLayer.FULL,
            PublicBookingPublishLayer.WITHOUT_DAY_HOURS,
            PublicBookingPublishLayer.COMPACT_STOREFRONT,
            PublicBookingPublishLayer.NO_IMAGES
        )
        expectedLayers.forEach { layer ->
            val candidate = candidates.firstOrNull { it.layer == layer }
            assertNotNull("Expected layer $layer", candidate)
            val payload = candidate!!.payload
            assertEquals(true, payload["pixEnabled"])
            @Suppress("UNCHECKED_CAST")
            val svc = (payload["services"] as List<Map<String, Any>>).single()
            assertEquals(true, svc["promoEnabled"])
            assertEquals(15.0, svc["promoPrice"])
            assertEquals(19.98, svc["originalPrice"])
            assertEquals(true, svc["advanceEnabled"])
            assertEquals(ServiceItem.ADVANCE_TYPE_FIXED, svc["advanceType"])
            assertEquals(5.0, svc["advanceValue"])
            @Suppress("UNCHECKED_CAST")
            val prod = (payload["products"] as List<Map<String, Any>>).single()
            assertEquals(true, prod["promoEnabled"])
            assertEquals(39.90, prod["promoPrice"])
            assertEquals(50.0, prod["originalPrice"])
            assertEquals(true, prod["advanceEnabled"])
            assertEquals(Product.ADVANCE_TYPE_PERCENT, prod["advanceType"])
            assertEquals(20.0, prod["advanceValue"])
        }

        val minimal = candidates.firstOrNull { it.layer == PublicBookingPublishLayer.MINIMAL_LEGACY }
        assertNotNull("Expected MINIMAL_LEGACY layer", minimal)
        @Suppress("UNCHECKED_CAST")
        val minSvc = (minimal!!.payload["services"] as List<Map<String, Any>>).single()
        assertEquals(15.0, minSvc["price"])
    }
}
