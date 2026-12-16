package com.example.ui.dialogs

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.theme.AppBorder
import com.example.ui.theme.OrangeDeep
import com.example.ui.theme.OrangePrimary
import com.example.ui.theme.OrangeSoft
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSoft
import kotlin.math.max

@Composable
fun StaffPhotoCropDialog(
    sourceBitmap: Bitmap,
    professionalName: String,
    onCancel: () -> Unit,
    onConfirmCrop: (zoom: Float, panNormX: Float, panNormY: Float) -> Unit
) {
    val previewImageBitmap = remember(sourceBitmap) { sourceBitmap.asImageBitmap() }
    var zoom by remember(sourceBitmap) { mutableFloatStateOf(1f) }
    var offsetX by remember(sourceBitmap) { mutableFloatStateOf(0f) }
    var offsetY by remember(sourceBitmap) { mutableFloatStateOf(0f) }
    var viewportSize by remember { mutableStateOf(IntSize.Zero) }

    fun maxOffsetsFor(targetZoom: Float): Pair<Float, Float> {
        val vpW = viewportSize.width.toFloat()
        val vpH = viewportSize.height.toFloat()
        if (vpW <= 0f || vpH <= 0f) return 0f to 0f
        val srcW = sourceBitmap.width.coerceAtLeast(1).toFloat()
        val srcH = sourceBitmap.height.coerceAtLeast(1).toFloat()
        val baseScale = max(vpW / srcW, vpH / srcH)
        val drawnW = srcW * baseScale * targetZoom
        val drawnH = srcH * baseScale * targetZoom
        val maxDx = ((drawnW - vpW) / 2f).coerceAtLeast(0f)
        val maxDy = ((drawnH - vpH) / 2f).coerceAtLeast(0f)
        return maxDx to maxDy
    }

    Dialog(
        onDismissRequest = onCancel,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .testTag("staff_photo_crop_dialog"),
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(OrangeSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Crop,
                            contentDescription = null,
                            tint = OrangeDeep,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Ajustar foto do perfil (1:1)",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                        Text(
                            text = "Arraste ou dê zoom para centralizar o rosto no círculo.",
                            fontSize = 12.sp,
                            color = TextSoft
                        )
                    }
                }

                // 1:1 circular guide viewport matching app-wide StaffAvatar & public site team avatar
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFF14141A))
                        .border(2.dp, OrangePrimary, RoundedCornerShape(16.dp))
                        .clipToBounds()
                        .onSizeChanged { size ->
                            viewportSize = size
                            val (maxDx, maxDy) = maxOffsetsFor(zoom)
                            offsetX = offsetX.coerceIn(-maxDx, maxDx)
                            offsetY = offsetY.coerceIn(-maxDy, maxDy)
                        }
                        .pointerInput(sourceBitmap) {
                            detectTransformGestures { _, pan, gestureZoom, _ ->
                                val nextZoom = (zoom * gestureZoom).coerceIn(1f, 4f)
                                val (maxDx, maxDy) = maxOffsetsFor(nextZoom)
                                zoom = nextZoom
                                offsetX = (offsetX + pan.x).coerceIn(-maxDx, maxDx)
                                offsetY = (offsetY + pan.y).coerceIn(-maxDy, maxDy)
                            }
                        }
                        .testTag("staff_photo_crop_viewport")
                ) {
                    Image(
                        bitmap = previewImageBitmap,
                        contentDescription = "Prévia do recorte circular da foto",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = zoom
                                scaleY = zoom
                                translationX = offsetX
                                translationY = offsetY
                            }
                    )

                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val diameter = minOf(size.width, size.height)
                        val left = (size.width - diameter) / 2f
                        val top = (size.height - diameter) / 2f
                        val overlayPath = Path().apply {
                            fillType = PathFillType.EvenOdd
                            addRect(Rect(0f, 0f, size.width, size.height))
                            addOval(Rect(left, top, left + diameter, top + diameter))
                        }
                        drawPath(
                            path = overlayPath,
                            color = Color.Black.copy(alpha = 0.56f)
                        )
                        drawOval(
                            color = Color.White.copy(alpha = 0.9f),
                            topLeft = androidx.compose.ui.geometry.Offset(left, top),
                            size = androidx.compose.ui.geometry.Size(diameter, diameter),
                            style = Stroke(width = 2.dp.toPx())
                        )
                    }

                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color.Black.copy(alpha = 0.62f))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "Recorte circular · Avatar 1:1",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.ZoomIn,
                        contentDescription = "Zoom",
                        tint = OrangeDeep,
                        modifier = Modifier.size(18.dp)
                    )
                    Slider(
                        value = zoom,
                        onValueChange = { nextZoom ->
                            zoom = nextZoom.coerceIn(1f, 4f)
                            val (maxDx, maxDy) = maxOffsetsFor(zoom)
                            offsetX = offsetX.coerceIn(-maxDx, maxDx)
                            offsetY = offsetY.coerceIn(-maxDy, maxDy)
                        },
                        valueRange = 1f..4f,
                        colors = SliderDefaults.colors(
                            thumbColor = OrangePrimary,
                            activeTrackColor = OrangePrimary,
                            inactiveTrackColor = AppBorder
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("staff_crop_zoom_slider")
                    )
                    TextButton(
                        onClick = {
                            zoom = 1f
                            offsetX = 0f
                            offsetY = 0f
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("staff_crop_reset_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.CenterFocusStrong,
                            contentDescription = null,
                            tint = OrangeDeep,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Centralizar", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = OrangeDeep)
                    }
                }

                Text(
                    text = "Profissional: ${professionalName.ifBlank { "Equipe" }} · Aparece em todo o app e no link público.",
                    fontSize = 11.5.sp,
                    color = TextSoft
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onCancel,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("staff_crop_cancel_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Cancelar", fontWeight = FontWeight.SemiBold, color = TextPrimary)
                    }
                    Button(
                        onClick = {
                            val (maxDx, maxDy) = maxOffsetsFor(zoom)
                            val panNormX = if (maxDx > 0.5f) (offsetX / maxDx).coerceIn(-1f, 1f) else 0f
                            val panNormY = if (maxDy > 0.5f) (offsetY / maxDy).coerceIn(-1f, 1f) else 0f
                            onConfirmCrop(zoom, panNormX, panNormY)
                        },
                        modifier = Modifier
                            .weight(1.3f)
                            .heightIn(min = 48.dp)
                            .testTag("staff_crop_confirm_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = OrangePrimary)
                    ) {
                        Text("Aplicar recorte", fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }
            }
        }
    }
}
