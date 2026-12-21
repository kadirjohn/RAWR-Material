package com.rawr.camera.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal fun <T> snappySpring() = spring<T>(dampingRatio = .72f, stiffness = 650f)
internal fun <T> expressiveSpatialSpring() = spring<T>(dampingRatio = 0.68f, stiffness = 520f)
internal fun <T> expressiveFastSpring() = spring<T>(dampingRatio = 0.78f, stiffness = 750f)
internal fun <T> panelSpring() = spring<T>(dampingRatio = .82f, stiffness = 460f)
internal fun <T> gentleSpring() = spring<T>(dampingRatio = .88f, stiffness = 340f)
internal fun <T> indicatorSpring() = spring<T>(dampingRatio = .85f, stiffness = 380f)
internal fun <T> detentSpring() = spring<T>(dampingRatio = .78f, stiffness = 700f)
internal fun <T> captureColorSpec() = tween<T>(180)

/**
 * Material 3 Expressive corner-radius morphing for circular/pill toggle buttons:
 * full circle idle → squishes inward while pressed → settles into an expressive squircle when active.
 * Respects explicit [ButtonShapeStyle.Square] selection with a softer 10dp ↔ 14dp morph.
 */
@Composable
internal fun rememberExpressiveCornerRadius(
    active: Boolean,
    pressed: Boolean,
    inactiveRadius: Dp,
    activeRadius: Dp,
    pressedRadius: Dp
): State<Dp> {
    val target = when (CapturePalette.buttonShape) {
        ButtonShapeStyle.Square -> when {
            pressed -> 8.dp
            active -> 14.dp
            else -> 10.dp
        }
        ButtonShapeStyle.Rounded, ButtonShapeStyle.Pill -> when {
            pressed -> pressedRadius
            active -> activeRadius
            else -> inactiveRadius
        }
    }
    return animateDpAsState(
        targetValue = target,
        animationSpec = if (pressed) expressiveFastSpring() else expressiveSpatialSpring(),
        label = "expressiveCornerRadius"
    )
}

/** Vertical slide + fade transition for cycling top-bar values (format, aspect, timer, FPS, codec, S/I). */
@Composable
internal fun AnimatedTopBarLabel(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 12.sp,
    fontWeight: FontWeight = FontWeight.SemiBold,
    tabular: Boolean = true,
    maxLines: Int = 1
) {
    AnimatedContent(
        targetState = text,
        transitionSpec = {
            (slideInVertically(expressiveFastSpring()) { it / 2 } + fadeIn(tween(150))) togetherWith
                (slideOutVertically(tween(110)) { -it / 2 } + fadeOut(tween(100)))
        },
        contentAlignment = Alignment.Center,
        modifier = modifier,
        label = "topBarLabel"
    ) { value ->
        Text(
            text = value,
            color = color,
            style = TextStyle(
                fontSize = fontSize,
                lineHeight = fontSize * 1.1f,
                fontWeight = fontWeight,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                fontFeatureSettings = if (tabular) "tnum" else null
            ),
            maxLines = maxLines,
            softWrap = maxLines > 1,
            overflow = TextOverflow.Clip
        )
    }
}

/** Draw-phase +60° gear spin with subtle scale pulse on Settings tap. */
@Composable
internal fun Modifier.animateGearSpinOnTap(tapTick: Int): Modifier {
    val rotation by animateFloatAsState(
        targetValue = tapTick * 60f,
        animationSpec = expressiveSpatialSpring(),
        label = "gearSpin"
    )
    val scale = remember { Animatable(1f) }
    LaunchedEffect(tapTick) {
        if (tapTick <= 0) return@LaunchedEffect
        scale.animateTo(1.10f, tween(70))
        scale.animateTo(1f, expressiveSpatialSpring())
    }
    return graphicsLayer {
        rotationZ = rotation
        scaleX = scale.value
        scaleY = scale.value
    }
}

/** Draw-phase 180° flip + spring pop on camera front/back switch. */
@Composable
internal fun Modifier.animateFlip180OnTap(tapTick: Int): Modifier {
    val rotation by animateFloatAsState(
        targetValue = tapTick * 180f,
        animationSpec = expressiveSpatialSpring(),
        label = "cameraFlip"
    )
    val scale = remember { Animatable(1f) }
    LaunchedEffect(tapTick) {
        if (tapTick <= 0) return@LaunchedEffect
        scale.animateTo(1.12f, tween(80))
        scale.animateTo(1f, expressiveSpatialSpring())
    }
    return graphicsLayer {
        rotationZ = rotation
        scaleX = scale.value
        scaleY = scale.value
    }
}

