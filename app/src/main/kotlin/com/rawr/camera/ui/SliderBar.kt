package com.rawr.camera.ui

import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

/** What the horizontal slider bar edits: the value labels and what picking one, or AUTO, does. */
internal class SliderBarSpec(
    val tag: String,
    val title: String,
    val labels: List<String>,
    val autoLabel: String?,
    val onAuto: (() -> Unit)?,
    val onSelect: (Int) -> Unit,
    /** Rawr 17U fork: the indices that get a long tick and a label (the tele zoom's 75/85/90/100 mm); null = every
     *  Nth by the number of values. */
    val majors: Set<Int>? = null,
    /** Rawr 17U fork: finger travel per value (the tele zoom's 26 values use less, so 75 to 100 mm is one swipe). */
    val spacingDp: Float = 14f
)

/**
 * The bar a single tap on ISO / SS / EV / WB / focus opens above the exposure row (Settings › Control Style ›
 * "Tap opens slider bar"). One bar at a time; tapping the same control again closes it, and it hides itself a
 * few seconds after the last touch.
 */
internal object SliderBar {
    var spec by mutableStateOf<SliderBarSpec?>(null)
        private set
    var index by mutableIntStateOf(0)
    @Volatile
    var lastTouchMs: Long = 0L
        private set
    var dragging by mutableStateOf(false)
    /** True while the bar is temporarily opened by swiping horizontally on a compact control tile. */
    var quickSwipeActive by mutableStateOf(false)
        private set
    /** Sub-step pixel offset driven externally during a horizontal quick-swipe (positive = toward higher index). */
    var externalDragPx by mutableFloatStateOf(0f)
        private set

    fun toggle(next: SliderBarSpec, currentIndex: Int) {
        if (spec?.tag == next.tag && !quickSwipeActive) {
            close()
        } else {
            spec = next
            index = currentIndex.coerceIn(0, (next.labels.size - 1).coerceAtLeast(0))
            quickSwipeActive = false
            externalDragPx = 0f
            dragging = false
            touch()
        }
    }

    /** Opens the horizontal slider temporarily for a single-gesture left/right swipe from a control tile. */
    fun openForQuickSwipe(next: SliderBarSpec, currentIndex: Int) {
        TeleZoomSheetState.open = false
        LookSheetState.open = false
        spec = next
        index = currentIndex.coerceIn(0, (next.labels.size - 1).coerceAtLeast(0))
        quickSwipeActive = true
        dragging = true
        externalDragPx = 0f
        touch()
    }

    /** Advances [SliderBar] continuously while swiping horizontally on a control tile (right = higher index). */
    fun scrubQuickSwipe(deltaPx: Float, spacingPx: Float, onDetent: (major: Boolean) -> Unit) {
        val current = spec ?: return
        if (current.labels.isEmpty() || spacingPx <= 0f) return
        val oldIndex = index
        val beyondEdge = (oldIndex == 0 && deltaPx < 0f) ||
            (oldIndex == current.labels.lastIndex && deltaPx > 0f)
        externalDragPx += if (beyondEdge) deltaPx * .22f else deltaPx
        val labelEvery = if (current.labels.size <= 16) 1 else if (current.labels.size <= 40) 3 else 5
        while (abs(externalDragPx) >= spacingPx) {
            val step = if (externalDragPx > 0f) 1 else -1
            val next = (index + step).coerceIn(0, current.labels.lastIndex)
            if (next == index) {
                externalDragPx = externalDragPx.coerceIn(-spacingPx, spacingPx)
                break
            }
            externalDragPx -= step * spacingPx
            index = next
            current.onSelect(next)
            val major = current.majors?.contains(next) ?: (next % labelEvery == 0)
            onDetent(major)
        }
        touch()
    }

    /** Closes the temporary horizontal slider immediately when the finger lifts from a quick-swipe. */
    fun endQuickSwipe() {
        if (quickSwipeActive) {
            close()
        }
    }

    /** The control's live value, while its bar is open and not being dragged. */
    fun sync(tag: String, currentIndex: Int) {
        val open = spec ?: return
        if (open.tag == tag && !dragging && currentIndex in open.labels.indices && index != currentIndex) {
            index = currentIndex
        }
    }

    fun touch() {
        lastTouchMs = SystemClock.uptimeMillis()
    }

