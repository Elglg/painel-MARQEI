package com.example.ui.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.ui.theme.AppBorder
import com.example.ui.theme.OrangeDeep
import com.example.ui.theme.OrangePrimary
import com.example.ui.theme.OrangeSoft
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSoft
import kotlin.math.roundToInt

@Composable
fun ProductTourOverlay(
    steps: List<TourStepSpec>,
    currentStepIndex: Int,
    tourTargetRegistry: TourTargetRegistry?,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSkip: () -> Unit,
    onComplete: () -> Unit
) {
    if (steps.isEmpty()) return
    val safeIndex = currentStepIndex.coerceIn(0, steps.lastIndex)
    val currentStep = steps[safeIndex]
    val isLastStep = safeIndex == steps.lastIndex

    BackHandler {
        if (safeIndex > 0) {
            onPrevious()
        } else {
            onSkip()
        }
    }

    val density = LocalDensity.current
    val spotlightPaddingPx = with(density) { 8.dp.toPx() }
    val spotlightRadiusPx = with(density) { 14.dp.toPx() }
    val ringStrokePx = with(density) { 2.5.dp.toPx() }
    val cardSpacingPx = with(density) { 16.dp.toPx() }

    var overlayOriginInWindow by remember { mutableStateOf(Offset.Zero) }
    var overlaySize by remember { mutableStateOf(IntSize.Zero) }

    val windowRect = tourTargetRegistry?.getRect(currentStep.targetId)
    val targetLocalRect = remember(windowRect, overlayOriginInWindow, overlaySize, spotlightPaddingPx) {
        if (windowRect != null && windowRect.width > 0f && windowRect.height > 0f && overlaySize.width > 0) {
            val left = (windowRect.left - overlayOriginInWindow.x - spotlightPaddingPx).coerceAtLeast(4f)
            val top = (windowRect.top - overlayOriginInWindow.y - spotlightPaddingPx).coerceAtLeast(4f)
            val right = (windowRect.right - overlayOriginInWindow.x + spotlightPaddingPx)
                .coerceAtMost((overlaySize.width - 4).toFloat().coerceAtLeast(left + 12f))
            val bottom = (windowRect.bottom - overlayOriginInWindow.y + spotlightPaddingPx)
                .coerceAtMost((overlaySize.height - 4).toFloat().coerceAtLeast(top + 12f))
            Rect(left, top, right, bottom)
        } else {
            null
        }
    }

    val fallbackRect = remember(overlaySize) {
        val cx = (overlaySize.width / 2f).coerceAtLeast(100f)
        val cy = (overlaySize.height / 2f).coerceAtLeast(100f)
        Rect(cx, cy, cx, cy)
    }

    val targetOrFallback = targetLocalRect ?: fallbackRect
    val animLeft by animateFloatAsState(targetOrFallback.left, tween(260), label = "spot_l")
    val animTop by animateFloatAsState(targetOrFallback.top, tween(260), label = "spot_t")
    val animRight by animateFloatAsState(targetOrFallback.right, tween(260), label = "spot_r")
    val animBottom by animateFloatAsState(targetOrFallback.bottom, tween(260), label = "spot_b")

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(60f)
            .onGloballyPositioned { coords ->
                if (coords.isAttached) {
                    overlayOriginInWindow = coords.positionInWindow()
                    overlaySize = coords.size
                }
            }
            .pointerInput(Unit) {
                detectTapGestures { /* Intercepta toques no fundo escurecido durante o guia */ }
            }
            .testTag("product_tour_overlay")
    ) {
        // Spotlight scrim + cutout ring
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
        ) {
            drawRect(color = Color(0xCC0D0E12))
            if (targetLocalRect != null) {
                val spotWidth = (animRight - animLeft).coerceAtLeast(16f)
                val spotHeight = (animBottom - animTop).coerceAtLeast(16f)
                drawRoundRect(
                    color = Color.Transparent,
                    topLeft = Offset(animLeft, animTop),
                    size = Size(spotWidth, spotHeight),
                    cornerRadius = CornerRadius(spotlightRadiusPx, spotlightRadiusPx),
                    blendMode = BlendMode.Clear
                )
                drawRoundRect(
                    color = OrangePrimary,
                    topLeft = Offset(animLeft, animTop),
                    size = Size(spotWidth, spotHeight),
                    cornerRadius = CornerRadius(spotlightRadiusPx, spotlightRadiusPx),
                    style = Stroke(width = ringStrokePx)
                )
            }
        }

        // Safe-area container for tooltip card
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(16.dp)
        ) {
            var safeOriginInOverlay by remember { mutableStateOf(Offset.Zero) }
            var cardHeightPx by remember { mutableIntStateOf(0) }
            val safeHeightPx = with(density) { maxHeight.toPx() }

            val computedTopOffsetPx = remember(
                targetLocalRect,
                safeOriginInOverlay,
                cardHeightPx,
                safeHeightPx,
                cardSpacingPx
            ) {
                val measuredCardH = if (cardHeightPx > 0) cardHeightPx.toFloat() else with(density) { 230.dp.toPx() }
                val maxTop = (safeHeightPx - measuredCardH).coerceAtLeast(0f)

                if (targetLocalRect == null) {
                    ((safeHeightPx - measuredCardH) / 2f).coerceIn(0f, maxTop)
                } else {
                    val localTargetTopInSafe = targetLocalRect.top - safeOriginInOverlay.y
                    val localTargetBottomInSafe = targetLocalRect.bottom - safeOriginInOverlay.y
                    val spaceBelow = safeHeightPx - localTargetBottomInSafe - cardSpacingPx
                    val spaceAbove = localTargetTopInSafe - cardSpacingPx

                    if (spaceBelow >= measuredCardH || spaceBelow >= spaceAbove) {
                        (localTargetBottomInSafe + cardSpacingPx).coerceIn(0f, maxTop)
                    } else {
                        (localTargetTopInSafe - cardSpacingPx - measuredCardH).coerceIn(0f, maxTop)
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .onGloballyPositioned { coords ->
                        if (coords.isAttached) {
                            safeOriginInOverlay = coords.positionInWindow() - overlayOriginInWindow
                        }
                    },
                contentAlignment = Alignment.TopCenter
            ) {
                Card(
                    modifier = Modifier
                        .offset { IntOffset(0, computedTopOffsetPx.roundToInt()) }
                        .widthIn(max = 460.dp)
                        .fillMaxWidth()
                        .onSizeChanged { cardHeightPx = it.height }
                        .testTag("tour_tooltip_card"),
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.2.dp, OrangePrimary.copy(alpha = 0.45f)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 12.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Top Row: Step counter + optional Business badge + Close/Skip
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(OrangeSoft)
                                        .padding(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = "Passo ${safeIndex + 1} de ${steps.size}",
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = OrangeDeep,
                                        modifier = Modifier.testTag("tour_step_counter")
                                    )
                                }

                                currentStep.businessBadge?.let { badge ->
                                    Row(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(Color(0xFFDBEAFE))
                                            .padding(horizontal = 9.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.AutoAwesome,
                                            contentDescription = null,
                                            tint = Color(0xFF1D4ED8),
                                            modifier = Modifier.size(12.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = badge,
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF1D4ED8)
                                        )
                                    }
                                }
                            }

                            IconButton(
                                onClick = onSkip,
                                modifier = Modifier
                                    .size(36.dp)
                                    .testTag("tour_close_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Fechar guia",
                                    tint = TextSoft,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        // Title & Description
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = currentStep.title,
                                fontSize = 17.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = TextPrimary,
                                modifier = Modifier.testTag("tour_step_title")
                            )
                            Text(
                                text = currentStep.description,
                                fontSize = 13.5.sp,
                                lineHeight = 19.sp,
                                color = TextSoft,
                                modifier = Modifier.testTag("tour_step_description")
                            )
                        }

                        // Step indicator dots
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            steps.forEachIndexed { idx, _ ->
                                Box(
                                    modifier = Modifier
                                        .height(6.dp)
                                        .width(if (idx == safeIndex) 18.dp else 6.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (idx == safeIndex) OrangePrimary
                                            else if (idx < safeIndex) OrangePrimary.copy(alpha = 0.4f)
                                            else AppBorder
                                        )
                                )
                            }
                        }

                        // Footer Actions
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            TextButton(
                                onClick = onSkip,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                modifier = Modifier.testTag("tour_skip_button")
                            ) {
                                Text(
                                    text = "Pular guia",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = TextSoft
                                )
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (safeIndex > 0) {
                                    OutlinedButton(
                                        onClick = onPrevious,
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, AppBorder),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                        modifier = Modifier.testTag("tour_prev_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                            contentDescription = null,
                                            tint = TextPrimary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = "Voltar",
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = TextPrimary
                                        )
                                    }
                                }

                                Button(
                                    onClick = { if (isLastStep) onComplete() else onNext() },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = OrangePrimary),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 9.dp),
                                    modifier = Modifier.testTag("tour_next_button")
                                ) {
                                    Text(
                                        text = if (isLastStep) "Concluir" else "Próximo",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Icon(
                                        imageVector = if (isLastStep) Icons.Default.Check else Icons.AutoMirrored.Filled.ArrowForward,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
