package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.AgendamentoApp
import com.example.data.model.Appointment
import com.example.data.model.AppointmentProductEntry
import com.example.data.model.AppSettings
import com.example.data.model.BlockedTime
import com.example.data.model.Client
import com.example.data.model.OnlineBookingRequest
import com.example.data.model.PixConfig
import com.example.data.model.Product
import com.example.data.model.Professional
import com.example.data.model.ServiceItem
import com.example.data.model.StaffWorkspaceLink
import com.example.data.model.Transaction
import com.example.data.model.UserSubscription
import com.example.notifications.NotificationHelper
import com.example.ui.onboarding.DashboardChecklistEngine
import com.example.ui.onboarding.DashboardChecklistState
import com.example.ui.onboarding.OnboardingStepId
import com.example.ui.onboarding.ProductTourEngine
import com.example.ui.onboarding.TourStepSpec
import com.example.ui.screens.StaffTab
import com.example.util.BookingLinkUtils
import com.example.util.DateUtils
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import com.example.data.repository.ClientDeletionImpact
import com.example.data.repository.DemoRecordsInspection
import com.example.data.repository.LegacyOwnerlessSummary
import com.example.data.repository.ResidualRecordsReview
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

enum class AppTab {
    HOME,
    AGENDA,
    FINANCEIRO,
    CLIENTES
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as AgendamentoApp
    private val repository = app.repository
    private val syncManager = app.syncManager
    private val subscriptionRepository = app.subscriptionRepository
    private val staffWorkspaceRepository = app.staffWorkspaceRepository
    private val auth: FirebaseAuth? = app.firebaseAuth

    private val _currentUser = MutableStateFlow<FirebaseUser?>(auth?.currentUser)
    val currentUser: StateFlow<FirebaseUser?> = _currentUser.asStateFlow()

    @Volatile
    private var lastObservedUid: String? = auth?.currentUser?.uid

    val currentSubscription: StateFlow<UserSubscription?> = subscriptionRepository.currentSubscription
    val pixConfig: StateFlow<PixConfig> = subscriptionRepository.pixConfig
    val allSubscriptions: StateFlow<List<UserSubscription>> = subscriptionRepository.allSubscriptions

    val staffWorkspaces: StateFlow<List<StaffWorkspaceLink>> = staffWorkspaceRepository.staffWorkspaces
    val activeStaffWorkspace: StateFlow<StaffWorkspaceLink?> = staffWorkspaceRepository.activeWorkspace
    val staffAppointments: StateFlow<List<Appointment>> = staffWorkspaceRepository.staffAppointments
    val staffBlockedTimes: StateFlow<List<BlockedTime>> = staffWorkspaceRepository.staffBlockedTimes
    val staffSettings: StateFlow<AppSettings?> = staffWorkspaceRepository.staffSettings
    val staffProfessional: StateFlow<Professional?> = staffWorkspaceRepository.staffProfessional
    val isStaffSyncing: StateFlow<Boolean> = staffWorkspaceRepository.isSyncing
    val staffWorkspaceError: StateFlow<String?> = staffWorkspaceRepository.workspaceError

    private val _staffTab = MutableStateFlow(StaffTab.AGENDA)
    val staffTab: StateFlow<StaffTab> = _staffTab.asStateFlow()

