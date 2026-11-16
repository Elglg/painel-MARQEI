package com.example.ui.dialogs

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.AppBorder
import com.example.ui.theme.OrangeDeep
import com.example.ui.theme.OrangePrimary
import com.example.ui.theme.OrangeSoft
import com.example.ui.theme.RedDanger
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSoft
import com.example.util.BusinessLogoUtils
import com.example.util.PixPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditBusinessNameDialog(
    currentName: String,
    currentSubtitle: String,
    currentLogoBase64: String = "",
    userId: String? = null,
    onDismiss: () -> Unit,
    onSave: (name: String, subtitle: String, logoBase64: String) -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()

    var name by remember(currentName) { mutableStateOf(currentName) }
    var subtitle by remember(currentSubtitle) { mutableStateOf(currentSubtitle) }
    var logoBase64 by remember(currentLogoBase64) { mutableStateOf(currentLogoBase64) }
    var isProcessingImage by remember { mutableStateOf(false) }
    var imageError by remember { mutableStateOf<String?>(null) }

    val previewBitmap = remember(logoBase64) {
        BusinessLogoUtils.decodeBase64ToImageBitmap(logoBase64)
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            isProcessingImage = true
            imageError = null
            val result = withContext(Dispatchers.IO) {
                BusinessLogoUtils.encodeUriToOptimizedBase64(context, uri)
            }
            isProcessingImage = false
            result.onSuccess { encoded ->
                logoBase64 = encoded
            }.onFailure { err ->
                imageError = err.message ?: "Não foi possível carregar a imagem."
            }
        }
    }

    val initialPixConfig = remember(userId) { PixPreferences.getPixConfig(context, userId) }
    var pixKey by remember(userId) { mutableStateOf(initialPixConfig.pixKey) }
    var pixKeyType by remember(userId) { mutableStateOf(initialPixConfig.keyType) }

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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 32.dp)
                .testTag("edit_business_name_sheet")
        ) {
            Text("Perfil do Negócio", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = TextPrimary)

            Spacer(modifier = Modifier.height(14.dp))

            // Foto / Logotipo do negócio
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .border(1.dp, AppBorder, RoundedCornerShape(14.dp))
                    .background(Color(0xFFFAFAFC))
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(OrangeSoft)
                        .border(1.5.dp, OrangePrimary.copy(alpha = 0.35f), CircleShape)
                        .testTag("edit_business_logo_preview"),
                    contentAlignment = Alignment.Center
                ) {
                    when {
                        isProcessingImage -> {
                            CircularProgressIndicator(
                                color = OrangePrimary,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        previewBitmap != null -> {
                            Image(
                                bitmap = previewBitmap,
                                contentDescription = "Prévia do logotipo",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .testTag("edit_business_logo_image")
                            )
                        }
                        else -> {
                            Icon(
                                imageVector = Icons.Default.Person,
                                contentDescription = "Sem logotipo",
                                tint = OrangeDeep,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Foto ou logotipo",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                    Text(
                        text = if (previewBitmap != null) "Imagem pronta para exibir no perfil" else "Opcional • aparece no topo do painel",
                        fontSize = 11.5.sp,
                        color = TextSoft,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                if (!isProcessingImage) {
                                    imageError = null
                                    try {
                                        photoPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    } catch (e: Exception) {
                                        imageError = "Não foi possível abrir a galeria neste dispositivo."
                                    }
                                }
                            },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, OrangePrimary),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("pick_business_logo_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.AddPhotoAlternate,
                                contentDescription = null,
                                tint = OrangeDeep,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (logoBase64.isNotBlank()) "Alterar" else "Escolher",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = OrangeDeep,
                                maxLines = 1
                            )
                        }

                        if (logoBase64.isNotBlank()) {
                            OutlinedButton(
                                onClick = {
                                    logoBase64 = ""
                                    imageError = null
                                },
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, RedDanger.copy(alpha = 0.5f)),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier.testTag("remove_business_logo_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DeleteOutline,
                                    contentDescription = "Remover logotipo",
                                    tint = RedDanger,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Remover",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = RedDanger,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    val currentImageError = imageError
                    if (currentImageError != null) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = currentImageError,
                            fontSize = 11.5.sp,
                            color = RedDanger,
                            modifier = Modifier.testTag("business_logo_error_text")
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            val standardTextFieldColors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = Color.White,
                unfocusedContainerColor = Color.White,
                focusedTextColor = TextPrimary,
                unfocusedTextColor = TextPrimary,
                focusedLabelColor = OrangePrimary,
                unfocusedLabelColor = Color(0xFF26262E),
                focusedPlaceholderColor = Color(0xFF26262E),
                unfocusedPlaceholderColor = Color(0xFF26262E),
                focusedBorderColor = OrangePrimary,
                unfocusedBorderColor = Color(0xFFD6D6DC)
            )

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Nome do seu negócio / salão / estúdio") },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(11.dp),
                singleLine = true,
                colors = standardTextFieldColors
            )

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = subtitle,
                onValueChange = { subtitle = it },
                label = { Text("Subtítulo ou lema") },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(11.dp),
                singleLine = true,
                colors = standardTextFieldColors
            )

            Spacer(modifier = Modifier.height(16.dp))

            Text("Chave Pix para Recebimento (0% taxa)", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
            Text("Receba pagamentos direto na sua conta bancária sem tarifas.", fontSize = 11.5.sp, color = Color(0xFF2E7D32))

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf("Celular", "CPF/CNPJ", "E-mail", "Aleatória").forEach { type ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (pixKeyType == type) OrangePrimary else Color(0xFFF0F0F4))
                            .clickable { pixKeyType = type }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = type,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (pixKeyType == type) Color.White else TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
                value = pixKey,
                onValueChange = { pixKey = it },
                label = { Text("Sua Chave Pix ($pixKeyType)") },
                placeholder = { Text("Ex: 11999998888 ou CPF") },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(11.dp),
                singleLine = true,
                colors = standardTextFieldColors
            )

            Spacer(modifier = Modifier.height(18.dp))

            Button(
                onClick = {
                    PixPreferences.savePixConfig(
                        context,
                        initialPixConfig.copy(
                            pixKey = pixKey.trim(),
                            keyType = pixKeyType,
                            merchantName = name.ifBlank { "MEU NEGOCIO" }
                        ),
                        userId
                    )
                    onSave(name, subtitle, logoBase64)
                },
                enabled = !isProcessingImage,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("save_business_profile_button"),
                shape = RoundedCornerShape(11.dp),
                colors = ButtonDefaults.buttonColors(containerColor = OrangePrimary)
            ) {
                Text("Salvar Informações", fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
        }
    }
}
