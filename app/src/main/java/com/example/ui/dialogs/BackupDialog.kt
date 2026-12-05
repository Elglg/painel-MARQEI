package com.example.ui.dialogs

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DataObject
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.ExitToApp
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.AppBorder
import com.example.ui.theme.GreenSuccess
import com.example.ui.theme.OrangeDeep
import com.example.ui.theme.OrangePrimary
import com.example.ui.theme.OrangeSoft
import com.example.ui.theme.RedDanger
import com.example.ui.theme.RedSoft
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSoft
import com.example.ui.theme.TextSoft2

import com.example.data.repository.DemoRecordsInspection
import com.example.data.repository.LegacyOwnerlessSummary
import com.example.data.repository.ResidualRecordsReview
import com.example.data.model.UserSubscription
import com.example.ui.screens.formatMoney
import com.example.util.MAX_SAFE_IPC_TEXT_LENGTH
import com.example.util.safeCopyToClipboard
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Star

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupDialog(
    onDismiss: () -> Unit,
    onExportJson: () -> String,
    onRestoreJson: (json: String, replaceAll: Boolean, onComplete: (Boolean, String) -> Unit) -> Unit,
    onWipeData: () -> Unit,
    onShowToast: (String) -> Unit = {},
    userEmail: String? = null,
    isSyncing: Boolean = false,
    syncError: String? = null,
    subscription: UserSubscription? = null,
    isAdmin: Boolean = false,
    legacyOwnerlessSummary: LegacyOwnerlessSummary = LegacyOwnerlessSummary(),
    demoRecordsInspection: DemoRecordsInspection = DemoRecordsInspection(),
    residualRecordsReview: ResidualRecordsReview = ResidualRecordsReview(),
    onClaimLegacyOwnerlessData: () -> Unit = {},
    onDiscardLegacyOwnerlessData: () -> Unit = {},
    onRemoveInspectedDemoRecords: () -> Unit = {},
    onRemoveSelectedResidualRecords: (clientIds: Set<String>, serviceIds: Set<String>) -> Unit = { _, _ -> },
    onOpenPixSheet: () -> Unit = {},
    onOpenAdminPanel: () -> Unit = {},
    onSignOut: () -> Unit = {},
    onForceSync: () -> Unit = {},
    onExportJsonAsync: (suspend () -> String)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var showRestoreSheet by remember { mutableStateOf(false) }
    var restoreJsonText by remember { mutableStateOf("") }
    var replaceAllOnRestore by remember { mutableStateOf(true) }
    var showConfirmWipeDialog by remember { mutableStateOf(false) }
    var showResidualReviewSheet by remember { mutableStateOf(false) }
    var selectedResidualClientIds by remember(residualRecordsReview) { mutableStateOf(emptySet<String>()) }
    var selectedResidualServiceIds by remember(residualRecordsReview) { mutableStateOf(emptySet<String>()) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color.White,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 18.dp)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 24.dp)
                .testTag("backup_sheet")
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Backup & Dados",
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
                IconButton(onClick = onDismiss) {
                    Icon(imageVector = Icons.Default.Close, contentDescription = "Fechar")
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // SECTION 0: LOCAL STORAGE / CLOUD DATABASE
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFF0FDF4)),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFBBF7D0))
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(androidx.compose.foundation.shape.CircleShape)
                                    .background(Color(0xFFDCFCE7)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CloudDone,
                                    contentDescription = null,
                                    tint = Color(0xFF16A34A),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (!userEmail.isNullOrBlank()) "Nuvem Firebase Firestore" else "Banco de Dados Local (Room)",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = Color(0xFF166534),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (!userEmail.isNullOrBlank()) "Sincronização em tempo real ativa" else "Armazenamento seguro no aparelho",
                                    fontSize = 11.5.sp,
                                    color = Color(0xFF15803D),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (!userEmail.isNullOrBlank() && syncError != null) Color(0xFFEF4444) else if (isSyncing) OrangePrimary else Color(0xFF22C55E))
                                .padding(horizontal = 7.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = if (!userEmail.isNullOrBlank()) {
                                    if (syncError != null) "Erro de rede" else if (isSyncing) "Sincronizando..." else "Online"
                                } else {
                                    "Modo Local"
                                },
                                fontSize = 10.5.sp,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    if (!userEmail.isNullOrBlank() && syncError != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "⚠️ $syncError",
                            fontSize = 11.5.sp,
                            color = Color(0xFFDC2626),
                            fontWeight = FontWeight.Medium
                        )
                    }

                    if (!userEmail.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "Conta Google: $userEmail",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color(0xFF166534)
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = onForceSync,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 38.dp),
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A))
                            ) {
                                Icon(imageVector = Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Sincronizar", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }

                            OutlinedButton(
                                onClick = onSignOut,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 38.dp),
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = RedDanger),
                                border = androidx.compose.foundation.BorderStroke(1.dp, RedSoft)
                            ) {
                                Icon(imageVector = Icons.Default.ExitToApp, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Sair da conta", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    } else {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "Seus clientes, agendamentos e transações estão salvos localmente e serão sincronizados com sua conta Google.",
                            fontSize = 12.sp,
                            color = Color(0xFF166534),
                            lineHeight = 16.sp
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Cartão de Assinatura & Licença Pix
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF7ED)),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFFFEDD5))
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Star,
                                contentDescription = null,
                                tint = OrangePrimary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Plano & Assinatura Pix",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.5.sp,
                                color = OrangeDeep
                            )
                        }

                        val statusLabel = when {
                            subscription?.isActive() == true -> "Ativo"
                            subscription?.isBusinessTrialActive() == true -> "${subscription.remainingTrialDays()}d Teste Business"
                            subscription?.isTrialActive() == true -> "${subscription.remainingTrialDays()}d de Teste"
                            subscription?.isSuspended() == true -> "Suspenso"
                            else -> "Expirado"
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(
                                    when {
                                        subscription?.isActive() == true -> Color(0xFF22C55E)
                                        subscription?.isBusinessTrialActive() == true -> Color(0xFF1D4ED8)
                                        else -> OrangePrimary
                                    }
                                )
                                .padding(horizontal = 7.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = statusLabel,
                                fontSize = 10.5.sp,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = when {
                            subscription?.isActive() == true ->
                                "${subscription.formattedPlanName()} ativo até ${subscription.formattedExpiration()}."
                            subscription?.isBusinessTrialActive() == true ->
                                "Você está no Teste Business liberado pelo Dono (termina em ${subscription.formattedExpiration()})."
                            subscription?.isTrialActive() == true ->
                                "Você está no período de demonstração gratuita (termina em ${subscription.formattedExpiration()})."
                            else ->
                                "Sua licença precisa ser renovada via Pix para liberar novos agendamentos."
                        },
                        fontSize = 12.sp,
                        color = TextPrimary,
                        lineHeight = 16.sp
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                onDismiss()
                                onOpenPixSheet()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 38.dp),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = OrangePrimary)
                        ) {
                            Text("Ver Pix / Assinar", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }

                        if (isAdmin) {
                            OutlinedButton(
                                onClick = {
                                    onDismiss()
                                    onOpenAdminPanel()
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 38.dp),
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFD97706))
                            ) {
                                Icon(imageVector = Icons.Default.AdminPanelSettings, contentDescription = null, tint = Color(0xFFD97706), modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Painel Dono", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFFD97706), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "Além da nuvem, você pode gerar arquivos de backup offline para levar seus dados para outro dispositivo a qualquer momento.",
                fontSize = 12.5.sp,
                color = TextSoft
            )

            Spacer(modifier = Modifier.height(18.dp))

            // SECTION 1: EXPORT BACKUP
            Text("Exportar Cópia de Segurança", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
            Spacer(modifier = Modifier.height(8.dp))

            Button(
                onClick = {
                    scope.launch {
                        try {
                            val json = withContext(Dispatchers.Default) {
                                onExportJsonAsync?.invoke() ?: onExportJson()
                            }
                            if (json.length > MAX_SAFE_IPC_TEXT_LENGTH) {
                                onShowToast("Backup grande demais para compartilhamento direto via texto. Reduza ou remova a imagem de perfil.")
                                return@launch
                            }
                            val sendIntent = Intent().apply {
                                action = Intent.ACTION_SEND
                                putExtra(Intent.EXTRA_TEXT, json)
                                type = "text/plain"
                            }
                            val shareIntent = Intent.createChooser(sendIntent, "Exportar backup do MARQEI")
                            context.startActivity(shareIntent)
                        } catch (_: Throwable) {
                            onShowToast("Não foi possível abrir o compartilhamento.")
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("export_backup_button"),
                shape = RoundedCornerShape(11.dp),
                colors = ButtonDefaults.buttonColors(containerColor = OrangePrimary)
            ) {
                Icon(imageVector = Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Exportar e compartilhar backup", fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
            }

            Spacer(modifier = Modifier.height(8.dp))

            OutlinedButton(
                onClick = {
                    scope.launch {
                        try {
                            val json = withContext(Dispatchers.Default) {
                                onExportJsonAsync?.invoke() ?: onExportJson()
                            }
                            context.safeCopyToClipboard(
                                label = "Backup Agendamentos",
                                text = json,
                                successMessage = "Backup completo copiado para a área de transferência!",
                                showFeedback = { msg -> onShowToast(msg) }
                            )
                        } catch (_: Throwable) {
                            onShowToast("Não foi possível gerar o backup para cópia.")
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp),
                shape = RoundedCornerShape(11.dp),
                border = androidx.compose.foundation.BorderStroke(1.2.dp, AppBorder)
            ) {
                Icon(imageVector = Icons.Default.DataObject, contentDescription = null, tint = TextSoft, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Copiar texto do backup (JSON)", fontWeight = FontWeight.SemiBold, color = TextPrimary, fontSize = 13.sp)
            }

            Spacer(modifier = Modifier.height(22.dp))

            // SECTION 2: RESTORE BACKUP
            Text("Restaurar Cópia de Segurança", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                "Recupere todos os clientes, histórico de atendimentos, preços e produtos a partir de um backup.",
                fontSize = 12.5.sp,
                color = TextSoft
            )
            Spacer(modifier = Modifier.height(8.dp))

            Button(
                onClick = { showRestoreSheet = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("open_restore_button"),
                shape = RoundedCornerShape(11.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E88E5))
            ) {
                Icon(imageVector = Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Restaurar backup agora", fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
            }

            // Safe Quarantine Recovery Panel (shown ONLY if pre-migration ownerless records exist locally)
            if (legacyOwnerlessSummary.totalCount > 0) {
                Spacer(modifier = Modifier.height(18.dp))
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("legacy_ownerless_recovery_card"),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFEFF6FF)),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFBFDBFE))
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = "Registros locais antigos detectados",
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF1E3A8A)
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Foram encontrados ${legacyOwnerlessSummary.clientsCount} clientes, ${legacyOwnerlessSummary.appointmentsCount} agendamentos e ${legacyOwnerlessSummary.transactionsCount} lançamentos salvos antes da separação de contas. Eles permanecem isolados por segurança.",
                            fontSize = 12.sp,
                            color = Color(0xFF1E40AF),
                            lineHeight = 16.sp
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = onClaimLegacyOwnerlessData,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 40.dp)
                                    .testTag("claim_legacy_data_button"),
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1D4ED8))
                            ) {
                                Text("Importar p/ conta", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            OutlinedButton(
                                onClick = onDiscardLegacyOwnerlessData,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 40.dp)
                                    .testTag("discard_legacy_data_button"),
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF93C5FD))
                            ) {
                                Text("Descartar antigos", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF1E3A8A), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }

            // Safe Separation Panel for Pre-existing Legacy Demo Records (never auto-deletes)
            if (demoRecordsInspection.totalCount > 0) {
                Spacer(modifier = Modifier.height(18.dp))
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("legacy_demo_separation_card"),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = OrangeSoft),
                    border = androidx.compose.foundation.BorderStroke(1.dp, OrangePrimary.copy(alpha = 0.4f))
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = "Registros antigos de demonstração encontrados",
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = OrangeDeep
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        val previewNames = demoRecordsInspection.clients.take(3).joinToString(", ") { it.name }
                        val details = buildString {
                            append("Identificamos ${demoRecordsInspection.totalCount} registro(s) marcados como demonstração")
                            if (previewNames.isNotBlank()) {
                                append(" (ex.: $previewNames)")
                            }
                            append(". Seus dados reais não foram alterados.")
                        }
                        Text(
                            text = details,
                            fontSize = 12.sp,
                            color = TextPrimary,
                            lineHeight = 16.sp
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = onRemoveInspectedDemoRecords,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 42.dp)
                                .testTag("remove_inspected_demo_button"),
                            shape = RoundedCornerShape(8.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, OrangePrimary)
                        ) {
                            Text("Remover somente registros de demonstração", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = OrangeDeep, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }

            if (residualRecordsReview.totalCount > 0) {
                Spacer(modifier = Modifier.height(14.dp))
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("residual_records_review_card"),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFFFFBEB)),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFFDE68A))
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = "Revisar serviços padrão e clientes DDD 11",
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF92400E)
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Identificamos ${residualRecordsReview.templateServices.size} serviço(s) de catálogo padrão e ${residualRecordsReview.ddd11Clients.size} cliente(s) com DDD 11 sincronizados na conta. Revise o que deseja manter ou remover da conta e da nuvem.",
                            fontSize = 12.sp,
                            color = TextPrimary,
                            lineHeight = 16.sp
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = { showResidualReviewSheet = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 42.dp)
                                .testTag("open_residual_cleanup_button"),
                            shape = RoundedCornerShape(8.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFD97706))
                        ) {
                            Text(
                                "Revisar e limpar itens antigos",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF92400E),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // SECTION 4: WIPE ALL DATA
            OutlinedButton(
                onClick = { showConfirmWipeDialog = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp),
                shape = RoundedCornerShape(11.dp),
                colors = ButtonDefaults.outlinedButtonColors(containerColor = RedSoft, contentColor = RedDanger),
                border = null
            ) {
                Icon(imageVector = Icons.Default.DeleteForever, contentDescription = null, tint = RedDanger, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Apagar todos os dados do aplicativo", fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
        }
    }

    // Modal Sheet to Paste/Enter JSON to Restore
    if (showRestoreSheet) {
        val restoreSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showRestoreSheet = false },
            sheetState = restoreSheetState,
            containerColor = Color.White,
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
            contentWindowInsets = { WindowInsets(0, 0, 0, 0) }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 18.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 24.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Restaurar Backup JSON", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                    IconButton(onClick = { showRestoreSheet = false }) {
                        Icon(imageVector = Icons.Default.Close, contentDescription = "Fechar")
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    "Cole o conteúdo do backup JSON exportado anteriormente:",
                    fontSize = 13.sp,
                    color = TextSoft
                )

                Spacer(modifier = Modifier.height(10.dp))

                // Paste from clipboard button
                OutlinedButton(
                    onClick = {
                        try {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            val clip = clipboard?.primaryClip
                            val text = if (clip != null && clip.itemCount > 0) {
                                clip.getItemAt(0)?.coerceToText(context)?.toString()
                            } else {
                                null
                            }
                            if (!text.isNullOrBlank()) {
                                restoreJsonText = text
                                onShowToast("Texto colado da área de transferência!")
                            } else {
                                onShowToast("A área de transferência está vazia.")
                            }
                        } catch (_: Throwable) {
                            onShowToast("Não foi possível ler a área de transferência.")
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(42.dp),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(imageVector = Icons.Default.ContentPaste, contentDescription = null, tint = TextSoft, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Colar da área de transferência", fontSize = 13.sp, color = TextPrimary, fontWeight = FontWeight.SemiBold)
                }

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = restoreJsonText,
                    onValueChange = { restoreJsonText = it },
                    label = { Text("Conteúdo JSON do backup") },
                    placeholder = { Text("{\n  \"version\": 2,\n  \"clients\": [...]\n}") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp)
                        .testTag("restore_json_input"),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = Color(0xFFFAFAFB),
                        unfocusedContainerColor = Color(0xFFFAFAFB),
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        focusedLabelColor = OrangePrimary,
                        unfocusedLabelColor = TextSoft,
                        focusedBorderColor = OrangePrimary,
                        unfocusedBorderColor = AppBorder
                    )
                )

                Spacer(modifier = Modifier.height(14.dp))

                // Replace vs Merge toggle
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFF7F7F9)),
                    border = androidx.compose.foundation.BorderStroke(1.dp, AppBorder)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Substituir dados atuais",
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary
                            )
                            Text(
                                text = if (replaceAllOnRestore) "Substitui totalmente o banco pelo backup" else "Acrescenta registros sem apagar os existentes",
                                fontSize = 12.sp,
                                color = TextSoft
                            )
                        }

                        Switch(
                            checked = replaceAllOnRestore,
                            onCheckedChange = { replaceAllOnRestore = it },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = OrangePrimary
                            )
                        )
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                Button(
                    onClick = {
                        if (restoreJsonText.isBlank()) {
                            onShowToast("Cole o texto JSON antes de restaurar.")
                            return@Button
                        }
                        onRestoreJson(restoreJsonText, replaceAllOnRestore) { success, msg ->
                            if (success) {
                                showRestoreSheet = false
                                onDismiss()
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("confirm_restore_button"),
                    shape = RoundedCornerShape(11.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = OrangePrimary)
                ) {
                    Icon(imageVector = Icons.Default.Upload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Confirmar Restauração", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
            }
        }
    }

    // Confirmation dialog before wiping all data
    if (showConfirmWipeDialog) {
        AlertDialog(
            onDismissRequest = { showConfirmWipeDialog = false },
            title = { Text("Apagar todos os dados?", fontWeight = FontWeight.Bold, color = TextPrimary) },
            text = { Text("Essa ação removerá permanentemente todos os clientes, agendamentos, serviços e lançamentos financeiros do aplicativo. Deseja continuar?", color = TextPrimary) },
            confirmButton = {
                Button(
                    onClick = {
                        showConfirmWipeDialog = false
                        onWipeData()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RedDanger)
                ) {
                    Text("Sim, apagar tudo", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmWipeDialog = false }) {
                    Text("Cancelar", color = TextPrimary, fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    if (showResidualReviewSheet) {
        val reviewSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val totalSelected = selectedResidualClientIds.size + selectedResidualServiceIds.size
        ModalBottomSheet(
            onDismissRequest = { showResidualReviewSheet = false },
            sheetState = reviewSheetState,
            containerColor = Color.White,
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
            contentWindowInsets = { WindowInsets(0, 0, 0, 0) }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 18.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 24.dp)
                    .testTag("residual_review_sheet")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Limpeza Seletiva de Resquícios",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                    IconButton(onClick = { showResidualReviewSheet = false }) {
                        Icon(imageVector = Icons.Default.Close, contentDescription = "Fechar")
                    }
                }

                Text(
                    text = "Marque apenas os serviços ou clientes que você não cadastrou. Itens desmarcados permanecem salvos normalmente.",
                    fontSize = 12.5.sp,
                    color = TextSoft,
                    lineHeight = 17.sp
                )

                if (residualRecordsReview.templateServices.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Serviços (${residualRecordsReview.templateServices.size})",
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                        val allServicesSelected = residualRecordsReview.templateServices.all { it.id in selectedResidualServiceIds }
                        TextButton(
                            onClick = {
                                selectedResidualServiceIds = if (allServicesSelected) {
                                    emptySet()
                                } else {
                                    residualRecordsReview.templateServices.map { it.id }.toSet()
                                }
                            }
                        ) {
                            Text(
                                text = if (allServicesSelected) "Desmarcar todos" else "Marcar todos",
                                fontSize = 12.sp,
                                color = OrangeDeep,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFFFAFAFB)),
                        border = androidx.compose.foundation.BorderStroke(1.dp, AppBorder)
                    ) {
                        Column {
                            residualRecordsReview.templateServices.forEachIndexed { idx, srv ->
                                val checked = srv.id in selectedResidualServiceIds
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            selectedResidualServiceIds = if (checked) {
                                                selectedResidualServiceIds - srv.id
                                            } else {
                                                selectedResidualServiceIds + srv.id
                                            }
                                        }
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = checked,
                                        onCheckedChange = { isChecked ->
                                            selectedResidualServiceIds = if (isChecked) {
                                                selectedResidualServiceIds + srv.id
                                            } else {
                                                selectedResidualServiceIds - srv.id
                                            }
                                        },
                                        colors = CheckboxDefaults.colors(checkedColor = OrangePrimary)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = srv.name,
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = formatMoney(srv.price),
                                            fontSize = 12.sp,
                                            color = OrangeDeep,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                }
                                if (idx < residualRecordsReview.templateServices.size - 1) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(1.dp)
                                            .background(AppBorder)
                                    )
                                }
                            }
                        }
                    }
                }

                if (residualRecordsReview.ddd11Clients.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Clientes DDD 11 (${residualRecordsReview.ddd11Clients.size})",
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                        val allClientsSelected = residualRecordsReview.ddd11Clients.all { it.id in selectedResidualClientIds }
                        TextButton(
                            onClick = {
                                selectedResidualClientIds = if (allClientsSelected) {
                                    emptySet()
                                } else {
                                    residualRecordsReview.ddd11Clients.map { it.id }.toSet()
                                }
                            }
                        ) {
                            Text(
                                text = if (allClientsSelected) "Desmarcar todos" else "Marcar todos",
                                fontSize = 12.sp,
                                color = OrangeDeep,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFFFAFAFB)),
                        border = androidx.compose.foundation.BorderStroke(1.dp, AppBorder)
                    ) {
                        Column {
                            residualRecordsReview.ddd11Clients.forEachIndexed { idx, client ->
                                val checked = client.id in selectedResidualClientIds
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            selectedResidualClientIds = if (checked) {
                                                selectedResidualClientIds - client.id
                                            } else {
                                                selectedResidualClientIds + client.id
                                            }
                                        }
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = checked,
                                        onCheckedChange = { isChecked ->
                                            selectedResidualClientIds = if (isChecked) {
                                                selectedResidualClientIds + client.id
                                            } else {
                                                selectedResidualClientIds - client.id
                                            }
                                        },
                                        colors = CheckboxDefaults.colors(checkedColor = OrangePrimary)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = client.name,
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = client.phone,
                                            fontSize = 12.sp,
                                            color = TextSoft
                                        )
                                    }
                                }
                                if (idx < residualRecordsReview.ddd11Clients.size - 1) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(1.dp)
                                            .background(AppBorder)
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                Button(
                    onClick = {
                        onRemoveSelectedResidualRecords(selectedResidualClientIds, selectedResidualServiceIds)
                        selectedResidualClientIds = emptySet()
                        selectedResidualServiceIds = emptySet()
                        showResidualReviewSheet = false
                    },
                    enabled = totalSelected > 0,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("confirm_residual_cleanup_button"),
                    shape = RoundedCornerShape(11.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = RedDanger)
                ) {
                    Icon(imageVector = Icons.Default.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (totalSelected > 0) "Remover selecionados ($totalSelected)" else "Selecione itens para remover",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.5.sp
                    )
                }
            }
        }
    }
}