    fun close() {
        spec = null
        dragging = false
        quickSwipeActive = false
        externalDragPx = 0f
    }
}

@Composable
internal fun SliderBarView(
    modifier: Modifier = Modifier,
    visible: Boolean = true,
    orientation: com.rawr.camera.model.Orientation = com.rawr.camera.model.Orientation.Portrait
) {
    val current = SliderBar.spec
    var previous by remember { mutableStateOf<SliderBarSpec?>(null) }
    if (visible && current != null) previous = current
    val shown = previous
    val active = visible && current != null
    AnimatedVisibility(
        visible = active,
        modifier = modifier,
        enter = fadeIn(tween(110)) + slideInVertically(snappySpring()) { it / 4 },
        exit = fadeOut(tween(90)) + slideOutVertically(tween(90)) { it / 3 }
    ) {
        if (shown != null) key(shown.tag) { SliderBarContent(shown, active, orientation) }
    }
}

@Composable
private fun SliderBarContent(
    spec: SliderBarSpec,
    active: Boolean,
    orientation: com.rawr.camera.model.Orientation
) {
    val haptics = LocalCaptureHaptics.current
    var rulerDragging by remember { mutableStateOf(false) }
    val isDragging = rulerDragging || SliderBar.quickSwipeActive
    val keptLandscape = orientation == com.rawr.camera.model.Orientation.Landscape && !PanelPlace.sideways
    val labelOrientation = if (keptLandscape) orientation else com.rawr.camera.model.Orientation.Portrait
    LaunchedEffect(active, spec.tag) {
        if (!active) return@LaunchedEffect
        while (true) {
            val elapsed = SystemClock.uptimeMillis() - SliderBar.lastTouchMs
            val remaining = 4_000L - elapsed
            if (remaining <= 0L) {
                if (!SliderBar.dragging && SliderBar.spec?.tag == spec.tag) {
                    SliderBar.close()
                    break
                }
                kotlinx.coroutines.delay(250L)
            } else {
                kotlinx.coroutines.delay(remaining)
            }
        }
    }
    val index = SliderBar.index
    val currentLabel = spec.labels.getOrNull(index).orEmpty()
    val colorScheme = MaterialTheme.colorScheme
    val pillColor by animateColorAsState(
        if (isDragging) colorScheme.primaryContainer
        else Color.Transparent,
        captureColorSpec(),
        label = "slider value pill"
    )
    val pillTextColor by animateColorAsState(
        if (isDragging) colorScheme.onPrimaryContainer else Color.White,
        captureColorSpec(),
        label = "slider value text"
    )

    val pillScale by animateFloatAsState(
        if (isDragging) 1.06f else 1f,
        expressiveFastSpring(),
        label = "slider value pill scale"
    )
    val pillLiftDp by animateFloatAsState(
        if (isDragging) -1.5f else 0f,
        expressiveFastSpring(),
        label = "slider value pill lift"
    )
    val caretAlpha by animateFloatAsState(
        if (isDragging) 1f else 0f,
        tween(durationMillis = 110),
        label = "slider value caret alpha"
    )
    val sheetColor by animateColorAsState(
        colorScheme.surfaceContainerLow.copy(alpha = if (isDragging) .96f else .90f),
        tween(durationMillis = 90),
        label = "slider sheet fill"
    )
    val topDividerColor by animateColorAsState(
        if (isDragging) colorScheme.primary.copy(alpha = .60f)
        else colorScheme.outlineVariant,
        tween(durationMillis = 90),
        label = "slider top line"
    )

    val sheetShape = if (PanelPlace.sideways) {
        RoundedCornerShape(20.dp)
    } else {
        RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 0.dp, bottomEnd = 0.dp)
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(if (keptLandscape) 128.dp else 104.dp)
            .swipeDownToDismiss(enabled = active) { SliderBar.close() }
            .testTag("slider_bar_${spec.tag}"),
        shape = sheetShape,
        color = sheetColor,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp
    ) {
        Box(Modifier.fillMaxSize()) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .align(Alignment.TopCenter)
                    .background(topDividerColor)
            )
            Row(
                Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
            if (spec.autoLabel != null && spec.onAuto != null) {
                val autoInteraction = remember { MutableInteractionSource() }
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier
                        .widthIn(min = if (keptLandscape) 42.dp else 56.dp)
                        .height(if (keptLandscape) 56.dp else 42.dp)
                        .testTag("slider_bar_${spec.tag}_auto")
                        .capturePressDim(autoInteraction, pressedScale = 0.92f)
                        .clip(CircleShape)
                        .clickable(
                            interactionSource = autoInteraction,
                            indication = ripple(bounded = true),
                            enabled = active,
                            role = Role.Button
                        ) {
                            haptics.selection()
                            SliderBar.touch()
                            spec.onAuto.invoke()
                        }
                ) {
                    Box(
                        Modifier.padding(
                            horizontal = if (keptLandscape) 6.dp else 14.dp,
                            vertical = if (keptLandscape) 8.dp else 0.dp
                        ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            com.rawr.camera.i18n.tr(spec.autoLabel),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            modifier = Modifier.uprightPanelInLandscape(labelOrientation)
                        )
                    }
                }
            }
            Column(
                Modifier.weight(1f).fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp)
                        .padding(top = 2.dp)
                ) {
                    if (!keptLandscape) {
                        Text(
                            com.rawr.camera.i18n.tr(spec.title),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.align(Alignment.CenterStart)
                        )
                    }
                    if (currentLabel.isNotEmpty()) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .testTag("slider_bar_${spec.tag}_value")
                                .graphicsLayer {
                                    scaleX = pillScale
                                    scaleY = pillScale
                                    translationY = pillLiftDp.dp.toPx()
                                }
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = pillColor
                            ) {
                                Text(
                                    currentLabel,
                                    color = pillTextColor,
                                    fontFamily = CaptureMono,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = if (keptLandscape) 14.sp else 16.sp,
                                    style = TextStyle(fontFeatureSettings = "tnum"),
                                    maxLines = 1,
                                    modifier = Modifier
                                        .padding(
                                            horizontal = if (keptLandscape) 8.dp else 14.dp,
                                            vertical = if (keptLandscape) 4.dp else 3.dp
                                        )
                                        .uprightPanelInLandscape(labelOrientation)
                                )
                            }
                            if (!keptLandscape) {
                                Canvas(
                                    Modifier
                                        .size(width = 10.dp, height = 5.dp)
                                        .graphicsLayer { alpha = caretAlpha }
                                ) {
                                    val triangle = Path().apply {
                                        moveTo(0f, 0f)
                                        lineTo(size.width, 0f)
                                        lineTo(size.width / 2f, size.height)
                                        close()
                                    }
                                    drawPath(triangle, color = pillColor)
                                }
                            }
                        }
                    }
                }
                SliderRuler(
                    spec = spec,
                    modifier = Modifier.weight(1f).fillMaxWidth().testTag("slider_bar_${spec.tag}_ruler"),
                    active = active,
                    keptLandscape = keptLandscape,
                    onDraggingChange = { rulerDragging = it },
                    onDetent = { major -> if (major) haptics.detent() else haptics.sliderTick() }
                )
            }
            }
        }
    }
}

