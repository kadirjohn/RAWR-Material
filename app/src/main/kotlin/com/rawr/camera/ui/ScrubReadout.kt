package com.rawr.camera.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rawr.camera.model.Orientation
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor

/**
 * While a viewfinder control is scrubbed (finger down and moved), its title and current value are
 * shown at the lower-center of the viewfinder with large typography and a smooth vertical rolling
 * scale so quick adjustments stay readable without eye travel.
 */
internal object ScrubReadout {
    /** testTag of the control being scrubbed, null when none. */
    var activeTag by mutableStateOf<String?>(null)
    var title by mutableStateOf("")
    var value by mutableStateOf("")
    /** Ordered labels for the vertical rolling scale (empty: fallback single-value transition) and current index. */
    var scale by mutableStateOf<List<String>>(emptyList())
    var scaleIndex by mutableIntStateOf(-1)
    var fractionalOffset by mutableFloatStateOf(0f)
        private set

    fun publish(
        tag: String,
        title: String,
        value: String,
        scale: List<String> = emptyList(),
        scaleIndex: Int = -1,
        fractionalOffset: Float = 0f
    ) {
        activeTag = tag
        this.title = title
        this.value = value
        this.scale = scale
        this.scaleIndex = scaleIndex
        this.fractionalOffset = fractionalOffset.coerceIn(-1f, 1f)
    }
}

/** Up to [radius] labels on each side of [index] in [labels]: the scale slice and the current index in it. */
internal fun scaleAround(labels: List<String>, index: Int, radius: Int = 3): Pair<List<String>, Int> {
    if (index !in labels.indices) return emptyList<String>() to -1
    val from = (index - radius).coerceAtLeast(0)
    val to = (index + radius).coerceAtMost(labels.lastIndex)
    return labels.subList(from, to + 1) to (index - from)
}

/** Translucent rounded backing for a viewfinder control; red outline while it is being scrubbed. */
@Composable
internal fun Modifier.viewfinderChip(active: Boolean = false): Modifier {
    if (LocalLookPanel.current) return this
    val shape = CapturePalette.shape()
    if (!CapturePalette.valueBackgrounds) {
        return if (active) this.border(1.dp, CaptureColors.Accent, shape) else this
    }
    if (CaptureFlat.on) {
        return this.flatPanel(CaptureFlat.Fill, shape, overPicture = true)
            .border(1.dp, if (active) CaptureColors.Accent else Color.Transparent, shape)
    }
    return this
        .background(Color.Black.copy(alpha = .55f), shape)
        .border(1.dp, if (active) CaptureColors.Accent else CaptureColors.Outline, shape)
}

/**
 * Tracks finger press state on a control cell (for tactile scale animation) without interfering
 * with its tap or directional drag handlers.
 */
internal fun Modifier.observeScrub(tag: String, onPressed: (Boolean) -> Unit): Modifier = pointerInput(tag) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        try {
            onPressed(true)
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                if (!change.pressed) break
            }
        } finally {
            onPressed(false)
        }
    }
}

/**
 * Separates vertical quick-scrub (floating slot wheel) from horizontal quick-slider (temporary
 * [SliderBar] that closes on finger release), honoring [com.rawr.camera.settings.model.RedesignControlSettings].
 */
internal fun Modifier.controlDirectionalScrub(
    vararg keys: Any?,
    verticalEnabled: Boolean,
    horizontalEnabled: Boolean,
    onVerticalStart: () -> Unit,
    onVerticalDrag: (change: androidx.compose.ui.input.pointer.PointerInputChange, deltaY: Float) -> Unit,
    onVerticalEnd: () -> Unit,
    onHorizontalStart: () -> Unit,
    onHorizontalDrag: (change: androidx.compose.ui.input.pointer.PointerInputChange, deltaX: Float) -> Unit,
    onHorizontalEnd: () -> Unit
): Modifier = pointerInput(keys = arrayOf(*keys, verticalEnabled, horizontalEnabled)) {
    val touchSlop = viewConfiguration.touchSlop
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        var lockedAxis = 0 // 0 = undecided, 1 = vertical, 2 = horizontal, -1 = ignored
        var accumX = 0f
        var accumY = 0f
        var prevPos = down.position
        try {
            while (true) {
                val event = awaitPointerEvent()
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                if (!change.pressed) break
                val dx = change.position.x - prevPos.x
                val dy = change.position.y - prevPos.y
                prevPos = change.position
                if (dx == 0f && dy == 0f) continue
                if (lockedAxis == 0) {
                    accumX += dx
                    accumY += dy
                    val absX = abs(accumX)
                    val absY = abs(accumY)
                    if (absX >= touchSlop || absY >= touchSlop) {
                        change.consume()
                        if (absX > absY) {
                            if (horizontalEnabled) {
                                lockedAxis = 2
                                onHorizontalStart()
                                onHorizontalDrag(change, accumX)
                            } else {
                                lockedAxis = -1
                            }
                        } else {
                            if (verticalEnabled) {
                                lockedAxis = 1
                                onVerticalStart()
                                onVerticalDrag(change, accumY)
                            } else {
                                lockedAxis = -1
                            }
                        }
                    }
                } else if (lockedAxis == 1) {
                    change.consume()
                    onVerticalDrag(change, dy)
                } else if (lockedAxis == 2) {
                    change.consume()
                    onHorizontalDrag(change, dx)
                } else {
                    change.consume()
                }
            }
        } finally {
            when (lockedAxis) {
                1 -> onVerticalEnd()
                2 -> onHorizontalEnd()
            }
        }
    }
}

