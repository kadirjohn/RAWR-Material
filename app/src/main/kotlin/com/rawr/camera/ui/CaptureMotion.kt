package com.rawr.camera.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.border
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

internal fun <T> snappySpring() = spring<T>(dampingRatio = .72f, stiffness = 650f)
internal fun <T> panelSpring() = spring<T>(dampingRatio = .82f, stiffness = 460f)
internal fun <T> gentleSpring() = spring<T>(dampingRatio = .88f, stiffness = 340f)
internal fun <T> indicatorSpring() = spring<T>(dampingRatio = .85f, stiffness = 380f)
internal fun <T> detentSpring() = spring<T>(dampingRatio = .78f, stiffness = 700f)
internal fun <T> captureColorSpec() = tween<T>(180)

internal fun capturePanelContentTransform() =
    fadeIn(tween(160)) + scaleIn(panelSpring(), initialScale = .97f) togetherWith fadeOut(tween(90))

@Composable
internal fun CapturePanelVisibility(
    visible: Boolean,
    modifier: Modifier = Modifier,
    fromTop: Boolean = false,
    content: @Composable () -> Unit
) {
    val direction = if (fromTop) -1 else 1
    val visibility = remember { MutableTransitionState(false) }
    visibility.targetState = visible
    AnimatedVisibility(
        visibleState = visibility,
        modifier = modifier,
        enter = fadeIn(tween(180)) + slideInVertically(panelSpring()) { direction * it / 4 } +
            scaleIn(panelSpring(), initialScale = .95f),
        exit = fadeOut(tween(100)) + slideOutVertically(panelSpring()) { direction * it / 6 } +
            scaleOut(panelSpring(), targetScale = .96f)
    ) { content() }
}

/** Measures options in their row's coordinates so selection can move without remeasuring children. */
internal class CaptureSelectionIndicator {
    internal val bounds = mutableStateMapOf<String, Rect>()
}

internal fun Modifier.captureSelectionOption(indicator: CaptureSelectionIndicator, key: String): Modifier = onPlaced {
    val position = it.positionInParent()
    if (position.x.isFinite() && position.y.isFinite()) {
        indicator.bounds[key] = Rect(position, Size(it.size.width.toFloat(), it.size.height.toFloat()))
    }
}

@Composable
internal fun Modifier.captureSelectionTrack(
    indicator: CaptureSelectionIndicator,
    keys: List<String>,
    selection: String?,
    shape: Shape,
    color: Color,
    idleColor: Color = Color.Transparent
): Modifier {
    val target = indicator.bounds[selection]
    val left by animateFloatAsState(target?.left ?: 0f, indicatorSpring(), label = "selection left")
    val width by animateFloatAsState(target?.width ?: 0f, indicatorSpring(), label = "selection width")
    val tint by animateColorAsState(color, captureColorSpec(), label = "selection color")
    return drawBehind {
        if (idleColor != Color.Transparent) {
            for (key in keys) {
                val cell = indicator.bounds[key] ?: continue
                translate(cell.left, cell.top) {
                    drawOutline(shape.createOutline(cell.size, layoutDirection, this), idleColor)
                }
            }
        }
        if (target != null && width > 0f) {
            translate(left, target.top) {
                drawOutline(shape.createOutline(Size(width, target.height), layoutDirection, this), tint)
            }
        }
    }
}

@Composable
internal fun Modifier.animatedCapturePill(active: Boolean, shape: Shape): Modifier {
    val fill by animateColorAsState(
        if (active) CaptureColors.Accent else if (CapturePalette.valueBackgrounds) {
            CaptureFlat.fill(Color(0xFF141414))
        } else Color.Transparent,
        captureColorSpec(),
        label = "pill fill"
    )
    val outline by animateColorAsState(
        if (active) CaptureColors.Accent else if (CapturePalette.valueBackgrounds) {
            CaptureFlat.outline(Color(0xFF262626))
        } else Color.Transparent,
        captureColorSpec(),
        label = "pill outline"
    )
    return flatPanel(fill, shape).border(1.dp, outline, shape)
}

/**
 * Keeps Android 15+ ViewRootImpl (Compose windows, ModalBottomSheet, Popup, Settings) voted at the
 * display's peak refresh rate (120 Hz) during touch and for 1500 ms after finger release, avoiding
 * Android 15's FrameRateCategory::Normal (60 Hz) throttle and HyperOS's 200 ms touchTimer drop.
 */
internal object TouchRefreshBoost {
    var active by mutableStateOf(false)
        private set

    @Volatile
    private var lastPokeMs = 0L

    fun poke() {
        lastPokeMs = android.os.SystemClock.uptimeMillis()
        if (!active) active = true
    }

    fun clear() {
        lastPokeMs = 0L
        active = false
    }

    fun peakHz(view: android.view.View): Float {
        val d = view.display ?: return 120f
        val mode = d.mode
        return d.supportedModes
            .filter { it.physicalWidth == mode.physicalWidth && it.physicalHeight == mode.physicalHeight }
            .maxOfOrNull { it.refreshRate }
            ?.coerceAtLeast(60f)
            ?: 120f
    }

    @Composable
    fun Effect() {
        LaunchedEffect(active) {
            while (active) {
                val elapsed = android.os.SystemClock.uptimeMillis() - lastPokeMs
                val remaining = 1_500L - elapsed
                if (remaining <= 0L) {
                    active = false
                    break
                }
                delay(remaining)
            }
        }
    }
}

@Composable
internal fun ApplyTouchRefreshRateBoost() {
    TouchRefreshBoost.Effect()
    if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.VANILLA_ICE_CREAM) return
    val view = LocalView.current
    val rate = if (TouchRefreshBoost.active) TouchRefreshBoost.peakHz(view) else 0f
    SideEffect {
        if (view.requestedFrameRate != rate) {
            view.requestedFrameRate = rate
            view.invalidate()
        }
    }
}

internal fun Modifier.observeTouchRefreshBoost(): Modifier = pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) {
            awaitPointerEvent(PointerEventPass.Initial)
            TouchRefreshBoost.poke()
        }
    }
}
