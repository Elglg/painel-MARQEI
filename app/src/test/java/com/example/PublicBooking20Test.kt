package com.example

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.model.AppSettings
import com.example.data.model.Client
import com.example.data.model.OnlineBookingRequest
import com.example.data.model.ServiceItem
import com.example.data.model.UserSubscription
import com.example.data.repository.AppRepository
import com.example.ui.dialogs.BookingLinkSheet
import com.example.ui.dialogs.EditBusinessNameDialog
import com.example.ui.dialogs.ServiceDialog
import com.example.ui.theme.MyApplicationTheme
import com.example.util.BookingLinkUtils
import com.example.util.BusinessLogoUtils
import com.example.util.PublicBookingPublishLayer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PublicBooking20Test {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var repository: AppRepository

    private val uidOwner = "pub20_owner_uid"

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
    fun bookingLinkUtils_normalizesColorsInstagramAndEnforcesPayloadBudget() {
        assertEquals("#FF7A1A", BookingLinkUtils.normalizeOptionalHexColor("ff7a1a"))
        assertEquals("#0F766E", BookingLinkUtils.normalizeOptionalHexColor(" #0f766e "))
        assertEquals("", BookingLinkUtils.normalizeOptionalHexColor("javascript:alert(1)"))

        assertEquals("https://instagram.com/studio_marqei/", BookingLinkUtils.normalizeInstagramHandleOrUrl("https://instagram.com/studio_marqei/"))
        assertEquals("@studiomarqei", BookingLinkUtils.normalizeInstagramHandleOrUrl("studiomarqei"))
        val longInsta = BookingLinkUtils.normalizeInstagramHandleOrUrl("a".repeat(90))
        assertEquals(80, longInsta.length)
        assertTrue(longInsta.startsWith("@"))

        val hugePhoto = "data:image/jpeg;base64," + "A".repeat(320_000)
        val payload = hashMapOf<String, Any>(
            "slug" to "studio-budget",
            "ownerUid" to uidOwner,
            "enabled" to true,
            "businessName" to "Studio Teste",
            "coverPhotoDataUrl" to hugePhoto,
            "logoDataUrl" to hugePhoto,
            "galleryPhotos" to listOf(hugePhoto, hugePhoto, hugePhoto),
            "services" to listOf(
                mapOf("id" to "s1", "name" to "Corte", "price" to 60.0, "durationMinutes" to 45, "photoDataUrl" to hugePhoto)
            ),
            "professionals" to listOf(
                mapOf("id" to "p1", "name" to "Ana", "photoDataUrl" to hugePhoto)
            )
        )

        val fitted = BookingLinkUtils.fitPublicBookingPayloadToBudget(payload, maxBytes = 820_000)
        val totalJsonChars = fitted.toString().length
        assertTrue("Fitted payload must strip oversized media ($totalJsonChars)", totalJsonChars <= 820_000)
        assertEquals("Studio Teste", fitted["businessName"])
    }

    @Test
    fun businessLogoUtils_galleryJsonCapsAtMaxAndFormatsDataUrl() {
        val raw = listOf("a", "b", "c", "d", "e")
        val encoded = BusinessLogoUtils.encodeGalleryJson(raw)
        val decoded = BusinessLogoUtils.decodeGalleryJson(encoded)
        assertEquals(listOf("a", "b", "c", "d"), decoded)

        assertEquals("data:image/jpeg;base64,YWJj", BusinessLogoUtils.toJpegDataUrl("YWJj"))
        assertNull(BusinessLogoUtils.decodeBase64ToBitmap("data:image/jpeg;base64,not_valid_image"))
    }

    @Test
    fun roomMigration11To12_preservesExistingDataAndAddsStorefrontColumns() {
        val dbName = "migration_11_12_test.db"
        context.deleteDatabase(dbName)

        val callback = object : SupportSQLiteOpenHelper.Callback(11) {
            override fun onCreate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS app_settings (
                        id INTEGER NOT NULL,
                        ownerUid TEXT NOT NULL,
                        businessName TEXT NOT NULL,
                        businessSubtitle TEXT NOT NULL,
                        businessLogoBase64 TEXT NOT NULL,
                        updatedAt INTEGER NOT NULL,
                        PRIMARY KEY(ownerUid, id)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS services (
                        id TEXT NOT NULL,
                        ownerUid TEXT NOT NULL,
                        name TEXT NOT NULL,
                        price REAL NOT NULL,
                        durationMinutes INTEGER NOT NULL,
                        updatedAt INTEGER NOT NULL,
                        PRIMARY KEY(ownerUid, id)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS professionals (
                        id TEXT NOT NULL,
                        ownerUid TEXT NOT NULL,
                        name TEXT NOT NULL,
                        specialty TEXT NOT NULL,
                        phone TEXT NOT NULL,
                        email TEXT NOT NULL,
                        colorHex TEXT NOT NULL,
                        commissionPercent REAL NOT NULL,
                        active INTEGER NOT NULL,
                        availableOnline INTEGER NOT NULL,
                        createdAt INTEGER NOT NULL,
                        updatedAt INTEGER NOT NULL,
                        PRIMARY KEY(ownerUid, id)
                    )
                    """.trimIndent()
                )
                db.execSQL("INSERT INTO app_settings VALUES (1, '$uidOwner', 'Salão Real', 'Sub antigo', '', 1000)")
                db.execSQL("INSERT INTO services VALUES ('s_old', '$uidOwner', 'Corte Clássico', 55.0, 45, 1000)")
                db.execSQL("INSERT INTO professionals VALUES ('p_old', '$uidOwner', 'Fernanda', 'Cabelo', '11999990000', 'fer@test.com', '#FF6B00', 40.0, 1, 1, 1000, 1000)")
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
        AppDatabase.MIGRATION_11_12.migrate(sqlite)

        val settingsCursor = sqlite.query("SELECT businessName, primaryColorHex, businessAddress FROM app_settings WHERE id = 1")
        assertTrue(settingsCursor.moveToFirst())
        assertEquals("Salão Real", settingsCursor.getString(0))
        assertEquals("", settingsCursor.getString(1))
        assertEquals("", settingsCursor.getString(2))
        settingsCursor.close()

        val svcCursor = sqlite.query("SELECT name, category, description, photoBase64 FROM services WHERE id = 's_old'")
        assertTrue(svcCursor.moveToFirst())
        assertEquals("Corte Clássico", svcCursor.getString(0))
        assertEquals("", svcCursor.getString(1))
        assertEquals("", svcCursor.getString(2))
        assertEquals("", svcCursor.getString(3))
        svcCursor.close()

        val profCursor = sqlite.query("SELECT name, photoBase64 FROM professionals WHERE id = 'p_old'")
        assertTrue(profCursor.moveToFirst())
        assertEquals("Fernanda", profCursor.getString(0))
        assertEquals("", profCursor.getString(1))
        profCursor.close()

        helper.close()
        context.deleteDatabase(dbName)
    }

    @Test
    fun approveBookingRequest_reusesExistingClientAndCreatesMultiServiceAppointment(): Unit = runBlocking {
        repository.setActiveUser(uidOwner)
        val existingClient = Client(
            id = "cli_existing_1",
            ownerUid = uidOwner,
            name = "Maria Silva",
            phone = "(11) 98888-7777"
        )
        repository.insertClient(existingClient)

        val req = OnlineBookingRequest(
            id = "req_20_multi",
            ownerUid = uidOwner,
            slug = "studio-real",
            clientName = "Maria Silva",
            clientPhone = "11988887777",
            serviceId = "s1,s2",
            serviceName = "Corte + Escova",
            servicePrice = 130.0,
            durationMinutes = 90,
            date = "2026-12-22",
            time = "15:00",
            notes = "Prefiro água morna",
            status = OnlineBookingRequest.STATUS_PENDING,
            professionalId = "p1",
            professionalName = "Camila",
            servicesJson = """[{"serviceId":"s1","name":"Corte","price":70.0,"durationMinutes":45},{"serviceId":"s2","name":"Escova","price":60.0,"durationMinutes":45}]"""
        )
        repository.insertOnlineBookingRequest(req)

        val result = repository.approveBookingRequest(req.id)
        assertTrue(result.success)

        val clients = repository.clients.first()
        assertEquals(1, clients.size)
        assertEquals("cli_existing_1", clients.first().id)

        val appts = repository.appointments.first()
        assertEquals(1, appts.size)
        val created = appts.first()
        assertEquals("cli_existing_1", created.clientId)
        assertEquals("p1", created.professionalId)
        assertEquals(90, created.duration)
        assertEquals(130.0, created.value, 0.01)
    }

    @Test
    fun composeDialogs_saveExtendedServiceAndStorefrontFieldsAndCustomizeButtonInBookingSheet() {
        var savedCat = ""
        var savedDesc = ""
        composeRule.setContent {
            MyApplicationTheme {
                ServiceDialog(
                    service = ServiceItem(id = "s1", name = "Manicure", price = 50.0, durationMinutes = 45),
                    onDismiss = {},
                    onSave = { _, _, _, _ -> },
                    onSaveWithDetails = { _, _, _, _, desc, cat, _ ->
                        savedDesc = desc
                        savedCat = cat
                    }
                )
            }
        }

        composeRule.onNodeWithTag("service_category_input").performScrollTo().performTextInput("Unhas")
        composeRule.onNodeWithTag("service_description_input").performScrollTo().performTextInput("Cutilagem e esmaltação completa")
        composeRule.onNodeWithTag("save_service_button").performScrollTo().performClick()

        assertEquals("Unhas", savedCat)
        assertEquals("Cutilagem e esmaltação completa", savedDesc)
    }

    @Test
    fun editBusinessNameDialog_savesStorefrontBrandingAndContacts() {
        var capturedName = ""
        var capturedPrimary = ""
        var capturedAddress = ""
        var capturedWhatsapp = ""
        var capturedInstagram = ""

        composeRule.setContent {
            MyApplicationTheme {
                EditBusinessNameDialog(
                    currentName = "Studio Original",
                    currentSubtitle = "Desc",
                    onDismiss = {},
                    onSave = { _, _, _ -> },
                    onSaveExtended = { name, _, _, primary, _, _, addr, wa, ig, _ ->
                        capturedName = name
                        capturedPrimary = primary
                        capturedAddress = addr
                        capturedWhatsapp = wa
                        capturedInstagram = ig
                    }
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("brand_primary_hex_input").performScrollTo()
        composeRule.onNodeWithTag("brand_primary_swatch_2").performClick()
        composeRule.onNodeWithTag("business_address_input").performScrollTo().performTextInput("Av. Paulista, 1000")
        composeRule.onNodeWithTag("business_whatsapp_input").performScrollTo().performTextInput("11999998888")
        composeRule.onNodeWithTag("business_instagram_input").performScrollTo().performTextInput("@studio_novo")
        composeRule.onNodeWithTag("save_business_profile_button").performScrollTo().performClick()

        assertEquals("Studio Original", capturedName)
        assertEquals("#0F766E", capturedPrimary)
        assertEquals("Av. Paulista, 1000", capturedAddress)
        assertEquals("11999998888", capturedWhatsapp)
        assertEquals("@studio_novo", capturedInstagram)
    }

    @Test
    fun bookingLinkSheet_displaysCustomizeStorefrontAction() {
        var clicked = false
        composeRule.setContent {
            MyApplicationTheme {
                BookingLinkSheet(
                    settings = AppSettings(ownerUid = uidOwner, businessName = "Studio Marqei", bookingSlug = "studio-marqei"),
                    userUid = uidOwner,
                    servicesCount = 2,
                    pendingRequestsCount = 0,
                    onDismiss = {},
                    onOpenRequests = {},
                    onSaveConfig = { _, _, _, _, _, _, _, _, _, _ -> },
                    onRotateSlug = {},
                    onCustomizeStorefront = { clicked = true }
                )
            }
        }

        composeRule.onNodeWithTag("booking_customize_storefront_button").performScrollTo().performClick()
        assertTrue(clicked)
    }

    @Test
    fun individualAndTrialPlans_neverGainBusinessAccessForStorefront() {
        val trial = UserSubscription(status = "trial", planType = "trial", trialEndDate = System.currentTimeMillis() + 86_400_000L)
        val individual = UserSubscription(status = "active", planType = "mensal", validUntil = 0L)
        val business = UserSubscription(status = "active", planType = "business_mensal", validUntil = 0L)

        assertFalse(trial.hasBusinessAccess(isAdmin = false))
        assertFalse(individual.hasBusinessAccess(isAdmin = false))
        assertTrue(business.hasBusinessAccess(isAdmin = false))
    }

    @Test
    fun roomMigration12To13_preservesExistingDataAndAddsBackgroundColorColumn() {
        val dbName = "migration_12_13_test.db"
        context.deleteDatabase(dbName)

        val callback = object : SupportSQLiteOpenHelper.Callback(12) {
            override fun onCreate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS app_settings (
                        id INTEGER NOT NULL,
                        ownerUid TEXT NOT NULL,
                        businessName TEXT NOT NULL,
                        businessSubtitle TEXT NOT NULL,
                        businessLogoBase64 TEXT NOT NULL,
                        primaryColorHex TEXT NOT NULL,
                        secondaryColorHex TEXT NOT NULL,
                        coverPhotoBase64 TEXT NOT NULL,
                        businessAddress TEXT NOT NULL,
                        businessWhatsapp TEXT NOT NULL,
                        businessInstagram TEXT NOT NULL,
                        galleryPhotosJson TEXT NOT NULL,
                        updatedAt INTEGER NOT NULL,
                        PRIMARY KEY(ownerUid, id)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO app_settings VALUES (
                        1, '$uidOwner', 'Salão Real', 'Sub', '', '#0F766E', '#18181D', '',
                        'Av. Paulista, 1000', '11999998888', '@salaoreal', '[]', 2000
                    )
                    """.trimIndent()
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
        AppDatabase.MIGRATION_12_13.migrate(sqlite)

        val cursor = sqlite.query("SELECT businessName, primaryColorHex, backgroundColorHex, businessAddress FROM app_settings WHERE id = 1")
        assertTrue(cursor.moveToFirst())
        assertEquals("Salão Real", cursor.getString(0))
        assertEquals("#0F766E", cursor.getString(1))
        assertEquals("", cursor.getString(2))
        assertEquals("Av. Paulista, 1000", cursor.getString(3))
        cursor.close()

        helper.close()
        context.deleteDatabase(dbName)
    }

    @Test
    fun editBusinessNameDialog_savesCustomBackgroundColorViaOnSaveStorefront() {
        var capturedBg = ""
        var capturedPrimary = ""

        composeRule.setContent {
            MyApplicationTheme {
                EditBusinessNameDialog(
                    currentName = "Studio Noturno",
                    currentSubtitle = "Desc",
                    onDismiss = {},
                    onSave = { _, _, _ -> },
                    onSaveStorefront = { _, _, _, primary, _, bgColor, _, _, _, _, _ ->
                        capturedPrimary = primary
                        capturedBg = bgColor
                    }
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("brand_primary_hex_input").performScrollTo()
        composeRule.onNodeWithTag("brand_primary_swatch_0").performClick()
        composeRule.onNodeWithTag("brand_background_hex_input").performScrollTo()
        composeRule.onNodeWithTag("brand_background_swatch_5").performClick()
        composeRule.onNodeWithTag("save_business_profile_button").performScrollTo().performClick()

        assertEquals("#FF7A1A", capturedPrimary)
        assertEquals("#121218", capturedBg)
    }

    @Test
    fun bookingLinkUtils_perWeekdayScheduleRoundTripAndSummary() {
        val raw = BookingLinkUtils.encodeDayHoursJson(
            mapOf(
                7 to com.example.util.DayScheduleWindow("08:00", "14:00"),
                1 to com.example.util.DayScheduleWindow("08:00", "20:00")
            )
        )
        val parsed = BookingLinkUtils.parseDayHoursJson(raw)
        assertEquals(2, parsed.size)
        assertEquals("08:00", parsed[7]?.startHour)
        assertEquals("14:00", parsed[7]?.endHour)

        val publicMap = BookingLinkUtils.buildPublicDayHoursPayload(
            workingDays = listOf(1, 2, 3, 4, 5, 7),
            defaultStartHour = "08:00",
            defaultEndHour = "20:00",
            rawDayHoursJson = raw
        )
        assertEquals(6, publicMap.size)
        assertEquals("14:00", publicMap["7"]?.get("endHour"))
        assertEquals("20:00", publicMap["3"]?.get("endHour"))

        val summary = BookingLinkUtils.formatWeeklyScheduleSummary(
            workingDays = listOf(1, 2, 3, 4, 5, 7),
            defaultStartHour = "08:00",
            defaultEndHour = "20:00",
            rawDayHoursJson = raw
        )
        assertEquals("Seg–Sex 08:00–20:00 · Dom 08:00–14:00", summary)
    }

    @Test
    fun repository_saveOnlineBookingConfigValidatesAndPersistsPerWeekdayHours(): Unit = runBlocking {
        repository.setActiveUser(uidOwner)
        val customJson = """{"7":{"startHour":"08:00","endHour":"14:00"}}"""
        val okRes = repository.saveOnlineBookingConfig(
            enabled = true,
            requestedSlug = "studio-semanal",
            workingDays = listOf(1, 2, 3, 4, 5, 7),
            startHour = "08:00",
            endHour = "20:00",
            slotStepMinutes = 30,
            minAdvanceHours = 2,
            maxDaysAhead = 30,
            baseUrl = "",
            dayHoursJson = customJson
        )
        assertTrue(okRes.isSuccess)
        assertTrue(repository.getSettingsSync().bookingDayHoursJson.contains("\"7\""))

        val badRes = repository.saveOnlineBookingConfig(
            enabled = true,
            requestedSlug = "studio-semanal",
            workingDays = listOf(1, 2, 3, 4, 5, 7),
            startHour = "08:00",
            endHour = "20:00",
            slotStepMinutes = 30,
            minAdvanceHours = 2,
            maxDaysAhead = 30,
            baseUrl = "",
            dayHoursJson = """{"7":{"startHour":"14:00","endHour":"08:00"}}"""
        )
        assertTrue(badRes.isFailure)
    }

    @Test
    fun roomMigration13To14_preservesDataAndAddsBookingDayHoursJson() {
        val dbName = "migration_13_14_test.db"
        context.deleteDatabase(dbName)

        val callback = object : SupportSQLiteOpenHelper.Callback(13) {
            override fun onCreate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS app_settings (
                        id INTEGER NOT NULL,
                        ownerUid TEXT NOT NULL,
                        businessName TEXT NOT NULL,
                        bookingStartHour TEXT NOT NULL,
                        bookingEndHour TEXT NOT NULL,
                        backgroundColorHex TEXT NOT NULL,
                        updatedAt INTEGER NOT NULL,
                        PRIMARY KEY(ownerUid, id)
                    )
                    """.trimIndent()
                )
                db.execSQL("INSERT INTO app_settings VALUES (1, '$uidOwner', 'Barbearia Top', '08:00', '20:00', '#FFFFFF', 3000)")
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
        AppDatabase.MIGRATION_13_14.migrate(sqlite)

        val cursor = sqlite.query("SELECT businessName, bookingStartHour, bookingDayHoursJson FROM app_settings WHERE id = 1")
        assertTrue(cursor.moveToFirst())
        assertEquals("Barbearia Top", cursor.getString(0))
        assertEquals("08:00", cursor.getString(1))
        assertEquals("", cursor.getString(2))
        cursor.close()

        helper.close()
        context.deleteDatabase(dbName)
    }

    @Test
    fun businessLogoUtils_cropBitmapTo4By3ProducesExactTargetDimensions() {
        val squareSrc = Bitmap.createBitmap(1000, 1000, Bitmap.Config.ARGB_8888)
        val portraitSrc = Bitmap.createBitmap(600, 1200, Bitmap.Config.ARGB_8888)
        val wideSrc = Bitmap.createBitmap(1600, 600, Bitmap.Config.ARGB_8888)

        val c1 = BusinessLogoUtils.cropBitmapTo4By3(squareSrc, zoom = 1.5f, panNormX = 0.25f, panNormY = -0.5f)
        val c2 = BusinessLogoUtils.cropBitmapTo4By3(portraitSrc, zoom = 1f, panNormX = 0f, panNormY = 0f)
        val c3 = BusinessLogoUtils.cropBitmapTo4By3(wideSrc, zoom = 2f, panNormX = -0.8f, panNormY = 0.4f)

        assertEquals(BusinessLogoUtils.SERVICE_PHOTO_MAX_WIDTH, c1.width)
        assertEquals(BusinessLogoUtils.SERVICE_PHOTO_MAX_HEIGHT, c1.height)
        assertEquals(BusinessLogoUtils.SERVICE_PHOTO_MAX_WIDTH, c2.width)
        assertEquals(BusinessLogoUtils.SERVICE_PHOTO_MAX_HEIGHT, c2.height)
        assertEquals(BusinessLogoUtils.SERVICE_PHOTO_MAX_WIDTH, c3.width)
        assertEquals(BusinessLogoUtils.SERVICE_PHOTO_MAX_HEIGHT, c3.height)

        c1.recycle()
        c2.recycle()
        c3.recycle()
        squareSrc.recycle()
        portraitSrc.recycle()
        wideSrc.recycle()
    }

    @Test
    fun bookingLinkSheet_customizesSundayHoursViaWeeklyCard() {
        var capturedDayHours = ""
        composeRule.setContent {
            MyApplicationTheme {
                BookingLinkSheet(
                    settings = AppSettings(
                        ownerUid = uidOwner,
                        businessName = "Studio Dom",
                        bookingSlug = "studio-dom",
                        bookingWorkingDays = "1,2,3,4,5,7",
                        bookingStartHour = "08:00",
                        bookingEndHour = "20:00"
                    ),
                    userUid = uidOwner,
                    servicesCount = 2,
                    pendingRequestsCount = 0,
                    onDismiss = {},
                    onOpenRequests = {},
                    onSaveConfig = { _, _, _, _, _, _, _, _, _, _ -> },
                    onRotateSlug = {},
                    onSaveConfigWithSchedule = { _, _, _, _, _, dayHoursJson, _, _, _, _, _ ->
                        capturedDayHours = dayHoursJson
                    }
                )
            }
        }

        composeRule.onNodeWithTag("booking_weekly_hours_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("booking_day_row_7").performScrollTo().performClick()
        composeRule.onNodeWithTag("booking_day_end_7").performScrollTo().performTextClearance()
        composeRule.onNodeWithTag("booking_day_end_7").performTextInput("14:00")
        composeRule.onNodeWithTag("booking_save_button").performScrollTo().performClick()

        val parsed = BookingLinkUtils.parseDayHoursJson(capturedDayHours)
        assertEquals("08:00", parsed[7]?.startHour)
        assertEquals("14:00", parsed[7]?.endHour)
    }

    @Test
    fun serviceDialog_displaysVitrine4By3GuidelinesAndPreview() {
        composeRule.setContent {
            MyApplicationTheme {
                ServiceDialog(
                    service = ServiceItem(id = "s1", name = "Corte Degradê", price = 45.0, durationMinutes = 40),
                    onDismiss = {},
                    onSave = { _, _, _, _ -> }
                )
            }
        }

        composeRule.onNodeWithTag("service_photo_guidelines").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("service_photo_vitrine_preview").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun businessLogoUtils_toJpegDataUrlStripsWhitespaceAndRejectsInvalidPayloads() {
        assertEquals(
            "data:image/jpeg;base64,YWJj/w==",
            BusinessLogoUtils.toJpegDataUrl("YWJj\n/w==\r ")
        )
        assertEquals(
            "data:image/png;base64,iVBORw0KGgo=",
            BusinessLogoUtils.toJpegDataUrl(" DATA:IMAGE/PNG;BASE64, iVBOR\nw0KGgo= ")
        )
        assertEquals(
            "https://cdn.example.com/photo.jpg",
            BusinessLogoUtils.toJpegDataUrl("https://cdn.example.com/photo.jpg")
        )
        assertEquals("", BusinessLogoUtils.toJpegDataUrl("javascript:alert(1)"))
        assertEquals("", BusinessLogoUtils.toJpegDataUrl("data:image/svg+xml;base64,PHN2Zz4="))
        assertEquals("", BusinessLogoUtils.toJpegDataUrl("not valid base64!@#"))
    }

    @Test
    fun bookingLinkSheet_blocksSharingDraftBeforePublishAndShowsPublishedWhenActive() {
        var shareCallbackCount = 0
        composeRule.setContent {
            MyApplicationTheme {
                BookingLinkSheet(
                    settings = AppSettings(
                        ownerUid = uidOwner,
                        businessName = "Keila Fidencio",
                        bookingSlug = "",
                        onlineBookingEnabled = false
                    ),
                    userUid = uidOwner,
                    servicesCount = 2,
                    pendingRequestsCount = 0,
                    onDismiss = {},
                    onOpenRequests = {},
                    onSaveConfig = { _, _, _, _, _, _, _, _, _, _ -> },
                    onRotateSlug = {},
                    onLinkShared = { shareCallbackCount++ }
                )
            }
        }

        composeRule.onNodeWithTag("booking_publish_status_badge").performScrollTo().assertIsDisplayed()
        // Copy / share on an unpublished draft link must NOT trigger onLinkShared
        composeRule.onNodeWithTag("booking_copy_link_button").performScrollTo().performClick()
        assertEquals(0, shareCallbackCount)
    }

    @Test
    fun bookingLinkSheet_allowsCopyingWhenPublishedAndMatchesPersistedSlug() {
        var shareCallbackCount = 0
        composeRule.setContent {
            MyApplicationTheme {
                BookingLinkSheet(
                    settings = AppSettings(
                        ownerUid = uidOwner,
                        businessName = "Keila Fidencio",
                        bookingSlug = "keila-fidencio-w7xdl1",
                        onlineBookingEnabled = true
                    ),
                    userUid = uidOwner,
                    servicesCount = 2,
                    pendingRequestsCount = 0,
                    onDismiss = {},
                    onOpenRequests = {},
                    onSaveConfig = { _, _, _, _, _, _, _, _, _, _ -> },
                    onRotateSlug = {},
                    onLinkShared = { shareCallbackCount++ }
                )
            }
        }

        composeRule.onNodeWithTag("booking_copy_link_button").performScrollTo().performClick()
        assertEquals(1, shareCallbackCount)
    }

    @Test
    fun businessLogoUtils_optimizeImageToJpegDataUrlShrinksLargeBitmapsWithoutDropping() {
        val largeBitmap = Bitmap.createBitmap(960, 720, Bitmap.Config.ARGB_8888)
        val rawLargeBase64 = BusinessLogoUtils.encodeBitmapToOptimizedBase64(
            bitmap = largeBitmap,
            maxDimension = 960,
            jpegQuality = 92,
            maxEncodedBytes = 250_000
        )
        largeBitmap.recycle()

        val logoDataUrl = BusinessLogoUtils.optimizeImageToJpegDataUrl(
            rawOrDataUrl = rawLargeBase64,
            maxDimension = BusinessLogoUtils.LOGO_MAX_DIMENSION,
            maxEncodedBytes = BusinessLogoUtils.LOGO_MAX_BYTES
        )
        val compactLogoDataUrl = BusinessLogoUtils.optimizeImageToJpegDataUrl(
            rawOrDataUrl = rawLargeBase64,
            maxDimension = BusinessLogoUtils.COMPACT_LOGO_MAX_DIMENSION,
            maxEncodedBytes = BusinessLogoUtils.COMPACT_LOGO_MAX_BYTES
        )
        val coverDataUrl = BusinessLogoUtils.optimizeImageToJpegDataUrl(
            rawOrDataUrl = rawLargeBase64,
            maxDimension = BusinessLogoUtils.COVER_MAX_DIMENSION,
            maxEncodedBytes = BusinessLogoUtils.COVER_MAX_BYTES
        )
        val galleryDataUrl = BusinessLogoUtils.optimizeImageToJpegDataUrl(
            rawOrDataUrl = rawLargeBase64,
            maxDimension = BusinessLogoUtils.GALLERY_MAX_DIMENSION,
            maxEncodedBytes = BusinessLogoUtils.GALLERY_MAX_BYTES
        )

        assertTrue(logoDataUrl.startsWith("data:image/jpeg;base64,"))
        assertTrue(compactLogoDataUrl.startsWith("data:image/jpeg;base64,"))
        assertTrue(coverDataUrl.startsWith("data:image/jpeg;base64,"))
        assertTrue(galleryDataUrl.startsWith("data:image/jpeg;base64,"))

        fun decodedBytesCount(dataUrl: String): Int {
            val b64 = dataUrl.substringAfter("base64,")
            return android.util.Base64.decode(b64, android.util.Base64.DEFAULT).size
        }

        assertTrue(decodedBytesCount(logoDataUrl) <= BusinessLogoUtils.LOGO_MAX_BYTES)
        assertTrue(decodedBytesCount(compactLogoDataUrl) <= BusinessLogoUtils.COMPACT_LOGO_MAX_BYTES)
        assertTrue(decodedBytesCount(coverDataUrl) <= BusinessLogoUtils.COVER_MAX_BYTES)
        assertTrue(decodedBytesCount(galleryDataUrl) <= BusinessLogoUtils.GALLERY_MAX_BYTES)
    }

    @Test
    fun bookingLinkUtils_layeredCandidatesOmitEmptyMediaAndGenerateOrderedFallbacks() {
        val sampleLogo = "data:image/jpeg;base64,TE9HTw=="
        val sampleCompactLogo = "data:image/jpeg;base64,Q09NUEFDVA=="
        val sampleCover = "data:image/jpeg;base64,Q09WRVI="
        val sampleGallery = listOf("data:image/jpeg;base64,RzE=", "data:image/jpeg;base64,RzI=")
        val sampleSvcPhoto = "data:image/jpeg;base64,U1ZD"
        val sampleProfPhoto = "data:image/jpeg;base64,UFJPRg=="

        val candidates = BookingLinkUtils.buildPublicBookingLayerCandidates(
            slug = "keila-studio",
            ownerUid = uidOwner,
            enabled = true,
            businessName = "Keila Studio",
            businessSubtitle = "Cabelos e estética",
            workingDays = listOf(1, 2, 3, 4, 5),
            startHour = "09:00",
            endHour = "18:00",
            dayHours = mapOf("1" to mapOf("startHour" to "09:00", "endHour" to "18:00")),
            slotStepMinutes = 30,
            minAdvanceHours = 2,
            maxDaysAhead = 30,
            services = listOf(
                mapOf(
                    "id" to "s1",
                    "name" to "Escova",
                    "price" to 80.0,
                    "durationMinutes" to 45,
                    "description" to "Com finalização",
                    "category" to "Cabelo",
                    "photoDataUrl" to sampleSvcPhoto
                )
            ),
            busySlots = emptyList(),
            professionals = listOf(
                mapOf(
                    "id" to "p1",
                    "name" to "Keila",
                    "specialty" to "Hair",
                    "colorHex" to "#FF6B00",
                    "photoDataUrl" to sampleProfPhoto
                )
            ),
            primaryColorHex = "#FF7A1A",
            secondaryColorHex = "#18181D",
            backgroundColorHex = "#FFFFFF",
            logoDataUrl = sampleLogo,
            compactLogoDataUrl = sampleCompactLogo,
            coverPhotoDataUrl = sampleCover,
            address = "Rua A, 123",
            whatsapp = "11999998888",
            instagram = "@keilastudio",
            galleryPhotos = sampleGallery,
            updatedAtValue = 123456L
        )

        assertEquals(
            listOf(
                PublicBookingPublishLayer.FULL,
                PublicBookingPublishLayer.WITHOUT_DAY_HOURS,
                PublicBookingPublishLayer.COMPACT_STOREFRONT,
                PublicBookingPublishLayer.NO_IMAGES,
                PublicBookingPublishLayer.MINIMAL_LEGACY
            ),
            candidates.map { it.layer }
        )

        // Layer 1: FULL
        val full = candidates[0].payload
        assertTrue(full.containsKey("dayHours"))
        assertEquals(sampleLogo, full["logoDataUrl"])
        assertEquals(sampleCover, full["coverPhotoDataUrl"])
        assertEquals(sampleGallery, full["galleryPhotos"])

        // Layer 2: WITHOUT_DAY_HOURS
        val noDayHours = candidates[1].payload
        assertFalse(noDayHours.containsKey("dayHours"))
        assertEquals(sampleLogo, noDayHours["logoDataUrl"])
        assertEquals(sampleCover, noDayHours["coverPhotoDataUrl"])
        assertEquals(sampleGallery, noDayHours["galleryPhotos"])

        // Layer 3: COMPACT_STOREFRONT
        val compact = candidates[2].payload
        assertFalse(compact.containsKey("dayHours"))
        assertFalse(compact.containsKey("coverPhotoDataUrl"))
        assertFalse(compact.containsKey("galleryPhotos"))
        assertEquals(sampleCompactLogo, compact["logoDataUrl"])
        assertEquals("#FF7A1A", compact["primaryColorHex"])
        assertEquals("11999998888", compact["whatsapp"])

        // Layer 4: NO_IMAGES
        val noImages = candidates[3].payload
        assertFalse(noImages.containsKey("dayHours"))
        assertFalse(noImages.containsKey("logoDataUrl"))
        assertFalse(noImages.containsKey("coverPhotoDataUrl"))
        assertFalse(noImages.containsKey("galleryPhotos"))
        assertEquals("#FF7A1A", noImages["primaryColorHex"])
        @Suppress("UNCHECKED_CAST")
        val noImgServices = noImages["services"] as List<Map<String, Any>>
        assertFalse(noImgServices.first().containsKey("photoDataUrl"))
        @Suppress("UNCHECKED_CAST")
        val noImgProfs = noImages["professionals"] as List<Map<String, Any>>
        assertFalse(noImgProfs.first().containsKey("photoDataUrl"))

        // Layer 5: MINIMAL_LEGACY (exact 15 base fields)
        val minimal = candidates[4].payload
        assertEquals(
            setOf(
                "slug", "ownerUid", "enabled", "businessName", "businessSubtitle",
                "workingDays", "startHour", "endHour", "slotStepMinutes",
                "minAdvanceHours", "maxDaysAhead", "services", "busySlots",
                "professionals", "updatedAt"
            ),
            minimal.keys
        )

        // Empty media fields must be omitted entirely (never "" or [])
        val emptyMediaCandidates = BookingLinkUtils.buildPublicBookingLayerCandidates(
            slug = "keila-studio",
            ownerUid = uidOwner,
            enabled = true,
            businessName = "Keila Studio",
            businessSubtitle = "Sub",
            workingDays = listOf(1, 2, 3),
            startHour = "09:00",
            endHour = "18:00",
            dayHours = emptyMap(),
            slotStepMinutes = 30,
            minAdvanceHours = 2,
            maxDaysAhead = 30,
            services = emptyList(),
            busySlots = emptyList(),
            professionals = emptyList(),
            primaryColorHex = "",
            secondaryColorHex = "",
            backgroundColorHex = "",
            logoDataUrl = "",
            compactLogoDataUrl = "",
            coverPhotoDataUrl = "",
            address = "",
            whatsapp = "",
            instagram = "",
            galleryPhotos = emptyList(),
            updatedAtValue = 123L
        )
        val firstEmpty = emptyMediaCandidates.first().payload
        assertFalse(firstEmpty.containsKey("logoDataUrl"))
        assertFalse(firstEmpty.containsKey("coverPhotoDataUrl"))
        assertFalse(firstEmpty.containsKey("galleryPhotos"))
        assertFalse(firstEmpty.containsKey("dayHours"))
        // Deduplication skips identical layers (FULL==WITHOUT_DAY_HOURS==COMPACT==NO_IMAGES when empty)
        assertEquals(
            listOf(PublicBookingPublishLayer.FULL, PublicBookingPublishLayer.MINIMAL_LEGACY),
            emptyMediaCandidates.map { it.layer }
        )
    }

    @Test
    fun bookingLinkUtils_fallbackWarningsAreNullOnFullAndClearOnFallbacks() {
        assertNull(BookingLinkUtils.buildFallbackWarningMessage(PublicBookingPublishLayer.FULL))
        listOf(
            PublicBookingPublishLayer.WITHOUT_DAY_HOURS,
            PublicBookingPublishLayer.COMPACT_STOREFRONT,
            PublicBookingPublishLayer.NO_IMAGES,
            PublicBookingPublishLayer.MINIMAL_LEGACY
        ).forEach { layer ->
            val msg = BookingLinkUtils.buildFallbackWarningMessage(layer)
            assertTrue("Expected warning for $layer", !msg.isNullOrBlank())
        }
    }

    @Test
    fun bookingLinkSheet_displaysClearFallbackWarningBannerWhenProvided() {
        val warningText = BookingLinkUtils.buildFallbackWarningMessage(PublicBookingPublishLayer.NO_IMAGES)!!
        composeRule.setContent {
            MyApplicationTheme {
                BookingLinkSheet(
                    settings = AppSettings(
                        ownerUid = uidOwner,
                        businessName = "Keila Fidencio",
                        bookingSlug = "keila-fidencio-w7xdl1",
                        onlineBookingEnabled = true
                    ),
                    userUid = uidOwner,
                    servicesCount = 2,
                    pendingRequestsCount = 0,
                    onDismiss = {},
                    onOpenRequests = {},
                    onSaveConfig = { _, _, _, _, _, _, _, _, _, _ -> },
                    onRotateSlug = {},
                    publishWarning = warningText
                )
            }
        }

        composeRule.onNodeWithTag("booking_publish_fallback_warning").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText(warningText).assertIsDisplayed()
    }

    @Test
    fun roomMigration14To15_preservesDataAndAddsAutoConfirmColumns() {
        val dbName = "migration_14_15_test.db"
        context.deleteDatabase(dbName)

        val callback = object : SupportSQLiteOpenHelper.Callback(14) {
            override fun onCreate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS app_settings (
                        id INTEGER NOT NULL,
                        ownerUid TEXT NOT NULL,
                        businessName TEXT NOT NULL,
                        onlineBookingEnabled INTEGER NOT NULL,
                        bookingDayHoursJson TEXT NOT NULL,
                        updatedAt INTEGER NOT NULL,
                        PRIMARY KEY(ownerUid, id)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS online_booking_requests (
                        id TEXT NOT NULL,
                        ownerUid TEXT NOT NULL,
                        clientName TEXT NOT NULL,
                        status TEXT NOT NULL,
                        PRIMARY KEY(ownerUid, id)
                    )
                    """.trimIndent()
                )
                db.execSQL("INSERT INTO app_settings VALUES (1, '$uidOwner', 'Studio Auto', 1, '', 5000)")
                db.execSQL("INSERT INTO online_booking_requests VALUES ('req_old', '$uidOwner', 'Julia', 'pendente')")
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
        AppDatabase.MIGRATION_14_15.migrate(sqlite)

        val sCursor = sqlite.query("SELECT businessName, autoConfirmOnlineBooking FROM app_settings WHERE id = 1")
        assertTrue(sCursor.moveToFirst())
        assertEquals("Studio Auto", sCursor.getString(0))
        assertEquals(0, sCursor.getInt(1))
        sCursor.close()

        val rCursor = sqlite.query("SELECT clientName, autoConfirmed FROM online_booking_requests WHERE id = 'req_old'")
        assertTrue(rCursor.moveToFirst())
        assertEquals("Julia", rCursor.getString(0))
        assertEquals(0, rCursor.getInt(1))
        rCursor.close()

        helper.close()
        context.deleteDatabase(dbName)
    }

    @Test
    fun bookingLinkUtils_layers1To4IncludeAutoConfirmAndLayer5OmitsIt() {
        val candidates = BookingLinkUtils.buildPublicBookingLayerCandidates(
            slug = "studio-auto",
            ownerUid = uidOwner,
            enabled = true,
            businessName = "Studio Auto",
            businessSubtitle = "Sub",
            workingDays = listOf(1, 2, 3, 4, 5),
            startHour = "09:00",
            endHour = "18:00",
            dayHours = mapOf("1" to mapOf("startHour" to "09:00", "endHour" to "19:00")),
            slotStepMinutes = 30,
            minAdvanceHours = 2,
            maxDaysAhead = 30,
            services = listOf(mapOf("id" to "s1", "name" to "Corte", "price" to 60.0, "durationMinutes" to 30)),
            busySlots = emptyList(),
            professionals = emptyList(),
            primaryColorHex = "#FF7A1A",
            secondaryColorHex = "#18181D",
            backgroundColorHex = "#FFFFFF",
            logoDataUrl = "data:image/jpeg;base64,/9j/4AAQSkZJRgABAQAAAQABAAD=",
            compactLogoDataUrl = "data:image/jpeg;base64,/9j/4AAQSkZJRgABAQAAAQABAAD=",
            coverPhotoDataUrl = "data:image/jpeg;base64,/9j/4AAQSkZJRgABAQAAAQABAAD=",
            address = "Rua A, 10",
            whatsapp = "11999998888",
            instagram = "@studio",
            galleryPhotos = listOf("data:image/jpeg;base64,/9j/4AAQSkZJRgABAQAAAQABAAD="),
            updatedAtValue = 1234L,
            autoConfirmOnlineBooking = true
        )

        candidates.dropLast(1).forEach { candidate ->
            assertEquals("Layer ${candidate.layer} must include autoConfirmOnlineBooking = true", true, candidate.payload["autoConfirmOnlineBooking"])
        }
        val legacy = candidates.last()
        assertEquals(PublicBookingPublishLayer.MINIMAL_LEGACY, legacy.layer)
        assertFalse(legacy.payload.containsKey("autoConfirmOnlineBooking"))
    }

    @Test
    fun repository_saveOnlineBookingConfigPersistsAutoConfirmOnlineBooking() = runBlocking {
        repository.setActiveUser(uidOwner)
        val res = repository.saveOnlineBookingConfig(
            enabled = true,
            requestedSlug = "studio-auto-repo",
            workingDays = listOf(1, 2, 3, 4, 5),
            startHour = "08:00",
            endHour = "19:00",
            slotStepMinutes = 30,
            minAdvanceHours = 2,
            maxDaysAhead = 30,
            baseUrl = "",
            autoConfirmOnlineBooking = true
        )
        assertTrue(res.isSuccess)
        val saved = repository.getSettingsSync()
        assertTrue(saved.onlineBookingEnabled)
        assertTrue(saved.autoConfirmOnlineBooking)
    }

    @Test
    fun bookingLinkSheet_togglesAndSavesAutoConfirmOnlineBooking() {
        var capturedAutoConfirm: Boolean? = null
        var capturedEnabled: Boolean? = null

        composeRule.setContent {
            MyApplicationTheme {
                BookingLinkSheet(
                    settings = AppSettings(
                        ownerUid = uidOwner,
                        businessName = "Studio Marqei",
                        bookingSlug = "studio-marqei",
                        onlineBookingEnabled = true,
                        autoConfirmOnlineBooking = false
                    ),
                    userUid = uidOwner,
                    servicesCount = 2,
                    pendingRequestsCount = 0,
                    onDismiss = {},
                    onOpenRequests = {},
                    onSaveConfig = { _, _, _, _, _, _, _, _, _, _ -> },
                    onRotateSlug = {},
                    onSaveConfigFull = { enabled, _, _, _, _, _, _, _, _, _, autoConfirm, _ ->
                        capturedEnabled = enabled
                        capturedAutoConfirm = autoConfirm
                    }
                )
            }
        }

        composeRule.onNodeWithTag("booking_auto_confirm_toggle").performScrollTo().performClick()
        composeRule.onNodeWithTag("booking_save_button").performScrollTo().performClick()

        assertEquals(true, capturedEnabled)
        assertEquals(true, capturedAutoConfirm)
    }
}
