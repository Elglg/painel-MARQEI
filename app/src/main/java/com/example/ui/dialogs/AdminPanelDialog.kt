package com.example.ui.dialogs

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Payment
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.QrCode
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.PixConfig
import com.example.data.model.UserSubscription
import com.example.ui.theme.AppBorder
import com.example.ui.theme.GreenSuccess
import com.example.ui.theme.OrangeDeep
import com.example.ui.theme.OrangePrimary
import com.example.ui.theme.OrangeSoft
import com.example.ui.theme.RedDanger
import com.example.ui.theme.RedSoft
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSoft
import com.example.util.PixPayloadGenerator
import com.example.util.parseFiniteDoubleOrDefault
import com.example.util.safeCopyToClipboard
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val OWNER_DAY_MS = 24L * 60L * 60L * 1000L
private val BusinessBlue = Color(0xFF1D4ED8)
private val BusinessBlueSoft = Color(0xFFDBEAFE)
private val BusinessBlueBg = Color(0xFFEFF6FF)
private val WarningAmber = Color(0xFFB45309)
private val WarningAmberBg = Color(0xFFFEF3C7)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminPanelDialog(
    allSubscriptions: List<UserSubscription>,
    pixConfig: PixConfig,
    currentAdminEmail: String?,
    onUpdateSubscription: (userId: String, status: String, validUntil: Long, planType: String, notes: String) -> Unit = { _, _, _, _, _ -> },
    onExtendTrial: (userId: String, extraDays: Int) -> Unit = { _, _ -> },
    onSavePixConfig: (PixConfig) -> Unit,
    onDismiss: () -> Unit,
    onGrantPlanAccess: ((userId: String, tier: String, isTrial: Boolean, days: Int, isLifetime: Boolean, notes: String) -> Unit)? = null,
    onSuspendSubscription: ((userId: String, notes: String) -> Unit)? = null,
    onUpdateNotes: (userId: String, notes: String) -> Unit = { _, _ -> },
    onDeleteRecord: (userId: String) -> Unit = {}
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedTab by remember { mutableIntStateOf(0) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFFF7F7FA),
        dragHandle = null,
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
        modifier = Modifier
            .fillMaxHeight(0.94f)
            .testTag("admin_panel_dialog")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .imePadding()
                .padding(top = 16.dp)
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(OrangePrimary),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.AdminPanelSettings,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Painel do Dono do App",
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Gestão de Assinantes, Testes & Pix",
                            fontSize = 11.5.sp,
                            color = TextSoft,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("close_admin_panel_button")
                ) {
                    Icon(imageVector = Icons.Default.Close, contentDescription = "Fechar", tint = TextSoft)
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Tab Selector
            TabRow(
                selectedTabIndex = selectedTab,
                containerColor = Color.White,
                contentColor = OrangePrimary,
                modifier = Modifier.fillMaxWidth()
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = {
                        val pendingCount = allSubscriptions.count { it.paymentReported }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Assinantes (${allSubscriptions.size})", fontWeight = FontWeight.Bold)
                            if (pendingCount > 0) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(RedDanger)
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = "$pendingCount",
                                        color = Color.White,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = {
                        Text("Configurar Pix", fontWeight = FontWeight.Bold)
                    }
                )
            }

            if (selectedTab == 0) {
                AdminUsersTab(
                    subscriptions = allSubscriptions,
                    onGrantPlanAccess = { uid, tier, isTrial, days, isLifetime, notes ->
                        if (onGrantPlanAccess != null) {
                            onGrantPlanAccess(uid, tier, isTrial, days, isLifetime, notes)
                        } else {
                            val now = System.currentTimeMillis()
                            if (isTrial) {
                                onExtendTrial(uid, days)
                            } else {
                                val planType = when {
                                    tier == "business" && isLifetime -> "business_vitalicio"
                                    tier == "business" && days >= 365 -> "business_anual"
                                    tier == "business" -> "business_mensal"
                                    isLifetime -> "vitalicio"
                                    days >= 365 -> "anual"
                                    else -> "mensal"
                                }
                                val validUntil = if (isLifetime) 0L else now + (days.toLong() * OWNER_DAY_MS)
                                onUpdateSubscription(uid, "active", validUntil, planType, notes)
                            }
                        }
                    },
                    onSuspendSubscription = { uid, notes ->
                        if (onSuspendSubscription != null) {
                            onSuspendSubscription(uid, notes)
                        } else {
                            val existing = allSubscriptions.find { it.userId == uid }
                            onUpdateSubscription(uid, "suspended", 0L, existing?.planType ?: "mensal", notes)
                        }
                    },
                    onUpdateNotes = onUpdateNotes,
                    onDeleteRecord = onDeleteRecord
                )
            } else {
                AdminPixConfigTab(
                    pixConfig = pixConfig,
                    onSavePixConfig = onSavePixConfig
                )
            }
        }
    }
}

