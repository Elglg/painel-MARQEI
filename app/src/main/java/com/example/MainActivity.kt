package com.example

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import com.example.notifications.NotificationHelper
import com.example.ui.AppTab
import com.example.ui.MainViewModel
import com.example.ui.components.BottomNavBar
import com.example.ui.components.QuickActionsSheet
import com.example.ui.components.TopBar
import com.example.ui.dialogs.AdminPanelDialog
import com.example.ui.dialogs.AppointmentDetailSheet
import com.example.ui.dialogs.AppointmentDialog
import com.example.ui.dialogs.BackupDialog
import com.example.ui.dialogs.BlockDialog
import com.example.ui.dialogs.BookingLinkSheet
import com.example.ui.dialogs.ClientDetailSheet
import com.example.ui.dialogs.ClientDialog
import com.example.ui.dialogs.EditBusinessNameDialog
import com.example.ui.dialogs.EquipeSheet
import com.example.ui.dialogs.InventorySheet
import com.example.ui.dialogs.NotificationSettingsDialog
import com.example.ui.dialogs.OnlineBookingRequestsSheet
import com.example.ui.dialogs.PixSubscriptionSheet
import com.example.ui.dialogs.ProductDialog
import com.example.ui.dialogs.ProfessionalDialog
import com.example.ui.dialogs.ServiceDialog
import com.example.ui.dialogs.ServicesManagerSheet
import com.example.ui.dialogs.ServiceStatsSheet
import com.example.ui.dialogs.TransactionDialog
import com.example.ui.screens.AgendaScreen
import com.example.ui.screens.BlockedAccessScreen
import com.example.ui.screens.ClientesScreen
import com.example.ui.screens.FinanceiroScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.SignInScreen
import com.example.ui.screens.StaffModeScreen
import com.example.ui.onboarding.ChecklistItemId
import com.example.ui.onboarding.HelpCenterSheet
import com.example.ui.onboarding.OnboardingSetupSheet
import com.example.ui.onboarding.OnboardingStepId
import com.example.ui.onboarding.OnboardingWelcomeScreen
import com.example.ui.onboarding.ProductTourOverlay
import com.example.ui.onboarding.rememberTourTargetRegistry
import com.example.ui.theme.MyApplicationTheme

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(
                android.graphics.Color.WHITE,
                android.graphics.Color.WHITE
            ),
            navigationBarStyle = SystemBarStyle.light(
                android.graphics.Color.WHITE,
                android.graphics.Color.WHITE
            )
        )

        // Check if opened from notification
        handleNotificationIntent()

        setContent {
            MyApplicationTheme {
                val currentUser by viewModel.currentUser.collectAsStateWithLifecycle()
                val currentSubscription by viewModel.currentSubscription.collectAsStateWithLifecycle()
                val pixConfig by viewModel.pixConfig.collectAsStateWithLifecycle()
                val isAdmin by viewModel.isAdmin.collectAsStateWithLifecycle()
                val isReportingPayment by viewModel.isReportingPayment.collectAsStateWithLifecycle()
                val showAdminPanel by viewModel.showAdminPanel.collectAsStateWithLifecycle()
                val allSubscriptions by viewModel.allSubscriptions.collectAsStateWithLifecycle()

                val activeUser = currentUser
                if (activeUser == null) {
                    SignInScreen(
                        onSignInSuccess = {
                            viewModel.onAuthChanged()
                        }
                    )
                } else {
                    key(activeUser.uid) {
                        val activeStaffWorkspace by viewModel.activeStaffWorkspace.collectAsStateWithLifecycle()
                        val staffWorkspaces by viewModel.staffWorkspaces.collectAsStateWithLifecycle()
                        val staffAppointments by viewModel.staffAppointments.collectAsStateWithLifecycle()
                        val staffBlockedTimes by viewModel.staffBlockedTimes.collectAsStateWithLifecycle()
                        val staffSettings by viewModel.staffSettings.collectAsStateWithLifecycle()
                        val staffProfessional by viewModel.staffProfessional.collectAsStateWithLifecycle()
                        val isStaffSyncing by viewModel.isStaffSyncing.collectAsStateWithLifecycle()
                        val staffTab by viewModel.staffTab.collectAsStateWithLifecycle()
                        val staffAgendaDate by viewModel.staffAgendaDate.collectAsStateWithLifecycle()
                        val staffCommissionsPeriod by viewModel.staffCommissionsPeriod.collectAsStateWithLifecycle()
                        val selectedStaffAppointmentDetail by viewModel.selectedStaffAppointmentDetail.collectAsStateWithLifecycle()

                        val isAccessAllowed = currentSubscription?.isAccessAllowed(isAdmin) ?: true
                        val currentStaffWorkspace = activeStaffWorkspace

                        if (currentStaffWorkspace != null) {
                            val staffSnackbarHostState = remember { SnackbarHostState() }
                            LaunchedEffect(Unit) {
                                viewModel.toastEvents.collect { msg ->
                                    staffSnackbarHostState.showSnackbar(msg)
                                }
                            }
                            StaffModeScreen(
                                activeWorkspace = currentStaffWorkspace,
                                allWorkspaces = staffWorkspaces,
                                appointments = staffAppointments,
                                blockedTimes = staffBlockedTimes,
                                settings = staffSettings,
                                professional = staffProfessional,
                                userEmail = activeUser.email,
                                isSyncing = isStaffSyncing,
                                currentTab = staffTab,
                                agendaDate = staffAgendaDate,
                                commissionsPeriod = staffCommissionsPeriod,
                                selectedAppointmentDetail = selectedStaffAppointmentDetail,
                                snackbarHostState = staffSnackbarHostState,
                                onTabSelected = { viewModel.setStaffTab(it) },
                                onAgendaDateChange = { viewModel.setStaffAgendaDate(it) },
                                onShiftAgendaDay = { viewModel.shiftStaffAgendaDate(it) },
                                onCommissionsPeriodChange = { viewModel.setStaffCommissionsPeriod(it) },
                                onAppointmentClick = { viewModel.selectedStaffAppointmentDetail.value = it },
                                onDismissAppointmentDetail = { viewModel.selectedStaffAppointmentDetail.value = null },
                                onSelectWorkspace = { viewModel.enterStaffWorkspace(it) },
                                onExitToPersonalAccount = { viewModel.exitStaffWorkspaceToPersonal() },
                                onSignOut = { viewModel.signOut() }
                            )
                        } else if (!isAccessAllowed) {
                            BlockedAccessScreen(
                                subscription = currentSubscription,
                                pixConfig = pixConfig,
                                userEmail = activeUser.email,
                                isReportingPayment = isReportingPayment,
                                onReportPayment = { viewModel.reportPixPayment() },
                                onRefreshAccess = { viewModel.refreshSubscription() },
                                onSignOut = { viewModel.signOut() },
                                onOpenAdminPanel = if (isAdmin) { { viewModel.showAdminPanel.value = true } } else null,
                                staffWorkspaces = staffWorkspaces,
                                onEnterStaffWorkspace = { viewModel.enterStaffWorkspace(it) }
                            )
                        } else {
                            MainAppContent(viewModel = viewModel)
                        }

                        if (showAdminPanel && isAdmin) {
                            AdminPanelDialog(
                                allSubscriptions = allSubscriptions,
                                pixConfig = pixConfig,
                                currentAdminEmail = activeUser.email,
                                onUpdateSubscription = { uid, status, validUntil, planType, notes ->
                                    viewModel.adminUpdateSubscription(uid, status, validUntil, planType, notes)
                                },
                                onExtendTrial = { uid, days ->
                                    viewModel.adminExtendTrial(uid, days)
                                },
                                onSavePixConfig = { cfg ->
                                    viewModel.adminSavePixConfig(cfg)
                                },
                                onDismiss = { viewModel.showAdminPanel.value = false },
                                onGrantPlanAccess = { uid, tier, isTrial, days, isLifetime, notes ->
                                    viewModel.adminGrantPlanAccess(uid, tier, isTrial, days, isLifetime, notes)
                                },
                                onSuspendSubscription = { uid, notes ->
                                    viewModel.adminSuspendSubscription(uid, notes)
                                },
                                onUpdateNotes = { uid, notes ->
                                    viewModel.adminUpdateSubscriptionNotes(uid, notes)
                                },
                                onDeleteRecord = { uid ->
                                    viewModel.adminDeleteSubscriptionRecord(uid)
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleNotificationIntent(intent)
    }

    private fun handleNotificationIntent(intentToProcess: android.content.Intent = intent) {
        try {
            val targetUserUid = intentToProcess.getStringExtra("target_user_uid")
            val signedInUid = viewModel.currentUser.value?.uid
            if (!targetUserUid.isNullOrBlank() && signedInUid != targetUserUid) {
                return
            }

            if (intentToProcess.getBooleanExtra(NotificationHelper.EXTRA_OPEN_ONLINE_BOOKING_REQUESTS, false)) {
                if (viewModel.hasBusinessAccess.value) {
                    viewModel.showOnlineBookingRequestsSheet.value = true
                } else {
                    viewModel.triggerBusinessUpgrade("Solicitações Online")
                }
                return
            }

            val targetApptId = intentToProcess.getStringExtra("target_appointment_id")
            if (!targetApptId.isNullOrBlank()) {
                lifecycleScope.launch {
                    try {
                        repeat(6) {
                            if (signedInUid != viewModel.currentUser.value?.uid) return@launch
                            val appt = viewModel.appointments.value.find { it.id == targetApptId }
                            if (appt != null) {
                                viewModel.selectedAppointmentDetail.value = appt
                                viewModel.selectTab(AppTab.AGENDA)
                                viewModel.setAgendaDate(appt.date)
                                return@launch
                            }
                            kotlinx.coroutines.delay(300)
                        }
                    } catch (_: Throwable) {
                    }
                }
            }

            val targetClientId = intentToProcess.getStringExtra("target_client_id")
            if (!targetClientId.isNullOrBlank()) {
                lifecycleScope.launch {
                    try {
                        repeat(6) {
                            if (signedInUid != viewModel.currentUser.value?.uid) return@launch
                            val client = viewModel.clients.value.find { it.id == targetClientId }
                            if (client != null) {
                                viewModel.selectedClientDetail.value = client
                                viewModel.selectTab(AppTab.CLIENTES)
                                return@launch
                            }
                            kotlinx.coroutines.delay(300)
                        }
                    } catch (_: Throwable) {
                    }
                }
            }
        } catch (_: Throwable) {
        }
    }
}

@Composable
fun MainAppContent(viewModel: MainViewModel) {
    val currentUser by viewModel.currentUser.collectAsStateWithLifecycle()
    val clients by viewModel.clients.collectAsStateWithLifecycle()
    val activeClients by viewModel.activeClients.collectAsStateWithLifecycle()
    val archivedClients by viewModel.archivedClients.collectAsStateWithLifecycle()
    val appointments by viewModel.appointments.collectAsStateWithLifecycle()
    val transactions by viewModel.transactions.collectAsStateWithLifecycle()
    val services by viewModel.services.collectAsStateWithLifecycle()
    val blockedTimes by viewModel.blockedTimes.collectAsStateWithLifecycle()
    val products by viewModel.products.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val isSyncing by viewModel.isSyncing.collectAsStateWithLifecycle()
    val syncError by viewModel.syncError.collectAsStateWithLifecycle()

    val currentTab by viewModel.currentTab.collectAsStateWithLifecycle()
    val homePeriod by viewModel.homePeriod.collectAsStateWithLifecycle()
    val agendaDate by viewModel.agendaDate.collectAsStateWithLifecycle()
    val clientSearchQuery by viewModel.clientSearchQuery.collectAsStateWithLifecycle()
    val clientFilter by viewModel.clientFilter.collectAsStateWithLifecycle()
    val finFilter by viewModel.finFilter.collectAsStateWithLifecycle()

    // Dialog & Sheet states
    val showQuickActions by viewModel.showQuickActions.collectAsStateWithLifecycle()
    val showAppointmentDialog by viewModel.showAppointmentDialog.collectAsStateWithLifecycle()
    val editingAppointment by viewModel.editingAppointment.collectAsStateWithLifecycle()
    val selectedAppointmentTime by viewModel.selectedAppointmentTime.collectAsStateWithLifecycle()
    val selectedAppointmentDetail by viewModel.selectedAppointmentDetail.collectAsStateWithLifecycle()

    val showClientDialog by viewModel.showClientDialog.collectAsStateWithLifecycle()
    val editingClient by viewModel.editingClient.collectAsStateWithLifecycle()
    val selectedClientDetail by viewModel.selectedClientDetail.collectAsStateWithLifecycle()

    val showTransactionDialog by viewModel.showTransactionDialog.collectAsStateWithLifecycle()
    val editingTransaction by viewModel.editingTransaction.collectAsStateWithLifecycle()

    val showServiceDialog by viewModel.showServiceDialog.collectAsStateWithLifecycle()
    val editingService by viewModel.editingService.collectAsStateWithLifecycle()
    val showServicesListSheet by viewModel.showServicesListSheet.collectAsStateWithLifecycle()

    val showBlockDialog by viewModel.showBlockDialog.collectAsStateWithLifecycle()

    val showInventorySheet by viewModel.showInventorySheet.collectAsStateWithLifecycle()
    val showProductDialog by viewModel.showProductDialog.collectAsStateWithLifecycle()
    val editingProduct by viewModel.editingProduct.collectAsStateWithLifecycle()
    val productDialogInitialForSale by viewModel.productDialogInitialForSale.collectAsStateWithLifecycle()

    val showNotificationSettingsDialog by viewModel.showNotificationSettingsDialog.collectAsStateWithLifecycle()
    val reminderTestFeedback by viewModel.reminderTestFeedback.collectAsStateWithLifecycle()
    val showEditBusinessNameDialog by viewModel.showEditBusinessNameDialog.collectAsStateWithLifecycle()
    val showBackupDialog by viewModel.showBackupDialog.collectAsStateWithLifecycle()
    val showServiceStatsSheet by viewModel.showServiceStatsSheet.collectAsStateWithLifecycle()
    val showBookingLinkSheet by viewModel.showBookingLinkSheet.collectAsStateWithLifecycle()
    val isSavingBookingLink by viewModel.isSavingBookingLink.collectAsStateWithLifecycle()
    val bookingPublishWarning by viewModel.bookingPublishWarning.collectAsStateWithLifecycle()
    val showOnlineBookingRequestsSheet by viewModel.showOnlineBookingRequestsSheet.collectAsStateWithLifecycle()
    val onlineBookingRequests by viewModel.onlineBookingRequests.collectAsStateWithLifecycle()
    val pendingBookingRequests by viewModel.pendingBookingRequests.collectAsStateWithLifecycle()

    val currentSubscription by viewModel.currentSubscription.collectAsStateWithLifecycle()
    val pixConfig by viewModel.pixConfig.collectAsStateWithLifecycle()
    val isAdmin by viewModel.isAdmin.collectAsStateWithLifecycle()
    val hasBusinessAccess by viewModel.hasBusinessAccess.collectAsStateWithLifecycle()
    val showPixSheet by viewModel.showPixSheet.collectAsStateWithLifecycle()
    val pixInitialPlan by viewModel.pixInitialPlan.collectAsStateWithLifecycle()
    val showBusinessUpgradeReason by viewModel.showBusinessUpgradeReason.collectAsStateWithLifecycle()
    val professionals by viewModel.professionals.collectAsStateWithLifecycle()
    val showTeamSheet by viewModel.showTeamSheet.collectAsStateWithLifecycle()
    val showProfessionalDialog by viewModel.showProfessionalDialog.collectAsStateWithLifecycle()
    val editingProfessional by viewModel.editingProfessional.collectAsStateWithLifecycle()
    val selectedAgendaProfessionalId by viewModel.selectedAgendaProfessionalId.collectAsStateWithLifecycle()
    val isReportingPayment by viewModel.isReportingPayment.collectAsStateWithLifecycle()
    val legacyOwnerlessSummary by viewModel.legacyOwnerlessSummary.collectAsStateWithLifecycle()
    val demoRecordsInspection by viewModel.demoRecordsInspection.collectAsStateWithLifecycle()
    val residualRecordsReview by viewModel.residualRecordsReview.collectAsStateWithLifecycle()
    val staffWorkspaces by viewModel.staffWorkspaces.collectAsStateWithLifecycle()

    val shouldShowWelcomeScreen by viewModel.shouldShowWelcomeScreen.collectAsStateWithLifecycle()
    val showOnboardingWizard by viewModel.showOnboardingWizard.collectAsStateWithLifecycle()
    val onboardingWizardStepIndex by viewModel.onboardingWizardStepIndex.collectAsStateWithLifecycle()
    val onboardingSteps by viewModel.onboardingSteps.collectAsStateWithLifecycle()
    val dashboardChecklistState by viewModel.dashboardChecklistState.collectAsStateWithLifecycle()
    val showHelpCenterSheet by viewModel.showHelpCenterSheet.collectAsStateWithLifecycle()
    val isTourActive by viewModel.isTourActive.collectAsStateWithLifecycle()
    val tourStepIndex by viewModel.tourStepIndex.collectAsStateWithLifecycle()
    val tourSteps by viewModel.tourSteps.collectAsStateWithLifecycle()
    val tourTargetRegistry = rememberTourTargetRegistry()

    val welcomePlanBadgeText = remember(hasBusinessAccess, currentSubscription) {
        val sub = currentSubscription
        when {
            sub?.isBusinessTrialActive() == true -> {
                val days = sub.remainingTrialDays()
                "Teste Business · ${days}d restantes"
            }
            hasBusinessAccess -> "Plano Business Ativo"
            sub?.isTrialActive() == true -> {
                val days = sub.remainingTrialDays()
                "Plano Individual · ${days}d teste grátis"
            }
            else -> "Plano Individual"
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.onAppResumed()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.toastEvents.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    Scaffold(
        containerColor = Color(0xFFF6F6F8),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopBar(
                businessName = settings.businessName,
                businessSubtitle = settings.businessSubtitle,
                businessLogoBase64 = settings.businessLogoBase64,
                notificationsEnabled = settings.notificationsEnabled,
                isSyncing = isSyncing,
                syncError = syncError,
                trialDaysRemaining = if (currentSubscription?.isTrialActive() == true) currentSubscription?.remainingTrialDays() else null,
                isAdmin = isAdmin,
                onPixClick = { viewModel.showPixSheet.value = true },
                onAdminClick = { viewModel.showAdminPanel.value = true },
                staffWorkspaceCount = staffWorkspaces.size,
                onSwitchToStaffMode = {
                    staffWorkspaces.firstOrNull()?.let { viewModel.enterStaffWorkspace(it) }
                },
                onEditBusinessNameClick = { viewModel.showEditBusinessNameDialog.value = true },
                onNotificationsClick = { viewModel.showNotificationSettingsDialog.value = true },
                onBackupClick = {
                    viewModel.refreshDataAudit()
                    viewModel.showBackupDialog.value = true
                },
                onHelpClick = { viewModel.openHelpCenter() },
                tourTargetRegistry = tourTargetRegistry
            )
        },
        bottomBar = {
            BottomNavBar(
                selectedTab = currentTab,
                onTabSelected = { viewModel.selectTab(it) },
                onQuickAddClick = { viewModel.showQuickActions.value = true },
                tourTargetRegistry = tourTargetRegistry
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        modifier = Modifier.fillMaxSize()
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding(),
            contentAlignment = Alignment.TopCenter
        ) {
            Crossfade(
                targetState = currentTab,
                label = "tab_crossfade",
                modifier = Modifier
                    .fillMaxHeight()
                    .widthIn(max = 840.dp)
                    .fillMaxWidth()
            ) { tab ->
                when (tab) {
                    AppTab.HOME -> {
                        HomeScreen(
                            clients = clients,
                            appointments = appointments,
                            transactions = transactions,
                            selectedPeriod = homePeriod,
                            onPeriodChange = { viewModel.setHomePeriod(it) },
                            onGoToFinanceiro = { viewModel.selectTab(AppTab.FINANCEIRO) },
                            onGoToAgenda = { viewModel.selectTab(AppTab.AGENDA) },
                            onGoToClientes = { viewModel.selectTab(AppTab.CLIENTES) },
                            onNewTransactionClick = {
                                viewModel.editingTransaction.value = null
                                viewModel.showTransactionDialog.value = true
                            },
                            onAppointmentClick = { appt ->
                                viewModel.selectedAppointmentDetail.value = appt
                            },
                            onClientClick = { client ->
                                viewModel.selectedClientDetail.value = client
                            },
                            onManageServices = {
                                viewModel.showServicesListSheet.value = true
                            },
                            pendingOnlineRequestsCount = if (hasBusinessAccess) pendingBookingRequests.size else 0,
                            onOpenOnlineBookingRequests = {
                                if (hasBusinessAccess) {
                                    viewModel.showOnlineBookingRequestsSheet.value = true
                                } else {
                                    viewModel.triggerBusinessUpgrade("Solicitações Online")
                                }
                            },
                            checklistState = dashboardChecklistState,
                            onChecklistItemClick = { itemId ->
                                when (itemId) {
                                    ChecklistItemId.SERVICES -> {
                                        viewModel.showServicesListSheet.value = true
                                    }
                                    ChecklistItemId.PROFESSIONALS -> {
                                        if (hasBusinessAccess) {
                                            viewModel.showTeamSheet.value = true
                                        } else {
                                            viewModel.triggerBusinessUpgrade("Equipe e Profissionais")
                                        }
                                    }
                                    ChecklistItemId.BOOKING_LINK_AND_HOURS -> {
                                        if (hasBusinessAccess) {
                                            viewModel.showBookingLinkSheet.value = true
                                        } else {
                                            viewModel.triggerBusinessUpgrade("Link público e horários")
                                        }
                                    }
                                    ChecklistItemId.BUSINESS_INFO -> {
                                        viewModel.showEditBusinessNameDialog.value = true
                                    }
                                    ChecklistItemId.SHARE_BOOKING_LINK -> {
                                        if (hasBusinessAccess) {
                                            viewModel.showBookingLinkSheet.value = true
                                        } else {
                                            viewModel.triggerBusinessUpgrade("Link público de agendamento")
                                        }
                                    }
                                }
                            },
                            onResumeOnboarding = {
                                viewModel.openOnboardingWizard()
                            },
                            onDismissChecklist = {
                                viewModel.setChecklistDismissed(true)
                            },
                            onOpenBusinessUpgrade = {
                                viewModel.triggerBusinessUpgrade("Link público e gestão de equipe")
                            },
                            tourTargetRegistry = tourTargetRegistry
                        )
                    }

                    AppTab.AGENDA -> {
                        AgendaScreen(
                            currentDate = agendaDate,
                            clients = clients,
                            appointments = appointments,
                            blockedTimes = blockedTimes,
                            onDateChange = { viewModel.setAgendaDate(it) },
                            onShiftDay = { viewModel.shiftAgendaDate(it) },
                            onAppointmentClick = { appt ->
                                viewModel.selectedAppointmentDetail.value = appt
                            },
                            onBlockedTimeClick = { block ->
                                viewModel.deleteBlockedTime(block.id)
                            },
                            onAddAppointmentClick = { clickedTime ->
                                viewModel.editingAppointment.value = null
                                viewModel.selectedAppointmentTime.value = clickedTime
                                viewModel.showAppointmentDialog.value = true
                            },
                            pendingOnlineRequestsCount = if (hasBusinessAccess) pendingBookingRequests.size else 0,
                            onOpenOnlineBookingRequests = {
                                if (hasBusinessAccess) {
                                    viewModel.showOnlineBookingRequestsSheet.value = true
                                } else {
                                    viewModel.triggerBusinessUpgrade("Solicitações Online")
                                }
                            },
                            isBusinessPlan = hasBusinessAccess,
                            professionals = professionals,
                            selectedProfessionalId = selectedAgendaProfessionalId,
                            onSelectProfessional = { profId ->
                                viewModel.setAgendaProfessionalFilter(profId)
                            }
                        )
                    }

                    AppTab.FINANCEIRO -> {
                        FinanceiroScreen(
                            transactions = transactions,
                            clients = clients,
                            currentFilter = finFilter,
                            onFilterChange = { viewModel.setFinFilter(it) },
                            onTransactionClick = { trans ->
                                viewModel.editingTransaction.value = trans
                                viewModel.showTransactionDialog.value = true
                            },
                            onNewTransactionClick = {
                                viewModel.editingTransaction.value = null
                                viewModel.showTransactionDialog.value = true
                            },
                            isBusinessPlan = hasBusinessAccess,
                            appointments = appointments,
                            professionals = professionals
                        )
                    }

                    AppTab.CLIENTES -> {
                        ClientesScreen(
                            clients = activeClients,
                            transactions = transactions,
                            searchQuery = clientSearchQuery,
                            onSearchChange = { viewModel.setClientSearchQuery(it) },
                            currentFilter = clientFilter,
                            onFilterChange = { viewModel.setClientFilter(it) },
                            onClientClick = { client ->
                                viewModel.selectedClientDetail.value = client
                            },
                            onNewClientClick = {
                                viewModel.editingClient.value = null
                                viewModel.showClientDialog.value = true
                            },
                            onImportContactClick = { name, phone ->
                                viewModel.openNewClientWithContact(name, phone)
                            },
                            archivedClients = archivedClients,
                            onRestoreClient = { client ->
                                viewModel.restoreClient(client.id)
                            },
                            appointments = appointments
                        )
                    }
                }
            }
        }
    }

    // Full-screen Onboarding Welcome Overlay (displayed once for first access & legacy accounts)
    if (shouldShowWelcomeScreen && !showOnboardingWizard) {
        OnboardingWelcomeScreen(
            userDisplayName = currentUser?.displayName.orEmpty(),
            hasBusinessAccess = hasBusinessAccess,
            planBadgeText = welcomePlanBadgeText,
            onStartConfiguration = { viewModel.startOnboardingFromWelcome() },
            onDeferConfiguration = { viewModel.deferOnboardingFromWelcome() }
        )
    }

    // Full-screen Onboarding Wizard Overlay (kept inside Activity window so dialogs/sheets render on top)
    if (showOnboardingWizard) {
        OnboardingSetupSheet(
            hasBusinessAccess = hasBusinessAccess,
            steps = onboardingSteps,
            currentStepIndex = onboardingWizardStepIndex,
            settings = settings,
            services = services,
            professionals = professionals,
            onStepChange = { idx -> viewModel.setOnboardingWizardStep(idx) },
            onAddOrEditService = { svc ->
                viewModel.editingService.value = svc
                viewModel.showServiceDialog.value = true
            },
            onAddOrEditProfessional = { prof ->
                if (hasBusinessAccess) {
                    viewModel.editingProfessional.value = prof
                    viewModel.showProfessionalDialog.value = true
                } else {
                    viewModel.triggerBusinessUpgrade("Equipe e Profissionais")
                }
            },
            onOpenBusinessProfileEditor = {
                viewModel.showEditBusinessNameDialog.value = true
            },
            onOpenBookingLinkConfigurator = {
                if (hasBusinessAccess) {
                    viewModel.showBookingLinkSheet.value = true
                } else {
                    viewModel.triggerBusinessUpgrade("Agendamento por Link")
                }
            },
            onOpenBusinessUpgrade = { reason ->
                viewModel.triggerBusinessUpgrade(reason)
            },
            onDefer = { viewModel.deferOnboardingFromWizard() },
            onComplete = { viewModel.completeOnboardingWizard() }
        )
    }

    // Modal Sheets and Dialogs
    if (showQuickActions) {
        QuickActionsSheet(
            onDismiss = { viewModel.showQuickActions.value = false },
            onNewAppointment = {
                viewModel.editingAppointment.value = null
                viewModel.selectedAppointmentTime.value = null
                viewModel.showAppointmentDialog.value = true
            },
            onNewClient = {
                viewModel.editingClient.value = null
                viewModel.showClientDialog.value = true
            },
            onNewTransaction = {
                viewModel.editingTransaction.value = null
                viewModel.showTransactionDialog.value = true
            },
            onManageServices = {
                viewModel.showServicesListSheet.value = true
            },
            onBlockTime = {
                viewModel.showBlockDialog.value = true
            },
            onOpenInventory = {
                viewModel.showInventorySheet.value = true
            },
            onImportContact = {
                viewModel.editingClient.value = null
                viewModel.showClientDialog.value = true
            },
            onOpenNotifications = {
                viewModel.showNotificationSettingsDialog.value = true
            },
            onOpenPix = {
                viewModel.pixInitialPlan.value = "mensal"
                viewModel.showPixSheet.value = true
            },
            onOpenAdmin = if (isAdmin) { { viewModel.showAdminPanel.value = true } } else null,
            onlineBookingEnabled = settings.onlineBookingEnabled,
            pendingOnlineRequestsCount = pendingBookingRequests.size,
            onOpenBookingLink = {
                viewModel.showBookingLinkSheet.value = true
            },
            onOpenOnlineBookingRequests = {
                viewModel.showOnlineBookingRequestsSheet.value = true
            },
            hasBusinessAccess = hasBusinessAccess,
            onOpenTeam = {
                viewModel.showTeamSheet.value = true
            },
            onRequireBusinessUpgrade = { featureName ->
                viewModel.triggerBusinessUpgrade(featureName)
            }
        )
    }

    if (showAppointmentDialog) {
        AppointmentDialog(
            appointment = editingAppointment,
            clients = activeClients,
            services = services,
            defaultDate = agendaDate,
            defaultTime = selectedAppointmentTime ?: "14:00",
            onDismiss = {
                viewModel.showAppointmentDialog.value = false
                viewModel.selectedAppointmentTime.value = null
            },
            onSaveWithServices = { id, clientId, service, servicesJson, date, time, duration, value, notes, repeat, repeatFreq, repeatCount ->
                viewModel.saveAppointment(
                    id = id,
                    clientId = clientId,
                    service = service,
                    date = date,
                    time = time,
                    duration = duration,
                    value = value,
                    notes = notes,
                    repeat = repeat,
                    repeatFreqDays = repeatFreq,
                    repeatCount = repeatCount,
                    servicesJson = servicesJson
                )
            },
            onDelete = { id -> viewModel.deleteAppointment(id) },
            onQuickAddClient = {
                viewModel.editingClient.value = null
                viewModel.showClientDialog.value = true
            },
            onManageServices = {
                viewModel.showServicesListSheet.value = true
            },
            onCheckConflict = { d, t, dur, ignId ->
                viewModel.checkConflict(d, t, dur, ignId)
            },
            lookupClients = clients,
            appointments = appointments,
            isBusinessPlan = hasBusinessAccess,
            professionals = professionals,
            onCheckConflictWithProfessional = { d, t, dur, ignId, profId ->
                viewModel.checkConflict(d, t, dur, ignId, profId)
            },
            onSaveWithBusinessDetails = { id, clientId, service, servicesJson, date, time, duration, value, notes, repeat, repeatFreq, repeatCount, profId, profName, commPct ->
                viewModel.saveAppointment(
                    id = id,
                    clientId = clientId,
                    service = service,
                    date = date,
                    time = time,
                    duration = duration,
                    value = value,
                    notes = notes,
                    repeat = repeat,
                    repeatFreqDays = repeatFreq,
                    repeatCount = repeatCount,
                    servicesJson = servicesJson,
                    professionalId = profId,
                    professionalNameSnapshot = profName,
                    commissionPercent = commPct
                )
            },
            products = products,
            onSaveWithProductsAndBusinessDetails = { id, clientId, service, servicesJson, productsJson, date, time, duration, value, notes, repeat, repeatFreq, repeatCount, profId, profName, commPct ->
                viewModel.saveAppointment(
                    id = id,
                    clientId = clientId,
                    service = service,
                    date = date,
                    time = time,
                    duration = duration,
                    value = value,
                    notes = notes,
                    repeat = repeat,
                    repeatFreqDays = repeatFreq,
                    repeatCount = repeatCount,
                    servicesJson = servicesJson,
                    professionalId = profId,
                    professionalNameSnapshot = profName,
                    commissionPercent = commPct,
                    productsJson = productsJson
                )
            }
        )
    }

    selectedAppointmentDetail?.let { appt ->
        val liveAppt = appointments.find { it.id == appt.id } ?: appt
        val client = clients.find { it.id == liveAppt.clientId }
        AppointmentDetailSheet(
            appointment = liveAppt,
            allAppointments = appointments,
            client = client,
            products = products,
            businessName = settings.businessName,
            onDismiss = { viewModel.selectedAppointmentDetail.value = null },
            onEditAppointment = { item ->
                viewModel.selectedAppointmentDetail.value = null
                viewModel.selectedAppointmentTime.value = null
                viewModel.editingAppointment.value = item
                viewModel.showAppointmentDialog.value = true
            },
            onCancelAppointment = { id -> viewModel.cancelAppointment(id) },
            onFinishAppointment = { id -> viewModel.finishAppointment(id) },
            onCloseAccount = { id, method -> viewModel.closeAccount(id, method) },
            onRegisterPartialPayment = { id, amt, method -> viewModel.registerPartialPayment(id, amt, method) },
            onRegisterProductUse = { pId, qty -> viewModel.registerProductUse(pId, qty) },
            onViewClientProfile = { cl ->
                viewModel.selectedAppointmentDetail.value = null
                viewModel.selectedClientDetail.value = cl
            },
            onReopenAppointment = { id -> viewModel.reopenAppointment(id) },
            professionals = professionals,
            isBusinessPlan = hasBusinessAccess
        )
    }

    if (showClientDialog) {
        ClientDialog(
            client = editingClient,
            onDismiss = { viewModel.showClientDialog.value = false },
            onSave = { id, name, phone, type, notes, customSince, customLastVisit, birthday ->
                viewModel.saveClient(id, name, phone, type, notes, customSince, customLastVisit, birthday)
            },
            onDelete = { id -> viewModel.deleteClient(id) },
            onArchive = { id -> viewModel.archiveClient(id) },
            onRestore = { id -> viewModel.restoreClient(id) },
            onInspectDeletion = { id -> viewModel.getClientDeletionImpact(id) }
        )
    }

    selectedClientDetail?.let { cl ->
        val liveClient = clients.find { it.id == cl.id } ?: cl
        ClientDetailSheet(
            client = liveClient,
            appointments = appointments,
            transactions = transactions,
            onDismiss = { viewModel.selectedClientDetail.value = null },
            onEditClient = {
                viewModel.selectedClientDetail.value = null
                viewModel.editingClient.value = it
                viewModel.showClientDialog.value = true
            },
            onAppointmentClick = { appt ->
                viewModel.selectedClientDetail.value = null
                viewModel.selectedAppointmentDetail.value = appt
            },
            onArchiveClient = { id -> viewModel.archiveClient(id) },
            onRestoreClient = { id -> viewModel.restoreClient(id) },
            onInspectDeletion = { id -> viewModel.getClientDeletionImpact(id) },
            onPermanentDeleteClient = { id -> viewModel.deleteClient(id) }
        )
    }

    if (showTransactionDialog) {
        TransactionDialog(
            transaction = editingTransaction,
            clients = activeClients,
            onDismiss = { viewModel.showTransactionDialog.value = false },
            onSave = { id, type, desc, value, date, clientId, method ->
                viewModel.saveTransaction(id, type, desc, value, date, clientId, method)
            },
            onDelete = { id -> viewModel.deleteTransaction(id) },
            lookupClients = clients,
            appointments = appointments
        )
    }

    if (showServiceDialog) {
        ServiceDialog(
            service = editingService,
            onDismiss = { viewModel.showServiceDialog.value = false },
            onSave = { id, name, price, durationMinutes ->
                viewModel.saveService(id, name, price, durationMinutes)
            },
            onDelete = { id -> viewModel.deleteService(id) },
            onSaveWithDetails = { id, name, price, durationMinutes, description, category, photoBase64 ->
                viewModel.saveService(
                    id = id,
                    name = name,
                    price = price,
                    durationMinutes = durationMinutes,
                    description = description,
                    category = category,
                    photoBase64 = photoBase64
                )
            },
            onSaveFull = { id, name, price, durationMinutes, description, category, photoBase64, promoEnabled, promoPrice, advanceEnabled, advanceType, advanceValue ->
                viewModel.saveService(
                    id = id,
                    name = name,
                    price = price,
                    durationMinutes = durationMinutes,
                    description = description,
                    category = category,
                    photoBase64 = photoBase64,
                    promoEnabled = promoEnabled,
                    promoPrice = promoPrice,
                    advanceEnabled = advanceEnabled,
                    advanceType = advanceType,
                    advanceValue = advanceValue
                )
            }
        )
    }

    if (showServicesListSheet) {
        ServicesManagerSheet(
            services = services,
            onDismiss = { viewModel.showServicesListSheet.value = false },
            onAddNewService = {
                viewModel.editingService.value = null
                viewModel.showServiceDialog.value = true
            },
            onEditService = { item ->
                viewModel.editingService.value = item
                viewModel.showServiceDialog.value = true
            },
            onDeleteService = { id ->
                viewModel.deleteService(id)
            }
        )
    }

    if (showBlockDialog) {
        BlockDialog(
            initialDate = agendaDate,
            onDismiss = { viewModel.showBlockDialog.value = false },
            onSave = { date, start, end, reason -> viewModel.saveBlockedTime(date, start, end, reason) }
        )
    }

    if (showInventorySheet) {
        InventorySheet(
            products = products,
            onDismiss = { viewModel.showInventorySheet.value = false },
            onAddNewProduct = {
                viewModel.editingProduct.value = null
                viewModel.productDialogInitialForSale.value = false
                viewModel.showProductDialog.value = true
            },
            onEditProduct = { prod ->
                viewModel.editingProduct.value = prod
                viewModel.productDialogInitialForSale.value = prod.forSale
                viewModel.showProductDialog.value = true
            },
            clients = activeClients,
            onAddNewProductWithType = { forSale ->
                viewModel.editingProduct.value = null
                viewModel.productDialogInitialForSale.value = forSale
                viewModel.showProductDialog.value = true
            },
            onSellProducts = { items, clientId, method ->
                viewModel.sellProducts(items, clientId, method)
            }
        )
    }

    if (showProductDialog) {
        ProductDialog(
            product = editingProduct,
            onDismiss = {
                viewModel.showProductDialog.value = false
                viewModel.editingProduct.value = null
            },
            onSave = { id, name, qty, min, cost -> viewModel.saveProduct(id, name, qty, min, cost) },
            onDelete = { id -> viewModel.deleteProduct(id) },
            initialForSale = editingProduct?.forSale ?: productDialogInitialForSale,
            onSaveFull = { id, name, qty, min, cost, forSale, price, desc, category, photoBase64, showInBooking ->
                viewModel.saveProduct(
                    id = id,
                    name = name,
                    qty = qty,
                    minQty = min,
                    cost = cost,
                    forSale = forSale,
                    price = price,
                    description = desc,
                    category = category,
                    photoBase64 = photoBase64,
                    showInBooking = showInBooking
                )
            },
            onSaveWithPromoAndAdvance = { id, name, qty, min, cost, forSale, price, desc, category, photoBase64, showInBooking, promoEnabled, promoPrice, advanceEnabled, advanceType, advanceValue ->
                viewModel.saveProduct(
                    id = id,
                    name = name,
                    qty = qty,
                    minQty = min,
                    cost = cost,
                    forSale = forSale,
                    price = price,
                    description = desc,
                    category = category,
                    photoBase64 = photoBase64,
                    showInBooking = showInBooking,
                    promoEnabled = promoEnabled,
                    promoPrice = promoPrice,
                    advanceEnabled = advanceEnabled,
                    advanceType = advanceType,
                    advanceValue = advanceValue
                )
            }
        )
    }

    if (showNotificationSettingsDialog) {
        NotificationSettingsDialog(
            settings = settings,
            onDismiss = {
                viewModel.clearReminderTestFeedback()
                viewModel.showNotificationSettingsDialog.value = false
            },
            onSaveAllSettings = { enabled, mins, nCancelled, nBirthday, nArrived, nNewClient, nOnline, nUpcoming ->
                viewModel.updateNotificationCategories(
                    enabled = enabled,
                    minutesBefore = mins,
                    notifyCancelled = nCancelled,
                    notifyBirthday = nBirthday,
                    notifyArrived = nArrived,
                    notifyNewClient = nNewClient,
                    notifyOnlineBooking = nOnline,
                    notifyUpcoming = nUpcoming
                )
            },
            onTestCategoryNotification = { categoryName ->
                viewModel.triggerCategoryTest(categoryName)
            },
            testFeedbackMessage = reminderTestFeedback,
            onClearTestFeedback = { viewModel.clearReminderTestFeedback() }
        )
    }

    if (showEditBusinessNameDialog) {
        EditBusinessNameDialog(
            currentName = settings.businessName,
            currentSubtitle = settings.businessSubtitle,
            currentLogoBase64 = settings.businessLogoBase64,
            userId = currentUser?.uid,
            onDismiss = { viewModel.showEditBusinessNameDialog.value = false },
            onSave = { name, sub, logo -> viewModel.updateBusinessName(name, sub, logo) },
            currentPrimaryColorHex = settings.primaryColorHex,
            currentSecondaryColorHex = settings.secondaryColorHex,
            currentCoverPhotoBase64 = settings.coverPhotoBase64,
            currentAddress = settings.businessAddress,
            currentWhatsapp = settings.businessWhatsapp,
            currentInstagram = settings.businessInstagram,
            currentGalleryPhotosJson = settings.galleryPhotosJson,
            currentBackgroundColorHex = settings.backgroundColorHex,
            onSaveStorefront = { name, sub, logo, pColor, sColor, bgColor, cover, addr, wa, ig, gallery ->
                viewModel.updateBusinessName(
                    name = name,
                    subtitle = sub,
                    logoBase64 = logo,
                    primaryColorHex = pColor,
                    secondaryColorHex = sColor,
                    backgroundColorHex = bgColor,
                    coverPhotoBase64 = cover,
                    businessAddress = addr,
                    businessWhatsapp = wa,
                    businessInstagram = ig,
                    galleryPhotosJson = gallery
                )
            }
        )
    }

    if (showBackupDialog) {
        BackupDialog(
            onDismiss = { viewModel.showBackupDialog.value = false },
            onExportJson = { viewModel.exportBackupJson() },
            onRestoreJson = { json, replaceAll, onComplete ->
                viewModel.restoreBackupJson(json, replaceAll, onComplete)
            },
            onWipeData = { viewModel.wipeAllData() },
            onShowToast = { viewModel.showToast(it) },
            userEmail = currentUser?.email,
            isSyncing = isSyncing,
            syncError = syncError,
            subscription = currentSubscription,
            isAdmin = isAdmin,
            legacyOwnerlessSummary = legacyOwnerlessSummary,
            demoRecordsInspection = demoRecordsInspection,
            residualRecordsReview = residualRecordsReview,
            onClaimLegacyOwnerlessData = { viewModel.claimLegacyOwnerlessData() },
            onDiscardLegacyOwnerlessData = { viewModel.discardLegacyOwnerlessData() },
            onRemoveInspectedDemoRecords = { viewModel.removeInspectedDemoRecords() },
            onRemoveSelectedResidualRecords = { clientIds, serviceIds ->
                viewModel.removeSelectedResidualRecords(clientIds, serviceIds)
            },
            onOpenPixSheet = { viewModel.showPixSheet.value = true },
            onOpenAdminPanel = { viewModel.showAdminPanel.value = true },
            onSignOut = {
                viewModel.showBackupDialog.value = false
                viewModel.signOut()
            },
            onForceSync = {
                viewModel.forceSync()
                viewModel.showToast("Sincronização com Firebase Firestore iniciada!")
            },
            onExportJsonAsync = { viewModel.exportBackupJsonAsync() }
        )
    }

    if (showPixSheet) {
        PixSubscriptionSheet(
            subscription = currentSubscription,
            pixConfig = pixConfig,
            userEmail = currentUser?.email,
            isReportingPayment = isReportingPayment,
            onReportPayment = { viewModel.reportPixPayment() },
            onDismiss = { viewModel.showPixSheet.value = false },
            initialPlan = pixInitialPlan
        )
    }

    if (showServiceStatsSheet) {
        ServiceStatsSheet(
            appointments = appointments,
            onDismiss = { viewModel.showServiceStatsSheet.value = false }
        )
    }

    if (showBookingLinkSheet && hasBusinessAccess) {
        BookingLinkSheet(
            settings = settings,
            userUid = currentUser?.uid.orEmpty(),
            servicesCount = services.size,
            pendingRequestsCount = pendingBookingRequests.size,
            onDismiss = {
                viewModel.clearBookingPublishWarning()
                viewModel.showBookingLinkSheet.value = false
            },
            onOpenRequests = { viewModel.showOnlineBookingRequestsSheet.value = true },
            onSaveConfig = { enabled, slug, days, startH, endH, step, advance, maxDays, baseUrl, close ->
                viewModel.saveOnlineBookingConfig(
                    enabled = enabled,
                    slug = slug,
                    workingDays = days,
                    startHour = startH,
                    endHour = endH,
                    slotStepMinutes = step,
                    minAdvanceHours = advance,
                    maxDaysAhead = maxDays,
                    baseUrl = baseUrl,
                    closeSheetOnSuccess = close
                )
            },
            onRotateSlug = { viewModel.rotateBookingSlug() },
            onLinkShared = { viewModel.markBookingLinkShared() },
            onCustomizeStorefront = { viewModel.showEditBusinessNameDialog.value = true },
            onSaveConfigWithSchedule = { enabled, slug, days, startH, endH, dayHoursJson, step, advance, maxDays, baseUrl, close ->
                viewModel.saveOnlineBookingConfig(
                    enabled = enabled,
                    slug = slug,
                    workingDays = days,
                    startHour = startH,
                    endHour = endH,
                    slotStepMinutes = step,
                    minAdvanceHours = advance,
                    maxDaysAhead = maxDays,
                    baseUrl = baseUrl,
                    closeSheetOnSuccess = close,
                    dayHoursJson = dayHoursJson
                )
            },
            isSaving = isSavingBookingLink,
            publishWarning = bookingPublishWarning,
            onSaveConfigFull = { enabled, slug, days, startH, endH, dayHoursJson, step, advance, maxDays, baseUrl, autoConfirm, close ->
                viewModel.saveOnlineBookingConfig(
                    enabled = enabled,
                    slug = slug,
                    workingDays = days,
                    startHour = startH,
                    endHour = endH,
                    slotStepMinutes = step,
                    minAdvanceHours = advance,
                    maxDaysAhead = maxDays,
                    baseUrl = baseUrl,
                    closeSheetOnSuccess = close,
                    dayHoursJson = dayHoursJson,
                    autoConfirmOnlineBooking = autoConfirm
                )
            },
            onSaveConfigWithPix = { enabled, slug, days, startH, endH, dayHoursJson, step, advance, maxDays, baseUrl, autoConfirm, pixEnabled, pixMode, pixKeyType, pixKey, pixRecipientName, pixCity, close ->
                viewModel.saveOnlineBookingConfig(
                    enabled = enabled,
                    slug = slug,
                    workingDays = days,
                    startHour = startH,
                    endHour = endH,
                    slotStepMinutes = step,
                    minAdvanceHours = advance,
                    maxDaysAhead = maxDays,
                    baseUrl = baseUrl,
                    closeSheetOnSuccess = close,
                    dayHoursJson = dayHoursJson,
                    autoConfirmOnlineBooking = autoConfirm,
                    pixEnabled = pixEnabled,
                    pixMode = pixMode,
                    pixKeyType = pixKeyType,
                    pixKey = pixKey,
                    pixRecipientName = pixRecipientName,
                    pixCity = pixCity
                )
            },
            onSaveMercadoPagoToken = { token, onComplete ->
                viewModel.saveMercadoPagoAccessToken(token, onComplete)
            },
            onClearMercadoPagoToken = { onComplete ->
                viewModel.clearMercadoPagoAccessToken(onComplete)
            }
        )
    }

    if (showOnlineBookingRequestsSheet && hasBusinessAccess) {
        OnlineBookingRequestsSheet(
            requests = onlineBookingRequests,
            businessName = settings.businessName,
            onlineBookingEnabled = settings.onlineBookingEnabled,
            onDismiss = { viewModel.showOnlineBookingRequestsSheet.value = false },
            onOpenLinkSettings = { viewModel.showBookingLinkSheet.value = true },
            onCheckConflict = { date, time, dur, profId ->
                viewModel.checkConflict(date, time, dur, null, profId)
            },
            onApproveRequest = { reqId -> viewModel.approveBookingRequest(reqId) },
            onRejectRequest = { reqId, reason -> viewModel.rejectBookingRequest(reqId, reason) },
            autoConfirmEnabled = settings.autoConfirmOnlineBooking,
            professionals = professionals,
            onApproveRequestWithAdvance = { reqId, markAdvanceAsPaid ->
                viewModel.approveBookingRequest(reqId, markAdvanceAsPaid = markAdvanceAsPaid)
            }
        )
    }

    if (showTeamSheet && hasBusinessAccess) {
        EquipeSheet(
            professionals = professionals,
            onDismiss = { viewModel.showTeamSheet.value = false },
            onAddNewProfessional = {
                viewModel.editingProfessional.value = null
                viewModel.showProfessionalDialog.value = true
            },
            onEditProfessional = { prof ->
                viewModel.editingProfessional.value = prof
                viewModel.showProfessionalDialog.value = true
            }
        )
    }

    if (showProfessionalDialog && hasBusinessAccess) {
        ProfessionalDialog(
            professional = editingProfessional,
            onDismiss = {
                viewModel.showProfessionalDialog.value = false
                viewModel.editingProfessional.value = null
            },
            onSave = { id, name, specialty, phone, colorHex, commissionPercent, active, availableOnline ->
                viewModel.saveProfessional(
                    id = id,
                    name = name,
                    specialty = specialty,
                    phone = phone,
                    colorHex = colorHex,
                    commissionPercent = commissionPercent,
                    active = active,
                    availableOnline = availableOnline
                )
            },
            onDelete = { id -> viewModel.deleteProfessional(id) },
            onSaveWithEmail = { id, name, specialty, phone, email, colorHex, commissionPercent, active, availableOnline ->
                viewModel.saveProfessional(
                    id = id,
                    name = name,
                    specialty = specialty,
                    phone = phone,
                    colorHex = colorHex,
                    commissionPercent = commissionPercent,
                    active = active,
                    availableOnline = availableOnline,
                    email = email
                )
            },
            onSaveFull = { id, name, specialty, phone, email, colorHex, commissionPercent, active, availableOnline, photoBase64 ->
                viewModel.saveProfessional(
                    id = id,
                    name = name,
                    specialty = specialty,
                    phone = phone,
                    colorHex = colorHex,
                    commissionPercent = commissionPercent,
                    active = active,
                    availableOnline = availableOnline,
                    email = email,
                    photoBase64 = photoBase64
                )
            }
        )
    }

    showBusinessUpgradeReason?.let { featureName ->
        AlertDialog(
            onDismissRequest = { viewModel.showBusinessUpgradeReason.value = null },
            containerColor = Color.White,
            modifier = Modifier.testTag("business_upgrade_dialog"),
            title = {
                Text(
                    text = "Recurso do Plano Business",
                    fontWeight = FontWeight.Bold,
                    color = com.example.ui.theme.TextPrimary
                )
            },
            text = {
                Text(
                    text = "$featureName faz parte do Plano Business, que inclui Agendamento por Link público, Equipe com múltiplos profissionais e controle de Comissões.\n\nContas no plano Individual mantêm todas as funções atuais normalmente.",
                    fontSize = 13.5.sp,
                    color = com.example.ui.theme.TextSoft
                )
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.openBusinessPixSheet() },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1D4ED8)),
                    modifier = Modifier.testTag("upgrade_to_business_button")
                ) {
                    Text("Conhecer plano Business", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { viewModel.showBusinessUpgradeReason.value = null },
                    modifier = Modifier.testTag("dismiss_business_upgrade_button")
                ) {
                    Text("Agora não", color = com.example.ui.theme.TextSoft)
                }
            }
        )
    }

    if (showHelpCenterSheet && !showOnboardingWizard && !shouldShowWelcomeScreen) {
        HelpCenterSheet(
            hasBusinessAccess = hasBusinessAccess,
            checklistState = dashboardChecklistState,
            onDismiss = { viewModel.showHelpCenterSheet.value = false },
            onStartTour = { viewModel.startInteractiveTour(fromHelpCenter = true) },
            onOpenOnboardingWizard = {
                viewModel.showHelpCenterSheet.value = false
                viewModel.openOnboardingWizard(OnboardingStepId.SERVICES)
            },
            onOpenBusinessUpgrade = { featureName ->
                viewModel.showHelpCenterSheet.value = false
                viewModel.triggerBusinessUpgrade(featureName)
            },
            isBusinessTrial = currentSubscription?.isBusinessTrialActive() == true,
            trialDaysRemaining = if (currentSubscription?.isTrialActive() == true) {
                currentSubscription?.remainingTrialDays()
            } else {
                null
            }
        )
    }

    if (isTourActive && !showOnboardingWizard && !shouldShowWelcomeScreen) {
        ProductTourOverlay(
            steps = tourSteps,
            currentStepIndex = tourStepIndex,
            tourTargetRegistry = tourTargetRegistry,
            onNext = { viewModel.nextTourStep() },
            onPrevious = { viewModel.previousTourStep() },
            onSkip = { viewModel.skipInteractiveTour() },
            onComplete = { viewModel.completeInteractiveTour() }
        )
    }
}
