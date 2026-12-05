package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import com.example.data.model.PixConfig
import com.example.data.model.UserSubscription
import com.example.data.repository.SubscriptionRepository
import com.example.ui.dialogs.AdminPanelDialog
import com.example.ui.dialogs.PixSubscriptionSheet
import com.example.ui.onboarding.DashboardChecklistEngine
import com.example.ui.onboarding.HelpCenterSheet
import com.example.ui.theme.PainelClientesTheme
import com.example.data.model.AppSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h915dp")
class AdminOwnerPanelTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val dayMs = 24L * 60L * 60L * 1000L

    @Test
    fun userSubscription_businessTrialGrantsBusinessAccessAndExpiresCleanly() {
        val now = System.currentTimeMillis()
        val activeBusinessTrial = UserSubscription(
            userId = "u_bt",
            status = "trial_business",
            planType = "business_trial",
            trialStartDate = now,
            trialEndDate = now + 7L * dayMs,
            validUntil = 0L
        )
        assertTrue(activeBusinessTrial.isAccessAllowed())
        assertTrue(activeBusinessTrial.isBusinessTrialActive(now))
        assertTrue(activeBusinessTrial.isTrialActive())
        assertTrue(activeBusinessTrial.hasBusinessAccess())
        assertTrue(activeBusinessTrial.isBusinessPlan())
        assertEquals("Teste Business", activeBusinessTrial.formattedPlanName())
        assertEquals(7, activeBusinessTrial.remainingTrialDays())

        val standardTrial = UserSubscription(
            userId = "u_ind",
            status = "trial",
            planType = "trial",
            trialStartDate = now,
            trialEndDate = now + 7L * dayMs
        )
        assertTrue(standardTrial.isAccessAllowed())
        assertFalse(standardTrial.hasBusinessAccess())
        assertFalse(standardTrial.isBusinessPlan())
        assertEquals("Teste Individual", standardTrial.formattedPlanName())

        val expiredBusinessTrial = activeBusinessTrial.copy(trialEndDate = now - 60_000L)
        assertFalse(expiredBusinessTrial.isAccessAllowed())
        assertFalse(expiredBusinessTrial.hasBusinessAccess())
        assertTrue(expiredBusinessTrial.isExpired())
    }

    @Test
    fun subscriptionRepository_buildersNeverStackDaysAfterSuspendOrRegrant() {
        val fixedNow = 1_700_000_000_000L

        val suspendedMap = SubscriptionRepository.buildSuspendSubscriptionMap("Suspenso teste", now = fixedNow)
        assertEquals("suspended", suspendedMap["status"])
        assertEquals(0L, suspendedMap["validUntil"])
        assertEquals(0L, suspendedMap["trialEndDate"])
        assertEquals(false, suspendedMap["paymentReported"])

        // Grant 7 days Individual trial strictly from fixedNow (never stacks)
        val trial7Map = SubscriptionRepository.buildGrantPlanAccessMap(
            tier = "individual",
            isTrial = true,
            days = 7,
            isLifetime = false,
            notes = "",
            now = fixedNow
        )
        assertEquals("trial", trial7Map["status"])
        assertEquals("trial", trial7Map["planType"])
        assertEquals(fixedNow + 7L * dayMs, trial7Map["trialEndDate"])
        assertEquals(0L, trial7Map["validUntil"])

        // Re-grant 7 days Business trial later -> still exact 7 days from second timestamp
        val laterNow = fixedNow + 2L * dayMs
        val businessTrialMap = SubscriptionRepository.buildGrantPlanAccessMap(
            tier = "business",
            isTrial = true,
            days = 7,
            isLifetime = false,
            notes = "Liberado teste business",
            now = laterNow
        )
        assertEquals("trial_business", businessTrialMap["status"])
        assertEquals("business_trial", businessTrialMap["planType"])
        assertEquals(laterNow + 7L * dayMs, businessTrialMap["trialEndDate"])
        assertEquals(0L, businessTrialMap["validUntil"])

        // Active Business 45 days clears trialEndDate and sets exact validUntil
        val active45Map = SubscriptionRepository.buildGrantPlanAccessMap(
            tier = "business",
            isTrial = false,
            days = 45,
            isLifetime = false,
            notes = "45 dias combinados",
            now = laterNow
        )
        assertEquals("active", active45Map["status"])
        assertEquals("business_mensal", active45Map["planType"])
        assertEquals(laterNow + 45L * dayMs, active45Map["validUntil"])
        assertEquals(0L, active45Map["trialEndDate"])
    }

    @Test
    fun adminPanel_filtersByBusinessTrialExpiringAndSuspendedCorrectly() {
        val now = System.currentTimeMillis()
        val subs = listOf(
            UserSubscription(
                userId = "u_bt",
                userName = "Ana Business Trial",
                userEmail = "ana@studio.com",
                status = "trial_business",
                planType = "business_trial",
                trialEndDate = now + 5L * dayMs
            ),
            UserSubscription(
                userId = "u_expiring",
                userName = "Bia Vencendo",
                userEmail = "bia@studio.com",
                status = "active",
                planType = "mensal",
                validUntil = now + 2L * dayMs
            ),
            UserSubscription(
                userId = "u_susp",
                userName = "Carlos Suspenso",
                userEmail = "carlos@studio.com",
                status = "suspended",
                planType = "mensal",
                validUntil = 0L
            )
        )

        composeRule.setContent {
            PainelClientesTheme {
                AdminPanelDialog(
                    allSubscriptions = subs,
                    pixConfig = PixConfig(),
                    currentAdminEmail = "becca2julia@gmail.com",
                    onSavePixConfig = {},
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("user_sub_card_u_bt").assertIsDisplayed()
        composeRule.onNodeWithTag("user_sub_card_u_expiring").assertIsDisplayed()

        // Filter Teste Business
        composeRule.onNodeWithTag("admin_filter_trial_business").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("user_sub_card_u_bt").assertIsDisplayed()
        composeRule.onNodeWithTag("user_sub_card_u_expiring").assertDoesNotExist()
        composeRule.onNodeWithTag("user_sub_card_u_susp").assertDoesNotExist()

        // Filter Vencendo <=3d
        composeRule.onNodeWithTag("admin_filter_expiring").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("user_sub_card_u_expiring").assertIsDisplayed()
        composeRule.onNodeWithTag("user_sub_card_u_bt").assertDoesNotExist()

        // Filter Bloqueados
        composeRule.onNodeWithTag("admin_filter_suspended").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("user_sub_card_u_susp").assertIsDisplayed()
        composeRule.onNodeWithTag("user_sub_card_u_expiring").assertDoesNotExist()
    }

    @Test
    fun adminPanel_manageDialogAllowsBusinessTrialCustomDaysAndNotes() {
        val now = System.currentTimeMillis()
        val subs = listOf(
            UserSubscription(
                userId = "u_1",
                userName = "Joana Lima",
                userEmail = "joana@email.com",
                status = "suspended",
                planType = "mensal",
                validUntil = 0L
            ),
            UserSubscription(
                userId = "u_2",
                userName = "Joana Antiga",
                userEmail = "joana@email.com",
                status = "expired",
                planType = "trial",
                trialEndDate = now - dayMs
            )
        )

        var capturedArgs: List<Any>? = null

        composeRule.setContent {
            PainelClientesTheme {
                AdminPanelDialog(
                    allSubscriptions = subs,
                    pixConfig = PixConfig(),
                    currentAdminEmail = "becca2julia@gmail.com",
                    onSavePixConfig = {},
                    onDismiss = {},
                    onGrantPlanAccess = { uid, tier, isTrial, days, isLifetime, notes ->
                        capturedArgs = listOf(uid, tier, isTrial, days, isLifetime, notes)
                    }
                )
            }
        }
        composeRule.waitForIdle()

        // Duplicate email warning is displayed
        composeRule.onNodeWithTag("admin_users_list").performScrollToNode(hasTestTag("user_sub_card_u_1"))
        composeRule.onNodeWithTag("duplicate_email_badge_u_1").assertIsDisplayed()

        // Open Manage dialog for u_1
        composeRule.onNodeWithTag("btn_mais_opcoes_u_1").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("manage_subscription_dialog").assertIsDisplayed()

        // Choose Business + Teste Grátis + 14 custom days + note
        composeRule.onNodeWithTag("manage_tier_business").performScrollTo().performClick()
        composeRule.onNodeWithTag("manage_mode_trial").performScrollTo().performClick()
        composeRule.onNodeWithTag("manage_custom_days_input").performScrollTo().performTextReplacement("14")
        composeRule.onNodeWithTag("manage_notes_input").performScrollTo().performTextReplacement("Teste Business combinado")
        composeRule.onNodeWithTag("manage_apply_plan_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        assertEquals(
            listOf("u_1", "business", true, 14, false, "Teste Business combinado"),
            capturedArgs
        )
    }

    @Test
    fun adminPanel_suspendAndDeleteRequireSafeConfirmation() {
        val now = System.currentTimeMillis()
        val subs = listOf(
            UserSubscription(
                userId = "u_del",
                userName = "Conta Teste",
                userEmail = "conta@email.com",
                status = "active",
                planType = "mensal",
                validUntil = now + 20L * dayMs
            )
        )
        var suspendedUid: String? = null
        var deletedUid: String? = null

        composeRule.setContent {
            PainelClientesTheme {
                AdminPanelDialog(
                    allSubscriptions = subs,
                    pixConfig = PixConfig(),
                    currentAdminEmail = "becca2julia@gmail.com",
                    onSavePixConfig = {},
                    onDismiss = {},
                    onSuspendSubscription = { uid, _ -> suspendedUid = uid },
                    onDeleteRecord = { uid -> deletedUid = uid }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("btn_mais_opcoes_u_del").performClick()
        composeRule.waitForIdle()

        // Tapping suspend once shows confirmation, does not immediately suspend
        composeRule.onNodeWithTag("manage_suspend_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(null, suspendedUid)

        // Switching to delete shows delete confirmation without deleting immediately
        composeRule.onNodeWithTag("manage_delete_record_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(null, deletedUid)

        // Confirm delete
        composeRule.onNodeWithTag("confirm_delete_record_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals("u_del", deletedUid)
    }

    @Test
    fun clientFacingUi_showsTesteBusinessIndicatorsInHelpCenterAndPixSheet() {
        val now = System.currentTimeMillis()
        val businessTrialSub = UserSubscription(
            userId = "u_bt",
            status = "trial_business",
            planType = "business_trial",
            trialStartDate = now,
            trialEndDate = now + 7L * dayMs
        )

        composeRule.setContent {
            PainelClientesTheme {
                HelpCenterSheet(
                    hasBusinessAccess = true,
                    checklistState = DashboardChecklistEngine.compute(
                        settings = AppSettings(),
                        services = emptyList(),
                        professionals = emptyList(),
                        onlineBookingRequests = emptyList(),
                        hasBusinessAccess = true
                    ),
                    onDismiss = {},
                    onStartTour = {},
                    onOpenOnboardingWizard = {},
                    onOpenBusinessUpgrade = {},
                    isBusinessTrial = true,
                    trialDaysRemaining = 7
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Teste Business (7d)").assertIsDisplayed()
    }

    @Test
    fun pixSubscriptionSheet_displaysBusinessTrialBanner() {
        val now = System.currentTimeMillis()
        val businessTrialSub = UserSubscription(
            userId = "u_bt",
            status = "trial_business",
            planType = "business_trial",
            trialStartDate = now,
            trialEndDate = now + 5L * dayMs
        )

        composeRule.setContent {
            PainelClientesTheme {
                PixSubscriptionSheet(
                    subscription = businessTrialSub,
                    pixConfig = PixConfig(),
                    userEmail = "teste@studio.com",
                    isReportingPayment = false,
                    onReportPayment = {},
                    onDismiss = {},
                    initialPlan = "business_mensal"
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("pix_business_trial_banner").assertIsDisplayed()
        composeRule.onNodeWithText("Você está no Teste Business liberado pelo Dono").assertIsDisplayed()
    }
}
