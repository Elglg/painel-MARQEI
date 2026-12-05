package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ExitToApp
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.QrCode
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.PixConfig
import com.example.data.model.StaffWorkspaceLink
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
import com.example.util.safeCopyToClipboard
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun BlockedAccessScreen(
    subscription: UserSubscription?,
    pixConfig: PixConfig,
    userEmail: String?,
    isReportingPayment: Boolean = false,
    onReportPayment: () -> Unit,
    onRefreshAccess: () -> Unit,
    onSignOut: () -> Unit,
    onOpenAdminPanel: (() -> Unit)? = null,
    staffWorkspaces: List<StaffWorkspaceLink> = emptyList(),
    onEnterStaffWorkspace: (StaffWorkspaceLink) -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isCheckingAccess by remember { mutableStateOf(false) }
    var selectedTier by remember(subscription?.planType) {
        mutableStateOf(if (subscription?.isBusinessPlan() == true) "business" else "individual")
    }
    var selectedBilling by remember { mutableStateOf("mensal") }

    val isSuspended = subscription?.isSuspended() == true
    val currentPrice = when {
        selectedTier == "business" && selectedBilling == "anual" -> pixConfig.businessYearlyPrice
        selectedTier == "business" -> pixConfig.businessMonthlyPrice
        selectedBilling == "anual" -> pixConfig.yearlyPrice
        else -> pixConfig.monthlyPrice
    }
    val planLabel = when {
        selectedTier == "business" && selectedBilling == "anual" -> "Plano Business Anual"
        selectedTier == "business" -> "Plano Business Mensal"
        selectedBilling == "anual" -> "Plano Individual Anual"
        else -> "Plano Individual Mensal"
    }

    val pixCopiaECola = remember(pixConfig, currentPrice) {
        PixPayloadGenerator.generatePixPayload(
            key = pixConfig.pixKey,
            name = pixConfig.beneficiaryName,
            city = pixConfig.beneficiaryCity,
            amount = currentPrice,
            txId = "ASSINA"
        )
    }

    fun copyToClipboard(label: String, text: String) {
        context.safeCopyToClipboard(
            label = label,
            text = text,
            successMessage = "$label copiado para a área de transferência!"
        )
    }

    fun openWhatsAppProof() {
        val phone = pixConfig.supportWhatsApp.replace("[^0-9]".toRegex(), "")
        val formattedPrice = String.format(Locale("pt", "BR"), "R$ %.2f", currentPrice)
        val text = "Olá! Meu acesso ao MARQEI está bloqueado (${userEmail ?: "meu email"}). " +
                "Acabei de realizar o pagamento Pix do $planLabel no valor de $formattedPrice. " +
                "Segue meu comprovante para reativação imediata!"
        val uri = Uri.parse("https://api.whatsapp.com/send?phone=$phone&text=${Uri.encode(text)}")
        val intent = Intent(Intent.ACTION_VIEW, uri)
        try {
            context.startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(context, "Não foi possível abrir o WhatsApp automaticamente.", Toast.LENGTH_SHORT).show()
        }
    }

    fun checkAccessNow() {
        isCheckingAccess = true
        scope.launch {
            onRefreshAccess()
            delay(1200)
            isCheckingAccess = false
            Toast.makeText(context, "Status atualizado. Se o pagamento já foi aprovado, o painel abrirá automaticamente.", Toast.LENGTH_SHORT).show()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF7F7FA))
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .imePadding()
            .testTag("blocked_access_screen"),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxSize()
                .padding(horizontal = 20.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(24.dp))

            // Lock Icon with Alert styling
            Box(
                modifier = Modifier
                    .size(76.dp)
                    .clip(CircleShape)
                    .background(
                        if (isSuspended) RedSoft else Color(0xFFFEF3C7)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = "Acesso Bloqueado",
                    tint = if (isSuspended) RedDanger else Color(0xFFD97706),
                    modifier = Modifier.size(38.dp)
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = if (isSuspended) "Acesso Temporariamente Suspenso" else "Período de Demonstração Encerrado",
                fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold,
                color = TextPrimary,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = when {
                    isSuspended ->
                        "O acesso ao aplicativo foi pausado pelo proprietário até a confirmação da mensalidade."
                    subscription?.status == "trial_business" ->
                        "Seu período de Teste Business chegou ao fim. Para continuar usando os recursos Business, ative seu plano via Pix."
                    else ->
                        "Seu período gratuito de demonstração chegou ao fim. Para continuar usando todos os recursos, ative seu plano via Pix."
                },
                fontSize = 13.5.sp,
                color = TextSoft,
                textAlign = TextAlign.Center,
                lineHeight = 19.sp,
                modifier = Modifier.padding(horizontal = 10.dp)
            )

            Spacer(modifier = Modifier.height(18.dp))

            // ========================================================
            // GARANTIA CRÍTICA: SEUS DADOS NÃO FORAM APAGADOS!
            // ========================================================
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFF0FDF4)),
                border = BorderStroke(1.5.dp, Color(0xFFBBF7D0))
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFDCFCE7)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Security,
                            contentDescription = null,
                            tint = GreenSuccess,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Column {
                        Text(
                            text = "Seus dados estão 100% seguros!",
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = GreenSuccess
                        )
                        Text(
                            text = "Nenhum cliente, agendamento ou histórico financeiro foi ou será apagado. Tudo permanece intacto e será restaurado imediatamente após a confirmação.",
                            fontSize = 12.sp,
                            color = TextPrimary,
                            lineHeight = 16.5.sp
                        )
                    }
                }
            }

            if (staffWorkspaces.isNotEmpty()) {
                Spacer(modifier = Modifier.height(16.dp))
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("blocked_staff_invites_card"),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFEFF6FF)),
                    border = BorderStroke(1.5.dp, Color(0xFF93C5FD))
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Groups,
                                contentDescription = null,
                                tint = Color(0xFF1D4ED8),
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Acesso liberado como Equipe!",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF1E3A8A)
                            )
                        }
                        Text(
                            text = "Você está vinculado(a) a um salão no Plano Business. Entre no Modo Equipe gratuitamente:",
                            fontSize = 12.sp,
                            color = TextPrimary,
                            lineHeight = 16.sp
                        )
                        staffWorkspaces.forEach { link ->
                            Button(
                                onClick = { onEnterStaffWorkspace(link) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("blocked_enter_staff_${link.docId}"),
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1D4ED8))
                            ) {
                                Text(
                                    text = "Entrar em ${link.businessName.ifBlank { "Salão" }} (${link.professionalName})",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Seletor de Planos
            Text(
                text = "Escolha um plano para reativar:",
                fontWeight = FontWeight.Bold,
                fontSize = 13.5.sp,
                color = TextPrimary,
                modifier = Modifier.align(Alignment.Start)
            )

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val isInd = selectedTier == "individual"
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { selectedTier = "individual" }
                        .testTag("blocked_tier_individual"),
                    shape = RoundedCornerShape(10.dp),
                    color = if (isInd) OrangeSoft else Color.White,
                    border = BorderStroke(if (isInd) 1.5.dp else 1.dp, if (isInd) OrangePrimary else AppBorder)
                ) {
                    Text(
                        text = "Individual",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isInd) OrangeDeep else TextSoft,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(vertical = 9.dp)
                    )
                }

                val isBus = selectedTier == "business"
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { selectedTier = "business" }
                        .testTag("blocked_tier_business"),
                    shape = RoundedCornerShape(10.dp),
                    color = if (isBus) Color(0xFFDBEAFE) else Color.White,
                    border = BorderStroke(if (isBus) 1.5.dp else 1.dp, if (isBus) Color(0xFF1D4ED8) else AppBorder)
                ) {
                    Text(
                        text = "Plano Business",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isBus) Color(0xFF1D4ED8) else TextSoft,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(vertical = 9.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            val displayedMonthly = if (selectedTier == "business") pixConfig.businessMonthlyPrice else pixConfig.monthlyPrice
            val displayedYearly = if (selectedTier == "business") pixConfig.businessYearlyPrice else pixConfig.yearlyPrice
            val highlightColor = if (selectedTier == "business") Color(0xFF1D4ED8) else OrangePrimary

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Mensal
                Card(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { selectedBilling = "mensal" }
                        .testTag("blocked_plan_monthly"),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (selectedBilling == "mensal") Color.White else Color(0xFFF1F1F5)
                    ),
                    border = BorderStroke(
                        width = if (selectedBilling == "mensal") 2.dp else 1.dp,
                        color = if (selectedBilling == "mensal") highlightColor else AppBorder
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = if (selectedTier == "business") "BUSINESS MENSAL" else "MENSAL",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (selectedBilling == "mensal") highlightColor else TextSoft,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = String.format(Locale("pt", "BR"), "R$ %.2f", displayedMonthly),
                            fontSize = 17.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = TextPrimary
                        )
                        Text(
                            text = "por mês",
                            fontSize = 11.sp,
                            color = TextSoft
                        )
                    }
                }

                // Anual
                Card(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { selectedBilling = "anual" }
                        .testTag("blocked_plan_yearly"),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (selectedBilling == "anual") Color.White else Color(0xFFF1F1F5)
                    ),
                    border = BorderStroke(
                        width = if (selectedBilling == "anual") 2.dp else 1.dp,
                        color = if (selectedBilling == "anual") highlightColor else AppBorder
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(GreenSuccess)
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "MELHOR VALOR",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = String.format(Locale("pt", "BR"), "R$ %.2f", displayedYearly),
                            fontSize = 17.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = TextPrimary
                        )
                        Text(
                            text = "por ano",
                            fontSize = 11.sp,
                            color = TextSoft
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Card de Pagamento Pix
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, AppBorder)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Pagamento via Pix",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = TextPrimary
                        )
                        Text(
                            text = String.format(Locale("pt", "BR"), "R$ %.2f", currentPrice),
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 15.sp,
                            color = OrangeDeep
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(text = "Titular:", fontSize = 12.sp, color = TextSoft)
                        Text(
                            text = pixConfig.beneficiaryName,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = TextPrimary
                        )
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(text = "Tipo de Chave:", fontSize = 12.sp, color = TextSoft)
                        Text(
                            text = pixConfig.pixKeyType,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = TextPrimary
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Chave Pix Box
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFFF3F4F6))
                            .padding(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Chave Pix:",
                                    fontSize = 11.sp,
                                    color = TextSoft
                                )
                                Text(
                                    text = pixConfig.pixKey,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TextPrimary
                                )
                            }
                            IconButton(
                                onClick = { copyToClipboard("Chave Pix", pixConfig.pixKey) },
                                modifier = Modifier
                                    .size(34.dp)
                                    .testTag("blocked_copy_key_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ContentCopy,
                                    contentDescription = "Copiar Chave Pix",
                                    tint = OrangePrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    OutlinedButton(
                        onClick = { copyToClipboard("Pix Copia e Cola", pixCopiaECola) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 46.dp)
                            .testTag("blocked_copy_payload_button"),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, OrangePrimary)
                    ) {
                        Icon(
                            imageVector = Icons.Default.QrCode,
                            contentDescription = null,
                            tint = OrangePrimary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Copiar Pix Copia e Cola Completo",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = OrangePrimary,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Botão Principal: Enviar Comprovante no WhatsApp
            Button(
                onClick = { openWhatsAppProof() },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag("blocked_whatsapp_button"),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF25D366),
                    contentColor = Color.White
                )
            ) {
                Icon(
                    imageVector = Icons.Default.Send,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "Enviar Comprovante via WhatsApp",
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.5.sp,
                    textAlign = TextAlign.Center
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Botão Informar Pagamento
            if (subscription?.paymentReported == true) {
                Surface(
                    color = Color(0xFFEFF6FF),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, Color(0xFFBFDBFE)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            tint = Color(0xFF2563EB),
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Pagamento informado! Aguardando o proprietário liberar.",
                            fontSize = 12.sp,
                            color = Color(0xFF1E40AF),
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            } else {
                OutlinedButton(
                    onClick = onReportPayment,
                    enabled = !isReportingPayment,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 46.dp)
                        .testTag("blocked_report_button"),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, AppBorder)
                ) {
                    if (isReportingPayment) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Text(
                            text = "Já fiz o Pix, avisar o proprietário",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = TextPrimary,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Botão Verificar Liberação de Acesso
            OutlinedButton(
                onClick = { checkAccessNow() },
                enabled = !isCheckingAccess,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 46.dp)
                    .testTag("blocked_check_access_button"),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, AppBorder)
            ) {
                if (isCheckingAccess) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = TextPrimary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Verificar Desbloqueio de Acesso",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = TextPrimary,
                        textAlign = TextAlign.Center
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Opção de Sair / Trocar de Conta
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = onSignOut,
                    modifier = Modifier.testTag("blocked_sign_out_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.ExitToApp,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = TextSoft
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Sair / Trocar de Conta",
                        fontSize = 12.5.sp,
                        color = TextSoft
                    )
                }

                if (onOpenAdminPanel != null) {
                    TextButton(
                        onClick = onOpenAdminPanel,
                        modifier = Modifier.testTag("blocked_admin_shortcut_button")
                    ) {
                        Text(
                            text = "Área do Dono",
                            fontSize = 12.5.sp,
                            color = OrangePrimary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}
