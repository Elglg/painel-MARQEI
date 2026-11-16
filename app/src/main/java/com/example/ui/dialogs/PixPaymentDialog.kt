package com.example.ui.dialogs

import android.content.Intent
import android.net.Uri
import android.widget.Toast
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
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.AppBorder
import com.example.ui.theme.GreenSoft
import com.example.ui.theme.GreenSuccess
import com.example.ui.theme.OrangeDeep
import com.example.ui.theme.OrangePrimary
import com.example.ui.theme.OrangeSoft
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSoft
import com.example.util.PixCodeGenerator
import com.example.util.PixConfig
import com.example.util.PixPreferences
import com.example.util.safeCopyToClipboard
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PixPaymentDialog(
    amount: Double,
    clientName: String? = null,
    clientPhone: String? = null,
    serviceName: String? = null,
    userId: String? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var currentConfig by remember(userId) { mutableStateOf(PixPreferences.getPixConfig(context, userId)) }
    var isEditingConfig by remember(currentConfig) { mutableStateOf(currentConfig.pixKey.isBlank()) }

    var inputKey by remember(currentConfig) { mutableStateOf(currentConfig.pixKey) }
    var inputKeyType by remember(currentConfig) { mutableStateOf(currentConfig.keyType) }
    var inputMerchant by remember(currentConfig) { mutableStateOf(currentConfig.merchantName) }
    var inputCity by remember(currentConfig) { mutableStateOf(currentConfig.merchantCity) }

    val formattedAmount = String.format(Locale("pt", "BR"), "R$ %.2f", amount)

    val pixPayload = remember(currentConfig, amount) {
        if (currentConfig.pixKey.isNotBlank()) {
            PixCodeGenerator.generatePayload(
                pixKey = currentConfig.pixKey,
                merchantName = currentConfig.merchantName,
                merchantCity = currentConfig.merchantCity,
                amount = amount
            )
        } else ""
    }

    fun copyToClipboard(label: String, text: String) {
        context.safeCopyToClipboard(
            label = label,
            text = text,
            successMessage = "$label copiado!"
        )
    }

    fun shareWhatsApp() {
        val cleanPhone = clientPhone?.replace("\\D".toRegex(), "") ?: ""
        val textBuilder = StringBuilder()
        textBuilder.append("Olá ${clientName ?: "cliente"}! 💖\n\n")
        if (!serviceName.isNullOrBlank()) {
            textBuilder.append("Aqui estão os dados para pagamento do atendimento *${serviceName}* no valor de *${formattedAmount}*:\n\n")
        } else {
            textBuilder.append("Aqui estão os dados para pagamento no valor de *${formattedAmount}*:\n\n")
        }
        textBuilder.append("⚡ *Chave Pix (${currentConfig.keyType}):*\n${currentConfig.pixKey}\n")
        textBuilder.append("👤 *Favorecido:* ${currentConfig.merchantName}\n\n")
        if (pixPayload.isNotBlank()) {
            textBuilder.append("📋 *Pix Copia e Cola:*\n$pixPayload\n\n")
        }
        textBuilder.append("Assim que fizer a transferência, me envie o comprovante por aqui. Muito obrigado(a)! ✨")

        val encoded = Uri.encode(textBuilder.toString())
        val url = if (cleanPhone.isNotEmpty()) {
            "https://wa.me/55$cleanPhone?text=$encoded"
        } else {
            "https://api.whatsapp.com/send?text=$encoded"
        }
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            context.startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(context, "Não foi possível abrir o WhatsApp", Toast.LENGTH_SHORT).show()
        }
    }

    val standardTextFieldColors = OutlinedTextFieldDefaults.colors(
        focusedContainerColor = Color.White,
        unfocusedContainerColor = Color.White,
        focusedTextColor = TextPrimary,
        unfocusedTextColor = TextPrimary,
        focusedLabelColor = OrangePrimary,
        unfocusedLabelColor = Color(0xFF26262E),
        focusedBorderColor = OrangePrimary,
        unfocusedBorderColor = Color(0xFFD6D6DC)
    )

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
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .verticalScroll(rememberScrollState())
                .testTag("pix_payment_sheet")
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(OrangeSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.MonetizationOn,
                            contentDescription = null,
                            tint = OrangeDeep,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "Pagamento por Pix",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = TextPrimary
                        )
                        Text(
                            text = "0% de taxa · Dinheiro direto na sua conta",
                            fontSize = 12.sp,
                            color = GreenSuccess,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Value Display Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF9F3)),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFF7DEC9))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Valor a receber",
                        fontSize = 13.sp,
                        color = TextSoft,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = formattedAmount,
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Black,
                        color = OrangeDeep
                    )
                    if (!clientName.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Cliente: $clientName",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = TextPrimary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            if (isEditingConfig) {
                // Setup / Edit Pix Key Form
                Text(
                    text = "Configurar sua Chave Pix",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
                Text(
                    text = "Insira sua chave para receber pagamentos sem nenhuma taxa ou desconto.",
                    fontSize = 12.5.sp,
                    color = TextSoft
                )
                Spacer(modifier = Modifier.height(12.dp))

                // Key Type Selector
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("Celular", "CPF/CNPJ", "E-mail", "Aleatória").forEach { type ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 38.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (inputKeyType == type) OrangePrimary else Color(0xFFF0F0F4))
                                .clickable { inputKeyType = type }
                                .padding(horizontal = 4.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = type,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (inputKeyType == type) Color.White else TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedTextField(
                    value = inputKey,
                    onValueChange = { inputKey = it },
                    label = { Text("Chave Pix ($inputKeyType)") },
                    placeholder = {
                        Text(
                            when (inputKeyType) {
                                "Celular" -> "Ex: 11999998888"
                                "CPF/CNPJ" -> "Ex: 12345678900"
                                "E-mail" -> "Ex: seuemail@pix.com"
                                else -> "Ex: chave-aleatoria-evp"
                            }
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    singleLine = true,
                    colors = standardTextFieldColors
                )

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedTextField(
                    value = inputMerchant,
                    onValueChange = { inputMerchant = it },
                    label = { Text("Nome do Titular / Razão Social") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    singleLine = true,
                    colors = standardTextFieldColors
                )

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedTextField(
                    value = inputCity,
                    onValueChange = { inputCity = it },
                    label = { Text("Cidade da Conta") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    singleLine = true,
                    colors = standardTextFieldColors
                )

                Spacer(modifier = Modifier.height(14.dp))

                Button(
                    onClick = {
                        if (inputKey.isNotBlank()) {
                            val newConfig = PixConfig(
                                pixKey = inputKey.trim(),
                                keyType = inputKeyType,
                                merchantName = inputMerchant.trim().ifBlank { "MEU NEGOCIO" },
                                merchantCity = inputCity.trim().ifBlank { "SAO PAULO" }
                            )
                            PixPreferences.savePixConfig(context, newConfig, userId)
                            currentConfig = newConfig
                            isEditingConfig = false
                            Toast.makeText(context, "Chave Pix salva com sucesso!", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(context, "Informe sua chave Pix", Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = OrangePrimary)
                ) {
                    Text("Salvar Chave Pix", fontWeight = FontWeight.Bold)
                }

                if (currentConfig.pixKey.isNotBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { isEditingConfig = false },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, AppBorder)
                    ) {
                        Text("Cancelar", color = TextPrimary)
                    }
                }
            } else {
                // Pix Action View
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFF8F8FA)),
                    border = androidx.compose.foundation.BorderStroke(1.dp, AppBorder)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Chave Pix cadastrada:",
                                fontSize = 12.sp,
                                color = TextSoft
                            )
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { isEditingConfig = true }
                                    .padding(4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Edit,
                                    contentDescription = "Editar",
                                    tint = OrangePrimary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Alterar chave", fontSize = 12.sp, color = OrangePrimary, fontWeight = FontWeight.Bold)
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = currentConfig.pixKey,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Titular: ${currentConfig.merchantName} (${currentConfig.keyType})",
                                    fontSize = 12.sp,
                                    color = TextSoft
                                )
                            }
                            IconButtonCustom(
                                icon = Icons.Default.ContentCopy,
                                label = "Copiar Chave",
                                onClick = { copyToClipboard("Chave Pix", currentConfig.pixKey) }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Pix Copia e Cola Card
                if (pixPayload.isNotBlank()) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        border = androidx.compose.foundation.BorderStroke(1.dp, AppBorder)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Código Pix Copia e Cola (Oficial)",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TextPrimary
                                )
                                Text(
                                    text = "Padrão Banco Central",
                                    fontSize = 11.sp,
                                    color = GreenSuccess,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0xFFF4F4F6))
                                    .padding(10.dp)
                            ) {
                                Text(
                                    text = pixPayload,
                                    fontSize = 11.sp,
                                    color = TextSoft,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Button(
                                onClick = { copyToClipboard("Código Pix Copia e Cola", pixPayload) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(44.dp),
                                shape = RoundedCornerShape(8.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = OrangePrimary)
                            ) {
                                Icon(imageVector = Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Copiar Pix Copia e Cola", fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                }

                // WhatsApp Charging Button
                OutlinedButton(
                    onClick = { shareWhatsApp() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(10.dp),
                    border = androidx.compose.foundation.BorderStroke(1.5.dp, Color(0xFF25D366))
                ) {
                    Text(
                        text = "📲 Enviar Pix pelo WhatsApp",
                        color = Color(0xFF168B45),
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Zero Fee explanation card
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(GreenSoft)
                        .padding(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            tint = GreenSuccess,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Sem intermediários: o valor cai 100% integral na sua conta bancária sem tarifas de cartão ou taxas de app.",
                            fontSize = 12.sp,
                            color = GreenSuccess,
                            lineHeight = 16.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun IconButtonCustom(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(OrangeSoft)
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(imageVector = icon, contentDescription = label, tint = OrangeDeep, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text(label, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = OrangeDeep)
        }
    }
}