@Composable
internal fun ScrubReadoutOverlay(
    modifier: Modifier = Modifier,
    orientation: Orientation = Orientation.Portrait
) {
    var shownTag by remember { mutableStateOf("") }
    var shownTitle by remember { mutableStateOf("") }
    var shownValue by remember { mutableStateOf("") }
    var shownScale by remember { mutableStateOf<List<String>>(emptyList()) }
    var shownIndex by remember { mutableIntStateOf(-1) }
    val visible = ScrubReadout.activeTag != null
    if (visible) {
        shownTag = ScrubReadout.activeTag.orEmpty()
        shownTitle = ScrubReadout.title
        shownValue = ScrubReadout.value
        shownScale = ScrubReadout.scale
        shownIndex = ScrubReadout.scaleIndex
    }
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(110)) + slideInVertically(snappySpring()) { it / 4 } +
            scaleIn(snappySpring(), initialScale = .94f),
        exit = fadeOut(tween(160, delayMillis = 180)) +
            slideOutVertically(tween(160, delayMillis = 180)) { it / 6 } +
            scaleOut(tween(160, delayMillis = 180), targetScale = .96f),
        modifier = modifier
    ) {
        val boxed = CapturePalette.valueBackgrounds
        val hasScale = CapturePalette.dragScale && shownScale.size > 1 && shownIndex in shownScale.indices
        val currentScaleLabel = shownScale.getOrNull(shownIndex)
        val extraSummary = if (hasScale && shownValue.isNotBlank() && currentScaleLabel != null &&
            shownValue != currentScaleLabel
        ) {
            shownValue
        } else {
            null
        }
        Surface(
            shape = RoundedCornerShape(36.dp),
            color = if (boxed) MaterialTheme.colorScheme.surfaceContainerHigh
            else Color(0xFF141315),
            contentColor = MaterialTheme.colorScheme.onSurface,
            tonalElevation = 0.dp,
            shadowElevation = 0.dp,
            border = if (boxed) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = .24f)) else null,
            modifier = Modifier
                .widthIn(min = 152.dp, max = 216.dp)
                .uprightPanelInLandscape(orientation)
        ) {
            Column(
                Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = if (boxed) .9f else .5f)
                ) {
                    Row(
                        Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(Modifier.size(6.dp).background(CaptureColors.Accent, CircleShape))
                        Text(
                            text = if (extraSummary != null) "$shownTitle · $extraSummary" else shownTitle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = .8.sp,
                            maxLines = 1
                        )
                    }
                }
                if (hasScale) {
                    key(shownTag) {
                        VerticalRollingScale(
                            tag = shownTag,
                            labels = shownScale,
                            fallbackIndex = shownIndex,
                            dragging = visible
                        )
                    }
                } else {
                    AnimatedContent(
                        targetState = shownValue,
                        transitionSpec = {
                            (fadeIn(tween(110)) + slideInVertically(snappySpring()) { it / 2 }) togetherWith
                                (fadeOut(tween(90)) + slideOutVertically(tween(90)) { -it / 2 })
                        },
                        label = "scrub vertical value"
                    ) { valueText ->
                        Text(
                            text = valueText,
                            color = Color.White,
                            fontFamily = CaptureMono,
                            fontWeight = FontWeight.Bold,
                            fontSize = 32.sp,
                            lineHeight = 36.sp,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun VerticalRollingScale(
    tag: String,
    labels: List<String>,
    fallbackIndex: Int,
    dragging: Boolean
) {
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val maxIndex = (labels.lastIndex).coerceAtLeast(0)
    val clampedFallback = fallbackIndex.coerceIn(0, maxIndex)
    val settleAnim = remember { Animatable(clampedFallback.toFloat()) }
    var lastLivePos by remember { mutableFloatStateOf(clampedFallback.toFloat()) }

    LaunchedEffect(dragging, clampedFallback) {
        if (!dragging) {
            settleAnim.snapTo(lastLivePos)
            settleAnim.animateTo(clampedFallback.toFloat(), detentSpring())
        }
    }

    val baseStyle = remember {
        TextStyle(
            color = Color.White,
            fontFamily = CaptureMono,
            fontWeight = FontWeight.Bold,
            fontSize = 30.sp,
            fontFeatureSettings = "tnum"
        )
    }
    // Pre-cache measured layouts per index so 120 Hz Canvas draw phase stays O(visible) with zero GC.
    val layoutCache = remember(labels, baseStyle) { HashMap<Int, TextLayoutResult>(16) }
    val activeColor = Color.White
    val inactiveColor = MaterialTheme.colorScheme.onSurfaceVariant
    val slotPillColor = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = .72f)
    val accentColor = CaptureColors.Accent
    val itemStepPx = with(density) { 29.dp.toPx() }
    val slotHeightPx = with(density) { 38.dp.toPx() }

    Canvas(
        Modifier
            .width(176.dp)
            .height(92.dp)
    ) {
        // Read live scrub position directly in the draw phase while dragging so fast finger swipes
        // stay locked to the actual parameter with 0-frame spring lag.
        val pos = if (dragging && ScrubReadout.activeTag == tag && ScrubReadout.scaleIndex in labels.indices) {
            (ScrubReadout.scaleIndex + ScrubReadout.fractionalOffset)
                .coerceIn(0f, maxIndex.toFloat())
                .also { lastLivePos = it }
        } else if (!dragging) {
            settleAnim.value
        } else {
            lastLivePos
        }

        val centerX = size.width / 2f
        val centerY = size.height / 2f
        drawRoundRect(
            color = slotPillColor,
            topLeft = Offset(0f, centerY - slotHeightPx / 2f),
            size = Size(size.width, slotHeightPx),
            cornerRadius = CornerRadius(slotHeightPx / 2f, slotHeightPx / 2f)
        )
        drawRoundRect(
            color = accentColor,
            topLeft = Offset(10.dp.toPx(), centerY - 7.dp.toPx()),
            size = Size(3.5.dp.toPx(), 14.dp.toPx()),
            cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
        )
        val from = (floor(pos).toInt() - 2).coerceAtLeast(0)
        val to = (ceil(pos).toInt() + 2).coerceAtMost(labels.lastIndex)
        for (i in from..to) {
            val dist = i - pos
            val absDist = abs(dist)
            if (absDist > 1.42f) continue
            // Smooth continuous interpolation from center (1.0x, bright white) to flanking items (0.54x, muted),
            // fading cleanly to 0 before reaching the canvas edge without an offscreen DstIn rectangle.
            val focus = smoothstep(1f - (absDist / 1.05f).coerceIn(0f, 1f))
            val scale = 0.54f + 0.46f * focus
            val color = lerp(inactiveColor, activeColor, focus)
            val edgeFade = 1f - smoothstep(((absDist - 1.02f) / 0.40f).coerceIn(0f, 1f))
            val alpha = (0.42f + 0.58f * focus) * edgeFade
            if (alpha <= 0.01f) continue

            val layout = layoutCache.getOrPut(i) {
                measurer.measure(labels[i], baseStyle, maxLines = 1)
            }
            val y = centerY + dist * itemStepPx
            val pivotX = centerX.coerceAtLeast(14.dp.toPx() + (layout.size.width * scale) / 2f)
            withTransform({
                scale(scaleX = scale, scaleY = scale, pivot = Offset(pivotX, y))
            }) {
                drawText(
                    layout,
                    color = color,
                    alpha = alpha.coerceIn(0f, 1f),
                    topLeft = Offset(pivotX - layout.size.width / 2f, y - layout.size.height / 2f)
                )
            }
        }
    }
}

private fun smoothstep(t: Float): Float = t * t * (3f - 2f * t)

internal fun Modifier.rulerEdgeFade(): Modifier = graphicsLayer {
    compositingStrategy = CompositingStrategy.Offscreen
}.drawWithContent {
    drawContent()
    drawRect(
        Brush.horizontalGradient(0f to Color.Transparent, .08f to Color.White, .92f to Color.White, 1f to Color.Transparent),
        blendMode = BlendMode.DstIn
    )
}
