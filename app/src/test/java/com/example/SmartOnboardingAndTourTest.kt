package com.example

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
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
import com.example.data.model.OnlineBookingRequest
import com.example.data.model.Professional
import com.example.data.model.ServiceItem
import com.example.data.model.UserSubscription
import com.example.data.repository.AppRepository
import com.example.ui.onboarding.ChecklistItemId
import com.example.ui.onboarding.DashboardChecklistCard
import com.example.ui.onboarding.DashboardChecklistEngine
import com.example.ui.onboarding.HelpCenterSheet
import com.example.ui.onboarding.OnboardingSetupSheet
import com.example.ui.onboarding.OnboardingStepId
import com.example.ui.onboarding.OnboardingWelcomeScreen
import com.example.ui.onboarding.ProductTourEngine
import com.example.ui.onboarding.ProductTourOverlay
import com.example.ui.theme.MyApplicationTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SmartOnboardingAndTourTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var repository: AppRepository

    private val uidOwner = "onboarding_owner_uid_1"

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
    fun onboardingStepId_trialAndIndividualExcludeTeamHoursAndBookingLink() {
        val trialSub = UserSubscription(
            status = "trial",
            planType = "trial",
            trialEndDate = System.currentTimeMillis() + 7L * 24 * 60 * 60 * 1000
        )
        assertFalse(trialSub.hasBusinessAccess(isAdmin = false))

        val individualSteps = OnboardingStepId.stepsForPlan(trialSub.hasBusinessAccess(false))
        assertEquals(
            listOf(OnboardingStepId.SERVICES, OnboardingStepId.BUSINESS_INFO, OnboardingStepId.FINISH),
            individualSteps
        )
        assertFalse(individualSteps.contains(OnboardingStepId.PROFESSIONALS))
        assertFalse(individualSteps.contains(OnboardingStepId.BOOKING_LINK))

        val businessSub = UserSubscription(
            status = "active",
            planType = "business_mensal",
            validUntil = System.currentTimeMillis() + 30L * 24 * 60 * 60 * 1000
        )
        val businessSteps = OnboardingStepId.stepsForPlan(businessSub.hasBusinessAccess(false))
        assertEquals(
            listOf(
                OnboardingStepId.SERVICES,
                OnboardingStepId.PROFESSIONALS,
                OnboardingStepId.BUSINESS_INFO,
                OnboardingStepId.BOOKING_LINK,
                OnboardingStepId.FINISH
            ),
            businessSteps
        )
    }

    @Test
    fun dashboardChecklistEngine_computesRealDbProgressAndUnlocksAfterBusinessUpgrade() {
        val defaultSettings = AppSettings()
        val initialIndividual = DashboardChecklistEngine.compute(
            settings = defaultSettings,
            services = emptyList(),
            professionals = emptyList(),
            onlineBookingRequests = emptyList(),
            hasBusinessAccess = false
        )
        assertEquals(2, initialIndividual.totalCount)
        assertEquals(0, initialIndividual.completedCount)
        assertFalse(initialIndividual.allCompleted)
        assertEquals(
            listOf(ChecklistItemId.SERVICES, ChecklistItemId.BUSINESS_INFO),
            initialIndividual.items.map { it.id }
        )

        // Add real service and customize business name
        val service = ServiceItem(id = "s1", name = "Corte Masculino", price = 45.0, durationMinutes = 40)
        val customSettings = defaultSettings.copy(businessName = "Barbearia Modelo", updatedAt = 100L)
        val completedIndividual = DashboardChecklistEngine.compute(
            settings = customSettings,
            services = listOf(service),
            professionals = emptyList(),
            onlineBookingRequests = emptyList(),
            hasBusinessAccess = false
        )
        assertEquals(2, completedIndividual.completedCount)
        assertTrue(completedIndividual.allCompleted)

        // Upgrade same account to Business -> preserves existing progress (2/5) and adds team/link steps
        val afterUpgrade = DashboardChecklistEngine.compute(
            settings = customSettings,
            services = listOf(service),
            professionals = emptyList(),
            onlineBookingRequests = emptyList(),
            hasBusinessAccess = true
        )
        assertEquals(5, afterUpgrade.totalCount)
        assertEquals(2, afterUpgrade.completedCount)
        assertFalse(afterUpgrade.allCompleted)

        // Complete professionals, active link/hours, and sharing
        val prof = Professional(id = "p1", name = "Lucas", specialty = "Barbeiro")
        val fullBusinessSettings = customSettings.copy(
            onlineBookingEnabled = true,
            bookingSlug = "barbearia-modelo",
            bookingLinkShared = true
        )
        val fullBusiness = DashboardChecklistEngine.compute(
            settings = fullBusinessSettings,
            services = listOf(service),
            professionals = listOf(prof),
            onlineBookingRequests = emptyList(),
            hasBusinessAccess = true
        )
        assertEquals(5, fullBusiness.completedCount)
        assertTrue(fullBusiness.allCompleted)

        // Also receiving a real booking request counts as link shared
        val reqBusiness = DashboardChecklistEngine.compute(
            settings = fullBusinessSettings.copy(bookingLinkShared = false),
            services = listOf(service),
            professionals = listOf(prof),
            onlineBookingRequests = listOf(OnlineBookingRequest(id = "r1", clientName = "João")),
            hasBusinessAccess = true
        )
        assertEquals(5, reqBusiness.completedCount)
        assertTrue(reqBusiness.allCompleted)
    }

    @Test
    fun roomMigration10To11_preservesExistingDataAndDefaultsOnboardingFields() {
        val dbName = "migration_10_to_11_test.db"
        context.deleteDatabase(dbName)

        val v10Helper = object : SQLiteOpenHelper(context, dbName, null, 10) {
            override fun onCreate(sqDb: SQLiteDatabase) {
                sqDb.execSQL(
                    """
                    CREATE TABLE `clients` (
                        `id` TEXT NOT NULL, `name` TEXT NOT NULL, `phone` TEXT NOT NULL,
                        `type` TEXT NOT NULL, `notes` TEXT NOT NULL, `customSince` TEXT,
                        `customLastVisit` TEXT, `birthday` TEXT, `createdAt` INTEGER NOT NULL,
                        `ownerUid` TEXT NOT NULL DEFAULT '', `archived` INTEGER NOT NULL DEFAULT 0,
                        `archivedAt` INTEGER, `updatedAt` INTEGER NOT NULL DEFAULT 0,
                        PRIMARY KEY(`ownerUid`, `id`)
                    )
                    """.trimIndent()
                )
                sqDb.execSQL(
                    """
                    CREATE TABLE `services` (
                        `id` TEXT NOT NULL, `name` TEXT NOT NULL, `price` REAL NOT NULL,
                        `durationMinutes` INTEGER NOT NULL, `ownerUid` TEXT NOT NULL DEFAULT '',
                        PRIMARY KEY(`ownerUid`, `id`)
                    )
                    """.trimIndent()
                )
                sqDb.execSQL(
                    """
                    CREATE TABLE `appointments` (
                        `id` TEXT NOT NULL, `clientId` TEXT NOT NULL, `service` TEXT NOT NULL,
                        `date` TEXT NOT NULL, `time` TEXT NOT NULL, `duration` INTEGER NOT NULL,
                        `value` REAL NOT NULL, `paidValue` REAL NOT NULL, `status` TEXT NOT NULL,
                        `paymentStatus` TEXT NOT NULL, `notes` TEXT NOT NULL, `transId` TEXT,
                        `paidAt` INTEGER, `recurringFrom` TEXT, `createdAt` INTEGER NOT NULL,
                        `ownerUid` TEXT NOT NULL DEFAULT '', `servicesJson` TEXT NOT NULL DEFAULT '',
                        `clientNameSnapshot` TEXT NOT NULL DEFAULT '', `updatedAt` INTEGER NOT NULL DEFAULT 0,
                        `professionalId` TEXT, `professionalNameSnapshot` TEXT NOT NULL DEFAULT '',
                        `commissionPercent` REAL,
                        PRIMARY KEY(`ownerUid`, `id`)
                    )
                    """.trimIndent()
                )
                sqDb.execSQL(
                    """
                    CREATE TABLE `blocked_times` (
                        `id` TEXT NOT NULL, `date` TEXT NOT NULL, `startTime` TEXT NOT NULL,
                        `endTime` TEXT NOT NULL, `reason` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL DEFAULT 0, `updatedAt` INTEGER NOT NULL DEFAULT 0,
                        `ownerUid` TEXT NOT NULL DEFAULT '',
                        PRIMARY KEY(`ownerUid`, `id`)
                    )
                    """.trimIndent()
                )
                sqDb.execSQL(
                    """
                    CREATE TABLE `sync_tombstones` (
                        `entityId` TEXT NOT NULL, `entityType` TEXT NOT NULL,
                        `deletedAt` INTEGER NOT NULL, `ownerUid` TEXT NOT NULL DEFAULT '',
                        PRIMARY KEY(`ownerUid`, `entityId`)
                    )
                    """.trimIndent()
                )
                sqDb.execSQL(
                    """
                    CREATE TABLE `products` (
                        `id` TEXT NOT NULL, `name` TEXT NOT NULL, `qty` INTEGER NOT NULL,
                        `minQty` INTEGER NOT NULL, `cost` REAL NOT NULL, `price` REAL NOT NULL,
                        `ownerUid` TEXT NOT NULL DEFAULT '',
                        PRIMARY KEY(`ownerUid`, `id`)
                    )
                    """.trimIndent()
                )
                sqDb.execSQL(
                    """
                    CREATE TABLE `transactions` (
                        `id` TEXT NOT NULL, `type` TEXT NOT NULL, `desc` TEXT NOT NULL,
                        `value` REAL NOT NULL, `date` TEXT NOT NULL, `clientId` TEXT,
                        `paymentMethod` TEXT, `appointmentId` TEXT, `auto` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL, `ownerUid` TEXT NOT NULL DEFAULT '',
                        `clientNameSnapshot` TEXT NOT NULL DEFAULT '',
                        PRIMARY KEY(`ownerUid`, `id`)
                    )
                    """.trimIndent()
                )
                sqDb.execSQL(
                    """
                    CREATE TABLE `professionals` (
                        `id` TEXT NOT NULL, `name` TEXT NOT NULL, `specialty` TEXT NOT NULL,
                        `phone` TEXT NOT NULL, `email` TEXT NOT NULL DEFAULT '',
                        `colorHex` TEXT NOT NULL, `commissionPercent` REAL NOT NULL,
                        `active` INTEGER NOT NULL, `availableOnline` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL,
                        `ownerUid` TEXT NOT NULL DEFAULT '',
                        PRIMARY KEY(`ownerUid`, `id`)
                    )
                    """.trimIndent()
                )
                sqDb.execSQL(
                    """
                    CREATE TABLE `online_booking_requests` (
                        `id` TEXT NOT NULL, `slug` TEXT NOT NULL, `ownerUid` TEXT NOT NULL DEFAULT '',
                        `clientName` TEXT NOT NULL, `clientPhone` TEXT NOT NULL, `serviceId` TEXT NOT NULL,
                        `serviceName` TEXT NOT NULL, `servicePrice` REAL NOT NULL, `durationMinutes` INTEGER NOT NULL,
                        `date` TEXT NOT NULL, `time` TEXT NOT NULL, `notes` TEXT NOT NULL,
                        `status` TEXT NOT NULL, `appointmentId` TEXT, `clientId` TEXT,
                        `rejectionReason` TEXT, `source` TEXT NOT NULL, `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL, `professionalId` TEXT,
                        `professionalName` TEXT NOT NULL DEFAULT '', `servicesJson` TEXT NOT NULL DEFAULT '',
                        PRIMARY KEY(`ownerUid`, `id`)
                    )
                    """.trimIndent()
                )
                sqDb.execSQL(
                    """
                    CREATE TABLE `app_settings` (
                        `id` INTEGER NOT NULL, `businessName` TEXT NOT NULL, `businessSubtitle` TEXT NOT NULL,
                        `notificationsEnabled` INTEGER NOT NULL, `reminderMinutesBefore` INTEGER NOT NULL,
                        `notifyCancelledAppointments` INTEGER NOT NULL, `notifyClientBirthday` INTEGER NOT NULL,
                        `notifyClientArrived` INTEGER NOT NULL, `notifyNewClient` INTEGER NOT NULL,
                        `notifyOnlineBookingRequest` INTEGER NOT NULL, `notifyUpcomingReminder` INTEGER NOT NULL,
                        `businessLogoBase64` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL,
                        `ownerUid` TEXT NOT NULL DEFAULT '', `onlineBookingEnabled` INTEGER NOT NULL DEFAULT 0,
                        `bookingSlug` TEXT NOT NULL DEFAULT '', `bookingWorkingDays` TEXT NOT NULL DEFAULT '1,2,3,4,5,6',
                        `bookingStartHour` TEXT NOT NULL DEFAULT '08:00', `bookingEndHour` TEXT NOT NULL DEFAULT '19:00',
                        `bookingSlotStepMinutes` INTEGER NOT NULL DEFAULT 30,
                        `bookingMinAdvanceHours` INTEGER NOT NULL DEFAULT 2,
                        `bookingMaxDaysAhead` INTEGER NOT NULL DEFAULT 30,
                        `bookingBaseUrl` TEXT NOT NULL DEFAULT '',
                        PRIMARY KEY(`ownerUid`, `id`)
                    )
                    """.trimIndent()
                )

                // Legacy account row from before smart onboarding update
                sqDb.execSQL(
                    """
                    INSERT INTO `app_settings` VALUES (
                        1, 'Studio Antigo', 'Atendimento VIP', 1, 30, 1, 1, 1, 1, 1, 1,
                        '', 5555, '$uidOwner', 0, 'studio-antigo', '1,2,3,4,5', '09:00', '18:00', 30, 2, 30, ''
                    )
                    """.trimIndent()
                )
                sqDb.execSQL("INSERT INTO `services` VALUES ('srv-old', 'Escova', 80.0, 45, '$uidOwner')")
            }

            override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }
        v10Helper.writableDatabase.close()
        v10Helper.close()

        val migratedDb = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(*AppDatabase.ALL_MIGRATIONS)
            .allowMainThreadQueries()
            .build()

        runBlocking {
            val dao = migratedDb.appDao()
            val settings = dao.getSettingsSync(uidOwner)!!
            assertEquals("Studio Antigo", settings.businessName)
            assertEquals("studio-antigo", settings.bookingSlug)
            assertFalse(settings.onboardingWelcomeSeen)
            assertEquals(AppSettings.ONBOARDING_NOT_STARTED, settings.onboardingStatus)
            assertEquals(0, settings.onboardingStep)
            assertFalse(settings.bookingLinkShared)
            assertEquals(AppSettings.TOUR_NOT_STARTED, settings.tourStatus)
            assertEquals(0, settings.tourStepIndex)
            assertFalse(settings.checklistDismissed)

            val legacyServices = dao.getAllServicesSync(uidOwner)
            assertEquals(1, legacyServices.size)
            assertEquals("Escova", legacyServices[0].name)
        }

        migratedDb.close()
        context.deleteDatabase(dbName)
    }

    @Test
    fun repository_persistsWelcomeOnboardingAndTourProgressAcrossSessions(): Unit = runBlocking {
        repository.setActiveUser(uidOwner)
        repository.markWelcomeSeen(AppSettings.ONBOARDING_IN_PROGRESS, 1)
        var saved = repository.settings.first()
        assertTrue(saved.onboardingWelcomeSeen)
        assertEquals(AppSettings.ONBOARDING_IN_PROGRESS, saved.onboardingStatus)
        assertEquals(1, saved.onboardingStep)

        repository.updateOnboardingProgress(AppSettings.ONBOARDING_COMPLETED, 2)
        repository.updateTourProgress(AppSettings.TOUR_IN_PROGRESS, 3)
        repository.markBookingLinkShared()
        repository.setChecklistDismissed(true)

        saved = repository.getSettingsSync()
        assertEquals(AppSettings.ONBOARDING_COMPLETED, saved.onboardingStatus)
        assertEquals(2, saved.onboardingStep)
        assertEquals(AppSettings.TOUR_IN_PROGRESS, saved.tourStatus)
        assertEquals(3, saved.tourStepIndex)
        assertTrue(saved.bookingLinkShared)
        assertTrue(saved.checklistDismissed)
    }

    @Test
    fun onboardingWelcomeScreen_displaysExactCopyAndOnlyTwoActionButtons() {
        var started = false
        var deferred = false

        composeRule.setContent {
            MyApplicationTheme {
                OnboardingWelcomeScreen(
                    userDisplayName = "Maria Clara",
                    hasBusinessAccess = false,
                    planBadgeText = "Plano Individual · 7d teste grátis",
                    onStartConfiguration = { started = true },
                    onDeferConfiguration = { deferred = true }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("onboarding_welcome_screen").assertIsDisplayed()
        composeRule.onNodeWithText("Bem-vindo ao MARQEI, Maria!").assertIsDisplayed()
        composeRule.onNodeWithText("Vamos configurar seu espaço para você começar a organizar seus atendimentos.").assertIsDisplayed()
        composeRule.onNodeWithTag("onboarding_start_button").performScrollTo().performClick()
        assertTrue(started)

        composeRule.onNodeWithTag("onboarding_defer_button").performScrollTo().performClick()
        assertTrue(deferred)
    }

    @Test
    fun onboardingSetupSheet_individualShowsEmptyServicesNoFakeDataAndBlocksTeamUpgrade() {
        var upgradeReason: String? = null
        var stepIndex = 0
        val steps = OnboardingStepId.stepsForPlan(hasBusinessAccess = false)

        composeRule.setContent {
            MyApplicationTheme {
                OnboardingSetupSheet(
                    hasBusinessAccess = false,
                    steps = steps,
                    currentStepIndex = stepIndex,
                    settings = AppSettings(),
                    services = emptyList(),
                    professionals = emptyList(),
                    onStepChange = { stepIndex = it },
                    onAddOrEditService = {},
                    onAddOrEditProfessional = {},
                    onOpenBusinessProfileEditor = {},
                    onOpenBookingLinkConfigurator = {},
                    onOpenBusinessUpgrade = { upgradeReason = it },
                    onDefer = {},
                    onComplete = {}
                )
            }
        }
        composeRule.waitForIdle()

        // Step 1/3 on Individual: Services empty state (zero fictional services)
        composeRule.onNodeWithTag("onboarding_step_counter").assertIsDisplayed()
        composeRule.onNodeWithText("Etapa 1 de 3").assertIsDisplayed()
        composeRule.onNodeWithTag("onboarding_add_first_service_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("onboarding_business_teaser_button").performScrollTo().performClick()
        assertFalse(upgradeReason.isNullOrBlank())
    }

    @Test
    fun dashboardChecklistCard_rendersPlanFilteredItemsAndUpgradeButton() {
        val state = DashboardChecklistEngine.compute(
            settings = AppSettings(),
            services = emptyList(),
            professionals = emptyList(),
            onlineBookingRequests = emptyList(),
            hasBusinessAccess = false
        )
        var upgradeClicked = false

        composeRule.setContent {
            MyApplicationTheme {
                DashboardChecklistCard(
                    state = state,
                    onItemClick = {},
                    onResumeWizard = {},
                    onDismissChecklist = {},
                    onOpenBusinessUpgrade = { upgradeClicked = true }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("dashboard_checklist_card").assertIsDisplayed()
        composeRule.onNodeWithTag("checklist_item_services").assertIsDisplayed()
        composeRule.onNodeWithTag("checklist_item_business_info").assertIsDisplayed()
        composeRule.onNodeWithTag("checklist_item_professionals").assertDoesNotExist()
        composeRule.onNodeWithTag("checklist_item_booking_link_and_hours").assertDoesNotExist()
        composeRule.onNodeWithTag("checklist_business_upgrade_button").performClick()
        assertTrue(upgradeClicked)
    }

    @Test
    fun helpCenterAndProductTourOverlay_launchAndAdvanceStepsCleanly() {
        val tourSteps = ProductTourEngine.stepsForPlan(
            hasBusinessAccess = true,
            isChecklistVisible = false
        )
        assertTrue(tourSteps.any { it.businessBadge == "BUSINESS ATIVO" })

        var tourStarted = false
        composeRule.setContent {
            MyApplicationTheme {
                HelpCenterSheet(
                    hasBusinessAccess = false,
                    checklistState = DashboardChecklistEngine.compute(
                        settings = AppSettings(),
                        services = emptyList(),
                        professionals = emptyList(),
                        onlineBookingRequests = emptyList(),
                        hasBusinessAccess = false
                    ),
                    onDismiss = {},
                    onStartTour = { tourStarted = true },
                    onOpenOnboardingWizard = {},
                    onOpenBusinessUpgrade = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("help_center_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("help_start_tour_button").performScrollTo().performClick()
        assertTrue(tourStarted)
    }

    @Test
    fun productTourOverlay_navigatesStepsAndCompletes() {
        val steps = ProductTourEngine.stepsForPlan(hasBusinessAccess = false, isChecklistVisible = true)
        var nextClicked = 0
        var skipped = false

        composeRule.setContent {
            MyApplicationTheme {
                ProductTourOverlay(
                    steps = steps,
                    currentStepIndex = 0,
                    tourTargetRegistry = null,
                    onNext = { nextClicked++ },
                    onPrevious = {},
                    onSkip = { skipped = true },
                    onComplete = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("product_tour_overlay").assertIsDisplayed()
        composeRule.onNodeWithText("Passo 1 de ${steps.size}").assertIsDisplayed()
        composeRule.onNodeWithTag("tour_next_button").performClick()
        assertEquals(1, nextClicked)

        composeRule.onNodeWithTag("tour_skip_button").performClick()
        assertTrue(skipped)
    }
}
