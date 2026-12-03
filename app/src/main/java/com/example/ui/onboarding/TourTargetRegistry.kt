package com.example.ui.onboarding

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned

@Stable
class TourTargetRegistry {
    private val _bounds = mutableStateMapOf<TourTargetId, Rect>()
    val bounds: Map<TourTargetId, Rect> get() = _bounds

    fun updateBounds(id: TourTargetId, rect: Rect) {
        if (rect.width > 0f && rect.height > 0f) {
            _bounds[id] = rect
        }
    }

    fun removeBounds(id: TourTargetId) {
        _bounds.remove(id)
    }

    fun getRect(id: TourTargetId): Rect? = _bounds[id]
}

@Composable
fun rememberTourTargetRegistry(): TourTargetRegistry {
    return remember { TourTargetRegistry() }
}

fun Modifier.tourTarget(
    registry: TourTargetRegistry?,
    targetId: TourTargetId
): Modifier = if (registry == null) {
    this
} else {
    composed {
        DisposableEffect(registry, targetId) {
            onDispose {
                registry.removeBounds(targetId)
            }
        }
        this.onGloballyPositioned { coords ->
            if (coords.isAttached) {
                registry.updateBounds(targetId, coords.boundsInWindow())
            }
        }
    }
}
