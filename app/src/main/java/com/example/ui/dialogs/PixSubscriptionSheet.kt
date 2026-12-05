package com.example.ui.dialogs

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.QrCode
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSoft
import com.example.util.PixPayloadGenerator
import com.example.util.safeCopyToClipboard
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PixSubscriptionSheet(
    subscription: UserSubscription?,
    pixConfig: PixConfig,
    userEmail: String?,
    isReportingPayment: Boolean = false,
    onReportPayment: () -> Unit,
    onDismiss: () -> Unit,
    initialPlan: String = "mensal"
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var selectedTier by remember(initialPlan) {
        mutableStateOf(
            if (initialPlan.trim().lowercase(Locale.ROOT).startsWith("business")) "business" else "individual"
        )
    }
    var selectedBilling by remember(initialPlan) {
        mutableStateOf(
            if (initialPlan.trim().lowercase(Locale.ROOT).endsWith("anual")) "anual" else "mensal"
        )
    }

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

    // Gerar código Pix Copia e Cola oficial para o valor selecionado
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
        val text = "Olá! Sou assinante do MARQEI (${userEmail ?: "meu email"}). " +
                "Acabei de realizar o pagamento Pix do $planLabel no valor de $formattedPrice. " +
                "Segue meu comprovante para liberação/renovação do meu acesso!"
        val uri = Uri.parse("https://api.whatsapp.com/send?phone=$phone&text=${Uri.encode(text)}")
        val intent = Intent(Intent.ACTION_VIEW, uri)
        try {
            context.startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(context, "Não foi possível abrir o WhatsApp automaticamente.", Toast.LENGTH_SHORT).show()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFFF9F9FB),
        dragHandle = null,
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
        modifier = Modifier.testTag("pix_subscription_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp, vertical = 20.dp)
                .verticalScroll(rememberScrollState())
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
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
                            .background(OrangeSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Star,
                            contentDescription = null,
                            tint = OrangeDeep,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Assinatura do App",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Acesso completo e ilimitado via Pix",
                            fontSize = 12.sp,
                            color = TextSoft,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("close_pix_sheet_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Fechar",
                        tint = TextSoft
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Status atual do usuário
            val remainingDays = subscription?.remainingTrialDays() ?: 0
            if (subscription?.isBusinessTrialActive() == true) {
                Surface(
                    color = Color(0xFFEFF6FF),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, Color(0xFFBFDBFE)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pix_business_trial_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = Color(0xFF1D4ED8),
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Você está no Teste Business liberado pelo Dono",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = Color(0xFF1D4ED8)
                            )
                            Text(
                                text = "Restam $remainingDays dias com Equipe e Link Público liberados. Assine o Plano Business antes do término para continuar!",
                                fontSize = 12.sp,
                                color = TextPrimary
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
            } else if (subscription?.isTrialActive() == true) {
                Surface(
                    color = Color(0xFFFFF7ED),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, Color(0xFFFFEDD5)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = OrangePrimary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Você está na demonstração gratuita (${subscription.formattedPlanName()})",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = OrangeDeep
                            )
                            Text(
                                text = "Restam $remainingDays dias de teste. Assine antes do término para não interromper seu trabalho!",
                                fontSize = 12.sp,
                                color = TextPrimary
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
            } else if (subscription?.isActive() == true) {
                Surface(
                    color = Color(0xFFF0FDF4),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, Color(0xFFDCFCE7)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = GreenSuccess,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Assinatura Ativa · ${subscription.formattedPlanName()}",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = GreenSuccess
                            )
                            Text(
                                text = "Vencimento: ${subscription.formattedExpiration()}. Você pode renovar ou mudar de plano abaixo.",
                                fontSize = 12.sp,
                                color = TextPrimary
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
            }

            // Seleção de Modalidade (Individual vs Business) + Mensal/Anual
            Text(
                text = "Escolha o seu plano:",
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                color = TextPrimary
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
                        .testTag("tier_individual_button"),
                    shape = RoundedCornerShape(10.dp),
                    color = if (isInd) OrangeSoft else Color.White,
                    border = BorderStroke(if (isInd) 1.5.dp else 1.dp, if (isInd) OrangePrimary else AppBorder)
                ) {
                    Text(
                        text = "Individual",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isInd) OrangeDeep else TextSoft,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(vertical = 10.dp)
                    )
                }

                val isBus = selectedTier == "business"
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { selectedTier = "business" }
                        .testTag("tier_business_button"),
                    shape = RoundedCornerShape(10.dp),
                    color = if (isBus) Color(0xFFDBEAFE) else Color.White,
                    border = BorderStroke(if (isBus) 1.5.dp else 1.dp, if (isBus) Color(0xFF1D4ED8) else AppBorder)
                ) {
                    Text(
                        text = "Plano Business",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isBus) Color(0xFF1D4ED8) else TextSoft,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(vertical = 10.dp)
                    )
                }
            }

            if (selectedTier == "business") {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFFEFF6FF),
                    border = BorderStroke(1.dp, Color(0xFFBFDBFE)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("business_benefits_callout")
                ) {
                    Text(
                        text = "Inclui Agendamento por Link público, Solicitações Online, Equipe com múltiplos profissionais e cálculo de Comissões.",
                        fontSize = 12.sp,
                        color = Color(0xFF1E3A8A),
                        lineHeight = 16.sp,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            val displayedMonthly = if (selectedTier == "business") pixConfig.businessMonthlyPrice else pixConfig.monthlyPrice
            val displayedYearly = if (selectedTier == "business") pixConfig.businessYearlyPrice else pixConfig.yearlyPrice
            val activeHighlightColor = if (selectedTier == "business") Color(0xFF1D4ED8) else OrangePrimary

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Plano Mensal
                Card(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { selectedBilling = "mensal" }
                        .testTag("plan_monthly_card"),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (selectedBilling == "mensal") Color.White else Color(0xFFF1F1F5)
                    ),
                    border = BorderStroke(
                        width = if (selectedBilling == "mensal") 2.dp else 1.dp,
                        color = if (selectedBilling == "mensal") activeHighlightColor else AppBorder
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
                            color = if (selectedBilling == "mensal") activeHighlightColor else TextSoft,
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

                // Plano Anual
                Card(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { selectedBilling = "anual" }
                        .testTag("plan_yearly_card"),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (selectedBilling == "anual") Color.White else Color(0xFFF1F1F5)
                    ),
                    border = BorderStroke(
                        width = if (selectedBilling == "anual") 2.dp else 1.dp,
                        color = if (selectedBilling == "anual") activeHighlightColor else AppBorder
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
                                text = "ECONOMIA",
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

            // Card com Chave Pix e Copia e Cola
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, AppBorder)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Dados para Pagamento Pix",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.5.sp,
                            color = TextPrimary
                        )
                        Text(
                            text = String.format(Locale("pt", "BR"), "Total: R$ %.2f", currentPrice),
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 14.sp,
                            color = OrangeDeep
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Beneficiário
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
                        Text(text = "Cidade:", fontSize = 12.sp, color = TextSoft)
                        Text(
                            text = pixConfig.beneficiaryCity,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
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
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TextPrimary
                                )
                            }
                            IconButton(
                                onClick = { copyToClipboard("Chave Pix", pixConfig.pixKey) },
                                modifier = Modifier
                                    .size(34.dp)
                                    .testTag("copy_pix_key_button")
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

                    // Botão Copiar Pix Copia e Cola Oficial
                    OutlinedButton(
                        onClick = { copyToClipboard("Pix Copia e Cola", pixCopiaECola) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .testTag("copy_pix_payload_button"),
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
                            text = "Copiar Código Pix Copia e Cola",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = OrangePrimary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Instruções
            Surface(
                color = Color.White,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, AppBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = "Como funciona a ativação:",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = TextPrimary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "1. Pague o Pix pelo app do seu banco utilizando a chave ou o código acima.\n" +
                                "2. Clique em 'Enviar Comprovante no WhatsApp' para envio imediato.\n" +
                                "3. Seu acesso é liberado ou renovado na hora, mantendo 100% dos seus dados intactos!",
                        fontSize = 12.sp,
                        color = TextSoft,
                        lineHeight = 17.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Botão Principal: Enviar Comprovante no WhatsApp
            Button(
                onClick = { openWhatsAppProof() },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("open_whatsapp_button"),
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
                    text = "Enviar Comprovante no WhatsApp",
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Botão Secundário: Informar que já pagou (atualiza no Firestore para o Admin ver)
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
                            text = "Aviso de pagamento enviado ao proprietário! Aguardando confirmação.",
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
                        .height(46.dp)
                        .testTag("report_payment_button"),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, AppBorder)
                ) {
                    if (isReportingPayment) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Text(
                            text = "Já fiz o Pix, avisar proprietário",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = TextPrimary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Garantia de Preservação dos Dados
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Security,
                    contentDescription = null,
                    tint = GreenSuccess,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Garantia de segurança: Seus dados cadastrados nunca são excluídos.",
                    fontSize = 11.sp,
                    color = TextSoft,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