@Composable
private fun AdminUsersTab(
    subscriptions: List<UserSubscription>,
    onGrantPlanAccess: (userId: String, tier: String, isTrial: Boolean, days: Int, isLifetime: Boolean, notes: String) -> Unit,
    onSuspendSubscription: (userId: String, notes: String) -> Unit,
    onUpdateNotes: (userId: String, notes: String) -> Unit,
    onDeleteRecord: (userId: String) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var filterMode by remember { mutableStateOf("all") }
    var managingUserId by remember { mutableStateOf<String?>(null) }

    val pendingCount = subscriptions.count { it.paymentReported }
    val trialCount = subscriptions.count { it.isTrialActive() }
    val businessTrialCount = subscriptions.count { it.isBusinessTrialActive() }
    val businessCount = subscriptions.count { it.isBusinessPlan() }
    val individualCount = subscriptions.count { !it.isBusinessPlan() }
    val activeCount = subscriptions.count { it.isActive() }
    val expiringCount = subscriptions.count { it.isExpiringSoon(3) }
    val blockedCount = subscriptions.count { it.isSuspended() || it.isExpired() }

    val emailCounts = remember(subscriptions) {
        subscriptions
            .mapNotNull { it.userEmail.trim().lowercase(Locale.ROOT).takeIf(String::isNotBlank) }
            .groupingBy { it }
            .eachCount()
    }

    val filteredList = remember(subscriptions, searchQuery, filterMode) {
        subscriptions.filter { sub ->
            val matchQuery = searchQuery.isBlank() ||
                sub.userEmail.contains(searchQuery, ignoreCase = true) ||
                sub.userName.contains(searchQuery, ignoreCase = true) ||
                sub.userId.contains(searchQuery, ignoreCase = true)

            val matchFilter = when (filterMode) {
                "pending" -> sub.paymentReported
                "business" -> sub.isBusinessPlan()
                "individual" -> !sub.isBusinessPlan()
                "trial_business" -> sub.isBusinessTrialActive()
                "trial" -> sub.isTrialActive()
                "active" -> sub.isActive()
                "expiring" -> sub.isExpiringSoon(3)
                "suspended" -> sub.isSuspended() || sub.isExpired()
                else -> true
            }

            matchQuery && matchFilter
        }
    }

    // Build stable keys by userId while safely disambiguating any synthetic duplicate userIds
    val keyedItems = remember(filteredList) {
        val seen = HashMap<String, Int>(filteredList.size)
        filteredList.map { sub ->
            val baseKey = sub.userId.ifBlank { "blank_uid" }
            val count = seen[baseKey] ?: 0
            seen[baseKey] = count + 1
            val stableKey = if (count == 0) baseKey else "${baseKey}__dup$count"
            stableKey to sub
        }
    }

    val managingSubscription = remember(subscriptions, managingUserId) {
        managingUserId?.let { targetId -> subscriptions.find { it.userId == targetId } }
    }

    if (managingSubscription != null) {
        val cleanEmail = managingSubscription.userEmail.trim().lowercase(Locale.ROOT)
        val duplicateEmailCount = emailCounts[cleanEmail] ?: 1
        BackHandler { managingUserId = null }
        SubscriptionManageView(
            subscription = managingSubscription,
            duplicateEmailCount = duplicateEmailCount,
            onBack = { managingUserId = null },
            onGrantPlanAccess = { tier, isTrial, days, isLifetime, notes ->
                onGrantPlanAccess(managingSubscription.userId, tier, isTrial, days, isLifetime, notes)
                managingUserId = null
            },
            onSaveNotes = { notes ->
                onUpdateNotes(managingSubscription.userId, notes)
            },
            onSuspend = { notes ->
                onSuspendSubscription(managingSubscription.userId, notes)
                managingUserId = null
            },
            onDeleteRecord = {
                onDeleteRecord(managingSubscription.userId)
                managingUserId = null
            }
        )
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {

        // Busca por nome, e-mail ou ID
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Buscar por nome, e-mail ou ID...", fontSize = 13.sp) },
            leadingIcon = { Icon(imageVector = Icons.Default.Search, contentDescription = null, tint = TextSoft) },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { searchQuery = "" }) {
                        Icon(imageVector = Icons.Default.Close, contentDescription = "Limpar", tint = TextSoft)
                    }
                }
            },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("admin_search_users_input"),
            shape = RoundedCornerShape(10.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = Color.White,
                unfocusedContainerColor = Color.White,
                focusedBorderColor = OrangePrimary,
                unfocusedBorderColor = AppBorder
            )
        )

        Spacer(modifier = Modifier.height(8.dp))

        // Filtros avançados por plano, tipo de teste e vencimento
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChip(
                selected = filterMode == "all",
                onClick = { filterMode = "all" },
                label = { Text("Todos (${subscriptions.size})", fontSize = 12.sp) },
                modifier = Modifier.testTag("admin_filter_all")
            )
            if (pendingCount > 0) {
                FilterChip(
                    selected = filterMode == "pending",
                    onClick = { filterMode = "pending" },
                    label = { Text("⚠️ Pix ($pendingCount)", fontSize = 12.sp, fontWeight = FontWeight.Bold) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = WarningAmberBg,
                        selectedLabelColor = WarningAmber
                    ),
                    modifier = Modifier.testTag("admin_filter_pending")
                )
            }
            FilterChip(
                selected = filterMode == "business",
                onClick = { filterMode = "business" },
                label = { Text("Business ($businessCount)", fontSize = 12.sp) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = BusinessBlueSoft,
                    selectedLabelColor = BusinessBlue
                ),
                modifier = Modifier.testTag("admin_filter_business")
            )
            FilterChip(
                selected = filterMode == "trial_business",
                onClick = { filterMode = "trial_business" },
                label = { Text("Teste Business ($businessTrialCount)", fontSize = 12.sp) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = BusinessBlueSoft,
                    selectedLabelColor = BusinessBlue
                ),
                modifier = Modifier.testTag("admin_filter_trial_business")
            )
            FilterChip(
                selected = filterMode == "individual",
                onClick = { filterMode = "individual" },
                label = { Text("Individual ($individualCount)", fontSize = 12.sp) },
                modifier = Modifier.testTag("admin_filter_individual")
            )
            FilterChip(
                selected = filterMode == "expiring",
                onClick = { filterMode = "expiring" },
                label = { Text("Vencendo ≤3d ($expiringCount)", fontSize = 12.sp) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = WarningAmberBg,
                    selectedLabelColor = WarningAmber
                ),
                modifier = Modifier.testTag("admin_filter_expiring")
            )
            FilterChip(
                selected = filterMode == "trial",
                onClick = { filterMode = "trial" },
                label = { Text("Em Teste ($trialCount)", fontSize = 12.sp) },
                modifier = Modifier.testTag("admin_filter_trial")
            )
            FilterChip(
                selected = filterMode == "suspended",
                onClick = { filterMode = "suspended" },
                label = { Text("Bloqueados ($blockedCount)", fontSize = 12.sp) },
                modifier = Modifier.testTag("admin_filter_suspended")
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .testTag("admin_users_list"),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 16.dp)
        ) {
            item(key = "kpi_summary_strip") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MetricBadge(
                        label = "Total",
                        count = subscriptions.size,
                        color = TextPrimary,
                        selected = filterMode == "all",
                        onClick = { filterMode = "all" },
                        modifier = Modifier.weight(1f)
                    )
                    MetricBadge(
                        label = "Ativos",
                        count = activeCount,
                        color = GreenSuccess,
                        selected = filterMode == "active",
                        onClick = { filterMode = "active" },
                        modifier = Modifier.weight(1f)
                    )
                    MetricBadge(
                        label = "Teste",
                        count = trialCount,
                        color = OrangeDeep,
                        selected = filterMode == "trial",
                        onClick = { filterMode = "trial" },
                        modifier = Modifier.weight(1f)
                    )
                    MetricBadge(
                        label = "Venc. ≤3d",
                        count = expiringCount,
                        color = WarningAmber,
                        selected = filterMode == "expiring",
                        onClick = { filterMode = "expiring" },
                        modifier = Modifier.weight(1f)
                    )
                    MetricBadge(
                        label = "Bloq.",
                        count = blockedCount,
                        color = RedDanger,
                        selected = filterMode == "suspended",
                        onClick = { filterMode = "suspended" },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            if (keyedItems.isEmpty()) {
                item(key = "empty_users_state") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 36.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (subscriptions.isEmpty()) "Nenhum usuário cadastrado ainda." else "Nenhum usuário encontrado com os filtros.",
                            fontSize = 13.sp,
                            color = TextSoft
                        )
                    }
                }
            } else {
                items(keyedItems, key = { it.first }) { (_, sub) ->
                    val normalizedEmail = sub.userEmail.trim().lowercase(Locale.ROOT)
                    val duplicateEmailCount = emailCounts[normalizedEmail] ?: 1
                    UserSubscriptionCard(
                        subscription = sub,
                        duplicateEmailCount = duplicateEmailCount,
                        onQuickRenew30Days = {
                            val targetTier = if (sub.isBusinessPlan()) "business" else "individual"
                            val note = if (targetTier == "business") {
                                "Business 30 dias liberado a partir de hoje"
                            } else {
                                "Individual 30 dias liberado a partir de hoje"
                            }
                            onGrantPlanAccess(sub.userId, targetTier, false, 30, false, note)
                        },
                        onOpenManage = {
                            managingUserId = sub.userId
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun MetricBadge(
    label: String,
    count: Int,
    color: Color,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(8.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) OrangeSoft.copy(alpha = 0.45f) else Color.White
        ),
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) OrangePrimary else AppBorder)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 6.dp, horizontal = 3.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(text = count.toString(), fontWeight = FontWeight.ExtraBold, fontSize = 14.5.sp, color = color)
            Text(text = label, fontSize = 9.5.sp, color = TextSoft, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun UserSubscriptionCard(
    subscription: UserSubscription,
    duplicateEmailCount: Int,
    onQuickRenew30Days: () -> Unit,
    onOpenManage: () -> Unit
) {
    val sdf = remember { SimpleDateFormat("dd/MM/yyyy", Locale.forLanguageTag("pt-BR")) }
    val isBusiness = subscription.isBusinessPlan()
    val isBusinessTrial = subscription.isBusinessTrialActive()
    val isExpiringSoon = subscription.isExpiringSoon(3)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("user_sub_card_${subscription.userId}"),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(
            width = if (subscription.paymentReported) 1.5.dp else 1.dp,
            color = when {
                subscription.paymentReported -> Color(0xFFF59E0B)
                isBusinessTrial -> Color(0xFF93C5FD)
                else -> AppBorder
            }
        )
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(if (isBusiness) BusinessBlueSoft else OrangeSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Person,
                            contentDescription = null,
                            tint = if (isBusiness) BusinessBlue else OrangeDeep,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = subscription.userName.ifBlank { subscription.userEmail.substringBefore("@").ifBlank { "Usuário" } },
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = subscription.userEmail.ifBlank { "ID: ${subscription.userId}" },
                            fontSize = 11.5.sp,
                            color = TextSoft,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    StatusPill(subscription)
                    if (isBusiness) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(BusinessBlueSoft)
                                .padding(horizontal = 7.dp, vertical = 2.dp)
                                .testTag("admin_business_badge_${subscription.userId}")
                        ) {
                            Text(
                                text = if (isBusinessTrial) "TESTE BUSINESS" else "BUSINESS",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = BusinessBlue
                            )
                        }
                    }
                }
            }

            if (duplicateEmailCount > 1) {
                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                    color = WarningAmberBg,
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier.testTag("duplicate_email_badge_${subscription.userId}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.WarningAmber,
                            contentDescription = null,
                            tint = WarningAmber,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "E-mail duplicado (${duplicateEmailCount}x) · ID: ${subscription.userId.take(8)}...",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = WarningAmber
                        )
                    }
                }
            }

            if (subscription.paymentReported) {
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    color = WarningAmberBg,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, Color(0xFFFDE68A)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Payment,
                            contentDescription = null,
                            tint = WarningAmber,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Cliente informou que fez o Pix! Confira seu extrato e libere o acesso.",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF92400E)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            val validityDescription = when {
                subscription.isSuspended() -> "Suspenso pelo Dono · Dados 100% preservados"
                subscription.isActive() -> {
                    if (subscription.validUntil <= 0L) "Vitalício (Sem vencimento)"
                    else "Válido até: ${sdf.format(Date(subscription.validUntil))} (${subscription.remainingActiveDays()}d)"
                }
                subscription.isTrialActive() -> {
                    "Teste até: ${sdf.format(Date(subscription.trialEndDate.coerceAtLeast(0L)))} (${subscription.remainingTrialDays()}d)"
                }
                else -> {
                    val lastEnd = maxOf(subscription.trialEndDate, subscription.validUntil)
                    if (lastEnd > 0L) "Expirado em ${sdf.format(Date(lastEnd))}" else "Expirado"
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${subscription.formattedPlanName()} · $validityDescription",
                    fontSize = 11.5.sp,
                    color = if (isExpiringSoon) WarningAmber else TextSoft,
                    fontWeight = if (isExpiringSoon) FontWeight.SemiBold else FontWeight.Normal,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (subscription.notes.isNotBlank()) {
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = "Nota: ${subscription.notes}",
                    fontSize = 11.sp,
                    color = TextSoft,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onQuickRenew30Days,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("btn_liberar_30d_${subscription.userId}"),
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isBusiness) BusinessBlue else GreenSuccess,
                        contentColor = Color.White
                    ),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    Icon(imageVector = Icons.Default.Check, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (isBusiness) "Business 30d" else "Individual 30d",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                OutlinedButton(
                    onClick = onOpenManage,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("btn_mais_opcoes_${subscription.userId}"),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, AppBorder),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Tune,
                        contentDescription = null,
                        tint = TextPrimary,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Gerenciar",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun SubscriptionManageView(
    subscription: UserSubscription,
    duplicateEmailCount: Int,
    onBack: () -> Unit,
    onGrantPlanAccess: (tier: String, isTrial: Boolean, days: Int, isLifetime: Boolean, notes: String) -> Unit,
    onSaveNotes: (notes: String) -> Unit,
    onSuspend: (notes: String) -> Unit,
    onDeleteRecord: () -> Unit
) {
    val context = LocalContext.current
    val sdf = remember { SimpleDateFormat("dd/MM/yyyy", Locale.forLanguageTag("pt-BR")) }
    val dateTimeSdf = remember { SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.forLanguageTag("pt-BR")) }

    var selectedTier by remember(subscription.userId) {
        mutableStateOf(if (subscription.isBusinessPlan()) "business" else "individual")
    }
    var isTrialMode by remember(subscription.userId) {
        mutableStateOf(subscription.status == "trial" || subscription.status == "trial_business")
    }
    var isLifetime by remember(subscription.userId) {
        mutableStateOf(
            subscription.status == "active" &&
                subscription.validUntil <= 0L &&
                subscription.planType.contains("vitalicio", ignoreCase = true)
        )
    }
    var daysText by remember(subscription.userId) {
        mutableStateOf(
            when {
                subscription.status == "trial" || subscription.status == "trial_business" -> "7"
                subscription.planType.contains("anual", ignoreCase = true) -> "365"
                else -> "30"
            }
        )
    }
    var notesText by remember(subscription.userId) { mutableStateOf(subscription.notes) }
    var confirmSuspend by remember(subscription.userId) { mutableStateOf(false) }
    var confirmDelete by remember(subscription.userId) { mutableStateOf(false) }

    val parsedDays = daysText.trim().toIntOrNull()?.takeIf { it in 1..3650 }
    val effectiveLifetime = !isTrialMode && isLifetime
    val canApplyPlan = effectiveLifetime || parsedDays != null

    val previewLabel = remember(selectedTier, isTrialMode, effectiveLifetime, parsedDays) {
        val tierLabel = if (selectedTier == "business") "Business" else "Individual"
        when {
            effectiveLifetime -> "$tierLabel Vitalício · Acesso ativo sem vencimento"
            isTrialMode && parsedDays != null -> {
                val endDate = sdf.format(Date(System.currentTimeMillis() + parsedDays.toLong() * OWNER_DAY_MS))
                "Teste $tierLabel · $parsedDays dias exatos (até $endDate)"
            }
            parsedDays != null -> {
                val endDate = sdf.format(Date(System.currentTimeMillis() + parsedDays.toLong() * OWNER_DAY_MS))
                "Plano $tierLabel Ativo · $parsedDays dias exatos (até $endDate)"
            }
            else -> "Informe de 1 a 3650 dias"
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .testTag("manage_subscription_dialog")
    ) {
        // Barra superior de navegação e identificação do assinante
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("manage_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Voltar para lista",
                        tint = TextPrimary
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = subscription.userName.ifBlank { subscription.userEmail.ifBlank { "Gerenciar Assinante" } },
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.5.sp,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${subscription.formattedPlanName()} · ${subscription.formattedExpiration()}",
                        fontSize = 11.5.sp,
                        color = TextSoft,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(modifier = Modifier.width(6.dp))
            StatusPill(subscription)
        }

        Spacer(modifier = Modifier.height(8.dp))

        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 20.dp)
        ) {
            // Ficha resumida da conta
                Surface(
                    color = Color(0xFFF8F9FA),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, AppBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = subscription.userEmail.ifBlank { "Sem e-mail" },
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = TextPrimary,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            IconButton(
                                onClick = {
                                    context.safeCopyToClipboard(
                                        label = "E-mail",
                                        text = subscription.userEmail,
                                        successMessage = "E-mail copiado!"
                                    )
                                },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ContentCopy,
                                    contentDescription = "Copiar e-mail",
                                    tint = TextSoft,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "ID: ${subscription.userId}",
                                fontSize = 10.5.sp,
                                color = TextSoft,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            IconButton(
                                onClick = {
                                    context.safeCopyToClipboard(
                                        label = "ID",
                                        text = subscription.userId,
                                        successMessage = "ID copiado!"
                                    )
                                },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ContentCopy,
                                    contentDescription = "Copiar ID",
                                    tint = TextSoft,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                        if (subscription.updatedAt > 0L) {
                            Text(
                                text = "Última atualização: ${dateTimeSdf.format(Date(subscription.updatedAt))}",
                                fontSize = 10.5.sp,
                                color = TextSoft
                            )
                        }
                    }
                }

                if (duplicateEmailCount > 1) {
                    Surface(
                        color = WarningAmberBg,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, Color(0xFFFDE68A))
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                imageVector = Icons.Default.WarningAmber,
                                contentDescription = null,
                                tint = WarningAmber,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Existem $duplicateEmailCount registros com este e-mail. Se algum for antigo, você pode removê-lo no fim desta tela sem afetar a conta atual.",
                                fontSize = 11.5.sp,
                                color = Color(0xFF92400E),
                                lineHeight = 16.sp
                            )
                        }
                    }
                }

                HorizontalDivider(color = AppBorder)

                // Seletor de Plano (Individual vs Business)
                Text(
                    text = "1. Escolha o Plano",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val isInd = selectedTier == "individual"
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clickable { selectedTier = "individual" }
                            .testTag("manage_tier_individual"),
                        shape = RoundedCornerShape(10.dp),
                        color = if (isInd) OrangeSoft else Color.White,
                        border = BorderStroke(if (isInd) 1.5.dp else 1.dp, if (isInd) OrangePrimary else AppBorder)
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 10.dp)) {
                            Text(
                                text = "Individual",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isInd) OrangeDeep else TextSoft
                            )
                        }
                    }

                    val isBus = selectedTier == "business"
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clickable { selectedTier = "business" }
                            .testTag("manage_tier_business"),
                        shape = RoundedCornerShape(10.dp),
                        color = if (isBus) BusinessBlueSoft else Color.White,
                        border = BorderStroke(if (isBus) 1.5.dp else 1.dp, if (isBus) BusinessBlue else AppBorder)
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 10.dp)) {
                            Text(
                                text = "Business",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isBus) BusinessBlue else TextSoft
                            )
                        }
                    }
                }

                // Seletor de Modalidade (Assinatura Ativa vs Teste Grátis)
                Text(
                    text = "2. Modalidade de Acesso",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val isActiveMode = !isTrialMode
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clickable {
                                isTrialMode = false
                            }
                            .testTag("manage_mode_active"),
                        shape = RoundedCornerShape(10.dp),
                        color = if (isActiveMode) Color(0xFFDCFCE7) else Color.White,
                        border = BorderStroke(if (isActiveMode) 1.5.dp else 1.dp, if (isActiveMode) GreenSuccess else AppBorder)
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 10.dp, horizontal = 4.dp)) {
                            Text(
                                text = "Assinatura Ativa",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isActiveMode) GreenSuccess else TextSoft,
                                textAlign = TextAlign.Center
                            )
                        }
                    }

                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clickable {
                                isTrialMode = true
                                isLifetime = false
                                if (daysText == "30" || daysText == "365" || daysText.isBlank()) {
                                    daysText = "7"
                                }
                            }
                            .testTag("manage_mode_trial"),
                        shape = RoundedCornerShape(10.dp),
                        color = if (isTrialMode) BusinessBlueBg else Color.White,
                        border = BorderStroke(if (isTrialMode) 1.5.dp else 1.dp, if (isTrialMode) BusinessBlue else AppBorder)
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 10.dp, horizontal = 4.dp)) {
                            Text(
                                text = if (selectedTier == "business") "Teste Business" else "Teste Grátis",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isTrialMode) BusinessBlue else TextSoft,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }

                // Atalhos rápidos e dias livres
                Text(
                    text = "3. Prazo (exatos X dias a partir de hoje)",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(7, 15, 30, 90, 365).forEach { preset ->
                        val selectedPreset = !effectiveLifetime && parsedDays == preset
                        FilterChip(
                            selected = selectedPreset,
                            onClick = {
                                isLifetime = false
                                daysText = preset.toString()
                            },
                            label = { Text("${preset}d", fontSize = 12.sp, fontWeight = FontWeight.SemiBold) },
                            modifier = Modifier.testTag("preset_days_$preset")
                        )
                    }
                    if (!isTrialMode) {
                        FilterChip(
                            selected = effectiveLifetime,
                            onClick = { isLifetime = !isLifetime },
                            label = { Text("Vitalício", fontSize = 12.sp, fontWeight = FontWeight.SemiBold) },
                            modifier = Modifier.testTag("preset_lifetime")
                        )
                    }
                }

                if (!effectiveLifetime) {
                    OutlinedTextField(
                        value = daysText,
                        onValueChange = { input ->
                            val digits = input.filter { it.isDigit() }.take(4)
                            daysText = digits
                        },
                        label = { Text("Dias personalizados (1 a 3650)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("manage_custom_days_input"),
                        shape = RoundedCornerShape(10.dp)
                    )
                }

                // Prévia clara do cálculo exato
                Surface(
                    color = if (selectedTier == "business") BusinessBlueBg else Color(0xFFFFF7ED),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(
                        1.dp,
                        if (selectedTier == "business") Color(0xFFBFDBFE) else Color(0xFFFFEDD5)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            text = previewLabel,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (selectedTier == "business") BusinessBlue else OrangeDeep,
                            modifier = Modifier.testTag("manage_plan_preview")
                        )
                        Text(
                            text = "Substitui datas antigas a partir de hoje — sem somar prazos.",
                            fontSize = 10.5.sp,
                            color = TextSoft
                        )
                    }
                }

                Button(
                    onClick = {
                        val finalDays = parsedDays ?: 30
                        val finalNotes = notesText.trim().ifBlank {
                            when {
                                effectiveLifetime && selectedTier == "business" -> "Business Vitalício concedido pelo Dono"
                                effectiveLifetime -> "Individual Vitalício concedido pelo Dono"
                                isTrialMode && selectedTier == "business" -> "Teste Business ($finalDays dias) liberado pelo Dono"
                                isTrialMode -> "Teste Individual ($finalDays dias) liberado pelo Dono"
                                selectedTier == "business" -> "Business ($finalDays dias) liberado pelo Dono"
                                else -> "Individual ($finalDays dias) liberado pelo Dono"
                            }
                        }
                        onGrantPlanAccess(
                            selectedTier,
                            isTrialMode,
                            finalDays,
                            effectiveLifetime,
                            finalNotes
                        )
                    },
                    enabled = canApplyPlan,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("manage_apply_plan_button"),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (selectedTier == "business") BusinessBlue else GreenSuccess,
                        contentColor = Color.White
                    )
                ) {
                    Icon(imageVector = Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isTrialMode) "Liberar Teste Selecionado" else "Aplicar Plano / Prazo",
                        fontWeight = FontWeight.Bold
                    )
                }

                HorizontalDivider(color = AppBorder)

                // Observações internas
                Text(
                    text = "Observações Internas",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
                OutlinedTextField(
                    value = notesText,
                    onValueChange = { notesText = it },
                    placeholder = { Text("Ex: Pagou Pix em 05/12, combinou renovação...", fontSize = 12.sp) },
                    maxLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("manage_notes_input"),
                    shape = RoundedCornerShape(10.dp)
                )
                OutlinedButton(
                    onClick = { onSaveNotes(notesText.trim()) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("manage_save_notes_button"),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(imageVector = Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Salvar Apenas Nota", fontWeight = FontWeight.SemiBold)
                }

                HorizontalDivider(color = AppBorder)

                // Ações Seguras (Suspender / Remover registro)
                Text(
                    text = "Ações de Segurança da Conta",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )

                if (!subscription.isSuspended()) {
                    if (!confirmSuspend) {
                        OutlinedButton(
                            onClick = {
                                confirmSuspend = true
                                confirmDelete = false
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("manage_suspend_button"),
                            border = BorderStroke(1.dp, RedDanger.copy(alpha = 0.6f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = RedDanger),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(imageVector = Icons.Default.Block, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Suspender Acesso (Mantém Dados)", fontWeight = FontWeight.Bold)
                        }
                    } else {
                        Surface(
                            color = RedSoft,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, RedDanger.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Confirmar suspensão? O cliente perderá o acesso imediatamente, mas agenda, clientes e financeiro continuam intactos.",
                                    fontSize = 11.5.sp,
                                    color = RedDanger,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = { confirmSuspend = false },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Cancelar")
                                    }
                                    Button(
                                        onClick = {
                                            val suspendNote = notesText.trim().ifBlank {
                                                "Acesso suspenso pelo Dono"
                                            }
                                            onSuspend(suspendNote)
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = RedDanger, contentColor = Color.White),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("confirm_suspend_button")
                                    ) {
                                        Text("Confirmar", fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }

                if (!confirmDelete) {
                    TextButton(
                        onClick = {
                            confirmDelete = true
                            confirmSuspend = false
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("manage_delete_record_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = null,
                            tint = TextSoft,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Remover Registro da Lista", color = TextSoft, fontSize = 12.5.sp)
                    }
                } else {
                    Surface(
                        color = WarningAmberBg,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, WarningAmber.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Remover este registro da lista de assinaturas? Use apenas para cadastros antigos ou duplicados. Se o usuário entrar novamente, um novo registro será criado.",
                                fontSize = 11.5.sp,
                                color = Color(0xFF92400E)
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { confirmDelete = false },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Cancelar")
                                }
                                Button(
                                    onClick = onDeleteRecord,
                                    colors = ButtonDefaults.buttonColors(containerColor = WarningAmber, contentColor = Color.White),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("confirm_delete_record_button")
                                ) {
                                    Text("Remover", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
        }
    }
}

@Composable
private fun StatusPill(subscription: UserSubscription) {
    val (bgColor, textColor, text) = when {
        subscription.paymentReported -> Triple(WarningAmberBg, WarningAmber, "PIX AVISADO ⚠️")
        subscription.isSuspended() -> Triple(RedSoft, RedDanger, "BLOQUEADO")
        subscription.isActive() -> Triple(Color(0xFFDCFCE7), GreenSuccess, "ATIVO")
        subscription.isBusinessTrialActive() -> Triple(BusinessBlueSoft, BusinessBlue, "TESTE BUS. (${subscription.remainingTrialDays()}d)")
        subscription.isTrialActive() -> Triple(Color(0xFFFFEDD5), OrangeDeep, "TESTE (${subscription.remainingTrialDays()}d)")
        else -> Triple(Color(0xFFF3F4F6), TextSoft, "EXPIRADO")
    }

    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(bgColor)
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(
            text = text,
            fontSize = 10.sp,
            fontWeight = FontWeight.ExtraBold,
            color = textColor
        )
    }
}

@Composable
private fun AdminPixConfigTab(
    pixConfig: PixConfig,
    onSavePixConfig: (PixConfig) -> Unit
) {
    val context = LocalContext.current
    var pixKey by remember(pixConfig) { mutableStateOf(pixConfig.pixKey) }
    var pixKeyType by remember(pixConfig) { mutableStateOf(pixConfig.pixKeyType) }
    var beneficiaryName by remember(pixConfig) { mutableStateOf(pixConfig.beneficiaryName) }
    var beneficiaryCity by remember(pixConfig) { mutableStateOf(pixConfig.beneficiaryCity) }
    var monthlyPriceStr by remember(pixConfig) { mutableStateOf(String.format(Locale.US, "%.2f", pixConfig.monthlyPrice)) }
    var yearlyPriceStr by remember(pixConfig) { mutableStateOf(String.format(Locale.US, "%.2f", pixConfig.yearlyPrice)) }
    var businessMonthlyPriceStr by remember(pixConfig) { mutableStateOf(String.format(Locale.US, "%.2f", pixConfig.businessMonthlyPrice)) }
    var businessYearlyPriceStr by remember(pixConfig) { mutableStateOf(String.format(Locale.US, "%.2f", pixConfig.businessYearlyPrice)) }
    var supportWhatsApp by remember(pixConfig) { mutableStateOf(pixConfig.supportWhatsApp) }
    var instructions by remember(pixConfig) { mutableStateOf(pixConfig.instructions) }

    var expandedTypeDropdown by remember { mutableStateOf(false) }
    val keyTypes = listOf("E-mail", "Telefone", "CPF", "CNPJ", "Chave Aleatória")

    fun copyPreviewCode() {
        val monthly = monthlyPriceStr.parseFiniteDoubleOrDefault(29.90).coerceAtLeast(0.0)
        val payload = PixPayloadGenerator.generatePixPayload(
            key = pixKey,
            name = beneficiaryName,
            city = beneficiaryCity,
            amount = monthly,
            txId = "ASSINA"
        )
        context.safeCopyToClipboard(
            label = "Pix Copia e Cola",
            text = payload,
            successMessage = "Código Pix Copia e Cola copiado!"
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 12.dp)
            .verticalScroll(rememberScrollState())
    ) {
        Text(
            text = "Configuração do seu Pix de Venda",
            fontWeight = FontWeight.Bold,
            fontSize = 16.sp,
            color = TextPrimary
        )
        Text(
            text = "Todos os usuários do app verão esses dados para efetuar o pagamento.",
            fontSize = 12.sp,
            color = TextSoft
        )

        Spacer(modifier = Modifier.height(14.dp))

        OutlinedTextField(
            value = pixKey,
            onValueChange = { pixKey = it },
            label = { Text("Chave Pix de Recebimento") },
            placeholder = { Text("Ex: seu_email@gmail.com ou CPF") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("admin_pix_key_input"),
            shape = RoundedCornerShape(10.dp)
        )

        Spacer(modifier = Modifier.height(10.dp))

        Box(modifier = Modifier.fillMaxWidth()) {
            OutlinedTextField(
                value = pixKeyType,
                onValueChange = {},
                readOnly = true,
                label = { Text("Tipo da Chave Pix") },
                trailingIcon = {
                    IconButton(onClick = { expandedTypeDropdown = true }) {
                        Icon(imageVector = Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expandedTypeDropdown = true },
                shape = RoundedCornerShape(10.dp)
            )
            DropdownMenu(
                expanded = expandedTypeDropdown,
                onDismissRequest = { expandedTypeDropdown = false }
            ) {
                keyTypes.forEach { type ->
                    DropdownMenuItem(
                        text = { Text(type) },
                        onClick = {
                            pixKeyType = type
                            expandedTypeDropdown = false
                        }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedTextField(
                value = beneficiaryName,
                onValueChange = { beneficiaryName = it },
                label = { Text("Nome do Titular") },
                singleLine = true,
                modifier = Modifier.weight(1.2f),
                shape = RoundedCornerShape(10.dp)
            )

            OutlinedTextField(
                value = beneficiaryCity,
                onValueChange = { beneficiaryCity = it },
                label = { Text("Cidade") },
                singleLine = true,
                modifier = Modifier.weight(0.8f),
                shape = RoundedCornerShape(10.dp)
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedTextField(
                value = monthlyPriceStr,
                onValueChange = { monthlyPriceStr = it },
                label = { Text("Individual Mensal (R$)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(10.dp)
            )

            OutlinedTextField(
                value = yearlyPriceStr,
                onValueChange = { yearlyPriceStr = it },
                label = { Text("Individual Anual (R$)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(10.dp)
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedTextField(
                value = businessMonthlyPriceStr,
                onValueChange = { businessMonthlyPriceStr = it },
                label = { Text("Business Mensal (R$)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier
                    .weight(1f)
                    .testTag("admin_business_monthly_price_input"),
                shape = RoundedCornerShape(10.dp)
            )

            OutlinedTextField(
                value = businessYearlyPriceStr,
                onValueChange = { businessYearlyPriceStr = it },
                label = { Text("Business Anual (R$)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier
                    .weight(1f)
                    .testTag("admin_business_yearly_price_input"),
                shape = RoundedCornerShape(10.dp)
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        OutlinedTextField(
            value = supportWhatsApp,
            onValueChange = { supportWhatsApp = it },
            label = { Text("WhatsApp para Comprovantes (com DDD)") },
            placeholder = { Text("Ex: 5511999999999") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("admin_whatsapp_input"),
            shape = RoundedCornerShape(10.dp)
        )

        Spacer(modifier = Modifier.height(10.dp))

        OutlinedTextField(
            value = instructions,
            onValueChange = { instructions = it },
            label = { Text("Instruções ao Assinante") },
            maxLines = 3,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(10.dp)
        )

        Spacer(modifier = Modifier.height(16.dp))

        OutlinedButton(
            onClick = { copyPreviewCode() },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(10.dp)
        ) {
            Icon(imageVector = Icons.Default.QrCode, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Testar Copia e Cola Pix Gerado")
        }

        Spacer(modifier = Modifier.height(14.dp))

        Button(
            onClick = {
                val monthly = monthlyPriceStr.parseFiniteDoubleOrDefault(29.90).coerceAtLeast(0.0)
                val yearly = yearlyPriceStr.parseFiniteDoubleOrDefault(197.00).coerceAtLeast(0.0)
                val businessMonthly = businessMonthlyPriceStr.parseFiniteDoubleOrDefault(49.90).coerceAtLeast(0.0)
                val businessYearly = businessYearlyPriceStr.parseFiniteDoubleOrDefault(397.00).coerceAtLeast(0.0)
                val updated = pixConfig.copy(
                    pixKey = pixKey.trim(),
                    pixKeyType = pixKeyType,
                    beneficiaryName = beneficiaryName.trim(),
                    beneficiaryCity = beneficiaryCity.trim(),
                    monthlyPrice = monthly,
                    yearlyPrice = yearly,
                    businessMonthlyPrice = businessMonthly,
                    businessYearlyPrice = businessYearly,
                    supportWhatsApp = supportWhatsApp.trim(),
                    instructions = instructions.trim(),
                    updatedAt = System.currentTimeMillis()
                )
                onSavePixConfig(updated)
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("admin_save_pix_config_button"),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = OrangePrimary,
                contentColor = Color.White
            )
        ) {
            Icon(imageVector = Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Salvar Configurações do Pix", fontWeight = FontWeight.Bold, fontSize = 14.sp)
        }

        Spacer(modifier = Modifier.height(24.dp))
    }
}
