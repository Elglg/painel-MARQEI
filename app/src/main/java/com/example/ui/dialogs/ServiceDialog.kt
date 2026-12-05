package com.example.ui.dialogs

import android.net.Uri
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Spa
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import com.example.data.model.ServiceItem
import com.example.ui.theme.AppBorder
import com.example.ui.theme.OrangeDeep
import com.example.ui.theme.OrangePrimary
import com.example.ui.theme.OrangeSoft
import com.example.ui.theme.RedDanger
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSoft
import com.example.util.BusinessLogoUtils
import com.example.util.parseFiniteDoubleOrDefault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ServiceDialog(
    service: ServiceItem? = null,
    onDismiss: () -> Unit,
    onSave: (id: String?, name: String, price: Double, durationMinutes: Int) -> Unit,
    onDelete: ((String) -> Unit)? = null,
    onSaveWithDetails: ((
        id: String?,
        name: String,
        price: Double,
        durationMinutes: Int,
        description: String,
        category: String,
        photoBase64: String
    ) -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val initialDuration = (service?.durationMinutes ?: 30).coerceIn(5, 720)
    var name by remember(service) { mutableStateOf(service?.name ?: "") }
    var priceText by remember(service) {
        mutableStateOf(
            if (service != null && service.price > 0.0) String.format(java.util.Locale.US, "%.2f", service.price) else ""
        )
    }
    var description by remember(service) { mutableStateOf(service?.description.orEmpty()) }
    var category by remember(service) { mutableStateOf(service?.category.orEmpty()) }
    var photoBase64 by remember(service) { mutableStateOf(service?.photoBase64.orEmpty()) }
    var isProcessingPhoto by remember { mutableStateOf(false) }
    var photoError by remember { mutableStateOf<String?>(null) }

    val photoPreview = remember(photoBase64) {
        BusinessLogoUtils.decodeBase64ToImageBitmap(photoBase64)
    }
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            isProcessingPhoto = true
            photoError = null
            val res = withContext(Dispatchers.IO) {
                BusinessLogoUtils.encodeUriToOptimizedBase64(
                    context = context,
                    uri = uri,
                    maxDimension = BusinessLogoUtils.THUMBNAIL_MAX_DIMENSION,
                    maxEncodedBytes = BusinessLogoUtils.THUMBNAIL_MAX_BYTES
                )
            }
            isProcessingPhoto = false
            res.onSuccess { photoBase64 = it }
                .onFailure { photoError = it.message ?: "Erro ao carregar foto do serviço." }
        }
    }
    var durationHours by remember(service) { mutableStateOf((initialDuration / 60).toString()) }
    var durationMinutes by remember(service) { mutableStateOf((initialDuration % 60).toString()) }

    val quickDurations = remember {
        listOf(
            15 to "15 min",
            30 to "30 min",
            45 to "45 min",
            60 to "1h",
            90 to "1h 30",
            120 to "2h",
            180 to "3h"
        )
    }

    val rawTotalMinutes = remember(durationHours, durationMinutes) {
        val h = durationHours.toIntOrNull() ?: 0
        val m = durationMinutes.toIntOrNull() ?: 0
        h * 60 + m
    }
    val clampedTotalMinutes = rawTotalMinutes.coerceIn(5, 720)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color.White,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 36.dp)
                .testTag("service_form_sheet")
        ) {
            // Drag handle
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .width(40.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFD6D6DC))
            )

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = if (service == null) "Novo Serviço" else "Editar Serviço",
                style = MaterialTheme.typography.titleLarge.copy(
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
            )

            Spacer(modifier = Modifier.height(18.dp))

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Nome do serviço *") },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("service_name_input"),
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = OrangePrimary,
                    unfocusedBorderColor = AppBorder
                )
            )

            Spacer(modifier = Modifier.height(14.dp))

            OutlinedTextField(
                value = priceText,
                onValueChange = { input ->
                    if (input.isEmpty() || input.matches(Regex("^\\d*([.,]\\d{0,2})?$"))) {
                        priceText = input
                    }
                },
                label = { Text("Preço (R$)") },
                placeholder = { Text("0,00") },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("service_price_input"),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = OrangePrimary,
                    unfocusedBorderColor = AppBorder
                )
            )

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "Duração do serviço *",
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
            )

            Spacer(modifier = Modifier.height(8.dp))

            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(quickDurations) { (mins, label) ->
                    val isSelected = rawTotalMinutes == mins
                    Box(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isSelected) OrangePrimary else Color(0xFFF6F6F8))
                            .border(
                                width = 1.dp,
                                color = if (isSelected) OrangePrimary else AppBorder,
                                shape = RoundedCornerShape(12.dp)
                            )
                            .clickable {
                                durationHours = (mins / 60).toString()
                                durationMinutes = (mins % 60).toString()
                            }
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                            .testTag("service_duration_chip_$mins"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            fontSize = 13.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                            color = if (isSelected) Color.White else TextPrimary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = durationHours,
                    onValueChange = { input ->
                        durationHours = input.filter { ch -> ch.isDigit() }.take(2)
                    },
                    label = { Text("Horas (h)") },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("service_duration_hours_input"),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = OrangePrimary,
                        unfocusedBorderColor = AppBorder
                    )
                )

                OutlinedTextField(
                    value = durationMinutes,
                    onValueChange = { input ->
                        durationMinutes = input.filter { ch -> ch.isDigit() }.take(3)
                    },
                    label = { Text("Minutos (min)") },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("service_duration_minutes_input"),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = OrangePrimary,
                        unfocusedBorderColor = AppBorder
                    )
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            val durationHintText = when {
                rawTotalMinutes < 5 -> "Informe uma duração mínima de 5 minutos."
                rawTotalMinutes > 720 -> "Duração máxima de 12 horas (720 min) — será ajustada ao salvar."
                clampedTotalMinutes >= 60 -> {
                    val h = clampedTotalMinutes / 60
                    val m = clampedTotalMinutes % 60
                    if (m > 0) "Tempo padrão do serviço: ${h}h ${m}min (${clampedTotalMinutes} min)"
                    else "Tempo padrão do serviço: ${h}h (${clampedTotalMinutes} min)"
                }
                else -> "Tempo padrão do serviço: $clampedTotalMinutes min"
            }
            Text(
                text = durationHintText,
                fontSize = 12.sp,
                fontWeight = if (rawTotalMinutes < 5) FontWeight.SemiBold else FontWeight.Medium,
                color = if (rawTotalMinutes < 5) RedDanger else TextSoft,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (rawTotalMinutes < 5) Color(0xFFFDE8E8) else OrangeSoft.copy(alpha = 0.65f))
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            )

            Spacer(modifier = Modifier.height(14.dp))

            OutlinedTextField(
                value = category,
                onValueChange = { category = it.take(40) },
                label = { Text("Categoria (opcional)") },
                placeholder = { Text("Ex: Unhas, Cabelo, Estética") },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("service_category_input"),
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = OrangePrimary,
                    unfocusedBorderColor = AppBorder
                )
            )

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = description,
                onValueChange = { description = it.take(240) },
                label = { Text("Descrição para o cliente (opcional)") },
                placeholder = { Text("O que está incluso neste serviço?") },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("service_description_input"),
                singleLine = false,
                minLines = 2,
                maxLines = 3,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = OrangePrimary,
                    unfocusedBorderColor = AppBorder
                )
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Foto opcional do serviço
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
                    modifier = Modifier
                        .size(54.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(OrangeSoft),
                    contentAlignment = Alignment.Center
                ) {
                    when {
                        isProcessingPhoto -> CircularProgressIndicator(
                            color = OrangePrimary,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(22.dp)
                        )
                        photoPreview != null -> Image(
                            bitmap = photoPreview,
                            contentDescription = "Foto do serviço",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        else -> Icon(
                            imageVector = Icons.Default.Spa,
                            contentDescription = null,
                            tint = OrangeDeep,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Foto do serviço (opcional)",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                    Text(
                        text = "Exibida nos cards da página pública",
                        fontSize = 11.5.sp,
                        color = TextSoft
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                                .heightIn(min = 40.dp)
                                .testTag("pick_service_photo_button")
                        ) {
                            Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, tint = OrangeDeep, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (photoBase64.isNotBlank()) "Alterar" else "Escolher", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = OrangeDeep)
                        }
                        if (photoBase64.isNotBlank()) {
                            OutlinedButton(
                                onClick = { photoBase64 = ""; photoError = null },
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, RedDanger.copy(alpha = 0.5f)),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier
                                    .heightIn(min = 40.dp)
                                    .testTag("remove_service_photo_button")
                            ) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = "Remover foto", tint = RedDanger, modifier = Modifier.size(15.dp))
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

            Spacer(modifier = Modifier.height(20.dp))

            Button(
                onClick = {
                    val price = priceText.parseFiniteDoubleOrDefault(0.0).coerceAtLeast(0.0)
                    if (name.isNotBlank() && rawTotalMinutes >= 5) {
                        if (onSaveWithDetails != null) {
                            onSaveWithDetails(
                                service?.id,
                                name.trim(),
                                price,
                                clampedTotalMinutes,
                                description.trim(),
                                category.trim(),
                                photoBase64
                            )
                        } else {
                            onSave(service?.id, name.trim(), price, clampedTotalMinutes)
                        }
                        onDismiss()
                    }
                },
                enabled = !isProcessingPhoto && name.isNotBlank() && rawTotalMinutes >= 5,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("save_service_button"),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = OrangePrimary,
                    contentColor = Color.White
                )
            ) {
                Text(
                    text = if (service == null) "Salvar serviço" else "Atualizar serviço",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            if (service != null && onDelete != null) {
                Spacer(modifier = Modifier.height(8.dp))
                TextButton(
                    onClick = {
                        onDelete(service.id)
                        onDismiss()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    Text("Excluir serviço", color = RedDanger, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