@Composable
private fun SliderRuler(
    spec: SliderBarSpec,
    modifier: Modifier,
    active: Boolean,
    keptLandscape: Boolean,
    onDraggingChange: (Boolean) -> Unit,
    onDetent: (Boolean) -> Unit
) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val spacingPx = with(density) { spec.spacingDp.dp.toPx() }
    val scope = rememberCoroutineScope()
    var dragPx by remember { mutableFloatStateOf(0f) }
    var dragging by remember { mutableStateOf(false) }
    var flingJob by remember { mutableStateOf<Job?>(null) }
    val animatedCenter = remember(spacingPx) { Animatable(SliderBar.index * spacingPx) }
    val index = SliderBar.index
    val externalActive = SliderBar.quickSwipeActive && !dragging
    val effectiveDragging = dragging || externalActive
    val needleExpansion by animateFloatAsState(if (effectiveDragging) 1f else 0f, snappySpring(), label = "needle")

    LaunchedEffect(dragging, externalActive, index, spacingPx) {
        if (dragging || externalActive || flingJob?.isActive == true) return@LaunchedEffect
        if (dragPx != 0f) {
            animatedCenter.snapTo(index * spacingPx - dragPx)
            dragPx = 0f
        }
        animatedCenter.animateTo(index * spacingPx, detentSpring())
    }

    val labelEvery = if (spec.labels.size <= 16) 1 else if (spec.labels.size <= 40) 3 else 5
    fun majorTick(i: Int) = spec.majors?.contains(i) ?: (i % labelEvery == 0)
    val accent = MaterialTheme.colorScheme.primary
    val onAccent = MaterialTheme.colorScheme.onPrimary
    val inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest
    val baseTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = .40f)
    val stopColor = MaterialTheme.colorScheme.onSurfaceVariant
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = .85f)
    val labelStyle = remember(labelColor) {
        TextStyle(
            color = labelColor,
            fontSize = 9.5.sp,
            fontFamily = CaptureMono,
            fontFeatureSettings = "tnum"
        )
    }
    val layoutCache = remember(spec.labels, labelStyle) { HashMap<Int, TextLayoutResult>(32) }
    val trackFadeCache = remember { SliderTrackFadeCache() }

    fun commitPosition(rawCenterPx: Float) {
        if (spec.labels.isEmpty()) return
        val maxCenter = spec.labels.lastIndex * spacingPx
        val clamped = rawCenterPx.coerceIn(0f, maxCenter)
        val next = (clamped / spacingPx).roundToInt().coerceIn(0, spec.labels.lastIndex)
        if (next != SliderBar.index) {
            SliderBar.index = next
            spec.onSelect(next)
            onDetent(majorTick(next))
        }
    }

    val tapModifier = if (active && spec.labels.isNotEmpty()) Modifier.pointerInput(spec, spacingPx) {
        detectTapGestures { offset ->
            flingJob?.cancel()
            val cx = size.width / 2f
            val currentCenter = SliderBar.index * spacingPx
            val targetCenter = currentCenter + (offset.x - cx)
            val target = (targetCenter / spacingPx).roundToInt().coerceIn(0, spec.labels.lastIndex)
            if (target != SliderBar.index) {
                SliderBar.index = target
                spec.onSelect(target)
                onDetent(majorTick(target))
            } else {
                onDetent(false)
            }
            SliderBar.touch()
        }
    } else Modifier

    val dragModifier = if (active && spec.labels.isNotEmpty()) Modifier.pointerInput(spec, spacingPx) {
        val tracker = VelocityTracker()
        fun finishDrag(launchFling: Boolean) {
            dragging = false
            onDraggingChange(false)
            SliderBar.dragging = false
            SliderBar.touch()
            val vx = tracker.calculateVelocity().x
            tracker.resetTracking()
            if (launchFling && abs(vx) > 260f) {
                val startCenter = SliderBar.index * spacingPx - dragPx
                dragPx = 0f
                val maxCenter = spec.labels.lastIndex * spacingPx
                flingJob?.cancel()
                flingJob = scope.launch {
                    animatedCenter.snapTo(startCenter.coerceIn(0f, maxCenter))
                    animatedCenter.animateDecay(-vx, exponentialDecay(frictionMultiplier = 2.6f)) {
                        commitPosition(value)
                        if (value <= 0f || value >= maxCenter) {
                            scope.launch { animatedCenter.stop() }
                        }
                    }
                    animatedCenter.animateTo(SliderBar.index * spacingPx, detentSpring())
                    SliderBar.touch()
                }
            }
        }
        try {
            detectHorizontalDragGestures(
                onDragStart = {
                    flingJob?.cancel()
                    tracker.resetTracking()
                    dragPx = 0f
                    dragging = true
                    onDraggingChange(true)
                    SliderBar.dragging = true
                    onDetent(false)
                    SliderBar.touch()
                },
                onDragEnd = { finishDrag(launchFling = true) },
                onDragCancel = { finishDrag(launchFling = false) },
                onHorizontalDrag = { change, amount ->
                    change.consume()
                    tracker.addPosition(change.uptimeMillis, change.position)
                    val oldIndex = SliderBar.index
                    val beyondEdge = (oldIndex == 0 && amount > 0f) ||
                        (oldIndex == spec.labels.lastIndex && amount < 0f)
                    dragPx += if (beyondEdge) amount * .22f else amount
                    while (abs(dragPx) >= spacingPx) {
                        val step = if (dragPx < 0f) 1 else -1
                        val next = (SliderBar.index + step).coerceIn(0, spec.labels.lastIndex)
                        if (next == SliderBar.index) {
                            dragPx = dragPx.coerceIn(-spacingPx, spacingPx)
                            break
                        }
                        dragPx += step * spacingPx
                        SliderBar.index = next
                        spec.onSelect(next)
                        onDetent(majorTick(next))
                    }
                    SliderBar.touch()
                }
            )
        } finally {
            if (dragging) finishDrag(launchFling = false)
        }
    } else Modifier

    Canvas(modifier.then(tapModifier).then(dragModifier)) {
        val cx = size.width / 2f
        val fadeWidth = (size.width * 0.08f).coerceAtLeast(1f)
        fun edgeAlpha(x: Float): Float {
            val t = (minOf(x, size.width - x) / fadeWidth).coerceIn(0f, 1f)
            return t * t * (3f - 2f * t)
        }
        val grooveTop = 10.dp.toPx()
        val grooveHeight = 12.dp.toPx()
        val trackCenterY = grooveTop + grooveHeight / 2f
        val trackLeft = 4.dp.toPx()
        val trackRight = (size.width - 4.dp.toPx()).coerceAtLeast(trackLeft)
        val trackRadius = CornerRadius(grooveHeight / 2f, grooveHeight / 2f)
        val innerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
        val extPx = if (externalActive) SliderBar.externalDragPx else 0f
        val rawDragCenter = if (externalActive) {
            SliderBar.index * spacingPx + extPx
        } else {
            SliderBar.index * spacingPx - dragPx
        }
        val center = when {
            externalActive -> {
                val phase = extPx / spacingPx
                val detentedExt = extPx - spacingPx * 0.18f * sin(phase * 2f * PI.toFloat())
                SliderBar.index * spacingPx + detentedExt
            }
            dragging || dragPx != 0f -> {
                val phase = dragPx / spacingPx
                val detentedDrag = dragPx - spacingPx * 0.18f * sin(phase * 2f * PI.toFloat())
                SliderBar.index * spacingPx - detentedDrag
            }
            else -> animatedCenter.value
        }
        val maxCenter = (spec.labels.lastIndex.coerceAtLeast(0)) * spacingPx
        val rangeLeft = maxOf(trackLeft, cx - center)
        val rangeRight = minOf(trackRight, cx + maxCenter - center)
        val handleGap = 6.dp.toPx()
        val activeColor = accent.copy(alpha = if (effectiveDragging) .96f else .84f)
        val (baseBrush, activeBrush, inactiveBrush) = trackFadeCache.resolve(
            width = size.width,
            baseColor = baseTrackColor,
            activeColor = activeColor,
            inactiveColor = inactiveTrackColor
        )

        // Native Material 3 Expressive segmented slider track around the solid vertical handle,
        // with draw-phase edge fade brushes (zero offscreen GPU pass).
        drawRoundRect(
            brush = baseBrush,
            topLeft = Offset(trackLeft, grooveTop),
            size = Size((trackRight - trackLeft).coerceAtLeast(0f), grooveHeight),
            cornerRadius = trackRadius
        )
        val activeEnd = minOf(rangeRight, cx - handleGap)
        if (activeEnd > rangeLeft) {
            drawRoundRect(
                brush = activeBrush,
                topLeft = Offset(rangeLeft, grooveTop),
                size = Size(activeEnd - rangeLeft, grooveHeight),
                cornerRadius = if (activeEnd >= cx - handleGap - 1f) innerRadius else trackRadius
            )
        }
        val inactiveStart = maxOf(rangeLeft, cx + handleGap)
        if (rangeRight > inactiveStart) {
            drawRoundRect(
                brush = inactiveBrush,
                topLeft = Offset(inactiveStart, grooveTop),
                size = Size(rangeRight - inactiveStart, grooveHeight),
                cornerRadius = if (inactiveStart <= cx + handleGap + 1f) innerRadius else trackRadius
            )
        }

        val nearest = (rawDragCenter / spacingPx).roundToInt().coerceIn(0, spec.labels.lastIndex.coerceAtLeast(0))
        val range = (size.width / spacingPx / 2f).toInt() + 2
        val labelY = grooveTop + grooveHeight + 7.dp.toPx()
        var lastLabelRight = Float.NEGATIVE_INFINITY
        val minLabelGapPx = 10.dp.toPx()
        for (k in -range..range) {
            val i = nearest + k
            if (i !in spec.labels.indices) continue
            val x = cx + i * spacingPx - center
            if (x < trackLeft || x > trackRight) continue
            val fade = edgeAlpha(x)
            if (fade <= 0.01f) continue
            val distFromCenter = abs(x - cx)
            val major = majorTick(i)
            if (distFromCenter >= handleGap + 3.dp.toPx()) {
                val onActiveSide = x < cx
                val dotRadius = if (major) 2.2.dp.toPx() else 1.1.dp.toPx()
                val baseDotAlpha = if (onActiveSide) {
                    if (major) .90f else .44f
                } else {
                    if (major) .82f else .40f
                }
                val dotColor = if (onActiveSide) onAccent.copy(alpha = baseDotAlpha * fade)
                    else stopColor.copy(alpha = baseDotAlpha * fade)
                drawCircle(color = dotColor, radius = dotRadius, center = Offset(x, trackCenterY))
            }
            if (major && distFromCenter > 22.dp.toPx()) {
                val layout = layoutCache.getOrPut(i) {
                    measurer.measure(spec.labels[i], labelStyle, maxLines = 1)
                }
                val fadedLabelColor = labelColor.copy(alpha = labelColor.alpha * fade)
                if (keptLandscape) {
                    val leftEdge = x - layout.size.height / 2f
                    if (leftEdge >= lastLabelRight + minLabelGapPx) {
                        val pivotY = labelY + layout.size.width / 2f
                        withTransform({
                            rotate(DeviceLandscapeSide.turnDegrees, pivot = Offset(x, pivotY))
                        }) {
                            drawText(
                                layout,
                                color = fadedLabelColor,
                                topLeft = Offset(x - layout.size.width / 2f, pivotY - layout.size.height / 2f)
                            )
                        }
                        lastLabelRight = x + layout.size.height / 2f
                    }
                } else {
                    val leftEdge = x - layout.size.width / 2f
                    if (leftEdge >= lastLabelRight + minLabelGapPx) {
                        drawText(
                            layout,
                            color = fadedLabelColor,
                            topLeft = Offset(leftEdge, labelY)
                        )
                        lastLabelRight = leftEdge + layout.size.width
                    }
                }
            }
        }
        // Native Material 3 Expressive vertical handle anchored cleanly inside Canvas bounds (never clipped).
        val needleWidth = (4.5.dp + 1.dp * needleExpansion).toPx()
        val needleHeight = (24.dp + 2.dp * needleExpansion).toPx()
        val needleTop = trackCenterY - needleHeight / 2f
        drawRoundRect(
            color = accent,
            topLeft = Offset(cx - needleWidth / 2f, needleTop),
            size = Size(needleWidth, needleHeight),
            cornerRadius = CornerRadius(needleWidth / 2f, needleWidth / 2f)
        )
    }
}

