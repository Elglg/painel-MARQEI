package com.example.ui.dialogs

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.HourglassEmpty
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Payment
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.QrCode
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminPanelDialog(
    allSubscriptions: List<UserSubscription>,
    pixConfig: PixConfig,
    currentAdminEmail: String?,
    onUpdateSubscription: (userId: String, status: String, validUntil: Long, planType: String, notes: String) -> Unit,
    onExtendTrial: (userId: String, extraDays: Int) -> Unit,
    onSavePixConfig: (PixConfig) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedTab by remember { mutableIntStateOf(0) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFFF7F7FA),
        dragHandle = null,
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
        modifier = Modifier
            .fillMaxHeight(0.92f)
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
                            text = "Gestão de Clientes & Pagamentos Pix",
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

            // Tab Content
            if (selectedTab == 0) {
                AdminUsersTab(
                    subscriptions = allSubscriptions,
                    onUpdateSubscription = onUpdateSubscription,
                    onExtendTrial = onExtendTrial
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
    onUpdateSubscription: (userId: String, status: String, validUntil: Long, planType: String, notes: String) -> Unit,
    onExtendTrial: (userId: String, extraDays: Int) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var filterMode by remember { mutableStateOf("all") } // "all", "pending", "trial", "active", "suspended"

    val pendingCount = subscriptions.count { it.paymentReported }
    val trialCount = subscriptions.count { it.isTrialActive() }
    val activeCount = subscriptions.count { it.isActive() }
    val blockedCount = subscriptions.count { it.isSuspended() || it.isExpired() }

    val filteredList = remember(subscriptions, searchQuery, filterMode) {
        subscriptions.filter { sub ->
            val matchQuery = searchQuery.isBlank() ||
                    sub.userEmail.contains(searchQuery, ignoreCase = true) ||
                    sub.userName.contains(searchQuery, ignoreCase = true) ||
                    sub.userId.contains(searchQuery, ignoreCase = true)

            val matchFilter = when (filterMode) {
                "pending" -> sub.paymentReported
                "trial" -> sub.isTrialActive()
                "active" -> sub.isActive()
                "suspended" -> sub.isSuspended() || sub.isExpired()
                else -> true
            }

            matchQuery && matchFilter
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        // Métricas Rápidas
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MetricBadge(label = "Total", count = subscriptions.size, color = TextPrimary, modifier = Modifier.weight(1f))
            MetricBadge(label = "Em Teste", count = trialCount, color = Color(0xFFD97706), modifier = Modifier.weight(1f))
            MetricBadge(label = "Ativos", count = activeCount, color = GreenSuccess, modifier = Modifier.weight(1f))
            MetricBadge(label = "Bloqueados", count = blockedCount, color = RedDanger, modifier = Modifier.weight(1f))
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Busca
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Buscar por email ou nome...", fontSize = 13.sp) },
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

        // Filtros
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChip(
                selected = filterMode == "all",
                onClick = { filterMode = "all" },
                label = { Text("Todos (${subscriptions.size})", fontSize = 12.sp) }
            )
            if (pendingCount > 0) {
                FilterChip(
                    selected = filterMode == "pending",
                    onClick = { filterMode = "pending" },
                    label = { Text("⚠️ Pagamentos ($pendingCount)", fontSize = 12.sp, fontWeight = FontWeight.Bold) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = Color(0xFFFEF3C7),
                        selectedLabelColor = Color(0xFFB45309)
                    )
                )
            }
            FilterChip(
                selected = filterMode == "trial",
                onClick = { filterMode = "trial" },
                label = { Text("Em Teste ($trialCount)", fontSize = 12.sp) }
            )
            FilterChip(
                selected = filterMode == "active",
                onClick = { filterMode = "active" },
                label = { Text("Ativos ($activeCount)", fontSize = 12.sp) }
            )
            FilterChip(
                selected = filterMode == "suspended",
                onClick = { filterMode = "suspended" },
                label = { Text("Bloqueados ($blockedCount)", fontSize = 12.sp) }
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Lista de Usuários
        if (filteredList.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (subscriptions.isEmpty()) "Nenhum usuário cadastrado ainda." else "Nenhum usuário encontrado com os filtros.",
                    fontSize = 13.sp,
                    color = TextSoft
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                itemsIndexed(filteredList, key = { index, sub -> "${index}_${sub.userId}" }) { _, sub ->
                    UserSubscriptionCard(
                        subscription = sub,
                        onUpdateSubscription = onUpdateSubscription,
                        onExtendTrial = onExtendTrial
                    )
                }
            }
        }
    }
}

@Composable
private fun MetricBadge(label: String, count: Int, color: Color, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, AppBorder)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 6.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(text = count.toString(), fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, color = color)
            Text(text = label, fontSize = 10.sp, color = TextSoft, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun UserSubscriptionCard(
    subscription: UserSubscription,
    onUpdateSubscription: (userId: String, status: String, validUntil: Long, planType: String, notes: String) -> Unit,
    onExtendTrial: (userId: String, extraDays: Int) -> Unit
) {
    var showActionDialog by remember { mutableStateOf(false) }
    val now = System.currentTimeMillis()
    val sdf = SimpleDateFormat("dd/MM/yyyy", Locale("pt", "BR"))

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("user_sub_card_${subscription.userId}"),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(
            width = if (subscription.paymentReported) 1.5.dp else 1.dp,
            color = if (subscription.paymentReported) Color(0xFFF59E0B) else AppBorder
        )
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            // Header do Card
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(OrangeSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Person,
                            contentDescription = null,
                            tint = OrangeDeep,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = subscription.userName.ifBlank { subscription.userEmail.substringBefore("@") },
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = subscription.userEmail,
                            fontSize = 11.5.sp,
                            color = TextSoft,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Badges de Plano & Status
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (subscription.isBusinessPlan()) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color(0xFFDBEAFE))
                                .padding(horizontal = 7.dp, vertical = 3.dp)
                                .testTag("admin_business_badge_${subscription.userId}")
                        ) {
                            Text(
                                text = "BUSINESS",
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFF1D4ED8)
                            )
                        }
                    }
                    StatusPill(subscription)
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Aviso de Pagamento Informado pelo Cliente
            if (subscription.paymentReported) {
                Surface(
                    color = Color(0xFFFEF3C7),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, Color(0xFFFDE68A)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Payment,
                            contentDescription = null,
                            tint = Color(0xFFB45309),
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

            // Informações de Validade e Plano
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${subscription.formattedPlanName()} · " + when (subscription.status) {
                        "active" -> {
                            if (subscription.validUntil <= 0L) "Sem vencimento"
                            else "Válido até: ${sdf.format(Date(subscription.validUntil.coerceAtLeast(0L)))}"
                        }
                        "trial" -> "Teste até: ${sdf.format(Date(subscription.trialEndDate.coerceAtLeast(0L)))} (${subscription.remainingTrialDays()}d)"
                        "suspended" -> "Suspenso pelo Dono"
                        else -> "Expirado"
                    },
                    fontSize = 12.sp,
                    color = TextSoft
                )

                if (subscription.notes.isNotBlank()) {
                    Text(
                        text = subscription.notes,
                        fontSize = 11.sp,
                        color = TextSoft,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Botões de Ação Rápida
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Liberar 30 Dias (Ativação Padrão)
                Button(
                    onClick = {
                        val baseTime = maxOf(now, subscription.validUntil)
                        val thirtyDays = 30L * 24 * 60 * 60 * 1000
                        onUpdateSubscription(
                            subscription.userId,
                            "active",
                            baseTime + thirtyDays,
                            "mensal",
                            "Liberado 30 dias via Pix"
                        )
                    },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 38.dp)
                        .testTag("btn_liberar_30d_${subscription.userId}"),
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = GreenSuccess,
                        contentColor = Color.White
                    ),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    Icon(imageVector = Icons.Default.Check, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(text = "+30 Dias", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }

                // Mais Opções (1 Ano, Vitalício, Dar +7 dias, Bloquear)
                OutlinedButton(
                    onClick = { showActionDialog = true },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 38.dp)
                        .testTag("btn_mais_opcoes_${subscription.userId}"),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, AppBorder),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = if (subscription.isSuspended()) "Desbloquear / Mais" else "Ações...",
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

    if (showActionDialog) {
        AlertDialog(
            onDismissRequest = { showActionDialog = false },
            title = {
                Text(
                    text = "Ações para ${subscription.userName.ifBlank { subscription.userEmail }}",
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                )
            },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = "Escolha a alteração de acesso para este assinante (seus dados permanecerão 100% salvos):",
                        fontSize = 12.5.sp,
                        color = TextSoft
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    Text(
                        text = "PLANO BUSINESS (Equipe + Agendamento por Link)",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF1D4ED8)
                    )

                    Button(
                        onClick = {
                            val baseTime = maxOf(now, subscription.validUntil)
                            val thirtyDays = 30L * 24 * 60 * 60 * 1000
                            onUpdateSubscription(
                                subscription.userId,
                                "active",
                                baseTime + thirtyDays,
                                "business_mensal",
                                "Plano Business Mensal ativado via Pix"
                            )
                            showActionDialog = false
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("btn_liberar_business_mensal_${subscription.userId}"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF1D4ED8),
                            contentColor = Color.White
                        )
                    ) {
                        Text("💼 Liberar Business Mensal (+30d)", fontWeight = FontWeight.Bold)
                    }

                    OutlinedButton(
                        onClick = {
                            val baseTime = maxOf(now, subscription.validUntil)
                            val oneYear = 365L * 24 * 60 * 60 * 1000
                            onUpdateSubscription(
                                subscription.userId,
                                "active",
                                baseTime + oneYear,
                                "business_anual",
                                "Plano Business Anual ativado via Pix"
                            )
                            showActionDialog = false
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("btn_liberar_business_anual_${subscription.userId}"),
                        border = BorderStroke(1.dp, Color(0xFF1D4ED8))
                    ) {
                        Text("🏢 Liberar Business Anual (+365d)", fontWeight = FontWeight.Bold, color = Color(0xFF1D4ED8))
                    }

                    OutlinedButton(
                        onClick = {
                            onUpdateSubscription(
                                subscription.userId,
                                "active",
                                0L,
                                "business_vitalicio",
                                "Plano Business Vitalício concedido pelo Dono"
                            )
                            showActionDialog = false
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("btn_liberar_business_vitalicio_${subscription.userId}"),
                        border = BorderStroke(1.dp, Color(0xFF1D4ED8))
                    ) {
                        Text("👑 Conceder Business Vitalício", fontWeight = FontWeight.Bold, color = Color(0xFF1D4ED8))
                    }

                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "PLANO INDIVIDUAL",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = OrangeDeep
                    )

                    // Liberar 1 Ano
                    OutlinedButton(
                        onClick = {
                            val baseTime = maxOf(now, subscription.validUntil)
                            val oneYear = 365L * 24 * 60 * 60 * 1000
                            onUpdateSubscription(
                                subscription.userId,
                                "active",
                                baseTime + oneYear,
                                "anual",
                                "Plano Anual ativado via Pix"
                            )
                            showActionDialog = false
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("⭐ Liberar Individual 1 Ano (+365 Dias)", fontWeight = FontWeight.Bold)
                    }

                    // Liberar Vitalício
                    OutlinedButton(
                        onClick = {
                            onUpdateSubscription(
                                subscription.userId,
                                "active",
                                0L,
                                "vitalicio",
                                "Acesso Vitalício concedido pelo Dono"
                            )
                            showActionDialog = false
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("♾️ Conceder Individual Vitalício")
                    }

                    // Dar +7 Dias de Teste
                    OutlinedButton(
                        onClick = {
                            onExtendTrial(subscription.userId, 7)
                            showActionDialog = false
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("🎁 Dar +7 Dias de Demonstração")
                    }

                    // ========================================================
                    // REQUISITO CRÍTICO: BLOQUEAR SEM EXCLUIR DADOS
                    // ========================================================
                    if (!subscription.isSuspended()) {
                        Button(
                            onClick = {
                                onUpdateSubscription(
                                    subscription.userId,
                                    "suspended",
                                    0L,
                                    subscription.planType,
                                    "Acesso bloqueado por falta de pagamento"
                                )
                                showActionDialog = false
                            },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = RedDanger,
                                contentColor = Color.White
                            )
                        ) {
                            Icon(imageVector = Icons.Default.Block, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("🚫 Bloquear Acesso (Mantém Dados)", fontWeight = FontWeight.Bold)
                        }
                    } else {
                        Button(
                            onClick = {
                                val thirtyDays = 30L * 24 * 60 * 60 * 1000
                                onUpdateSubscription(
                                    subscription.userId,
                                    "active",
                                    now + thirtyDays,
                                    "mensal",
                                    "Acesso reativado pelo Dono"
                                )
                                showActionDialog = false
                            },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = GreenSuccess,
                                contentColor = Color.White
                            )
                        ) {
                            Icon(imageVector = Icons.Default.LockOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("🔓 Desbloquear e Ativar (30 dias)", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showActionDialog = false }) {
                    Text("Cancelar")
                }
            }
        )
    }
}

@Composable
private fun StatusPill(subscription: UserSubscription) {
    val (bgColor, textColor, text) = when {
        subscription.paymentReported -> Triple(Color(0xFFFEF3C7), Color(0xFFB45309), "PIX AVISADO ⚠️")
        subscription.isSuspended() -> Triple(RedSoft, RedDanger, "BLOQUEADO")
        subscription.isActive() -> Triple(Color(0xFFDCFCE7), GreenSuccess, "ATIVO")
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

        // Chave Pix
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

        // Tipo de Chave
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

        // Titular e Cidade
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

        // Preço Individual Mensal e Anual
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

        // Preço Business Mensal e Anual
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

        // WhatsApp para receber comprovantes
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

        // Instruções
        OutlinedTextField(
            value = instructions,
            onValueChange = { instructions = it },
            label = { Text("Instruções ao Assinante") },
            maxLines = 3,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(10.dp)
        )

        Spacer(modifier = Modifier.height(16.dp))

        // Testar Copia e Cola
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

        // Botão Salvar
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