    private val _staffAgendaDate = MutableStateFlow(LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE))
    val staffAgendaDate: StateFlow<String> = _staffAgendaDate.asStateFlow()

    private val _staffCommissionsPeriod = MutableStateFlow("month")
    val staffCommissionsPeriod: StateFlow<String> = _staffCommissionsPeriod.asStateFlow()

    val selectedStaffAppointmentDetail = MutableStateFlow<Appointment?>(null)

    val isAdmin: StateFlow<Boolean> = _currentUser.map { user ->
        user?.email?.lowercase() == "becca2julia@gmail.com"
    }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val hasBusinessAccess: StateFlow<Boolean> = combine(currentSubscription, isAdmin) { sub, admin ->
        sub?.hasBusinessAccess(admin) ?: admin
    }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val showPixSheet = MutableStateFlow(false)
    val pixInitialPlan = MutableStateFlow("mensal")
    val showBusinessUpgradeReason = MutableStateFlow<String?>(null)
    val showAdminPanel = MutableStateFlow(false)
    val isReportingPayment = MutableStateFlow(false)
    val isSavingBookingLink = MutableStateFlow(false)

    private val _initialOwnerSyncSettled = MutableStateFlow(false)
    val initialOwnerSyncSettled: StateFlow<Boolean> = _initialOwnerSyncSettled.asStateFlow()

    val showOnboardingWizard = MutableStateFlow(false)
    private val _onboardingWizardStepIndex = MutableStateFlow(0)
    val onboardingWizardStepIndex: StateFlow<Int> = _onboardingWizardStepIndex.asStateFlow()

    val showHelpCenterSheet = MutableStateFlow(false)
    val isTourActive = MutableStateFlow(false)
    private val _tourStepIndex = MutableStateFlow(0)
    val tourStepIndex: StateFlow<Int> = _tourStepIndex.asStateFlow()

    private var initialSyncFallbackJob: Job? = null

    private val _legacyOwnerlessSummary = MutableStateFlow(LegacyOwnerlessSummary())
    val legacyOwnerlessSummary: StateFlow<LegacyOwnerlessSummary> = _legacyOwnerlessSummary.asStateFlow()

    private val _demoRecordsInspection = MutableStateFlow(DemoRecordsInspection())
    val demoRecordsInspection: StateFlow<DemoRecordsInspection> = _demoRecordsInspection.asStateFlow()

    private val _residualRecordsReview = MutableStateFlow(ResidualRecordsReview())
    val residualRecordsReview: StateFlow<ResidualRecordsReview> = _residualRecordsReview.asStateFlow()

    private val authListener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        handleAuthStateUpdate(firebaseAuth.currentUser)
    }

    init {
        auth?.addAuthStateListener(authListener)
        handleAuthStateUpdate(auth?.currentUser)
        safeLaunch(fallbackMessage = null) {
            clients.collect { clientList ->
                if (_currentUser.value != null) {
                    refreshDataAudit()
                    if (clientList.isNotEmpty()) {
                        checkAndNotifyBirthdays(clientList)
                    }
                }
            }
        }
        safeLaunch(fallbackMessage = null) {
            services.collect {
                if (_currentUser.value != null) {
                    refreshDataAudit()
                }
            }
        }
        safeLaunch(fallbackMessage = null) {
            syncManager.lastSyncTime.collect { ts ->
                if (ts > 0L && _currentUser.value != null) {
                    _initialOwnerSyncSettled.value = true
                    refreshDataAudit()
                }
            }
        }
        safeLaunch(fallbackMessage = null) {
            syncManager.syncError.collect { err ->
                if (!err.isNullOrBlank() && _currentUser.value != null) {
                    _initialOwnerSyncSettled.value = true
                }
            }
        }
        safeLaunch(fallbackMessage = null) {
            syncManager.lastPublishOutcome.collect { outcome ->
                if (_currentUser.value != null) {
                    _bookingPublishWarning.value = outcome?.warningMessage
                }
            }
        }
        safeLaunch(fallbackMessage = null) {
            appointments.collect {
                val activeUid = _currentUser.value?.uid
                if (!activeUid.isNullOrBlank()) {
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        NotificationHelper.syncRemindersForUser(getApplication(), app.database.appDao(), activeUid)
                    }
                }
            }
        }
        safeLaunch(fallbackMessage = null) {
            combine(_currentUser, currentSubscription, isAdmin) { user, sub, admin ->
                Triple(user, sub, admin)
            }.collect { (user, sub, admin) ->
                if (user != null && (admin || sub != null)) {
                    syncManager.setBusinessPlanAccess(
                        user.uid,
                        sub?.hasBusinessAccess(admin) ?: admin
                    )
                }
            }
        }
        safeLaunch(fallbackMessage = null) {
            staffWorkspaceError.collect { err ->
                if (!err.isNullOrBlank()) {
                    showToast(err)
                }
            }
        }
        safeLaunch(fallbackMessage = null) {
            val hasOwnDataFlow = combine(clients, appointments, services) { c, a, s ->
                c.isNotEmpty() || a.isNotEmpty() || s.isNotEmpty()
            }
            combine(
                _currentUser,
                staffWorkspaces,
                hasOwnDataFlow,
                currentSubscription,
                syncManager.lastSyncTime
            ) { user, links, hasOwnData, sub, lastSync ->
                arrayOf(user, links, hasOwnData, sub, lastSync)
            }.collect { tuple ->
                val user = tuple[0] as FirebaseUser?
                @Suppress("UNCHECKED_CAST")
                val links = tuple[1] as List<StaffWorkspaceLink>
                val hasOwnData = tuple[2] as Boolean
                val sub = tuple[3] as UserSubscription?
                val lastSync = tuple[4] as Long

                if (user == null || links.isEmpty() || activeStaffWorkspace.value != null) {
                    return@collect
                }
                val pref = getStaffWorkspacePref(user.uid)
                if (pref == "PERSONAL") return@collect

                val savedMatch = if (!pref.isNullOrBlank()) {
                    links.find { it.docId == pref }
                } else null

                if (savedMatch != null) {
                    staffWorkspaceRepository.enterWorkspace(savedMatch)
                } else if (
                    pref == null &&
                    links.size == 1 &&
                    lastSync > 0L &&
                    !hasOwnData &&
                    sub?.isActive() != true &&
                    !isAdmin.value
                ) {
                    enterStaffWorkspace(links.first())
                }
            }
        }
    }

    private fun safeLaunch(
        fallbackMessage: String? = "Não foi possível concluir a operação. Tente novamente.",
        block: suspend CoroutineScope.() -> Unit
    ): Job {
        return viewModelScope.launch {
            try {
                block()
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                android.util.Log.e("MainViewModel", "Erro em operação assíncrona", t)
                if (!fallbackMessage.isNullOrBlank()) {
                    _toastEvents.tryEmit(fallbackMessage)
                }
            }
        }
    }

    private fun handleAuthStateUpdate(user: FirebaseUser?) {
        val previousUid = lastObservedUid
        val newUid = user?.uid
        val uidChanged = previousUid != newUid
        lastObservedUid = newUid

        if (uidChanged) {
            if (!previousUid.isNullOrBlank()) {
                viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO + NonCancellable) {
                    NotificationHelper.cancelAllRemindersForUser(getApplication(), app.database.appDao(), previousUid)
                }
            }
            resetSessionUiState()
        }

        if (user != null) {
            if (uidChanged) {
                _initialOwnerSyncSettled.value = false
                initialSyncFallbackJob?.cancel()
                initialSyncFallbackJob = viewModelScope.launch {
                    kotlinx.coroutines.delay(2500L)
                    if (_currentUser.value?.uid == user.uid) {
                        _initialOwnerSyncSettled.value = true
                    }
                }
            }
            repository.setActiveUser(user.uid)
            syncManager.startSync(user.uid)
            _currentUser.value = user
            subscriptionRepository.startListeningToUserSubscription(user.uid, user.email, user.displayName)
            staffWorkspaceRepository.startListeningToStaffInvites(user.email)
            if (user.email?.lowercase() == "becca2julia@gmail.com") {
                subscriptionRepository.startListeningToAllSubscriptions()
            } else {
                subscriptionRepository.stopListeningToAllSubscriptions()
            }
            refreshDataAudit()
            viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                repository.recalculateAllClientsDerivedFields()
                NotificationHelper.syncRemindersForUser(getApplication(), app.database.appDao(), user.uid)
            }
        } else {
            initialSyncFallbackJob?.cancel()
            initialSyncFallbackJob = null
            _initialOwnerSyncSettled.value = false
            _currentUser.value = null
            syncManager.stopSync()
            repository.setActiveUser(null)
            subscriptionRepository.stopListeningToUserSubscription()
            subscriptionRepository.stopListeningToAllSubscriptions()
            staffWorkspaceRepository.stopAll()
            _legacyOwnerlessSummary.value = LegacyOwnerlessSummary()
            _demoRecordsInspection.value = DemoRecordsInspection()
            _residualRecordsReview.value = ResidualRecordsReview()
        }
    }

    private fun resetSessionUiState() {
        _currentTab.value = AppTab.HOME
        _homePeriod.value = "month"
        _agendaDate.value = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        _clientSearchQuery.value = ""
        _clientFilter.value = "all"
        _finFilter.value = "todos"

        showQuickActions.value = false
        editingAppointment.value = null
        selectedAppointmentTime.value = null
        showAppointmentDialog.value = false
        selectedAppointmentDetail.value = null

        editingClient.value = null
        showClientDialog.value = false
        selectedClientDetail.value = null

        editingTransaction.value = null
        showTransactionDialog.value = false

        editingService.value = null
        showServiceDialog.value = false
        showServicesListSheet.value = false

        showBlockDialog.value = false

        showInventorySheet.value = false
        editingProduct.value = null
        productDialogInitialForSale.value = false
        showProductDialog.value = false

        showNotificationSettingsDialog.value = false
        _reminderTestFeedback.value = null
        showEditBusinessNameDialog.value = false
        showBackupDialog.value = false
        showServiceStatsSheet.value = false
        showPixSheet.value = false
        pixInitialPlan.value = "mensal"
        showBusinessUpgradeReason.value = null
        showAdminPanel.value = false
        isReportingPayment.value = false
        showBookingLinkSheet.value = false
        showOnlineBookingRequestsSheet.value = false
        showTeamSheet.value = false
        editingProfessional.value = null
        showProfessionalDialog.value = false
        _selectedAgendaProfessionalId.value = null
        showOnboardingWizard.value = false
        _onboardingWizardStepIndex.value = 0
        showHelpCenterSheet.value = false
        isTourActive.value = false
        _tourStepIndex.value = 0
        _staffTab.value = StaffTab.AGENDA
        _staffAgendaDate.value = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        _staffCommissionsPeriod.value = "month"
        selectedStaffAppointmentDetail.value = null
    }

    private fun getStaffWorkspacePref(uid: String): String? {
        if (uid.isBlank()) return null
        val prefs = getApplication<Application>().getSharedPreferences("staff_workspace_prefs_$uid", android.content.Context.MODE_PRIVATE)
        return prefs.getString("preferred_workspace_doc_id", null)
    }

    private fun setStaffWorkspacePref(uid: String?, value: String?) {
        val cleanUid = uid?.takeIf { it.isNotBlank() } ?: return
        val prefs = getApplication<Application>().getSharedPreferences("staff_workspace_prefs_$cleanUid", android.content.Context.MODE_PRIVATE)
        prefs.edit().apply {
            if (value == null) remove("preferred_workspace_doc_id") else putString("preferred_workspace_doc_id", value)
        }.apply()
    }

    fun enterStaffWorkspace(link: StaffWorkspaceLink) {
        setStaffWorkspacePref(_currentUser.value?.uid, link.docId)
        _staffTab.value = StaffTab.AGENDA
        selectedStaffAppointmentDetail.value = null
        staffWorkspaceRepository.enterWorkspace(link)
    }

    fun exitStaffWorkspaceToPersonal() {
        setStaffWorkspacePref(_currentUser.value?.uid, "PERSONAL")
        selectedStaffAppointmentDetail.value = null
        staffWorkspaceRepository.exitWorkspace(null)
    }

    fun setStaffTab(tab: StaffTab) {
        _staffTab.value = tab
    }

    fun setStaffAgendaDate(date: String) {
        _staffAgendaDate.value = date
    }

    fun shiftStaffAgendaDate(days: Long) {
        try {
            val current = LocalDate.parse(_staffAgendaDate.value, DateTimeFormatter.ISO_LOCAL_DATE)
            _staffAgendaDate.value = current.plusDays(days).format(DateTimeFormatter.ISO_LOCAL_DATE)
        } catch (_: Exception) {
            _staffAgendaDate.value = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        }
    }

    fun setStaffCommissionsPeriod(period: String) {
        _staffCommissionsPeriod.value = period
    }

    fun signOut() {
        val previousUid = _currentUser.value?.uid ?: lastObservedUid
        syncManager.stopSync()
        repository.setActiveUser(null)
        subscriptionRepository.stopListeningToUserSubscription()
        subscriptionRepository.stopListeningToAllSubscriptions()
        staffWorkspaceRepository.stopAll()
        lastObservedUid = null
        resetSessionUiState()
        _currentUser.value = null

        viewModelScope.launch {
            withContext(NonCancellable) {
                if (!previousUid.isNullOrBlank()) {
                    withContext(kotlinx.coroutines.Dispatchers.IO) {
                        NotificationHelper.cancelAllRemindersForUser(getApplication(), app.database.appDao(), previousUid)
                    }
                }
                try {
                    CredentialManager.create(getApplication()).clearCredentialState(ClearCredentialStateRequest())
                } catch (_: Throwable) {
                    // ignore if no saved credential state exists
                }
                try {
                    auth?.signOut()
                } catch (_: Throwable) {
                    // ignore
                }
            }
        }
    }

    fun onAuthChanged() {
        handleAuthStateUpdate(auth?.currentUser)
    }

    fun refreshDataAudit() {
        val uid = _currentUser.value?.uid ?: return
        safeLaunch(fallbackMessage = null) {
            _legacyOwnerlessSummary.value = repository.inspectLegacyOwnerlessData()
            if (_currentUser.value?.uid == uid) {
                _demoRecordsInspection.value = repository.inspectExistingDemoRecords()
                _residualRecordsReview.value = repository.inspectResidualRecordsReview()
            }
        }
    }

    fun claimLegacyOwnerlessData() {
        safeLaunch {
            val ok = repository.claimLegacyOwnerlessDataToActiveUser()
            refreshDataAudit()
            if (ok) {
                showToast("Registros antigos importados para esta conta!")
            }
        }
    }

    fun discardLegacyOwnerlessData() {
        safeLaunch {
            repository.discardLegacyOwnerlessData()
            refreshDataAudit()
            showToast("Registros locais antigos descartados deste aparelho.")
        }
    }

    fun removeInspectedDemoRecords() {
        safeLaunch {
            val removed = repository.removeInspectedDemoRecords()
            refreshDataAudit()
            showToast("Registros antigos separados e removidos ($removed).")
        }
    }

    fun removeSelectedResidualRecords(clientIds: Set<String>, serviceIds: Set<String>) {
        safeLaunch {
            val removed = repository.removeSelectedResidualRecords(clientIds, serviceIds)
            refreshDataAudit()
            if (removed > 0) {
                showToast("$removed registro(s) removido(s) da conta e da nuvem.")
            }
        }
    }

    fun reportPixPayment() {
        val user = _currentUser.value ?: return
        safeLaunch {
            isReportingPayment.value = true
            try {
                val ok = subscriptionRepository.reportPixPayment(user.uid)
                if (ok) {
                    showToast("Pagamento informado! Envie o comprovante no WhatsApp para liberação imediata.")
                } else {
                    showToast("Não foi possível registrar o aviso. Envie o comprovante no WhatsApp.")
                }
            } finally {
                isReportingPayment.value = false
            }
        }
    }

    fun refreshSubscription() {
        val user = _currentUser.value ?: return
        subscriptionRepository.startListeningToUserSubscription(user.uid, user.email, user.displayName)
    }

    fun adminUpdateSubscription(userId: String, status: String, validUntil: Long, planType: String, notes: String) {
        safeLaunch {
            val ok = subscriptionRepository.updateSubscriptionStatus(userId, status, validUntil, planType, notes)
            if (ok) {
                showToast("Status da assinatura atualizado com sucesso!")
            } else {
                showToast("Erro ao atualizar status da assinatura.")
            }
        }
    }

    fun adminGrantPlanAccess(
        userId: String,
        tier: String,
        isTrial: Boolean,
        days: Int,
        isLifetime: Boolean,
        notes: String
    ) {
        safeLaunch {
            val ok = subscriptionRepository.grantPlanAccess(userId, tier, isTrial, days, isLifetime, notes)
            if (ok) {
                val label = when {
                    isTrial && tier == "business" -> "Teste Business ($days dias)"
                    isTrial -> "Teste Individual ($days dias)"
                    tier == "business" && isLifetime -> "Business Vitalício"
                    isLifetime -> "Individual Vitalício"
                    tier == "business" -> "Business ($days dias)"
                    else -> "Individual ($days dias)"
                }
                showToast("$label definido com sucesso!")
            } else {
                showToast("Erro ao atualizar plano do assinante.")
            }
        }
    }

    fun adminSuspendSubscription(userId: String, notes: String) {
        safeLaunch {
            val ok = subscriptionRepository.suspendSubscription(userId, notes)
            if (ok) {
                showToast("Acesso suspenso com segurança. Os dados do cliente foram preservados.")
            } else {
                showToast("Erro ao suspender acesso.")
            }
        }
    }

    fun adminUpdateSubscriptionNotes(userId: String, notes: String) {
        safeLaunch {
            val ok = subscriptionRepository.updateSubscriptionNotes(userId, notes)
            if (ok) {
                showToast("Observação salva com sucesso!")
            } else {
                showToast("Erro ao salvar observação.")
            }
        }
    }

    fun adminDeleteSubscriptionRecord(userId: String) {
        safeLaunch {
            val ok = subscriptionRepository.deleteSubscriptionRecord(userId)
            if (ok) {
                showToast("Registro de assinatura removido da lista.")
            } else {
                showToast("Erro ao remover registro de assinatura.")
            }
        }
    }

    fun adminExtendTrial(userId: String, extraDays: Int) {
        safeLaunch {
            val ok = subscriptionRepository.extendTrial(userId, extraDays)
            if (ok) {
                showToast("Teste de $extraDays dias liberado a partir de hoje!")
            } else {
                showToast("Erro ao liberar teste.")
            }
        }
    }

    fun adminSavePixConfig(config: PixConfig) {
        safeLaunch {
            val ok = subscriptionRepository.savePixConfig(config)
            if (ok) {
                showToast("Configurações do Pix salvas com sucesso!")
            } else {
                showToast("Erro ao salvar configurações do Pix.")
            }
        }
    }

    val isSyncing: StateFlow<Boolean> = syncManager.isSyncing
    val syncError: StateFlow<String?> = syncManager.syncError
    val lastSyncTime: StateFlow<Long> = syncManager.lastSyncTime

    fun onAppResumed() {
        syncManager.refreshSync()
        _currentUser.value?.email?.let { staffWorkspaceRepository.startListeningToStaffInvites(it) }
    }

    fun forceSync() {
        syncManager.refreshSync()
        _currentUser.value?.email?.let { staffWorkspaceRepository.startListeningToStaffInvites(it) }
    }

    override fun onCleared() {
        super.onCleared()
        auth?.removeAuthStateListener(authListener)
    }

    // Data streams from repository
    val clients: StateFlow<List<Client>> = repository.clients.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    val activeClients: StateFlow<List<Client>> = repository.activeClients.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    val archivedClients: StateFlow<List<Client>> = repository.archivedClients.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    val appointments: StateFlow<List<Appointment>> = repository.appointments.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    val transactions: StateFlow<List<Transaction>> = repository.transactions.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    val services: StateFlow<List<ServiceItem>> = repository.services.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    val blockedTimes: StateFlow<List<BlockedTime>> = repository.blockedTimes.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    val products: StateFlow<List<Product>> = repository.products.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    val settings: StateFlow<AppSettings> = repository.settings
        .map { it ?: AppSettings() }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000),
            AppSettings()
        )

    val onlineBookingRequests: StateFlow<List<OnlineBookingRequest>> = repository.onlineBookingRequests
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000),
            emptyList()
        )

    val pendingBookingRequests: StateFlow<List<OnlineBookingRequest>> = repository.pendingBookingRequests
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000),
            emptyList()
        )

    val professionals: StateFlow<List<Professional>> = repository.professionals
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000),
            emptyList()
        )

    val onboardingSteps: StateFlow<List<OnboardingStepId>> = hasBusinessAccess.map { business ->
        OnboardingStepId.stepsForPlan(business)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, OnboardingStepId.stepsForPlan(false))

    val dashboardChecklistState: StateFlow<DashboardChecklistState> = combine(
        settings,
        services,
        professionals,
        onlineBookingRequests,
        hasBusinessAccess
    ) { currentSettings, currentServices, currentProfessionals, requests, business ->
        DashboardChecklistEngine.compute(
            settings = currentSettings,
            services = currentServices,
            professionals = currentProfessionals,
            onlineBookingRequests = requests,
            hasBusinessAccess = business
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, DashboardChecklistState())

    val tourSteps: StateFlow<List<TourStepSpec>> = combine(
        hasBusinessAccess,
        dashboardChecklistState
    ) { business, checklist ->
        ProductTourEngine.stepsForPlan(
            hasBusinessAccess = business,
            isChecklistVisible = !checklist.dismissed
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        ProductTourEngine.stepsForPlan(hasBusinessAccess = false, isChecklistVisible = true)
    )

    val shouldShowWelcomeScreen: StateFlow<Boolean> = combine(
        _currentUser,
        activeStaffWorkspace,
        staffWorkspaces,
        currentSubscription,
        isAdmin,
        _initialOwnerSyncSettled,
        settings,
        combine(clients, appointments, services) { c, a, s ->
            c.isNotEmpty() || a.isNotEmpty() || s.isNotEmpty()
        }
    ) { values ->
        val user = values[0] as FirebaseUser?
        val activeStaff = values[1] as StaffWorkspaceLink?
        @Suppress("UNCHECKED_CAST")
        val staffLinks = values[2] as List<StaffWorkspaceLink>
        val sub = values[3] as UserSubscription?
        val admin = values[4] as Boolean
        val syncSettled = values[5] as Boolean
        val currentSettings = values[6] as AppSettings
        val hasOwnData = values[7] as Boolean

        if (user == null || activeStaff != null) return@combine false
        val accessAllowed = sub?.isAccessAllowed(admin) ?: admin
        if (!accessAllowed) return@combine false
        if (!syncSettled) return@combine false

        val pref = getStaffWorkspacePref(user.uid)
        val shouldWaitForStaffAutoEntry =
            staffLinks.isNotEmpty() &&
            pref == null &&
            !hasOwnData &&
            sub?.isActive() != true &&
            !admin

        !shouldWaitForStaffAutoEntry && !currentSettings.onboardingWelcomeSeen
    }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    // UI State
    private val _currentTab = MutableStateFlow(AppTab.HOME)
    val currentTab: StateFlow<AppTab> = _currentTab.asStateFlow()

    private val _homePeriod = MutableStateFlow("month") // "month", "week", "all"
    val homePeriod: StateFlow<String> = _homePeriod.asStateFlow()

    private val _agendaDate = MutableStateFlow(LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE))
    val agendaDate: StateFlow<String> = _agendaDate.asStateFlow()

    private val _clientSearchQuery = MutableStateFlow("")
    val clientSearchQuery: StateFlow<String> = _clientSearchQuery.asStateFlow()

    private val _clientFilter = MutableStateFlow("all") // "all", "top", "novo", "recorrente"
    val clientFilter: StateFlow<String> = _clientFilter.asStateFlow()

    private val _finFilter = MutableStateFlow("todos") // "todos", "entrada", "saida"
    val finFilter: StateFlow<String> = _finFilter.asStateFlow()

    // Modals / Dialogs visibility & selection
    val showQuickActions = MutableStateFlow(false)
    val editingAppointment = MutableStateFlow<Appointment?>(null)
    val selectedAppointmentTime = MutableStateFlow<String?>(null)
    val showAppointmentDialog = MutableStateFlow(false)
    val selectedAppointmentDetail = MutableStateFlow<Appointment?>(null)

    val editingClient = MutableStateFlow<Client?>(null)
    val showClientDialog = MutableStateFlow(false)
    val selectedClientDetail = MutableStateFlow<Client?>(null)

    val editingTransaction = MutableStateFlow<Transaction?>(null)
    val showTransactionDialog = MutableStateFlow(false)

    val editingService = MutableStateFlow<ServiceItem?>(null)
    val showServiceDialog = MutableStateFlow(false)
    val showServicesListSheet = MutableStateFlow(false)

    val showBlockDialog = MutableStateFlow(false)

    val showInventorySheet = MutableStateFlow(false)
    val editingProduct = MutableStateFlow<Product?>(null)
    val productDialogInitialForSale = MutableStateFlow(false)
    val showProductDialog = MutableStateFlow(false)

    val showNotificationSettingsDialog = MutableStateFlow(false)
    private val _reminderTestFeedback = MutableStateFlow<String?>(null)
    val reminderTestFeedback: StateFlow<String?> = _reminderTestFeedback.asStateFlow()

    fun clearReminderTestFeedback() {
        _reminderTestFeedback.value = null
    }

    val showEditBusinessNameDialog = MutableStateFlow(false)
    val showBackupDialog = MutableStateFlow(false)
    val showServiceStatsSheet = MutableStateFlow(false)
    val showBookingLinkSheet = MutableStateFlow(false)
    private val _bookingPublishWarning = MutableStateFlow<String?>(null)
    val bookingPublishWarning: StateFlow<String?> = _bookingPublishWarning.asStateFlow()

    fun clearBookingPublishWarning() {
        _bookingPublishWarning.value = null
    }
    val showOnlineBookingRequestsSheet = MutableStateFlow(false)
    val showTeamSheet = MutableStateFlow(false)
    val editingProfessional = MutableStateFlow<Professional?>(null)
    val showProfessionalDialog = MutableStateFlow(false)

    private val _selectedAgendaProfessionalId = MutableStateFlow<String?>(null)
    val selectedAgendaProfessionalId: StateFlow<String?> = _selectedAgendaProfessionalId.asStateFlow()

    fun setAgendaProfessionalFilter(profId: String?) {
        _selectedAgendaProfessionalId.value = profId?.takeIf { it.isNotBlank() }
    }

    fun triggerBusinessUpgrade(featureName: String) {
        showBusinessUpgradeReason.value = featureName
    }

    fun openBusinessPixSheet() {
        showBusinessUpgradeReason.value = null
        pixInitialPlan.value = "business_mensal"
        showPixSheet.value = true
    }

    // Onboarding Inteligente, Checklist e Tour Interativo
    fun startOnboardingFromWelcome() {
        val steps = OnboardingStepId.stepsForPlan(hasBusinessAccess.value)
        val initialStep = 0.coerceIn(0, (steps.size - 1).coerceAtLeast(0))
        _onboardingWizardStepIndex.value = initialStep
        showOnboardingWizard.value = true
        safeLaunch(fallbackMessage = null) {
            repository.markWelcomeSeen(AppSettings.ONBOARDING_IN_PROGRESS, initialStep)
        }
    }

    fun deferOnboardingFromWelcome() {
        showOnboardingWizard.value = false
        safeLaunch(fallbackMessage = null) {
            repository.markWelcomeSeen(AppSettings.ONBOARDING_DEFERRED, 0)
        }
    }

    fun openOnboardingWizard(targetStepId: OnboardingStepId? = null) {
        val steps = OnboardingStepId.stepsForPlan(hasBusinessAccess.value)
        val requestedIdx = if (targetStepId != null) {
            steps.indexOf(targetStepId).takeIf { it >= 0 } ?: 0
        } else {
            settings.value.onboardingStep.coerceIn(0, (steps.size - 1).coerceAtLeast(0))
        }
        _onboardingWizardStepIndex.value = requestedIdx
        showOnboardingWizard.value = true
        safeLaunch(fallbackMessage = null) {
            val nextStatus = if (settings.value.onboardingStatus == AppSettings.ONBOARDING_COMPLETED) {
                AppSettings.ONBOARDING_COMPLETED
            } else {
                AppSettings.ONBOARDING_IN_PROGRESS
            }
            repository.updateOnboardingProgress(nextStatus, requestedIdx)
        }
    }

    fun setOnboardingWizardStep(stepIndex: Int) {
        val steps = OnboardingStepId.stepsForPlan(hasBusinessAccess.value)
        val clamped = stepIndex.coerceIn(0, (steps.size - 1).coerceAtLeast(0))
        _onboardingWizardStepIndex.value = clamped
        safeLaunch(fallbackMessage = null) {
            val nextStatus = if (settings.value.onboardingStatus == AppSettings.ONBOARDING_COMPLETED) {
                AppSettings.ONBOARDING_COMPLETED
            } else {
                AppSettings.ONBOARDING_IN_PROGRESS
            }
            repository.updateOnboardingProgress(nextStatus, clamped)
        }
    }

    fun deferOnboardingFromWizard() {
        val step = _onboardingWizardStepIndex.value
        showOnboardingWizard.value = false
        safeLaunch(fallbackMessage = null) {
            repository.updateOnboardingProgress(AppSettings.ONBOARDING_DEFERRED, step)
        }
    }

    fun completeOnboardingWizard() {
        val steps = OnboardingStepId.stepsForPlan(hasBusinessAccess.value)
        val lastIdx = (steps.size - 1).coerceAtLeast(0)
        val shouldAutoStartTour = settings.value.tourStatus == AppSettings.TOUR_NOT_STARTED
        showOnboardingWizard.value = false
        _onboardingWizardStepIndex.value = lastIdx
        safeLaunch(fallbackMessage = null) {
            repository.updateOnboardingProgress(AppSettings.ONBOARDING_COMPLETED, lastIdx)
        }
        if (shouldAutoStartTour) {
            startInteractiveTour(fromHelpCenter = false)
        }
    }

    fun markBookingLinkShared() {
        safeLaunch(fallbackMessage = null) {
            repository.markBookingLinkShared()
        }
    }

    fun setChecklistDismissed(dismissed: Boolean) {
        safeLaunch(fallbackMessage = null) {
            repository.setChecklistDismissed(dismissed)
        }
    }

    fun openHelpCenter() {
        showHelpCenterSheet.value = true
    }

    fun startInteractiveTour(fromHelpCenter: Boolean = false) {
        showHelpCenterSheet.value = false
        val steps = tourSteps.value
        if (steps.isEmpty()) return
        _tourStepIndex.value = 0
        isTourActive.value = true
        _currentTab.value = steps.first().requiredTab
        safeLaunch(fallbackMessage = null) {
            repository.updateTourProgress(AppSettings.TOUR_IN_PROGRESS, 0)
        }
    }

    fun nextTourStep() {
        val steps = tourSteps.value
        if (steps.isEmpty()) {
            completeInteractiveTour()
            return
        }
        val next = _tourStepIndex.value + 1
        if (next >= steps.size) {
            completeInteractiveTour()
        } else {
            _tourStepIndex.value = next
            _currentTab.value = steps[next].requiredTab
            safeLaunch(fallbackMessage = null) {
                repository.updateTourProgress(AppSettings.TOUR_IN_PROGRESS, next)
            }
        }
    }

    fun previousTourStep() {
        val steps = tourSteps.value
        if (steps.isEmpty()) return
        val prev = (_tourStepIndex.value - 1).coerceAtLeast(0)
        _tourStepIndex.value = prev
        _currentTab.value = steps[prev].requiredTab
        safeLaunch(fallbackMessage = null) {
            repository.updateTourProgress(AppSettings.TOUR_IN_PROGRESS, prev)
        }
    }

    fun skipInteractiveTour() {
        val idx = _tourStepIndex.value
        isTourActive.value = false
        _currentTab.value = AppTab.HOME
        safeLaunch(fallbackMessage = null) {
            repository.updateTourProgress(AppSettings.TOUR_SKIPPED, idx)
        }
    }

    fun completeInteractiveTour() {
        val steps = tourSteps.value
        val lastIdx = (steps.size - 1).coerceAtLeast(0)
        isTourActive.value = false
        _tourStepIndex.value = lastIdx
        _currentTab.value = AppTab.HOME
        safeLaunch(fallbackMessage = null) {
            repository.updateTourProgress(AppSettings.TOUR_COMPLETED, lastIdx)
        }
        showToast("Guia concluído! Use o ícone de Ajuda no topo quando quiser rever.")
    }

    // Toast/Snackbar notifications
    private val _toastEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val toastEvents: SharedFlow<String> = _toastEvents.asSharedFlow()

    fun showToast(message: String) {
        if (!_toastEvents.tryEmit(message)) {
            viewModelScope.launch {
                _toastEvents.emit(message)
            }
        }
    }

    fun selectTab(tab: AppTab) {
        _currentTab.value = tab
    }

    fun setHomePeriod(period: String) {
        _homePeriod.value = period
    }

    fun setAgendaDate(date: String) {
        _agendaDate.value = date
    }

    fun shiftAgendaDate(days: Long) {
        try {
            val current = LocalDate.parse(_agendaDate.value, DateTimeFormatter.ISO_LOCAL_DATE)
            val updated = current.plusDays(days)
            _agendaDate.value = updated.format(DateTimeFormatter.ISO_LOCAL_DATE)
        } catch (e: Exception) {
            _agendaDate.value = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        }
    }

    fun setClientSearchQuery(q: String) {
        _clientSearchQuery.value = q
    }

    fun setClientFilter(filter: String) {
        _clientFilter.value = filter
    }

    fun setFinFilter(filter: String) {
        _finFilter.value = filter
    }

    private suspend fun checkAndNotifyBirthdays(clientList: List<Client>) {
        val uid = _currentUser.value?.uid ?: return
        val currentSettings = repository.getSettingsSync()
        if (!currentSettings.notificationsEnabled || !currentSettings.notifyClientBirthday) return
        val today = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        val prefs = getApplication<Application>().getSharedPreferences("birthday_prefs_$uid", android.content.Context.MODE_PRIVATE)
        for (client in clientList) {
            if (client.archived) continue
            if (DateUtils.isBirthdayToday(client.birthday)) {
                val prefKey = "bday_sent_${client.id}_$today"
                if (!prefs.getBoolean(prefKey, false)) {
                    NotificationHelper.showBirthdayNotification(getApplication(), client, targetUserUid = uid)
                    prefs.edit().putBoolean(prefKey, true).apply()
                }
            }
        }
    }

    // Client operations
    fun saveClient(
        id: String?,
        name: String,
        phone: String,
        type: String,
        notes: String,
        customSince: String?,
        customLastVisit: String?,
        birthday: String?
    ) {
        if (name.isBlank()) {
            showToast("Digite o nome do cliente")
            return
        }
        safeLaunch {
            val existing = if (id != null) clients.value.find { it.id == id } else null
            val now = System.currentTimeMillis()
            val client = Client(
                id = id ?: UUID.randomUUID().toString(),
                name = name.trim(),
                phone = phone.trim(),
                type = type,
                notes = notes.trim(),
                customSince = customSince?.ifBlank { null },
                customLastVisit = customLastVisit?.ifBlank { null },
                birthday = birthday?.ifBlank { null },
                createdAt = existing?.createdAt ?: now,
                archived = existing?.archived ?: false,
                archivedAt = existing?.archivedAt,
                updatedAt = now
            )
            repository.insertClient(client)
            showClientDialog.value = false
            editingClient.value = null
            showToast("Cliente salvo!")

            val currentSettings = repository.getSettingsSync()
            val uid = _currentUser.value?.uid
            if (uid != null && !client.archived && DateUtils.isBirthdayToday(client.birthday) && currentSettings.notificationsEnabled && currentSettings.notifyClientBirthday) {
                val today = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
                val prefs = getApplication<Application>().getSharedPreferences("birthday_prefs_$uid", android.content.Context.MODE_PRIVATE)
                val prefKey = "bday_sent_${client.id}_$today"
                if (!prefs.getBoolean(prefKey, false)) {
                    NotificationHelper.showBirthdayNotification(getApplication(), client, targetUserUid = uid)
                    prefs.edit().putBoolean(prefKey, true).apply()
                }
            }
        }
    }

    fun archiveClient(id: String) {
        safeLaunch {
            val archived = repository.archiveClient(id)
            showClientDialog.value = false
            editingClient.value = null
            selectedClientDetail.value = null
            if (archived) {
                showToast("Cliente arquivado! Agendamentos e histórico preservados.")
            }
        }
    }

    fun restoreClient(id: String) {
        safeLaunch {
            val restored = repository.restoreClient(id)
            showClientDialog.value = false
            editingClient.value = null
            selectedClientDetail.value = null
            if (restored) {
                showToast("Cliente restaurado para a lista ativa!")
            }
        }
    }

    suspend fun getClientDeletionImpact(clientId: String): ClientDeletionImpact {
        return repository.getClientDeletionImpact(clientId)
    }

    fun deleteClient(id: String) {
        safeLaunch {
            repository.deleteClient(id)
            showClientDialog.value = false
            editingClient.value = null
            selectedClientDetail.value = null
            showToast("Cliente excluído definitivamente")
        }
    }

    fun openNewClientWithContact(name: String, phone: String) {
        editingClient.value = Client(name = name, phone = phone)
        showClientDialog.value = true
        showToast("Contato importado da agenda!")
    }


    // Appointment conflict checks
    private fun parseMinutes(timeStr: String): Int {
        val parts = timeStr.trim().split(":").mapNotNull { it.trim().toIntOrNull() }
        if (parts.isEmpty()) return 0
        val h = parts[0].coerceIn(0, 23)
        val m = (parts.getOrNull(1) ?: 0).coerceIn(0, 59)
        return h * 60 + m
    }

    private fun rangesOverlap(startA: Int, endA: Int, startB: Int, endB: Int): Boolean {
        return startA < endB && startB < endA
    }

    fun checkConflict(
        date: String,
        time: String,
        duration: Int,
        ignoreId: String? = null,
        professionalId: String? = null
    ): String? {
        val start = parseMinutes(time)
        val end = start + duration
        val targetProfId = professionalId?.trim()?.takeIf { it.isNotEmpty() }

        // Check blocked times (studio-wide)
        val blockedList = blockedTimes.value.filter { it.date == date }
        for (b in blockedList) {
            val bStart = parseMinutes(b.start)
            val bEnd = parseMinutes(b.end)
            if (rangesOverlap(start, end, bStart, bEnd)) {
                return "Esse horário conflita com o bloqueio: ${b.reason} (${b.start} - ${b.end})"
            }
        }

        // Check other appointments
        val dayAppts = appointments.value.filter {
            it.date == date && it.status != "cancelado" && it.id != ignoreId
        }
        for (a in dayAppts) {
            val existingProfId = a.professionalId?.trim()?.takeIf { it.isNotEmpty() }
            val sameLane = targetProfId == null || existingProfId == null || existingProfId == targetProfId
            if (!sameLane) continue

            val aStart = parseMinutes(a.time)
            val aEnd = aStart + a.duration
            if (rangesOverlap(start, end, aStart, aEnd)) {
                val client = clients.value.find { it.id == a.clientId }?.name
                    ?: a.clientNameSnapshot.ifBlank { "Outro cliente" }
                val profSuffix = a.professionalNameSnapshot.takeIf { it.isNotBlank() }?.let { " com $it" }.orEmpty()
                val endStr = String.format(Locale.US, "%02d:%02d", (aEnd / 60) % 24, aEnd % 60)
                return "Já existe agendamento de $client$profSuffix às ${a.time} (${a.time} às $endStr)"
            }
        }
        return null
    }

    // Appointment operations
    fun saveAppointment(
        id: String?,
        clientId: String,
        service: String,
        date: String,
        time: String,
        duration: Int,
        value: Double,
        notes: String,
        repeat: Boolean = false,
        repeatFreqDays: Int = 7,
        repeatCount: Int = 5,
        servicesJson: String = "",
        professionalId: String? = null,
        professionalNameSnapshot: String = "",
        commissionPercent: Double? = null,
        productsJson: String? = null
    ): Boolean {
        if (clientId.isBlank()) {
            showToast("Selecione um cliente")
            return false
        }
        val targetClient = clients.value.find { it.id == clientId }
        if (id == null && targetClient?.archived == true) {
            showToast("Cliente arquivado. Restaure o cliente antes de criar um novo agendamento.")
            return false
        }
        if (service.isBlank()) {
            showToast("Informe o serviço")
            return false
        }
        if (date.isBlank() || time.isBlank()) {
            showToast("Informe data e horário")
            return false
        }

        val parsedDate = try {
            LocalDate.parse(date, DateTimeFormatter.ISO_LOCAL_DATE)
        } catch (_: Exception) {
            showToast("Data inválida")
            return false
        }

        val effectiveProfessionalId = professionalId?.trim()?.takeIf { it.isNotEmpty() }
        val resolvedProfessionalName = if (effectiveProfessionalId != null) {
            professionalNameSnapshot.trim().ifBlank {
                professionals.value.find { it.id == effectiveProfessionalId }?.name.orEmpty()
            }
        } else ""
        val sanitizedCommissionPercent = if (effectiveProfessionalId != null || commissionPercent != null) {
            commissionPercent?.takeIf { it.isFinite() }?.coerceIn(0.0, 100.0)
        } else null

        val conflict = checkConflict(date, time, duration, id, effectiveProfessionalId)
        if (conflict != null) {
            showToast(conflict)
            return false
        }

        val existingSnapshot = if (id != null) appointments.value.find { it.id == id } else null
        val requestedProductsJson = productsJson ?: existingSnapshot?.productsJson.orEmpty()
        val requestedProducts = Appointment.decodeProducts(requestedProductsJson)
        if (requestedProducts.isNotEmpty()) {
            val oldDeducted = if (existingSnapshot != null && existingSnapshot.stockDeducted && !existingSnapshot.status.equals(Appointment.STATUS_CANCELLED, ignoreCase = true)) {
                existingSnapshot.resolvedProducts()
                    .filter { it.productId.isNotBlank() && it.qty > 0 }
                    .groupBy { it.productId }
                    .mapValues { (_, items) -> items.sumOf { it.qty } }
            } else {
                emptyMap()
            }
            val groupedRequested = requestedProducts
                .filter { it.productId.isNotBlank() && it.qty > 0 }
                .groupBy { it.productId }
                .mapValues { (_, items) -> items.sumOf { it.qty } }
            for ((pid, reqQty) in groupedRequested) {
                val catalog = products.value.find { it.id == pid }
                val available = (catalog?.qty ?: 0) + (oldDeducted[pid] ?: 0)
                if (catalog == null || reqQty > available) {
                    showToast("Estoque insuficiente para ${catalog?.name ?: "o produto selecionado"} (disponível: $available).")
                    return false
                }
            }
        }

        val safeDuration = duration.coerceAtLeast(5)
        val safeValue = if (value.isFinite()) value.coerceAtLeast(0.0) else 0.0

        safeLaunch {
            val existing = if (id != null) appointments.value.find { it.id == id } else null
            val resolvedServicesJson = servicesJson.ifBlank {
                if (existing != null && existing.service == service.trim()) existing.servicesJson else ""
            }
            val resolvedProductsJson = productsJson ?: existing?.productsJson.orEmpty()
            val resolvedProducts = Appointment.decodeProducts(resolvedProductsJson)
            val resolvedProductsTotal = resolvedProducts.sumOf { it.lineTotal }
            val appt = Appointment(
                id = id ?: UUID.randomUUID().toString(),
                clientId = clientId,
                service = service.trim(),
                date = date,
                time = time,
                duration = safeDuration,
                value = safeValue,
                paidValue = existing?.paidValue ?: 0.0,
                status = if (existing?.status == "cancelado") "agendado" else (existing?.status ?: "agendado"),
                paymentStatus = existing?.paymentStatus ?: "pendente",
                notes = notes.trim(),
                transId = existing?.transId,
                paidAt = existing?.paidAt,
                recurringFrom = existing?.recurringFrom,
                createdAt = existing?.createdAt ?: System.currentTimeMillis(),
                servicesJson = resolvedServicesJson,
                professionalId = effectiveProfessionalId,
                professionalNameSnapshot = resolvedProfessionalName,
                commissionPercent = sanitizedCommissionPercent,
                productsJson = Appointment.encodeProducts(resolvedProducts),
                productsTotal = resolvedProductsTotal,
                stockDeducted = existing?.stockDeducted ?: false
            )

            val savedAppt = if (resolvedProducts.isNotEmpty() || (existing?.resolvedProducts()?.isNotEmpty() == true)) {
                val res = repository.saveAppointmentWithProducts(appt)
                if (res.isFailure) {
                    showToast(res.exceptionOrNull()?.message ?: "Estoque insuficiente para salvar os produtos.")
                    return@safeLaunch
                }
                res.getOrThrow()
            } else {
                repository.insertAppointment(appt)
                appt
            }

            // Schedule or cancel notification for this appointment
            val activeUid = _currentUser.value?.uid
            val currentSettings = repository.getSettingsSync()
            if (currentSettings.notificationsEnabled && currentSettings.notifyUpcomingReminder) {
                val client = clients.value.find { it.id == clientId }
                NotificationHelper.scheduleAppointmentReminder(
                    context = getApplication(),
                    appointment = savedAppt,
                    clientName = client?.name?.takeIf { it.isNotBlank() } ?: savedAppt.clientNameSnapshot.ifBlank { "Cliente" },
                    clientPhone = client?.phone ?: "",
                    minutesBefore = currentSettings.reminderMinutesBefore,
                    userId = activeUid
                )
            } else {
                NotificationHelper.cancelAppointmentReminder(getApplication(), savedAppt.id, activeUid)
            }

            // Recurrence (applies services only, without multiplying one-off retail products)
            if (repeat && id == null) {
                val safeFreqDays = repeatFreqDays.coerceIn(1, 365)
                val safeRepeatCount = repeatCount.coerceIn(1, 52)
                val recurringList = mutableListOf<Appointment>()
                var currentDate = parsedDate
                val recurringServicesValue = savedAppt.servicesOnlyValue()
                for (i in 1..safeRepeatCount) {
                    currentDate = currentDate.plusDays(safeFreqDays.toLong())
                    val dStr = currentDate.format(DateTimeFormatter.ISO_LOCAL_DATE)
                    if (checkConflict(dStr, time, safeDuration, null, effectiveProfessionalId) == null) {
                        val recAppt = Appointment(
                            clientId = clientId,
                            service = service.trim(),
                            date = dStr,
                            time = time,
                            duration = safeDuration,
                            value = recurringServicesValue,
                            paidValue = 0.0,
                            status = "agendado",
                            paymentStatus = "pendente",
                            notes = notes.trim(),
                            recurringFrom = savedAppt.id,
                            servicesJson = resolvedServicesJson,
                            professionalId = effectiveProfessionalId,
                            professionalNameSnapshot = resolvedProfessionalName,
                            commissionPercent = sanitizedCommissionPercent
                        )
                        recurringList.add(recAppt)

                        if (currentSettings.notificationsEnabled && currentSettings.notifyUpcomingReminder) {
                            val client = clients.value.find { it.id == clientId }
                            NotificationHelper.scheduleAppointmentReminder(
                                context = getApplication(),
                                appointment = recAppt,
                                clientName = client?.name?.takeIf { it.isNotBlank() } ?: recAppt.clientNameSnapshot.ifBlank { "Cliente" },
                                clientPhone = client?.phone ?: "",
                                minutesBefore = currentSettings.reminderMinutesBefore,
                                userId = activeUid
                            )
                        }
                    }
                }
                if (recurringList.isNotEmpty()) {
                    repository.insertAppointments(recurringList)
                }
            }

            showAppointmentDialog.value = false
            editingAppointment.value = null
            selectedAppointmentTime.value = null
            _agendaDate.value = date
            showToast(if (repeat) "Agendamento e repetições salvos!" else "Agendamento salvo!")
        }
        return true
    }

    fun deleteAppointment(id: String) {
        safeLaunch {
            NotificationHelper.cancelAppointmentReminder(getApplication(), id, _currentUser.value?.uid)
            repository.deleteAppointment(id)
            showAppointmentDialog.value = false
            selectedAppointmentDetail.value = null
            showToast("Agendamento removido")
        }
    }

    fun cancelAppointment(id: String) {
        safeLaunch {
            NotificationHelper.cancelAppointmentReminder(getApplication(), id, _currentUser.value?.uid)
            repository.cancelAppointment(id)
            selectedAppointmentDetail.value = null
            showToast("Agendamento cancelado")
        }
    }

    fun finishAppointment(id: String) {
        safeLaunch {
            val a = appointments.value.find { it.id == id } ?: return@safeLaunch
            NotificationHelper.cancelAppointmentReminder(getApplication(), id, _currentUser.value?.uid)
            val updated = a.copy(status = Appointment.STATUS_COMPLETED)
            repository.updateAppointment(updated)
            selectedAppointmentDetail.value = updated
            showToast("Atendimento finalizado!")
        }
    }

    fun reopenAppointment(id: String) {
        safeLaunch {
            val a = appointments.value.find { it.id == id } ?: return@safeLaunch
            val updated = a.copy(status = Appointment.STATUS_SCHEDULED)
            repository.updateAppointment(updated)
            val activeUid = _currentUser.value?.uid
            val currentSettings = repository.getSettingsSync()
            if (currentSettings.notificationsEnabled && currentSettings.notifyUpcomingReminder) {
                val client = clients.value.find { it.id == updated.clientId }
                NotificationHelper.scheduleAppointmentReminder(
                    context = getApplication(),
                    appointment = updated,
                    clientName = client?.name?.takeIf { it.isNotBlank() } ?: updated.clientNameSnapshot.ifBlank { "Cliente" },
                    clientPhone = client?.phone ?: "",
                    minutesBefore = currentSettings.reminderMinutesBefore,
                    userId = activeUid
                )
            }
            selectedAppointmentDetail.value = updated
            showToast("Atendimento reaberto como agendado")
        }
    }

    @Volatile
    private var isProcessingPayment = false

    fun closeAccount(
        appointmentId: String,
        paymentMethod: String = "Pix"
    ) {
        if (isProcessingPayment) return
        isProcessingPayment = true
        safeLaunch {
            try {
                val a = appointments.value.find { it.id == appointmentId } ?: return@safeLaunch
                val sameDayAppts = appointments.value.filter {
                    it.clientId == a.clientId && it.date == a.date && it.status != "cancelado"
                }
                val total = sameDayAppts.sumOf { it.value }
                val alreadyPaid = sameDayAppts.sumOf { it.paidValue }
                val due = (total - alreadyPaid).coerceAtLeast(0.0)

                if (due <= 0.009) {
                    showToast("Esta conta já está totalmente paga")
                    return@safeLaunch
                }

                for (item in sameDayAppts) {
                    if (item.resolvedProducts().isNotEmpty() && !item.stockDeducted) {
                        val stockRes = repository.ensureAppointmentStockDeducted(item.id)
                        if (stockRes.isFailure) {
                            showToast(stockRes.exceptionOrNull()?.message ?: "Estoque insuficiente para concluir a conta.")
                            return@safeLaunch
                        }
                    }
                }

                val today = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
                val paidNow = System.currentTimeMillis()
                val trans = Transaction(
                    type = "entrada",
                    desc = "Conta fechada — ${a.service}",
                    value = due,
                    date = today,
                    clientId = a.clientId,
                    paymentMethod = paymentMethod,
                    appointmentId = a.id,
                    auto = true
                )
                repository.insertTransaction(trans)

                val activeUid = _currentUser.value?.uid
                sameDayAppts.forEach { item ->
                    NotificationHelper.cancelAppointmentReminder(getApplication(), item.id, activeUid)
                    repository.updateAppointment(
                        item.copy(
                            paidValue = item.value,
                            paymentStatus = "pago",
                            status = "concluido",
                            transId = trans.id,
                            paidAt = paidNow,
                            stockDeducted = item.stockDeducted || item.resolvedProducts().isNotEmpty()
                        )
                    )
                }

                selectedAppointmentDetail.value = a.copy(
                    paidValue = a.value,
                    paymentStatus = "pago",
                    status = "concluido",
                    transId = trans.id,
                    paidAt = paidNow,
                    stockDeducted = a.stockDeducted || a.resolvedProducts().isNotEmpty()
                )
                showToast("Conta fechada e lançada no financeiro!")
            } finally {
                isProcessingPayment = false
            }
        }
    }

    fun registerPartialPayment(
        appointmentId: String,
        amount: Double,
        paymentMethod: String = "Pix"
    ) {
        if (isProcessingPayment) return
        if (!amount.isFinite() || amount <= 0.0) {
            showToast("Valor inválido")
            return
        }
        isProcessingPayment = true
        safeLaunch {
            try {
                val a = appointments.value.find { it.id == appointmentId } ?: return@safeLaunch
                val due = (a.value - a.paidValue).coerceAtLeast(0.0)
                if (amount > due + 0.01) {
                    showToast("Valor inválido")
                    return@safeLaunch
                }

                if (a.resolvedProducts().isNotEmpty() && !a.stockDeducted) {
                    val stockRes = repository.ensureAppointmentStockDeducted(a.id)
                    if (stockRes.isFailure) {
                        showToast(stockRes.exceptionOrNull()?.message ?: "Estoque insuficiente para os produtos do atendimento.")
                        return@safeLaunch
                    }
                }

                val appliedAmount = amount.coerceAtMost(due)
                val today = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
                val trans = Transaction(
                    type = "entrada",
                    desc = "Pagamento parcial — ${a.service}",
                    value = appliedAmount,
                    date = today,
                    clientId = a.clientId,
                    paymentMethod = paymentMethod,
                    appointmentId = a.id,
                    auto = true
                )
                repository.insertTransaction(trans)

                val newPaidValue = (a.paidValue + appliedAmount).coerceAtMost(a.value)
                val newPaymentStatus = if (newPaidValue >= a.value - 0.01) "pago" else "parcial"
                val newStatus = if (newPaymentStatus == "pago") "concluido" else a.status

                if (newStatus == Appointment.STATUS_COMPLETED) {
                    NotificationHelper.cancelAppointmentReminder(getApplication(), a.id, _currentUser.value?.uid)
                }

                val updated = a.copy(
                    paidValue = newPaidValue,
                    paymentStatus = newPaymentStatus,
                    status = newStatus,
                    paidAt = if (newPaymentStatus == "pago") System.currentTimeMillis() else a.paidAt,
                    stockDeducted = a.stockDeducted || a.resolvedProducts().isNotEmpty()
                )
                repository.updateAppointment(updated)
                selectedAppointmentDetail.value = updated
                showToast(if (newPaymentStatus == "pago") "Conta quitada!" else "Pagamento parcial registrado!")
            } finally {
                isProcessingPayment = false
            }
        }
    }

    fun registerProductUse(productId: String, quantity: Int) {
        safeLaunch {
            val p = products.value.find { it.id == productId } ?: return@safeLaunch
            if (quantity <= 0 || quantity > p.qty) {
                showToast("Quantidade indisponível no estoque")
                return@safeLaunch
            }
            repository.updateProduct(p.copy(qty = p.qty - quantity))
            showToast("$quantity unidade(s) de ${p.name} baixadas do estoque!")
        }
    }

    // Transactions
    fun saveTransaction(
        id: String?,
        type: String,
        desc: String,
        value: Double,
        date: String,
        clientId: String?,
        paymentMethod: String?
    ) {
        if (desc.isBlank() || !value.isFinite() || value <= 0.0) {
            showToast("Preencha descrição e valor válido")
            return
        }
        safeLaunch {
            val trans = Transaction(
                id = id ?: UUID.randomUUID().toString(),
                type = type,
                desc = desc.trim(),
                value = value,
                date = date.ifBlank { LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE) },
                clientId = clientId?.ifBlank { null },
                paymentMethod = paymentMethod?.ifBlank { null }
            )
            repository.insertTransaction(trans)
            showTransactionDialog.value = false
            editingTransaction.value = null
            showToast("Lançamento salvo!")
        }
    }

    fun deleteTransaction(id: String) {
        safeLaunch {
            repository.deleteTransaction(id)
            showTransactionDialog.value = false
            showToast("Lançamento removido")
        }
    }

    // Services
    fun saveService(
        id: String?,
        name: String,
        price: Double,
        durationMinutes: Int = 30,
        description: String = "",
        category: String = "",
        photoBase64: String = "",
        promoEnabled: Boolean = false,
        promoPrice: Double = 0.0,
        advanceEnabled: Boolean = false,
        advanceType: String = ServiceItem.ADVANCE_TYPE_FIXED,
        advanceValue: Double = 0.0
    ) {
        if (name.isBlank()) {
            showToast("Digite o nome do serviço")
            return
        }
        val safePrice = if (price.isFinite()) price.coerceAtLeast(0.0) else 0.0
        val safePromoPrice = if (promoPrice.isFinite()) promoPrice.coerceAtLeast(0.0) else 0.0
        if (promoEnabled && (safePromoPrice <= 0.0 || safePromoPrice >= safePrice)) {
            showToast("O preço promocional deve ser menor que o valor normal")
            return
        }
        val safeAdvanceType = if (advanceType.equals(ServiceItem.ADVANCE_TYPE_PERCENT, ignoreCase = true)) {
            ServiceItem.ADVANCE_TYPE_PERCENT
        } else {
            ServiceItem.ADVANCE_TYPE_FIXED
        }
        val effectivePrice = if (promoEnabled) safePromoPrice else safePrice
        val safeAdvanceValue = if (advanceValue.isFinite()) advanceValue.coerceAtLeast(0.0) else 0.0
        if (advanceEnabled) {
            if (safeAdvanceType == ServiceItem.ADVANCE_TYPE_PERCENT) {
                if (safeAdvanceValue <= 0.0 || safeAdvanceValue > 100.0) {
                    showToast("Informe uma porcentagem de sinal entre 1% e 100%")
                    return
                }
            } else {
                if (safeAdvanceValue <= 0.0 || (effectivePrice > 0.0 && safeAdvanceValue > effectivePrice)) {
                    showToast("O valor do sinal deve ser maior que zero e até o preço do serviço")
                    return
                }
            }
        }
        val safeDuration = durationMinutes.coerceIn(5, 720)
        safeLaunch {
            val resolvedDesc = description.trim().take(240)
            val resolvedCat = category.trim().take(40)
            val resolvedPhoto = photoBase64.ifBlank { "" }
            val item = ServiceItem(
                id = id ?: UUID.randomUUID().toString(),
                name = name.trim(),
                price = safePrice,
                durationMinutes = safeDuration,
                description = resolvedDesc,
                category = resolvedCat,
                photoBase64 = resolvedPhoto,
                promoEnabled = promoEnabled,
                promoPrice = if (promoEnabled) safePromoPrice else 0.0,
                advanceEnabled = advanceEnabled,
                advanceType = safeAdvanceType,
                advanceValue = if (advanceEnabled) safeAdvanceValue else 0.0
            )
            repository.insertService(item)
            showServiceDialog.value = false
            editingService.value = null
            showToast("Serviço salvo!")
        }
    }

    fun deleteService(id: String) {
        safeLaunch {
            repository.deleteService(id)
            showServiceDialog.value = false
            showToast("Serviço removido")
        }
    }

    // Blocked Times
    fun saveBlockedTime(date: String, start: String, end: String, reason: String) {
        if (date.isBlank() || start.isBlank() || end.isBlank()) {
            showToast("Preencha data e horários")
            return
        }
        if (parseMinutes(end) <= parseMinutes(start)) {
            showToast("O horário final deve ser após o inicial")
            return
        }
        safeLaunch {
            val blocked = BlockedTime(
                date = date,
                startTime = start,
                endTime = end,
                reason = reason.trim().ifBlank { "Horário bloqueado" }
            )
            repository.insertBlockedTime(blocked)
            showBlockDialog.value = false
            _agendaDate.value = date
            showToast("Horário bloqueado!")
        }
    }

    fun deleteBlockedTime(id: String) {
        safeLaunch {
            repository.deleteBlockedTime(id)
            showToast("Bloqueio removido")
        }
    }

    // Products
    fun saveProduct(id: String?, name: String, qty: Int, minQty: Int, cost: Double) {
        val existing = if (id != null) products.value.find { it.id == id } else null
        saveProduct(
            id = id,
            name = name,
            qty = qty,
            minQty = minQty,
            cost = cost,
            forSale = existing?.forSale ?: false,
            price = existing?.price ?: 0.0,
            description = existing?.description.orEmpty(),
            category = existing?.category.orEmpty(),
            photoBase64 = existing?.photoBase64.orEmpty(),
            showInBooking = existing?.showInBooking ?: true,
            promoEnabled = existing?.promoEnabled ?: false,
            promoPrice = existing?.promoPrice ?: 0.0,
            advanceEnabled = existing?.advanceEnabled ?: false,
            advanceType = existing?.advanceType ?: Product.ADVANCE_TYPE_FIXED,
            advanceValue = existing?.advanceValue ?: 0.0
        )
    }

    fun saveProduct(
        id: String?,
        name: String,
        qty: Int,
        minQty: Int,
        cost: Double,
        forSale: Boolean,
        price: Double,
        description: String,
        category: String,
        photoBase64: String,
        showInBooking: Boolean,
        promoEnabled: Boolean = false,
        promoPrice: Double = 0.0,
        advanceEnabled: Boolean = false,
        advanceType: String = Product.ADVANCE_TYPE_FIXED,
        advanceValue: Double = 0.0
    ) {
        if (name.isBlank()) {
            showToast("Informe o nome do produto")
            return
        }
        val safeCost = if (cost.isFinite()) cost.coerceAtLeast(0.0) else 0.0
        val safePrice = if (price.isFinite()) price.coerceAtLeast(0.0) else 0.0
        if (forSale && safePrice <= 0.0) {
            showToast("Informe um preço de venda válido")
            return
        }
        val safePromoPrice = if (promoPrice.isFinite()) promoPrice.coerceAtLeast(0.0) else 0.0
        if (forSale && promoEnabled && (safePromoPrice <= 0.0 || safePromoPrice >= safePrice)) {
            showToast("O preço promocional deve ser menor que o valor normal")
            return
        }
        val safeAdvanceType = if (advanceType.equals(Product.ADVANCE_TYPE_PERCENT, ignoreCase = true)) {
            Product.ADVANCE_TYPE_PERCENT
        } else {
            Product.ADVANCE_TYPE_FIXED
        }
        val effectivePrice = if (forSale && promoEnabled) safePromoPrice else safePrice
        val safeAdvanceValue = if (advanceValue.isFinite()) advanceValue.coerceAtLeast(0.0) else 0.0
        if (forSale && advanceEnabled) {
            if (safeAdvanceType == Product.ADVANCE_TYPE_PERCENT) {
                if (safeAdvanceValue <= 0.0 || safeAdvanceValue > 100.0) {
                    showToast("Informe uma porcentagem de sinal entre 1% e 100%")
                    return
                }
            } else {
                if (safeAdvanceValue <= 0.0 || (effectivePrice > 0.0 && safeAdvanceValue > effectivePrice)) {
                    showToast("O valor do sinal deve ser maior que zero e até o preço do produto")
                    return
                }
            }
        }
        safeLaunch {
            val prod = Product(
                id = id ?: UUID.randomUUID().toString(),
                name = name.trim(),
                qty = qty.coerceAtLeast(0),
                minQty = minQty.coerceAtLeast(0),
                cost = safeCost,
                price = safePrice,
                forSale = forSale,
                category = category.trim().take(40),
                description = description.trim().take(240),
                showInBooking = showInBooking,
                photoBase64 = photoBase64.trim(),
                updatedAt = System.currentTimeMillis(),
                promoEnabled = forSale && promoEnabled,
                promoPrice = if (forSale && promoEnabled) safePromoPrice else 0.0,
                advanceEnabled = forSale && advanceEnabled,
                advanceType = safeAdvanceType,
                advanceValue = if (forSale && advanceEnabled) safeAdvanceValue else 0.0
            )
            repository.insertProduct(prod)
            showProductDialog.value = false
            editingProduct.value = null
            showToast("Produto salvo!")
        }
    }

    fun sellProducts(
        items: List<AppointmentProductEntry>,
        clientId: String? = null,
        paymentMethod: String = "Pix",
        onComplete: ((Boolean, String) -> Unit)? = null
    ) {
        safeLaunch {
            val result = repository.sellProducts(items, clientId, paymentMethod)
            result.onSuccess {
                val msg = "Venda registrada no Financeiro e estoque atualizado!"
                showToast(msg)
                onComplete?.invoke(true, msg)
            }.onFailure { err ->
                val msg = err.message ?: "Não foi possível registrar a venda."
                showToast(msg)
                onComplete?.invoke(false, msg)
            }
        }
    }

    fun deleteProduct(id: String) {
        safeLaunch {
            repository.deleteProduct(id)
            showProductDialog.value = false
            editingProduct.value = null
            showToast("Produto removido")
        }
    }

    // Settings
    fun updateBusinessName(
        name: String,
        subtitle: String,
        logoBase64: String = settings.value.businessLogoBase64,
        primaryColorHex: String = settings.value.primaryColorHex,
        secondaryColorHex: String = settings.value.secondaryColorHex,
        coverPhotoBase64: String = settings.value.coverPhotoBase64,
        businessAddress: String = settings.value.businessAddress,
        businessWhatsapp: String = settings.value.businessWhatsapp,
        businessInstagram: String = settings.value.businessInstagram,
        galleryPhotosJson: String = settings.value.galleryPhotosJson,
        backgroundColorHex: String = settings.value.backgroundColorHex
    ) {
        safeLaunch {
            val updated = settings.value.copy(
                businessName = name.trim().ifBlank { "Meu Negócio" },
                businessSubtitle = subtitle.trim().ifBlank { "Você está no seu painel de clientes" },
                businessLogoBase64 = logoBase64,
                primaryColorHex = BookingLinkUtils.normalizeOptionalHexColor(primaryColorHex),
                secondaryColorHex = BookingLinkUtils.normalizeOptionalHexColor(secondaryColorHex),
                backgroundColorHex = BookingLinkUtils.normalizeOptionalHexColor(backgroundColorHex),
                coverPhotoBase64 = coverPhotoBase64,
                businessAddress = businessAddress.trim().take(160),
                businessWhatsapp = businessWhatsapp.trim().take(32),
                businessInstagram = BookingLinkUtils.normalizeInstagramHandleOrUrl(businessInstagram),
                galleryPhotosJson = galleryPhotosJson,
                updatedAt = System.currentTimeMillis()
            )
            repository.updateSettings(updated)
            showEditBusinessNameDialog.value = false
            showToast("Perfil do negócio atualizado!")
        }
    }

    // Online Booking by Link (Plano Business only)
    fun saveOnlineBookingConfig(
        enabled: Boolean,
        slug: String,
        workingDays: List<Int>,
        startHour: String,
        endHour: String,
        slotStepMinutes: Int,
        minAdvanceHours: Int,
        maxDaysAhead: Int,
        baseUrl: String,
        closeSheetOnSuccess: Boolean = false,
        dayHoursJson: String = settings.value.bookingDayHoursJson,
        autoConfirmOnlineBooking: Boolean = settings.value.autoConfirmOnlineBooking,
        pixEnabled: Boolean = settings.value.pixEnabled,
        pixMode: String = settings.value.pixMode,
        pixKeyType: String = settings.value.pixKeyType,
        pixKey: String = settings.value.pixKey,
        pixRecipientName: String = settings.value.pixRecipientName,
        pixCity: String = settings.value.pixCity
    ) {
        if (!hasBusinessAccess.value) {
            triggerBusinessUpgrade("Agendamento por Link")
            return
        }
        if (isSavingBookingLink.value) return
        _bookingPublishWarning.value = null
        safeLaunch {
            isSavingBookingLink.value = true
            try {
                val activeUid = _currentUser.value?.uid
                if (!activeUid.isNullOrBlank()) {
                    syncManager.setBusinessPlanAccess(activeUid, hasBusinessAccess.value)
                }
                val result = repository.saveOnlineBookingConfig(
                    enabled = enabled,
                    requestedSlug = slug,
                    workingDays = workingDays,
                    startHour = startHour,
                    endHour = endHour,
                    slotStepMinutes = slotStepMinutes,
                    minAdvanceHours = minAdvanceHours,
                    maxDaysAhead = maxDaysAhead,
                    baseUrl = baseUrl,
                    dayHoursJson = dayHoursJson,
                    autoConfirmOnlineBooking = autoConfirmOnlineBooking,
                    pixEnabled = pixEnabled,
                    pixMode = pixMode,
                    pixKeyType = pixKeyType,
                    pixKey = pixKey,
                    pixRecipientName = pixRecipientName,
                    pixCity = pixCity
                )
                result.onSuccess { saved ->
                    val warning = syncManager.lastPublishOutcome.value?.warningMessage
                    _bookingPublishWarning.value = warning
                    if (warning != null) {
                        showToast(warning)
                    } else {
                        if (closeSheetOnSuccess) {
                            showBookingLinkSheet.value = false
                        }
                        showToast(
                            when {
                                saved.onlineBookingEnabled && saved.autoConfirmOnlineBooking ->
                                    "Link publicado com confirmação automática na agenda!"
                                saved.onlineBookingEnabled ->
                                    "Link de agendamento ativado e publicado!"
                                else ->
                                    "Configurações salvas. Link desativado."
                            }
                        )
                    }
                }.onFailure { err ->
                    showToast(err.message ?: "Não foi possível publicar o link de agendamento.")
                }
            } finally {
                isSavingBookingLink.value = false
            }
        }
    }

    fun saveMercadoPagoAccessToken(
        accessToken: String,
        onComplete: ((Boolean) -> Unit)? = null
    ) {
        if (!hasBusinessAccess.value) {
            triggerBusinessUpgrade("Agendamento por Link")
            onComplete?.invoke(false)
            return
        }
        if (isSavingBookingLink.value) return
        safeLaunch {
            isSavingBookingLink.value = true
            try {
                val res = repository.saveMercadoPagoAccessToken(accessToken)
                res.onSuccess {
                    showToast("Mercado Pago conectado com segurança!")
                    onComplete?.invoke(true)
                }.onFailure { err ->
                    showToast(err.message ?: "Não foi possível salvar o token do Mercado Pago.")
                    onComplete?.invoke(false)
                }
            } finally {
                isSavingBookingLink.value = false
            }
        }
    }

    fun clearMercadoPagoAccessToken(onComplete: ((Boolean) -> Unit)? = null) {
        if (!hasBusinessAccess.value) {
            onComplete?.invoke(false)
            return
        }
        if (isSavingBookingLink.value) return
        safeLaunch {
            isSavingBookingLink.value = true
            try {
                val res = repository.clearMercadoPagoAccessToken()
                res.onSuccess {
                    showToast("Token do Mercado Pago removido.")
                    onComplete?.invoke(true)
                }.onFailure { err ->
                    showToast(err.message ?: "Não foi possível remover o token.")
                    onComplete?.invoke(false)
                }
            } finally {
                isSavingBookingLink.value = false
            }
        }
    }

    fun rotateBookingSlug(customSlug: String? = null) {
        if (!hasBusinessAccess.value) {
            triggerBusinessUpgrade("Agendamento por Link")
            return
        }
        if (isSavingBookingLink.value) return
        _bookingPublishWarning.value = null
        safeLaunch {
            isSavingBookingLink.value = true
            try {
                val activeUid = _currentUser.value?.uid
                if (!activeUid.isNullOrBlank()) {
                    syncManager.setBusinessPlanAccess(activeUid, hasBusinessAccess.value)
                }
                val result = repository.rotateBookingSlug(customSlug)
                result.onSuccess {
                    val warning = syncManager.lastPublishOutcome.value?.warningMessage
                    _bookingPublishWarning.value = warning
                    showToast(warning ?: "Novo link exclusivo gerado e publicado!")
                }.onFailure { err ->
                    showToast(err.message ?: "Não foi possível gerar e publicar o novo link.")
                }
            } finally {
                isSavingBookingLink.value = false
            }
        }
    }

    fun approveBookingRequest(
        requestId: String,
        markAdvanceAsPaid: Boolean = true,
        onApproved: ((OnlineBookingRequest) -> Unit)? = null
    ) {
        if (!hasBusinessAccess.value) {
            triggerBusinessUpgrade("Solicitações Online")
            return
        }
        safeLaunch {
            val result = repository.approveBookingRequest(
                requestId = requestId,
                markAdvanceAsPaid = markAdvanceAsPaid
            )
            if (result.success) {
                val createdAppt = result.appointment
                val activeUid = _currentUser.value?.uid
                if (createdAppt != null && !activeUid.isNullOrBlank()) {
                    val currentSettings = repository.getSettingsSync()
                    if (currentSettings.notificationsEnabled && currentSettings.notifyUpcomingReminder) {
                        val client = clients.value.find { it.id == createdAppt.clientId }
                        NotificationHelper.scheduleAppointmentReminder(
                            context = getApplication(),
                            appointment = createdAppt,
                            clientName = client?.name?.takeIf { it.isNotBlank() } ?: createdAppt.clientNameSnapshot,
                            clientPhone = client?.phone ?: "",
                            minutesBefore = currentSettings.reminderMinutesBefore,
                            userId = activeUid
                        )
                    }
                }
                result.updatedRequest?.let { onApproved?.invoke(it) }
                showToast(result.message)
            } else {
                showToast(result.message)
            }
        }
    }

    fun rejectBookingRequest(
        requestId: String,
        reason: String? = null,
        onRejected: ((OnlineBookingRequest) -> Unit)? = null
    ) {
        if (!hasBusinessAccess.value) {
            triggerBusinessUpgrade("Solicitações Online")
            return
        }
        safeLaunch {
            val reqBefore = onlineBookingRequests.value.find { it.id == requestId }
            val ok = repository.rejectBookingRequest(requestId, reason)
            if (ok) {
                val updated = onlineBookingRequests.value.find { it.id == requestId }
                    ?: reqBefore?.copy(status = OnlineBookingRequest.STATUS_REJECTED, rejectionReason = reason)
                if (updated != null) {
                    onRejected?.invoke(updated)
                }
                showToast("Solicitação recusada.")
            } else {
                showToast("Não foi possível recusar esta solicitação.")
            }
        }
    }

    // Team / Professionals (Plano Business only)
    fun saveProfessional(
        id: String?,
        name: String,
        specialty: String,
        phone: String,
        colorHex: String,
        commissionPercent: Double,
        active: Boolean,
        availableOnline: Boolean,
        email: String = "",
        photoBase64: String = ""
    ) {
        if (!hasBusinessAccess.value) {
            triggerBusinessUpgrade("Equipe e Comissões")
            return
        }
        if (name.isBlank()) {
            showToast("Informe o nome do profissional")
            return
        }
        val cleanEmail = email.trim().lowercase(Locale.ROOT)
        if (cleanEmail.isNotEmpty() && !Regex("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$").matches(cleanEmail)) {
            showToast("Informe um e-mail válido do Google")
            return
        }
        val safeCommission = if (commissionPercent.isFinite()) commissionPercent.coerceIn(0.0, 100.0) else 0.0
        safeLaunch {
            if (cleanEmail.isNotEmpty() && repository.hasDuplicateProfessionalEmail(cleanEmail, id)) {
                showToast("Este e-mail já está vinculado a outro profissional da equipe.")
                return@safeLaunch
            }
            val existing = if (id != null) professionals.value.find { it.id == id } else null
            val now = System.currentTimeMillis()
            val prof = Professional(
                id = id ?: UUID.randomUUID().toString(),
                name = name.trim(),
                specialty = specialty.trim(),
                phone = phone.trim(),
                email = cleanEmail,
                colorHex = colorHex.ifBlank { "#FF6B00" },
                commissionPercent = safeCommission,
                active = active,
                availableOnline = availableOnline,
                createdAt = existing?.createdAt ?: now,
                updatedAt = now,
                photoBase64 = photoBase64
            )
            repository.saveProfessional(prof)
            showProfessionalDialog.value = false
            editingProfessional.value = null
            showToast(
                if (cleanEmail.isNotEmpty()) {
                    "Profissional salvo! Login liberado para $cleanEmail"
                } else {
                    "Profissional salvo na equipe!"
                }
            )
        }
    }

    fun deleteProfessional(id: String) {
        if (!hasBusinessAccess.value) {
            triggerBusinessUpgrade("Equipe e Comissões")
            return
        }
        safeLaunch {
            repository.deleteProfessional(id)
            if (_selectedAgendaProfessionalId.value == id) {
                _selectedAgendaProfessionalId.value = null
            }
            showProfessionalDialog.value = false
            editingProfessional.value = null
            showToast("Profissional removido (histórico preservado)")
        }
    }

    fun updateNotificationSettings(enabled: Boolean, minutesBefore: Int) {
        safeLaunch {
            val updated = settings.value.copy(
                notificationsEnabled = enabled,
                reminderMinutesBefore = minutesBefore
            )
            repository.updateSettings(updated)

            // Reschedule or cancel upcoming alarms accordingly
            val activeUid = _currentUser.value?.uid
            if (!activeUid.isNullOrBlank()) {
                NotificationHelper.syncRemindersForUser(getApplication(), app.database.appDao(), activeUid)
            }
            if (enabled) {
                showToast("Notificações ativadas ($minutesBefore min antes)")
            } else {
                showToast("Notificações desativadas")
            }
        }
    }

    fun updateNotificationCategories(
        enabled: Boolean,
        minutesBefore: Int,
        notifyCancelled: Boolean,
        notifyBirthday: Boolean,
        notifyArrived: Boolean,
        notifyNewClient: Boolean,
        notifyOnlineBooking: Boolean,
        notifyUpcoming: Boolean
    ) {
        safeLaunch {
            val updated = settings.value.copy(
                notificationsEnabled = enabled,
                reminderMinutesBefore = minutesBefore,
                notifyCancelledAppointments = notifyCancelled,
                notifyClientBirthday = notifyBirthday,
                notifyClientArrived = notifyArrived,
                notifyNewClient = notifyNewClient,
                notifyOnlineBookingRequest = notifyOnlineBooking,
                notifyUpcomingReminder = notifyUpcoming
            )
            repository.updateSettings(updated)

            val activeUid = _currentUser.value?.uid
            if (!activeUid.isNullOrBlank()) {
                NotificationHelper.syncRemindersForUser(getApplication(), app.database.appDao(), activeUid)
            }
            showToast("Preferências de notificações salvas!")
        }
    }

    fun triggerCategoryTest(categoryName: String) {
        try {
            val result = NotificationHelper.triggerCategoryTest(
                context = getApplication(),
                categoryName = categoryName,
                appointments = appointments.value,
                clients = clients.value,
                minutesBefore = settings.value.reminderMinutesBefore,
                userId = _currentUser.value?.uid
            )
            _reminderTestFeedback.value = result.message
            showToast(result.message)
        } catch (_: Throwable) {
            val msg = "Não foi possível enviar a notificação de teste."
            _reminderTestFeedback.value = msg
            showToast(msg)
        }
    }

    fun triggerTestNotification() {
        triggerCategoryTest("Lembrete de agendamento próximo")
    }

    // Backup & Restore
    fun exportBackupJson(): String {
        return try {
            kotlinx.coroutines.runBlocking {
                repository.exportFullBackupJson()
            }
        } catch (_: Throwable) {
            "{}"
        }
    }

    suspend fun exportBackupJsonAsync(): String {
        return try {
            repository.exportFullBackupJson()
        } catch (_: Throwable) {
            "{}"
        }
    }

    fun restoreBackupJson(jsonString: String, replaceAll: Boolean = true, onComplete: ((Boolean, String) -> Unit)? = null) {
        safeLaunch(fallbackMessage = null) {
            val result = try {
                repository.restoreFullBackupJson(jsonString, replaceAll)
            } catch (t: Throwable) {
                onComplete?.invoke(false, "Erro ao restaurar backup.")
                showToast("Erro ao restaurar backup.")
                return@safeLaunch
            }
            if (result.success) {
                val detail = "${result.clientsCount} clientes, ${result.appointmentsCount} agendamentos, ${result.transactionsCount} lançamentos, ${result.servicesCount} serviços."
                showToast("Backup restaurado: $detail")
                onComplete?.invoke(true, detail)
            } else {
                showToast(result.message)
                onComplete?.invoke(false, result.message)
            }
        }
    }

    fun wipeAllData() {
        safeLaunch {
            repository.wipeAllData(_currentUser.value?.uid)
            refreshDataAudit()
            showBackupDialog.value = false
            showToast("Todos os dados desta conta foram apagados com sucesso!")
        }
    }
}