private class SliderTrackFadeCache {
    private var width = -1f
    private var baseColor = Color.Unspecified
    private var activeColor = Color.Unspecified
    private var inactiveColor = Color.Unspecified
    private var baseBrush: Brush = Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent))
    private var activeBrush: Brush = baseBrush
    private var inactiveBrush: Brush = baseBrush

    private fun makeBrush(color: Color, endX: Float): Brush = Brush.horizontalGradient(
        0f to Color.Transparent,
        0.08f to color,
        0.92f to color,
        1f to Color.Transparent,
        startX = 0f,
        endX = endX
    )

    fun resolve(
        width: Float,
        baseColor: Color,
        activeColor: Color,
        inactiveColor: Color
    ): Triple<Brush, Brush, Brush> {
        val safeWidth = width.coerceAtLeast(1f)
        val widthChanged = this.width != safeWidth
        if (widthChanged || this.baseColor != baseColor) {
            this.baseColor = baseColor
            baseBrush = makeBrush(baseColor, safeWidth)
        }
        if (widthChanged || this.activeColor != activeColor) {
            this.activeColor = activeColor
            activeBrush = makeBrush(activeColor, safeWidth)
        }
        if (widthChanged || this.inactiveColor != inactiveColor) {
            this.inactiveColor = inactiveColor
            inactiveBrush = makeBrush(inactiveColor, safeWidth)
        }
        this.width = safeWidth
        return Triple(baseBrush, activeBrush, inactiveBrush)
    }
}
