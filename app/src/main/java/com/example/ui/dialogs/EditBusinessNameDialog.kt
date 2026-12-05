package com.example.ui.dialogs

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Image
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
import androidx.compose.ui.graphics.luminance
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
import com.example.util.BookingLinkUtils
import com.example.util.BusinessLogoUtils
import com.example.util.BusinessStatsUtils
import com.example.util.PixPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val STOREFRONT_BRAND_PALETTE = listOf(
    "#FF7A1A",
    "#18181D",
    "#0F766E",
    "#1D4ED8",
    "#7C3AED",
    "#BE185D",
    "#B45309",
    "#15803D"
)

private val STOREFRONT_BG_PALETTE = listOf(
    "#F6F6F9",
    "#FAF6F0",
    "#FDF2F4",
    "#F0F8F5",
    "#F5F3FF",
    "#121218",
    "#0F172A",
    "#1F1218"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditBusinessNameDialog(
    currentName: String,
    currentSubtitle: String,
    currentLogoBase64: String = "",
    userId: String? = null,
    onDismiss: () -> Unit,
    onSave: (name: String, subtitle: String, logoBase64: String) -> Unit,
    currentPrimaryColorHex: String = "",
    currentSecondaryColorHex: String = "",
    currentCoverPhotoBase64: String = "",
    currentAddress: String = "",
    currentWhatsapp: String = "",
    currentInstagram: String = "",
    currentGalleryPhotosJson: String = "",
    onSaveExtended: ((
        name: String,
        subtitle: String,
        logoBase64: String,
        primaryColorHex: String,
        secondaryColorHex: String,
        coverPhotoBase64: String,
        address: String,
        whatsapp: String,
        instagram: String,
        galleryPhotosJson: String
    ) -> Unit)? = null,
    currentBackgroundColorHex: String = "",
    onSaveStorefront: ((
        name: String,
        subtitle: String,
        logoBase64: String,
        primaryColorHex: String,
        secondaryColorHex: String,
        backgroundColorHex: String,
        coverPhotoBase64: String,
        address: String,
        whatsapp: String,
        instagram: String,
        galleryPhotosJson: String
    ) -> Unit)? = null
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()

    var name by remember(currentName) { mutableStateOf(currentName) }
    var subtitle by remember(currentSubtitle) { mutableStateOf(currentSubtitle) }
    var logoBase64 by remember(currentLogoBase64) { mutableStateOf(currentLogoBase64) }
    var primaryColorHex by remember(currentPrimaryColorHex) { mutableStateOf(currentPrimaryColorHex) }
    var secondaryColorHex by remember(currentSecondaryColorHex) { mutableStateOf(currentSecondaryColorHex) }
    var backgroundColorHex by remember(currentBackgroundColorHex) { mutableStateOf(currentBackgroundColorHex) }
    var coverPhotoBase64 by remember(currentCoverPhotoBase64) { mutableStateOf(currentCoverPhotoBase64) }
    var address by remember(currentAddress) { mutableStateOf(currentAddress) }
    var whatsapp by remember(currentWhatsapp) { mutableStateOf(currentWhatsapp) }
    var instagram by remember(currentInstagram) { mutableStateOf(currentInstagram) }
    var galleryPhotos by remember(currentGalleryPhotosJson) {
        mutableStateOf(BusinessLogoUtils.decodeGalleryJson(currentGalleryPhotosJson))
    }

    var isProcessingImage by remember { mutableStateOf(false) }
    var isProcessingCover by remember { mutableStateOf(false) }
    var isProcessingGallery by remember { mutableStateOf(false) }
    var imageError by remember { mutableStateOf<String?>(null) }

    val previewBitmap = remember(logoBase64) {
        BusinessLogoUtils.decodeBase64ToImageBitmap(logoBase64)
    }
    val coverBitmap = remember(coverPhotoBase64) {
        BusinessLogoUtils.decodeBase64ToImageBitmap(coverPhotoBase64)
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

    val coverPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            isProcessingCover = true
            imageError = null
            val result = withContext(Dispatchers.IO) {
                BusinessLogoUtils.encodeUriToOptimizedBase64(
                    context = context,
                    uri = uri,
                    maxDimension = BusinessLogoUtils.COVER_MAX_DIMENSION,
                    maxEncodedBytes = BusinessLogoUtils.COVER_MAX_BYTES
                )
            }
            isProcessingCover = false
            result.onSuccess { encoded ->
                coverPhotoBase64 = encoded
            }.onFailure { err ->
                imageError = err.message ?: "Não foi possível carregar a foto de capa."
            }
        }
    }

    val galleryPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        if (galleryPhotos.size >= BusinessLogoUtils.MAX_GALLERY_PHOTOS) return@rememberLauncherForActivityResult
        scope.launch {
            isProcessingGallery = true
            imageError = null
            val result = withContext(Dispatchers.IO) {
                BusinessLogoUtils.encodeUriToOptimizedBase64(
                    context = context,
                    uri = uri,
                    maxDimension = BusinessLogoUtils.GALLERY_MAX_DIMENSION,
                    maxEncodedBytes = BusinessLogoUtils.GALLERY_MAX_BYTES
                )
            }
            isProcessingGallery = false
            result.onSuccess { encoded ->
                if (galleryPhotos.size < BusinessLogoUtils.MAX_GALLERY_PHOTOS) {
                    galleryPhotos = galleryPhotos + encoded
                }
            }.onFailure { err ->
                imageError = err.message ?: "Não foi possível adicionar a foto da galeria."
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
                onValueChange = { subtitle = it.take(500) },
                label = { Text("Descrição / Slogan do espaço") },
                placeholder = { Text("Conte brevemente sobre seus atendimentos e diferenciais") },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("business_subtitle_input"),
                shape = RoundedCornerShape(11.dp),
                singleLine = false,
                minLines = 2,
                maxLines = 4,
                colors = standardTextFieldColors
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Identidade Visual & Vitrine Pública 2.0
            Text(
                text = "Vitrine & Identidade do Link Público",
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = TextPrimary
            )
            Text(
                text = "Personalize foto de capa, cores, endereço e contatos exibidos aos clientes.",
                fontSize = 11.5.sp,
                color = TextSoft
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Foto de capa horizontal
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .border(1.dp, AppBorder, RoundedCornerShape(14.dp))
                    .background(Color(0xFFFAFAFC))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Foto de capa horizontal", fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                        Text("Destaque no topo da página pública (opcional)", fontSize = 11.5.sp, color = TextSoft)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(
                            onClick = {
                                if (!isProcessingCover) {
                                    imageError = null
                                    try {
                                        coverPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    } catch (_: Exception) {
                                        imageError = "Não foi possível abrir a galeria."
                                    }
                                }
                            },
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, OrangePrimary),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier
                                .heightIn(min = 40.dp)
                                .testTag("pick_cover_photo_button")
                        ) {
                            Icon(Icons.Default.Image, contentDescription = null, tint = OrangeDeep, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (coverPhotoBase64.isNotBlank()) "Alterar" else "Capa", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = OrangeDeep)
                        }
                        if (coverPhotoBase64.isNotBlank()) {
                            OutlinedButton(
                                onClick = { coverPhotoBase64 = "" },
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, RedDanger.copy(alpha = 0.5f)),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                modifier = Modifier
                                    .heightIn(min = 40.dp)
                                    .testTag("remove_cover_photo_button")
                            ) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = "Remover capa", tint = RedDanger, modifier = Modifier.size(15.dp))
                            }
                        }
                    }
                }
                if (isProcessingCover) {
                    Box(modifier = Modifier.fillMaxWidth().height(72.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = OrangePrimary, strokeWidth = 2.5.dp, modifier = Modifier.size(24.dp))
                    }
                } else if (coverBitmap != null) {
                    Image(
                        bitmap = coverBitmap,
                        contentDescription = "Prévia da foto de capa",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(104.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .testTag("cover_photo_preview")
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Cor principal & Cor secundária
            Text("Cor principal da página", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                STOREFRONT_BRAND_PALETTE.forEachIndexed { idx, hex ->
                    val parsed = BusinessStatsUtils.parseColorSafe(hex)
                    val selected = (primaryColorHex.ifBlank { "#FF7A1A" }).equals(hex, ignoreCase = true)
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(parsed)
                            .border(if (selected) 3.dp else 1.dp, if (selected) TextPrimary else AppBorder, CircleShape)
                            .testTag("brand_primary_swatch_$idx")
                            .clickable { primaryColorHex = hex },
                        contentAlignment = Alignment.Center
                    ) {
                        if (selected) {
                            Icon(Icons.Default.Check, contentDescription = "Selecionada", tint = if (parsed.luminance() > 0.55f) TextPrimary else Color.White, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = primaryColorHex,
                    onValueChange = { primaryColorHex = it.take(7) },
                    label = { Text("Hex principal") },
                    placeholder = { Text("#FF7A1A") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("brand_primary_hex_input"),
                    shape = RoundedCornerShape(11.dp),
                    colors = standardTextFieldColors
                )
                OutlinedTextField(
                    value = secondaryColorHex,
                    onValueChange = { secondaryColorHex = it.take(7) },
                    label = { Text("Hex secundária") },
                    placeholder = { Text("#18181D") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("brand_secondary_hex_input"),
                    shape = RoundedCornerShape(11.dp),
                    colors = standardTextFieldColors
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Cor de fundo da página pública", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                if (backgroundColorHex.isNotBlank()) {
                    TextButton(
                        onClick = { backgroundColorHex = "" },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        modifier = Modifier.testTag("reset_background_color_button")
                    ) {
                        Text("Usar padrão", fontSize = 11.5.sp, color = OrangeDeep, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                STOREFRONT_BG_PALETTE.forEachIndexed { idx, hex ->
                    val parsed = BusinessStatsUtils.parseColorSafe(hex)
                    val selected = (backgroundColorHex.ifBlank { "#F6F6F9" }).equals(hex, ignoreCase = true)
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(parsed)
                            .border(if (selected) 3.dp else 1.dp, if (selected) OrangePrimary else AppBorder, CircleShape)
                            .testTag("brand_background_swatch_$idx")
                            .clickable { backgroundColorHex = hex },
                        contentAlignment = Alignment.Center
                    ) {
                        if (selected) {
                            Icon(
                                Icons.Default.Check,
                                contentDescription = "Fundo selecionado",
                                tint = if (parsed.luminance() > 0.45f) TextPrimary else Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = backgroundColorHex,
                onValueChange = { backgroundColorHex = it.take(7) },
                label = { Text("Hex fundo (claro ou escuro)") },
                placeholder = { Text("#F6F6F9") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("brand_background_hex_input"),
                shape = RoundedCornerShape(11.dp),
                colors = standardTextFieldColors
            )

            val effectivePreviewColor = remember(primaryColorHex) {
                val normalized = BookingLinkUtils.normalizeOptionalHexColor(primaryColorHex)
                if (normalized.isNotEmpty()) BusinessStatsUtils.parseColorSafe(normalized) else OrangePrimary
            }
            val effectiveBgPreviewColor = remember(backgroundColorHex) {
                val normalized = BookingLinkUtils.normalizeOptionalHexColor(backgroundColorHex)
                if (normalized.isNotEmpty()) BusinessStatsUtils.parseColorSafe(normalized) else Color(0xFFF6F6F9)
            }
            val isDarkBgPreview = effectiveBgPreviewColor.luminance() < 0.25f
            val bgPreviewTitleColor = if (isDarkBgPreview) Color(0xFFF3F3F7) else TextPrimary
            val cardSurfacePreview = if (isDarkBgPreview) Color(0xFF1C1C24) else Color.White
            val buttonFg = if (effectivePreviewColor.luminance() > 0.52f) TextPrimary else Color.White
            Spacer(modifier = Modifier.height(8.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(effectiveBgPreviewColor)
                    .border(1.dp, AppBorder, RoundedCornerShape(12.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Prévia da página (${if (isDarkBgPreview) "modo escuro automático" else "modo claro"})",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = bgPreviewTitleColor
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(cardSurfacePreview)
                        .padding(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(9.dp))
                            .background(effectivePreviewColor)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Agendar horário (contraste automático)",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = buttonFg
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Endereço, WhatsApp e Instagram
            OutlinedTextField(
                value = address,
                onValueChange = { address = it.take(160) },
                label = { Text("Endereço do espaço (opcional — abre no Google Maps)") },
                placeholder = { Text("Ex: Rua das Flores, 120 - Centro") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("business_address_input"),
                shape = RoundedCornerShape(11.dp),
                colors = standardTextFieldColors
            )

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = whatsapp,
                    onValueChange = { whatsapp = it.take(32) },
                    label = { Text("WhatsApp público") },
                    placeholder = { Text("(11) 99999-8888") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("business_whatsapp_input"),
                    shape = RoundedCornerShape(11.dp),
                    colors = standardTextFieldColors
                )
                OutlinedTextField(
                    value = instagram,
                    onValueChange = { instagram = it.take(80) },
                    label = { Text("Instagram") },
                    placeholder = { Text("@seuestudio") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("business_instagram_input"),
                    shape = RoundedCornerShape(11.dp),
                    colors = standardTextFieldColors
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Galeria do espaço (até 4 fotos)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .border(1.dp, AppBorder, RoundedCornerShape(14.dp))
                    .background(Color(0xFFFAFAFC))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Fotos do espaço (${galleryPhotos.size}/${BusinessLogoUtils.MAX_GALLERY_PHOTOS})",
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                        Text(
                            text = "Exibidas no rodapé institucional da página pública",
                            fontSize = 11.5.sp,
                            color = TextSoft
                        )
                    }
                    if (galleryPhotos.size < BusinessLogoUtils.MAX_GALLERY_PHOTOS) {
                        OutlinedButton(
                            onClick = {
                                if (!isProcessingGallery) {
                                    imageError = null
                                    try {
                                        galleryPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    } catch (_: Exception) {
                                        imageError = "Não foi possível abrir a galeria."
                                    }
                                }
                            },
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, OrangePrimary),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier
                                .heightIn(min = 40.dp)
                                .testTag("add_gallery_photo_button")
                        ) {
                            Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, tint = OrangeDeep, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Adicionar", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = OrangeDeep)
                        }
                    }
                }
                if (isProcessingGallery) {
                    CircularProgressIndicator(color = OrangePrimary, strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
                }
                if (galleryPhotos.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        galleryPhotos.forEachIndexed { idx, rawB64 ->
                            val bmp = remember(rawB64) { BusinessLogoUtils.decodeBase64ToImageBitmap(rawB64) }
                            Box(
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(OrangeSoft)
                            ) {
                                if (bmp != null) {
                                    Image(
                                        bitmap = bmp,
                                        contentDescription = "Foto do espaço ${idx + 1}",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(4.dp)
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.65f))
                                        .testTag("remove_gallery_photo_$idx")
                                        .clickable {
                                            galleryPhotos = galleryPhotos.filterIndexed { i, _ -> i != idx }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = "Remover foto", tint = Color.White, modifier = Modifier.size(14.dp))
                                }
                            }
                        }
                    }
                }
            }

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
                    val cleanPrimary = BookingLinkUtils.normalizeOptionalHexColor(primaryColorHex)
                    val cleanSecondary = BookingLinkUtils.normalizeOptionalHexColor(secondaryColorHex)
                    val cleanBg = BookingLinkUtils.normalizeOptionalHexColor(backgroundColorHex)
                    val cleanAddress = address.trim()
                    val cleanWhatsapp = whatsapp.trim()
                    val cleanInstagram = BookingLinkUtils.normalizeInstagramHandleOrUrl(instagram)
                    val cleanGallery = BusinessLogoUtils.encodeGalleryJson(galleryPhotos)
                    when {
                        onSaveStorefront != null -> onSaveStorefront(
                            name,
                            subtitle,
                            logoBase64,
                            cleanPrimary,
                            cleanSecondary,
                            cleanBg,
                            coverPhotoBase64,
                            cleanAddress,
                            cleanWhatsapp,
                            cleanInstagram,
                            cleanGallery
                        )
                        onSaveExtended != null -> onSaveExtended(
                            name,
                            subtitle,
                            logoBase64,
                            cleanPrimary,
                            cleanSecondary,
                            coverPhotoBase64,
                            cleanAddress,
                            cleanWhatsapp,
                            cleanInstagram,
                            cleanGallery
                        )
                        else -> onSave(name, subtitle, logoBase64)
                    }
                },
                enabled = !isProcessingImage && !isProcessingCover && !isProcessingGallery,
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