/** Draw-phase eye blink on View/Monitor icon tap. */
@Composable
internal fun Modifier.animateEyeBlinkOnTap(tapTick: Int): Modifier {
    val scaleYAnim = remember { Animatable(1f) }
    LaunchedEffect(tapTick) {
        if (tapTick <= 0) return@LaunchedEffect
        scaleYAnim.animateTo(0.22f, tween(70))
        scaleYAnim.animateTo(1.08f, tween(85))
        scaleYAnim.animateTo(1f, expressiveFastSpring())
    }
    return graphicsLayer {
        scaleY = scaleYAnim.value
    }
}

/** Draw-phase spring pop + subtle tilt for WB, Look, HDR+, Film, Aspect, and Tune icons. */
@Composable
internal fun Modifier.animateIconPopOnTap(tapTick: Int): Modifier {
    val scale = remember { Animatable(1f) }
    val tilt = remember { Animatable(0f) }
    LaunchedEffect(tapTick) {
        if (tapTick <= 0) return@LaunchedEffect
        launch {
            scale.animateTo(1.20f, tween(70))
            scale.animateTo(1f, expressiveSpatialSpring())
        }
        launch {
            tilt.animateTo(-6f, tween(70))
            tilt.animateTo(0f, expressiveSpatialSpring())
        }
    }
    return graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
        rotationZ = tilt.value
    }
}

/** Draw-phase playful pendulum wiggle on Self-Timer icon tap. */
@Composable
internal fun Modifier.animateTimerWiggleOnTap(tapTick: Int): Modifier {
    val tilt = remember { Animatable(0f) }
    LaunchedEffect(tapTick) {
        if (tapTick <= 0) return@LaunchedEffect
        tilt.animateTo(-14f, tween(55))
        tilt.animateTo(12f, tween(70))
        tilt.animateTo(-4f, tween(60))
        tilt.animateTo(0f, expressiveFastSpring())
    }
    return graphicsLayer {
        rotationZ = tilt.value
    }
}

/** Pixel Camera 10 "photo booth" spring bounce when a fresh capture completes. */
@Composable
internal fun Modifier.animatePhotoBoothPop(captureKey: Any?): Modifier {
    val scale = remember { Animatable(1f) }
    val rot = remember { Animatable(0f) }
    var primed by remember { mutableStateOf(false) }
    LaunchedEffect(captureKey) {
        if (!primed) {
            primed = true
            return@LaunchedEffect
        }
        if (captureKey == null) return@LaunchedEffect
        launch {
            scale.animateTo(0.78f, tween(65))
            scale.animateTo(1.10f, expressiveSpatialSpring())
            scale.animateTo(1f, expressiveFastSpring())
        }
        launch {
            rot.animateTo(-3f, tween(65))
            rot.animateTo(2f, tween(80))
            rot.animateTo(0f, expressiveFastSpring())
        }
    }
    return graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
        rotationZ = rot.value
    }
}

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
                val remaining = 2_500L - elapsed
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
    var targetRate by remember(view) { androidx.compose.runtime.mutableFloatStateOf(0f) }
    androidx.lifecycle.compose.LifecycleResumeEffect(view) {
        val peak = TouchRefreshBoost.peakHz(view)
        targetRate = peak
        if (view.requestedFrameRate != peak) {
            view.requestedFrameRate = peak
            view.invalidate()
        }
        val attachListener = object : android.view.View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: android.view.View) {
                val attachedPeak = TouchRefreshBoost.peakHz(v)
                targetRate = attachedPeak
                if (v.requestedFrameRate != attachedPeak) {
                    v.requestedFrameRate = attachedPeak
                    v.invalidate()
                }
            }

            override fun onViewDetachedFromWindow(v: android.view.View) = Unit
        }
        view.addOnAttachStateChangeListener(attachListener)
        onPauseOrDispose {
            view.removeOnAttachStateChangeListener(attachListener)
            targetRate = 0f
            if (view.requestedFrameRate != 0f) {
                view.requestedFrameRate = 0f
            }
        }
    }
    SideEffect {
        val rate = targetRate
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
