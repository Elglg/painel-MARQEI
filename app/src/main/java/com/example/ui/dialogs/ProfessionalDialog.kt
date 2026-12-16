package com.example.ui.dialogs

import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Professional
import com.example.ui.components.StaffAvatar
import com.example.ui.theme.AppBorder
import com.example.ui.theme.OrangeDeep
import com.example.ui.theme.OrangePrimary
import com.example.ui.theme.OrangeSoft
import com.example.ui.theme.RedDanger
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSoft
import com.example.util.BusinessLogoUtils
import com.example.util.BusinessStatsUtils
import com.example.util.parseFiniteDoubleOrDefault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfessionalDialog(
    professional: Professional? = null,
    onDismiss: () -> Unit,
    onSave: (
        id: String?,
        name: String,
        specialty: String,
        phone: String,
        colorHex: String,
        commissionPercent: Double,
        active: Boolean,
        availableOnline: Boolean
    ) -> Unit,
    onDelete: ((String) -> Unit)? = null,
    onSaveWithEmail: ((
        id: String?,
        name: String,
        specialty: String,
        phone: String,
        email: String,
        colorHex: String,
        commissionPercent: Double,
        active: Boolean,
        availableOnline: Boolean
    ) -> Unit)? = null,
    onSaveFull: ((
        id: String?,
        name: String,
        specialty: String,
        phone: String,
        email: String,
        colorHex: String,
        commissionPercent: Double,
        active: Boolean,
        availableOnline: Boolean,
        photoBase64: String
    ) -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var name by remember(professional?.id) { mutableStateOf(professional?.name.orEmpty()) }
    var specialty by remember(professional?.id) { mutableStateOf(professional?.specialty.orEmpty()) }
    var phone by remember(professional?.id) { mutableStateOf(professional?.phone.orEmpty()) }
    var email by remember(professional?.id) { mutableStateOf(professional?.email.orEmpty()) }
    var photoBase64 by remember(professional?.id) { mutableStateOf(professional?.photoBase64.orEmpty()) }
    var isProcessingPhoto by remember { mutableStateOf(false) }
    var photoError by remember { mutableStateOf<String?>(null) }
    var pendingCropBitmap by remember { mutableStateOf<Bitmap?>(null) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            isProcessingPhoto = true
            photoError = null
            val res = withContext(Dispatchers.IO) {
                BusinessLogoUtils.decodeUriToBitmapForEditing(context = context, uri = uri)
            }
            isProcessingPhoto = false
            res.onSuccess { decoded ->
                pendingCropBitmap = decoded
            }.onFailure {
                photoError = it.message ?: "Não foi possível carregar a foto."
            }
        }
    }
    var colorHex by remember(professional?.id) {
        mutableStateOf(
            professional?.colorHex?.takeIf { it.isNotBlank() }
                ?: BusinessStatsUtils.PALETTE_HEX.first()
        )
    }
    var commissionText by remember(professional?.id) {
        mutableStateOf(
            if (professional != null && professional.commissionPercent > 0.0) {
                if (professional.commissionPercent % 1.0 == 0.0) {
                    professional.commissionPercent.toInt().toString()
                } else {
                    String.format(Locale.US, "%.1f", professional.commissionPercent)
                }
            } else {
                ""
            }
        )
    }
    var active by remember(professional?.id) { mutableStateOf(professional?.active ?: true) }
    var availableOnline by remember(professional?.id) { mutableStateOf(professional?.availableOnline ?: true) }
    var showConfirmDelete by remember { mutableStateOf(false) }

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
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp)
                .testTag("professional_dialog"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (professional == null) "Novo profissional" else "Editar profissional",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Fechar",
                        tint = TextSoft
                    )
                }
            }

            // Foto opcional do profissional
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .border(1.dp, AppBorder, RoundedCornerShape(12.dp))
                    .background(Color(0xFFFAFAFC))
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier.size(60.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (isProcessingPhoto) {
                        Box(
                            modifier = Modifier
                                .size(60.dp)
                                .clip(CircleShape)
                                .background(OrangeSoft),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(
                                color = OrangePrimary,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    } else {
                        StaffAvatar(
                            name = name.ifBlank { professional?.name ?: "P" },
                            colorHex = colorHex,
                            photoBase64 = photoBase64,
                            size = 60.dp,
                            borderWidth = 2.dp
                        )
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Foto do profissional (opcional)", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                    Text("Exibida em todo o app e no link público", fontSize = 11.5.sp, color = TextSoft)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                if (!isProcessingPhoto) {
                                    photoError = null
                                    try {
                                        photoPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    } catch (_: Exception) {
                                        photoError = "Não foi possível abrir a galeria."
                                    }
                                }
                            },
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, OrangePrimary),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("pick_professional_photo_button")
                        ) {
                            Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, tint = OrangeDeep, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (photoBase64.isNotBlank()) "Trocar" else "Escolher", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = OrangeDeep)
                        }
                        if (photoBase64.isNotBlank()) {
                            OutlinedButton(
                                onClick = {
                                    if (!isProcessingPhoto) {
                                        photoError = null
                                        scope.launch {
                                            val bmp = withContext(Dispatchers.IO) {
                                                BusinessLogoUtils.decodeBase64ToBitmap(photoBase64)
                                            }
                                            if (bmp != null) {
                                                pendingCropBitmap = bmp
                                            } else {
                                                photoError = "Escolha uma nova foto para ajustar o recorte."
                                            }
                                        }
                                    }
                                },
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, OrangePrimary.copy(alpha = 0.7f)),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("adjust_professional_photo_crop_button")
                            ) {
                                Icon(Icons.Default.Crop, contentDescription = "Ajustar recorte", tint = OrangeDeep, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Ajustar", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = OrangeDeep)
                            }
                            OutlinedButton(
                                onClick = { photoBase64 = ""; photoError = null },
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, RedDanger.copy(alpha = 0.5f)),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("remove_professional_photo_button")
                            ) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = "Remover foto", tint = RedDanger, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Remover", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = RedDanger)
                            }
                        }
                    }
                    photoError?.let {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(text = it, fontSize = 11.sp, color = RedDanger)
                    }
                }
            }

            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(60) },
                label = { Text("Nome do profissional *") },
                placeholder = { Text("Ex: Ana Paula") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("professional_name_input"),
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = OrangePrimary,
                    unfocusedBorderColor = AppBorder
                )
            )

            OutlinedTextField(
                value = specialty,
                onValueChange = { specialty = it.take(60) },
                label = { Text("Especialidade / Função (opcional)") },
                placeholder = { Text("Ex: Nail Designer, Cabeleireira") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("professional_specialty_input"),
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = OrangePrimary,
                    unfocusedBorderColor = AppBorder
                )
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = commissionText,
                    onValueChange = { input ->
                        commissionText = input.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' }.take(5)
                    },
                    label = { Text("Comissão padrão (%)") },
                    placeholder = { Text("Ex: 40") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("professional_commission_input"),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = OrangePrimary,
                        unfocusedBorderColor = AppBorder
                    )
                )

                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it.take(24) },
                    label = { Text("Telefone (opcional)") },
                    placeholder = { Text("(11) 99999-9999") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("professional_phone_input"),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = OrangePrimary,
                        unfocusedBorderColor = AppBorder
                    )
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it.trim().take(120) },
                    label = { Text("E-mail do Google (Login no Modo Equipe)") },
                    placeholder = { Text("Ex: camila@gmail.com") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("professional_email_input"),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = OrangePrimary,
                        unfocusedBorderColor = AppBorder
                    )
                )
                Text(
                    text = "Opcional: permite que a profissional entre no app pelo próprio celular vendo apenas a própria agenda e comissões.",
                    fontSize = 11.5.sp,
                    color = TextSoft,
                    lineHeight = 15.sp
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Cor na agenda",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimary
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    BusinessStatsUtils.PALETTE_HEX.forEachIndexed { idx, hex ->
                        val parsed = BusinessStatsUtils.parseColorSafe(hex)
                        val isSelected = colorHex.equals(hex, ignoreCase = true)
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(parsed)
                                .border(
                                    width = if (isSelected) 3.dp else 1.dp,
                                    color = if (isSelected) TextPrimary else Color.Transparent,
                                    shape = CircleShape
                                )
                                .clickable { colorHex = hex }
                                .testTag("professional_color_swatch_$idx"),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = "Cor selecionada",
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .border(BorderStroke(1.dp, AppBorder), RoundedCornerShape(12.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        text = "Profissional ativo",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = TextPrimary
                    )
                    Text(
                        text = "Aparece para novos agendamentos na agenda",
                        fontSize = 12.sp,
                        color = TextSoft
                    )
                }
                Switch(
                    checked = active,
                    onCheckedChange = { active = it },
                    modifier = Modifier.testTag("professional_active_switch"),
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = OrangePrimary
                    )
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .border(BorderStroke(1.dp, AppBorder), RoundedCornerShape(12.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        text = "Disponível no Link Público",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = TextPrimary
                    )
                    Text(
                        text = "Clientes podem escolher este profissional ao agendar pelo link",
                        fontSize = 12.sp,
                        color = TextSoft
                    )
                }
                Switch(
                    checked = availableOnline,
                    onCheckedChange = { availableOnline = it },
                    modifier = Modifier.testTag("professional_online_switch"),
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = OrangePrimary
                    )
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            Button(
                onClick = {
                    val trimmed = name.trim()
                    if (trimmed.isEmpty()) {
                        Toast.makeText(context, "Informe o nome do profissional", Toast.LENGTH_SHORT).show()
                        return@Button
                    }
                    val cleanEmail = email.trim().lowercase(Locale.ROOT)
                    if (cleanEmail.isNotEmpty() && !Regex("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$").matches(cleanEmail)) {
                        Toast.makeText(context, "Informe um e-mail válido do Google", Toast.LENGTH_SHORT).show()
                        return@Button
                    }
                    val pct = commissionText.parseFiniteDoubleOrDefault(0.0).coerceIn(0.0, 100.0)
                    when {
                        onSaveFull != null -> onSaveFull(
                            professional?.id,
                            trimmed,
                            specialty.trim(),
                            phone.trim(),
                            cleanEmail,
                            colorHex,
                            pct,
                            active,
                            availableOnline,
                            photoBase64
                        )
                        onSaveWithEmail != null -> onSaveWithEmail(
                            professional?.id,
                            trimmed,
                            specialty.trim(),
                            phone.trim(),
                            cleanEmail,
                            colorHex,
                            pct,
                            active,
                            availableOnline
                        )
                        else -> onSave(
                            professional?.id,
                            trimmed,
                            specialty.trim(),
                            phone.trim(),
                            colorHex,
                            pct,
                            active,
                            availableOnline
                        )
                    }
                },
                enabled = !isProcessingPhoto,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .testTag("save_professional_button"),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = OrangePrimary)
            ) {
                Text(
                    text = if (professional == null) "Salvar profissional" else "Atualizar profissional",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = Color.White
                )
            }

            if (professional != null && onDelete != null) {
                TextButton(
                    onClick = { showConfirmDelete = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("delete_professional_button")
                ) {
                    Text(
                        text = "Remover da equipe",
                        color = RedDanger,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }

    if (showConfirmDelete && professional != null && onDelete != null) {
        AlertDialog(
            onDismissRequest = { showConfirmDelete = false },
            containerColor = Color.White,
            title = {
                Text(
                    text = "Remover ${professional.name}?",
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
            },
            text = {
                Text(
                    text = "O profissional será removido da equipe ativa, mas o histórico e comissões dos atendimentos já realizados serão preservados.",
                    fontSize = 13.sp,
                    color = TextSoft
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showConfirmDelete = false
                        onDelete(professional.id)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RedDanger),
                    modifier = Modifier.testTag("confirm_delete_professional_button")
                ) {
                    Text("Remover", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmDelete = false }) {
                    Text("Cancelar", color = TextSoft)
                }
            }
        )
    }

    val cropSourceBitmap = pendingCropBitmap
    if (cropSourceBitmap != null) {
        StaffPhotoCropDialog(
            sourceBitmap = cropSourceBitmap,
            professionalName = name,
            onCancel = { pendingCropBitmap = null },
            onConfirmCrop = { zoom, panNormX, panNormY ->
                pendingCropBitmap = null
                scope.launch {
                    isProcessingPhoto = true
                    photoError = null
                    val encoded = withContext(Dispatchers.IO) {
                        val cropped = BusinessLogoUtils.cropBitmapToSquare(
                            source = cropSourceBitmap,
                            zoom = zoom,
                            panNormX = panNormX,
                            panNormY = panNormY,
                            targetSize = BusinessLogoUtils.STAFF_PHOTO_SIZE
                        )
                        try {
                            BusinessLogoUtils.encodeBitmapToOptimizedBase64(
                                bitmap = cropped,
                                maxDimension = BusinessLogoUtils.STAFF_PHOTO_SIZE,
                                maxEncodedBytes = BusinessLogoUtils.THUMBNAIL_MAX_BYTES
                            )
                        } finally {
                            if (!cropped.isRecycled) cropped.recycle()
                        }
                    }
                    isProcessingPhoto = false
                    if (encoded.isNotBlank()) {
                        photoBase64 = encoded
                    } else {
                        photoError = "Não foi possível otimizar a foto recortada."
                    }
                }
            }
        )
    }
}
