package com.example.ui.dialogs

import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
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
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Info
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
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.ServiceItem
import com.example.ui.components.PromoAndAdvanceSection
import com.example.ui.components.PromoBadgePill
import com.example.ui.theme.AppBorder
import com.example.ui.theme.GreenSuccess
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
    ) -> Unit)? = null,
    onSaveFull: ((
        id: String?,
        name: String,
        price: Double,
        durationMinutes: Int,
        description: String,
        category: String,
        photoBase64: String,
        promoEnabled: Boolean,
        promoPrice: Double,
        advanceEnabled: Boolean,
        advanceType: String,
        advanceValue: Double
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
    var promoEnabled by remember(service) { mutableStateOf(service?.promoEnabled ?: false) }
    var promoPriceText by remember(service) {
        mutableStateOf(
            if (service != null && service.promoPrice > 0.0) String.format(java.util.Locale.US, "%.2f", service.promoPrice) else ""
        )
    }
    var advanceEnabled by remember(service) { mutableStateOf(service?.advanceEnabled ?: false) }
    var advanceType by remember(service) { mutableStateOf(service?.advanceType ?: ServiceItem.ADVANCE_TYPE_FIXED) }
    var advanceValueText by remember(service) {
        mutableStateOf(
            if (service != null && service.advanceValue > 0.0) {
                if (service.advanceType == ServiceItem.ADVANCE_TYPE_PERCENT && service.advanceValue % 1.0 == 0.0) {
                    service.advanceValue.toInt().toString()
                } else {
                    String.format(java.util.Locale.US, "%.2f", service.advanceValue)
                }
            } else ""
        )
    }
    var description by remember(service) { mutableStateOf(service?.description.orEmpty()) }
    var category by remember(service) { mutableStateOf(service?.category.orEmpty()) }
    var photoBase64 by remember(service) { mutableStateOf(service?.photoBase64.orEmpty()) }
    var isProcessingPhoto by remember { mutableStateOf(false) }
    var photoError by remember { mutableStateOf<String?>(null) }
    var pendingCropBitmap by remember { mutableStateOf<Bitmap?>(null) }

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
                BusinessLogoUtils.decodeUriToBitmapForEditing(context = context, uri = uri)
            }
            isProcessingPhoto = false
            res.onSuccess { decoded ->
                pendingCropBitmap = decoded
            }.onFailure {
                photoError = it.message ?: "Erro ao carregar foto do serviço."
            }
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

            val parsedRegularPrice = priceText.parseFiniteDoubleOrDefault(0.0).coerceAtLeast(0.0)
            PromoAndAdvanceSection(
                tagPrefix = "service",
                regularPrice = parsedRegularPrice,
                promoEnabled = promoEnabled,
                onPromoEnabledChange = { promoEnabled = it },
                promoPriceText = promoPriceText,
                onPromoPriceTextChange = { promoPriceText = it },
                advanceEnabled = advanceEnabled,
                onAdvanceEnabledChange = { advanceEnabled = it },
                advanceType = advanceType,
                onAdvanceTypeChange = { advanceType = it },
                advanceValueText = advanceValueText,
                onAdvanceValueTextChange = { advanceValueText = it },
                itemKindLabel = "serviço"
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

            // Foto opcional do serviço com instruções da vitrine e prévia real 4:3
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .border(1.dp, AppBorder, RoundedCornerShape(14.dp))
                    .background(Color(0xFFFAFAFC))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Foto do serviço na vitrine (opcional)",
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )

                // Instruções claras de proporção 4:3 e enquadramento na vitrine
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(OrangeSoft.copy(alpha = 0.65f))
                        .border(1.dp, OrangePrimary.copy(alpha = 0.3f), RoundedCornerShape(10.dp))
                        .padding(10.dp)
                        .testTag("service_photo_guidelines"),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = null,
                        tint = OrangeDeep,
                        modifier = Modifier.size(18.dp)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Como fica na vitrine pública (proporção 4:3)",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = OrangeDeep
                        )
                        Text(
                            text = "• Use foto horizontal ou ajuste o recorte 4:3 (ex: 800×600).",
                            fontSize = 11.5.sp,
                            color = TextPrimary,
                            lineHeight = 15.sp
                        )
                        Text(
                            text = "• Centralize o foco do serviço no meio e evite textos perto das bordas.",
                            fontSize = 11.5.sp,
                            color = TextPrimary,
                            lineHeight = 15.sp
                        )
                    }
                }

                // Prévia real de como o card aparece na vitrine (4:3)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .border(1.dp, AppBorder, RoundedCornerShape(14.dp))
                        .background(Color.White)
                        .testTag("service_photo_vitrine_preview")
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(4f / 3f)
                            .background(OrangeSoft.copy(alpha = 0.55f)),
                        contentAlignment = Alignment.Center
                    ) {
                        when {
                            isProcessingPhoto -> CircularProgressIndicator(
                                color = OrangePrimary,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(28.dp)
                            )
                            photoPreview != null -> {
                                Image(
                                    bitmap = photoPreview,
                                    contentDescription = "Prévia da foto do serviço na vitrine 4:3",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(8.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(Color.Black.copy(alpha = 0.65f))
                                        .padding(horizontal = 9.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = "Prévia na vitrine · 4:3",
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color.White
                                    )
                                }
                            }
                            else -> Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(16.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Spa,
                                    contentDescription = null,
                                    tint = OrangeDeep,
                                    modifier = Modifier.size(28.dp)
                                )
                                Text(
                                    text = "Área da foto na vitrine (4:3 horizontal)",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = OrangeDeep
                                )
                                Text(
                                    text = "Ao escolher uma foto, você ajusta o zoom e o enquadramento 4:3.",
                                    fontSize = 11.sp,
                                    color = TextSoft
                                )
                            }
                        }
                    }

                    if (photoPreview != null) {
                        val previewRegular = priceText.parseFiniteDoubleOrDefault(0.0).coerceAtLeast(0.0)
                        val previewPromo = promoPriceText.parseFiniteDoubleOrDefault(0.0).coerceAtLeast(0.0)
                        val previewHasPromo = promoEnabled && previewRegular > 0.0 && previewPromo > 0.0 && previewPromo < previewRegular
                        val formattedRegular = String.format(java.util.Locale("pt", "BR"), "R$ %.2f", previewRegular)
                        val formattedEffective = String.format(
                            java.util.Locale("pt", "BR"),
                            "R$ %.2f",
                            if (previewHasPromo) previewPromo else previewRegular
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (category.isNotBlank()) {
                                        Text(
                                            text = category.trim(),
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = OrangeDeep,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(999.dp))
                                                .background(OrangeSoft)
                                                .padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                    if (previewHasPromo) {
                                        PromoBadgePill()
                                    }
                                }
                                Text(
                                    text = "$clampedTotalMinutes min",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = TextSoft
                                )
                            }
                            Text(
                                text = name.trim().ifBlank { "Nome do serviço" },
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (description.isNotBlank()) {
                                Text(
                                    text = description.trim(),
                                    fontSize = 11.5.sp,
                                    color = TextSoft,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (previewHasPromo) {
                                        Text(
                                            text = formattedRegular,
                                            fontSize = 11.5.sp,
                                            color = TextSoft,
                                            textDecoration = TextDecoration.LineThrough
                                        )
                                    }
                                    Text(
                                        text = formattedEffective,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (previewHasPromo) GreenSuccess else OrangeDeep
                                    )
                                }
                                Text(
                                    text = "Selecionar",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TextPrimary,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .border(1.dp, AppBorder, RoundedCornerShape(999.dp))
                                        .padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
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
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, OrangePrimary),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("pick_service_photo_button")
                    ) {
                        Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, tint = OrangeDeep, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (photoBase64.isNotBlank()) "Trocar foto" else "Escolher foto", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = OrangeDeep)
                    }
                    if (photoBase64.isNotBlank()) {
                        OutlinedButton(
                            onClick = {
                                if (!isProcessingPhoto) {
                                    photoError = null
                                    scope.launch {
                                        val existingBmp = withContext(Dispatchers.IO) {
                                            BusinessLogoUtils.decodeBase64ToBitmap(photoBase64)
                                        }
                                        if (existingBmp != null) {
                                            pendingCropBitmap = existingBmp
                                        } else {
                                            photoError = "Escolha uma nova foto para ajustar o recorte."
                                        }
                                    }
                                }
                            },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, OrangePrimary.copy(alpha = 0.7f)),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("adjust_service_photo_crop_button")
                        ) {
                            Icon(Icons.Default.Crop, contentDescription = "Ajustar 4:3", tint = OrangeDeep, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Ajustar 4:3", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = OrangeDeep)
                        }
                        OutlinedButton(
                            onClick = { photoBase64 = ""; photoError = null },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, RedDanger.copy(alpha = 0.5f)),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("remove_service_photo_button")
                        ) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = "Remover foto", tint = RedDanger, modifier = Modifier.size(16.dp))
                        }
                    }
                }
                photoError?.let {
                    Text(text = it, fontSize = 11.5.sp, color = RedDanger)
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            Button(
                onClick = {
                    val price = priceText.parseFiniteDoubleOrDefault(0.0).coerceAtLeast(0.0)
                    val parsedPromo = promoPriceText.parseFiniteDoubleOrDefault(0.0).coerceAtLeast(0.0)
                    val parsedAdv = advanceValueText.parseFiniteDoubleOrDefault(0.0).coerceAtLeast(0.0)
                    if (promoEnabled && (parsedPromo <= 0.0 || parsedPromo >= price)) {
                        Toast.makeText(context, "O preço promocional deve ser menor que o valor normal", Toast.LENGTH_SHORT).show()
                        return@Button
                    }
                    val effPrice = if (promoEnabled) parsedPromo else price
                    if (advanceEnabled) {
                        val isPct = advanceType.equals(ServiceItem.ADVANCE_TYPE_PERCENT, ignoreCase = true)
                        if (isPct && (parsedAdv <= 0.0 || parsedAdv > 100.0)) {
                            Toast.makeText(context, "Informe uma porcentagem de sinal entre 1% e 100%", Toast.LENGTH_SHORT).show()
                            return@Button
                        }
                        if (!isPct && (parsedAdv <= 0.0 || (effPrice > 0.0 && parsedAdv > effPrice))) {
                            Toast.makeText(context, "O valor do sinal deve ser maior que zero e até o preço do serviço", Toast.LENGTH_SHORT).show()
                            return@Button
                        }
                    }
                    if (name.isNotBlank() && rawTotalMinutes >= 5) {
                        if (onSaveFull != null) {
                            onSaveFull(
                                service?.id,
                                name.trim(),
                                price,
                                clampedTotalMinutes,
                                description.trim(),
                                category.trim(),
                                photoBase64,
                                promoEnabled,
                                if (promoEnabled) parsedPromo else 0.0,
                                advanceEnabled,
                                advanceType,
                                if (advanceEnabled) parsedAdv else 0.0
                            )
                        } else if (onSaveWithDetails != null) {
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

    val cropSourceBitmap = pendingCropBitmap
    if (cropSourceBitmap != null) {
        ServicePhotoCropDialog(
            sourceBitmap = cropSourceBitmap,
            serviceTitle = name,
            onCancel = { pendingCropBitmap = null },
            onConfirmCrop = { zoom, panNormX, panNormY ->
                pendingCropBitmap = null
                scope.launch {
                    isProcessingPhoto = true
                    photoError = null
                    val encoded = withContext(Dispatchers.IO) {
                        val cropped = BusinessLogoUtils.cropBitmapTo4By3(
                            source = cropSourceBitmap,
                            zoom = zoom,
                            panNormX = panNormX,
                            panNormY = panNormY,
                            targetWidth = BusinessLogoUtils.SERVICE_PHOTO_MAX_WIDTH,
                            targetHeight = BusinessLogoUtils.SERVICE_PHOTO_MAX_HEIGHT
                        )
                        try {
                            BusinessLogoUtils.encodeBitmapToOptimizedBase64(
                                bitmap = cropped,
                                maxDimension = BusinessLogoUtils.SERVICE_PHOTO_MAX_WIDTH,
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
