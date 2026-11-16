package com.example

import android.app.Activity
import android.content.ClipboardManager
import android.content.Context
import android.view.ContextThemeWrapper
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.Appointment
import com.example.data.model.Client
import com.example.data.model.PixConfig
import com.example.data.model.UserSubscription
import com.example.notifications.NotificationHelper
import com.example.ui.MainViewModel
import com.example.ui.dialogs.AdminPanelDialog
import com.example.ui.dialogs.FullScreenClientSelectorDialog
import com.example.ui.screens.SignInScreen
import com.example.ui.theme.PainelClientesTheme
import com.example.util.MAX_SAFE_IPC_TEXT_LENGTH
import com.example.util.findActivity
import com.example.util.parseFiniteDoubleOrDefault
import com.example.util.safeCopyToClipboard
import com.example.util.safeShowDatePicker
import com.example.util.safeShowTimePicker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CrashResilienceTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun contextUtils_findActivityUnwrapsWrappersAndPickersRejectNonActivitySafely() {
        val appContext = ApplicationProvider.getApplicationContext<Context>()
        assertNull(appContext.findActivity())
        assertFalse(appContext.safeShowDatePicker(2026, 0, 15) { _, _, _ -> })
        assertFalse(appContext.safeShowTimePicker(14, 30, true) { _, _ -> })

        val activity = Robolectric.buildActivity(Activity::class.java).create().get()
        val wrappedOnce = ContextThemeWrapper(activity, android.R.style.Theme_Material_Light)
        val wrappedTwice = ContextThemeWrapper(wrappedOnce, android.R.style.Theme_Material_Light)

        assertSame(activity, wrappedTwice.findActivity())
    }

    @Test
    fun safeCopyToClipboard_blocksOversizedPayloadsAndCopiesNormalText() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(android.content.ClipData.newPlainText("seed", "initial"))

        var feedback = ""
        val hugeText = "A".repeat(MAX_SAFE_IPC_TEXT_LENGTH + 500)
        val hugeCopied = context.safeCopyToClipboard(
            label = "Backup",
            text = hugeText,
            tooLargeMessage = "Payload muito grande",
            showFeedback = { feedback = it }
        )
        assertFalse(hugeCopied)
        assertEquals("Payload muito grande", feedback)
        assertEquals("initial", clipboard.primaryClip?.getItemAt(0)?.text?.toString())

        val okCopied = context.safeCopyToClipboard(
            label = "Chave",
            text = "pix-123",
            successMessage = "Copiado!",
            showFeedback = { feedback = it }
        )
        assertTrue(okCopied)
        assertEquals("Copiado!", feedback)
        assertEquals("pix-123", clipboard.primaryClip?.getItemAt(0)?.text?.toString())
    }

    @Test
    fun parseFiniteDoubleOrDefault_rejectsNonFiniteAndInvalidValues() {
        assertEquals(49.90, "49,90".parseFiniteDoubleOrDefault(0.0), 0.001)
        assertEquals(12.5, " 12.5 ".parseFiniteDoubleOrDefault(0.0), 0.001)
        assertEquals(29.90, "NaN".parseFiniteDoubleOrDefault(29.90), 0.001)
        assertEquals(29.90, "Infinity".parseFiniteDoubleOrDefault(29.90), 0.001)
        assertEquals(29.90, "-Infinity".parseFiniteDoubleOrDefault(29.90), 0.001)
        assertEquals(10.0, "abc".parseFiniteDoubleOrDefault(10.0), 0.001)
        assertEquals(0.0, "".parseFiniteDoubleOrDefault(0.0), 0.001)
    }

    @Test
    fun notificationHelper_allDispatchMethodsAreExceptionSafe() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appt = Appointment(
            id = "appt_safe_1",
            clientId = "c1",
            service = "Escova",
            date = "2099-12-31",
            time = "15:00",
            duration = 60,
            value = 80.0
        )
        val client = Client(id = "c1", name = "Marina", phone = "11999990000")

        NotificationHelper.createNotificationChannel(context)
        NotificationHelper.scheduleAppointmentReminder(context, appt, client.name, client.phone, 30, "uid_1")
        NotificationHelper.cancelAppointmentReminder(context, appt.id)
        NotificationHelper.showNotification(context, appt.id, client.name, client.phone, appt.service, appt.time, 30, "uid_1")
        NotificationHelper.showCustomNotification(context, "custom_1", "Aviso", "Teste seguro")
        NotificationHelper.showBirthdayNotification(context, client, "uid_1")
        NotificationHelper.triggerCategoryTest(context, "Cliente aniversariante")
        NotificationHelper.triggerTestNotification(context)
    }

    @Test
    fun signInScreen_withNonActivityContext_showsFriendlyErrorWithoutCrashing() {
        val nonActivityContext = ApplicationProvider.getApplicationContext<Context>()
        composeRule.setContent {
            PainelClientesTheme {
                CompositionLocalProvider(LocalContext provides nonActivityContext) {
                    SignInScreen(onSignInSuccess = {})
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("google_sign_in_button")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Não foi possível obter a janela do aplicativo. Reabra e tente novamente.")
            .assertIsDisplayed()
    }

    @Test
    fun duplicateLazyColumnKeys_inClientSelector_doNotCrash() {
        val duplicateClients = listOf(
            Client(id = "dup_id", name = "Ana Clara", phone = "11999991111"),
            Client(id = "dup_id", name = "Ana Beatriz", phone = "11999992222")
        )

        composeRule.setContent {
            PainelClientesTheme {
                FullScreenClientSelectorDialog(
                    clients = duplicateClients,
                    selectedClient = duplicateClients.first(),
                    onClientSelected = {},
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("full_screen_client_selector").assertIsDisplayed()
    }

    @Test
    fun duplicateLazyColumnKeys_inAdminPanel_doNotCrash() {
        val duplicateSubscriptions = listOf(
            UserSubscription(userId = "dup_sub", userEmail = "a@test.com", userName = "Usuario A"),
            UserSubscription(userId = "dup_sub", userEmail = "b@test.com", userName = "Usuario B")
        )

        composeRule.setContent {
            PainelClientesTheme {
                AdminPanelDialog(
                    allSubscriptions = duplicateSubscriptions,
                    pixConfig = PixConfig(),
                    currentAdminEmail = "admin@test.com",
                    onUpdateSubscription = { _, _, _, _, _ -> },
                    onExtendTrial = { _, _ -> },
                    onSavePixConfig = {},
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("admin_panel_dialog").assertIsDisplayed()
    }

    @Test
    fun pixGenerators_ignoreNonFiniteAmounts() {
        val p1 = com.example.util.PixPayloadGenerator.generatePixPayload(
            key = "12345678900",
            name = "Salao Teste",
            city = "Sao Paulo",
            amount = Double.NaN
        )
        assertTrue(p1.isNotBlank())
        assertFalse(p1.contains("NaN"))

        val p2 = com.example.util.PixCodeGenerator.generatePayload(
            pixKey = "12345678900",
            merchantName = "Salao Teste",
            merchantCity = "Sao Paulo",
            amount = Double.POSITIVE_INFINITY
        )
        assertTrue(p2.isNotBlank())
        assertFalse(p2.contains("Infinity"))
    }

    @Test
    fun mainViewModel_handlesUnauthenticatedOperationsAndBackupWithoutThrowing() {
        val app = ApplicationProvider.getApplicationContext<AgendamentoApp>()
        val vm = MainViewModel(app)
        val json = vm.exportBackupJson()
        assertNotNull(json)
        assertTrue(json.contains("\"clients\""))
        vm.triggerTestNotification()
    }

    @Test
    fun marqeiBranding_signInScreenAndTopBarRenderLogosAndName() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("MARQEI", context.getString(R.string.app_name))

        composeRule.setContent {
            PainelClientesTheme {
                androidx.compose.foundation.layout.Column {
                    com.example.ui.components.TopBar(
                        businessName = "Meu Studio",
                        businessSubtitle = "Agenda",
                        businessLogoBase64 = "",
                        notificationsEnabled = true,
                        onEditBusinessNameClick = {},
                        onNotificationsClick = {},
                        onBackupClick = {}
                    )
                    SignInScreen(onSignInSuccess = {})
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("top_bar_default_app_logo", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("sign_in_logo_image", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("MARQEI").assertIsDisplayed()
    }
}
