package com.rawr.camera.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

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
    var touchSeq by mutableIntStateOf(0)
        private set
    var dragging = false

    fun toggle(next: SliderBarSpec, currentIndex: Int) {
        if (spec?.tag == next.tag) {
            close()
        } else {
            spec = next
            index = currentIndex.coerceIn(0, (next.labels.size - 1).coerceAtLeast(0))
            touch()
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
        touchSeq++
    }

    fun close() {
        spec = null
        dragging = false
    }
}

@Composable
internal fun SliderBarView(modifier: Modifier = Modifier, visible: Boolean = true) {
    val current = SliderBar.spec
    var previous by remember { mutableStateOf<SliderBarSpec?>(null) }
    if (visible && current != null) previous = current
    val shown = previous
    val active = visible && current != null
    AnimatedVisibility(
        visible = active,
        modifier = modifier,
        enter = fadeIn(tween(110)) + slideInVertically(snappySpring()) { it / 6 } +
            scaleIn(snappySpring(), initialScale = .96f),
        exit = fadeOut(tween(90)) + scaleOut(tween(90), targetScale = .97f)
    ) {
        if (shown != null) key(shown.tag) { SliderBarContent(shown, active) }
    }
}

@Composable
private fun SliderBarContent(spec: SliderBarSpec, active: Boolean) {
    val haptics = LocalCaptureHaptics.current
    var rulerDragging by remember { mutableStateOf(false) }
    LaunchedEffect(active, SliderBar.touchSeq, spec.tag) {
        if (!active) return@LaunchedEffect
        kotlinx.coroutines.delay(4_000)
        if (!SliderBar.dragging && SliderBar.spec?.tag == spec.tag) SliderBar.close()
    }
    val index = SliderBar.index
    val currentLabel = spec.labels.getOrNull(index).orEmpty()
    val pillColor by animateColorAsState(
        if (rulerDragging) CaptureColors.Accent.copy(alpha = .20f)
        else MaterialTheme.colorScheme.surfaceContainerHighest,
        captureColorSpec(),
        label = "slider value pill"
    )
    val pillTextColor by animateColorAsState(
        if (rulerDragging) CaptureColors.AccentSoft else MaterialTheme.colorScheme.onSurface,
        captureColorSpec(),
        label = "slider value text"
    )

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(68.dp)
            .testTag("slider_bar_${spec.tag}"),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = .95f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 6.dp,
        shadowElevation = 6.dp
    ) {
        Row(
            Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (spec.autoLabel != null && spec.onAuto != null) {
                val autoInteraction = remember { MutableInteractionSource() }
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .widthIn(min = 54.dp)
                        .height(42.dp)
                        .testTag("slider_bar_${spec.tag}_auto")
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
                    Box(Modifier.padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                        Text(
                            com.rawr.camera.i18n.tr(spec.autoLabel),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }
            }
            Column(
                Modifier.weight(1f).fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Box(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
                    Text(
                        com.rawr.camera.i18n.tr(spec.title),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.align(Alignment.CenterStart)
                    )
                    if (currentLabel.isNotEmpty()) {
                        Surface(
                            shape = CircleShape,
                            color = pillColor,
                            modifier = Modifier.align(Alignment.Center)
                        ) {
                            Text(
                                currentLabel,
                                color = pillTextColor,
                                fontFamily = CaptureMono,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.sp,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                SliderRuler(
                    spec = spec,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    active = active,
                    onDraggingChange = { rulerDragging = it },
                    onDetent = { major -> if (major) haptics.detent() else haptics.sliderTick() }
                )
            }
        }
    }
}

@Composable
private fun SliderRuler(
    spec: SliderBarSpec,
    modifier: Modifier,
    active: Boolean,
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
    val needleExpansion by animateFloatAsState(if (dragging) 1f else 0f, snappySpring(), label = "needle")

    LaunchedEffect(dragging, index, spacingPx) {
        if (dragging || flingJob?.isActive == true) return@LaunchedEffect
        if (dragPx != 0f) {
            animatedCenter.snapTo(index * spacingPx - dragPx)
            dragPx = 0f
        }
        animatedCenter.animateTo(index * spacingPx, detentSpring())
    }

    val labelEvery = if (spec.labels.size <= 16) 1 else if (spec.labels.size <= 40) 3 else 5
    fun majorTick(i: Int) = spec.majors?.contains(i) ?: (i % labelEvery == 0)
    val accent = CaptureColors.Accent
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = .55f)
    val tickColor = MaterialTheme.colorScheme.onSurface
    val labelStyle = TextStyle(
        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = .8f),
        fontSize = 9.sp,
        fontFamily = CaptureMono
    )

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

    Canvas(modifier.then(tapModifier).then(dragModifier).rulerEdgeFade()) {
        val cx = size.width / 2f
        val grooveTop = 3.dp.toPx()
        val grooveHeight = 16.dp.toPx()
        val baseY = grooveTop + grooveHeight - 2.dp.toPx()
        drawRoundRect(
            color = trackColor,
            topLeft = Offset(4.dp.toPx(), grooveTop),
            size = Size((size.width - 8.dp.toPx()).coerceAtLeast(0f), grooveHeight),
            cornerRadius = CornerRadius(grooveHeight / 2f, grooveHeight / 2f)
        )
        val center = if (dragging || dragPx != 0f) SliderBar.index * spacingPx - dragPx else animatedCenter.value
        val nearest = (center / spacingPx).toInt()
        val range = (size.width / spacingPx / 2f).toInt() + 2
        for (k in -range..range) {
            val i = nearest + k
            if (i !in spec.labels.indices) continue
            val x = cx + i * spacingPx - center
            if (x < 0f || x > size.width) continue
            val distFromCenter = abs(x - cx)
            if (distFromCenter < 3.dp.toPx()) continue
            val major = majorTick(i)
            val tickHeight = if (major) 9.dp.toPx() else 5.dp.toPx()
            val tickTop = baseY - tickHeight
            val alpha = if (major) .72f else .34f
            drawLine(
                color = tickColor.copy(alpha = alpha),
                start = Offset(x, tickTop),
                end = Offset(x, baseY),
                strokeWidth = if (major) 1.75.dp.toPx() else 1.25.dp.toPx(),
                cap = StrokeCap.Round
            )
            if (major && distFromCenter > 22.dp.toPx()) {
                val layout = measurer.measure(spec.labels[i], labelStyle)
                drawText(layout, topLeft = Offset(x - layout.size.width / 2f, grooveTop + grooveHeight + 2.dp.toPx()))
            }
        }
        // Native Material capsule thumb/needle anchored at center.
        val needleWidth = (3.dp + 1.dp * needleExpansion).toPx()
        val needleHeight = (18.dp + 4.dp * needleExpansion).toPx()
        val needleTop = grooveTop + (grooveHeight - needleHeight) / 2f
        drawRoundRect(
            color = accent,
            topLeft = Offset(cx - needleWidth / 2f, needleTop),
            size = Size(needleWidth, needleHeight),
            cornerRadius = CornerRadius(needleWidth / 2f, needleWidth / 2f)
        )
    }
}
