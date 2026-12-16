package com.example.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.util.BusinessLogoUtils
import com.example.util.BusinessStatsUtils

@Composable
fun StaffAvatar(
    name: String,
    colorHex: String?,
    photoBase64: String,
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
    borderWidth: Dp = 2.dp,
    borderColorOverride: Color? = null
) {
    val accentColor = remember(colorHex) { BusinessStatsUtils.parseColorSafe(colorHex) }
    val resolvedBorder = borderColorOverride ?: accentColor
    val avatarBitmap = remember(photoBase64) {
        if (photoBase64.isBlank()) null else BusinessLogoUtils.decodeBase64ToImageBitmap(photoBase64)
    }
    val initial = name.trim().firstOrNull()?.uppercase() ?: "P"
    val fontSizeSp = (size.value * 0.40f).coerceIn(9f, 22f).sp

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(if (avatarBitmap != null) Color.White else accentColor.copy(alpha = 0.16f))
            .border(borderWidth, resolvedBorder, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        if (avatarBitmap != null) {
            Image(
                bitmap = avatarBitmap,
                contentDescription = "Foto de ${name.ifBlank { "profissional" }}",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Text(
                text = initial,
                fontWeight = FontWeight.ExtraBold,
                fontSize = fontSizeSp,
                color = accentColor,
                maxLines = 1
            )
        }
    }
}
