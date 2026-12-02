package com.rawr.camera.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.material3.Icon
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.changedToUp
import com.rawr.camera.i18n.tr
import com.rawr.camera.ui.icons.Icons
import com.rawr.camera.ui.icons.rounded.Lock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rawr.camera.architecture.CancelSpotAe
import com.rawr.camera.architecture.CaptureDispatch
import com.rawr.camera.architecture.ClearAutofocus
import com.rawr.camera.architecture.FinishSpotAeMove
import com.rawr.camera.architecture.MoveSpotAe
import com.rawr.camera.architecture.OpenFocusSelector
import com.rawr.camera.architecture.Refocus
import com.rawr.camera.architecture.SetFocusMode
import com.rawr.camera.architecture.SetExposureCandidate
import com.rawr.camera.architecture.SetManualFocus
import androidx.compose.ui.draw.clipToBounds
import com.rawr.camera.model.*
import kotlin.math.roundToInt
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Rawr 17U fork: the viewfinder's digital zoom (DigitalZoomSettings); the markers sit where their point shows. */
internal val LocalViewfinderZoom = androidx.compose.runtime.compositionLocalOf { 1f }

private fun NormalizedPoint.shownAt(zoom: Float): NormalizedPoint =
    if (zoom <= 1.001f) this else NormalizedPoint(x = .5f + (x - .5f) * zoom, y = .5f + (y - .5f) * zoom)

@Composable
internal fun AfTarget(state: CaptureUiState, dispatch: CaptureDispatch) {
    if (!state.capabilities.tapAfSupported) return
    // Full auto shows no box: the reticle only exists while a tap-AF request
    // is outstanding (Settling/Settled/Failed). Retapping it returns to
    // continuous AF; auto-dismiss does the same after a few seconds. MF has
    // no focus point (the lens sits at a distance), so the box goes too.
    if (state.focus.status == TargetStatus.Hidden || state.focus.mode == FocusMode.Mf) return
    val haptics = LocalCaptureHaptics.current
    val target = state.focus.target.shownAt(LocalViewfinderZoom.current)
    val locked = state.focus.mode == FocusMode.AfLock
    val color by animateColorAsState(
        if (locked && state.focus.status != TargetStatus.Failed) FocusAmber
        else if (state.focus.status == TargetStatus.Settling) Color(0xFFE8DB99)
        else targetColor(state.focus.status),
        captureColorSpec(), label = "focus reticle color"
    )
    val snap = remember { Animatable(1.44f) }
    val reveal = remember { Animatable(0f) }
    val confirmation = remember { Animatable(1f) }
    LaunchedEffect(state.focus.target) {
        snap.snapTo(1.44f)
        reveal.snapTo(0f)
        coroutineScope {
            launch { reveal.animateTo(1f, captureColorSpec()) }
            snap.animateTo(1f, snappySpring())
        }
    }
    LaunchedEffect(state.focus.status, locked) {
        if (!locked && state.focus.status == TargetStatus.Settled) {
            confirmation.snapTo(.93f)
            confirmation.animateTo(1f, snappySpring())
        }
    }
    val lockScale by animateFloatAsState(if (locked) .92f else 1f, snappySpring(), label = "focus lock scale")
    val pulse = if (state.focus.status == TargetStatus.Settling && !locked) {
        rememberInfiniteTransition(label = "focus settling").animateFloat(
            initialValue = 1.05f, targetValue = .95f,
            animationSpec = infiniteRepeatable(tween(400), RepeatMode.Reverse),
            label = "focus pulse"
        )
    } else null

    val evCandidates = state.capabilities.capabilityFor(ExposureParameter.Ev).candidates
    val exposureLocked = com.rawr.camera.architecture.CaptureTransitions.isParameterLocked(state, ExposureParameter.Shutter) &&
        com.rawr.camera.architecture.CaptureTransitions.isParameterLocked(state, ExposureParameter.Iso)
    val lockBannerText = when {
        locked && exposureLocked -> tr("AE/AF LOCK")
        locked -> tr("AF LOCK")
        else -> null
    }
    val canAdjustEv = !state.whiteBalancePickArmed && state.exposureControl.mode != ExposureMode.Manual &&
        evCandidates.size > 1
    BoxWithConstraints(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .offset(x = maxWidth * target.x - 29.dp, y = maxHeight * target.y - 29.dp)
                .size(58.dp)
                .testTag(CaptureTestTags.AF_TARGET)
                .semantics { contentDescription = tr("Autofocus target") + ", " + tr(state.focus.status.name.lowercase()) }
                .pointerInput(state.focus.mode, state.focus.status) {
                    detectTapGestures(
                        onTap = {
                            if (state.focus.mode == FocusMode.Af) {
                                haptics.selection()
                                dispatch(ClearAutofocus)
                            } else {
                                haptics.focusStart()
                                dispatch(Refocus)
                            }
                        },
                        onLongPress = {
                            haptics.longPress()
                            dispatch(OpenFocusSelector)
                        }
                    )
                }
        ) {
            Canvas(Modifier.matchParentSize().graphicsLayer {
                alpha = reveal.value
                scaleX = snap.value * lockScale * confirmation.value * (pulse?.value ?: 1f)
                scaleY = scaleX
            }) {
                val inset = 1.5.dp.toPx()
                val segment = 14.dp.toPx()
                val corners = listOf(
                    Offset(inset, inset) to Offset(1f, 1f),
                    Offset(size.width - inset, inset) to Offset(-1f, 1f),
                    Offset(inset, size.height - inset) to Offset(1f, -1f),
                    Offset(size.width - inset, size.height - inset) to Offset(-1f, -1f)
                )
                for ((corner, direction) in corners) {
                    val xEnd = corner + Offset(segment * direction.x, 0f)
                    val yEnd = corner + Offset(0f, segment * direction.y)
                    drawLine(Color.Black.copy(alpha = .65f), corner, xEnd, 3.5.dp.toPx(), StrokeCap.Round)
                    drawLine(Color.Black.copy(alpha = .65f), corner, yEnd, 3.5.dp.toPx(), StrokeCap.Round)
                    drawLine(color, corner, xEnd, 2.dp.toPx(), StrokeCap.Round)
                    drawLine(color, corner, yEnd, 2.dp.toPx(), StrokeCap.Round)
                }
                drawCircle(color, radius = 1.8.dp.toPx())
            }
            AnimatedVisibility(
                visible = lockBannerText != null,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .offset(y = (-28).dp)
                    .uprightPanelInLandscape(state.orientation),
                enter = scaleIn(snappySpring(), initialScale = .85f) + fadeIn(),
                exit = fadeOut(tween(120))
            ) {
                if (lockBannerText != null) {
                    Row(
                        Modifier
                            .testTag("capture_af_lock_badge")
                            .background(Color(0xE816171C), CircleShape)
                            .border(1.dp, FocusAmber.copy(alpha = .75f), CircleShape)
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Lock, contentDescription = null, tint = FocusAmber, modifier = Modifier.size(10.dp))
                        Text(
                            lockBannerText,
                            color = FocusAmber,
                            fontFamily = CaptureMono,
                            fontWeight = FontWeight.Bold,
                            fontSize = 9.5.sp,
                            letterSpacing = .4.sp,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
        if (canAdjustEv) {
            val x = maxWidth * target.x
            val y = maxHeight * target.y
            val landscape = state.orientation == Orientation.Landscape
            val railWidth = 56.dp
            val railLength = 152.dp
            val railX: androidx.compose.ui.unit.Dp
            val railY: androidx.compose.ui.unit.Dp
            if (landscape) {
                val preferPositiveY = DeviceLandscapeSide.turnDegrees > 0f
                val sideY = if (preferPositiveY) {
                    if (y + 92.dp > maxHeight) y - 92.dp else y + 36.dp
                } else {
                    if (y - 92.dp < 0.dp) y + 36.dp else y - 92.dp
                }
                railX = (x - railLength / 2).coerceIn(0.dp, (maxWidth - railLength).coerceAtLeast(0.dp))
                railY = sideY.coerceIn(0.dp, (maxHeight - railWidth).coerceAtLeast(0.dp))
            } else {
                val sideX = if (x + 92.dp > maxWidth) x - 92.dp else x + 36.dp
                railX = sideX.coerceIn(0.dp, (maxWidth - railWidth).coerceAtLeast(0.dp))
                railY = (y - railLength / 2).coerceIn(0.dp, (maxHeight - railLength).coerceAtLeast(0.dp))
            }
            AnimatedVisibility(
                visible = state.focus.status != TargetStatus.Hidden,
                modifier = Modifier
                    .offset(x = railX, y = railY)
                    .uprightPanelInLandscape(state.orientation),
                enter = fadeIn(tween(140)) + scaleIn(panelSpring(), initialScale = .86f),
                exit = fadeOut(tween(110))
            ) {
                FocusExposureRail(
                    selected = state.requestedCandidateIndexFor(ExposureParameter.Ev),
                    candidates = evCandidates,
                    color = color,
                    onSelect = { dispatch(SetExposureCandidate(ExposureParameter.Ev, evCandidates[it].id)) }
                )
            }
        }
    }
}

@Composable
private fun FocusExposureRail(
    selected: Int, candidates: List<ExposureCandidate>, color: Color, onSelect: (Int) -> Unit
) {
    val haptics = LocalCaptureHaptics.current
    val index = selected.coerceIn(candidates.indices)
    val latestIndex by rememberUpdatedState(index)
    val latestOnSelect by rememberUpdatedState(onSelect)
    var dragging by remember { mutableStateOf(false) }
    var dragIndex by remember { mutableFloatStateOf(index.toFloat()) }
    var releaseIndex by remember { mutableStateOf<Float?>(null) }
    val settledIndex = remember { Animatable(index.toFloat()) }
    LaunchedEffect(dragging, index) {
        if (!dragging) {
            releaseIndex?.let {
                settledIndex.snapTo(it)
                releaseIndex = null
            }
            settledIndex.animateTo(index.toFloat(), detentSpring())
        }
    }
    // Smooth the sun's visual position & rotation during drags so motion never jumps harshly.
    val smoothedDragPosition by animateFloatAsState(
        targetValue = if (dragging) dragIndex else releaseIndex ?: settledIndex.value,
        animationSpec = tween(durationMillis = if (dragging) 55 else 0),
        label = "focus sun smooth position"
    )
    val trackAlpha by animateFloatAsState(if (dragging) .92f else .46f, captureColorSpec(), label = "focus exposure track")
    val sunScale by animateFloatAsState(if (dragging) 1.24f else 1f, snappySpring(), label = "focus sun scale")
    Canvas(
        Modifier
            .size(width = 56.dp, height = 152.dp)
            .testTag(CaptureTestTags.FOCUS_EV_RAIL)
            .semantics {
                contentDescription = tr("Exposure compensation")
                stateDescription = candidates[index].displayLabel
                progressBarRangeInfo = ProgressBarRangeInfo(index.toFloat(), 0f..candidates.lastIndex.toFloat(), candidates.size - 2)
                setProgress { value ->
                    latestOnSelect(value.roundToInt().coerceIn(candidates.indices))
                    true
                }
            }
            .pointerInput(candidates) {
                coroutineScope {
                    // Longer virtual travel (210.dp) gives slower, finer iOS-style exposure control.
                    val travel = 210.dp.toPx()
                    var applied = 0
                    var pending: Job? = null
                    fun applyLatest() {
                        val next = dragIndex.roundToInt()
                        if (next != applied) {
                            applied = next
                            haptics.sliderTick()
                            latestOnSelect(next)
                        }
                    }
                    fun finish(commit: Boolean) {
                        pending?.cancel()
                        if (commit) applyLatest()
                        releaseIndex = dragIndex
                        dragging = false
                    }
                    try {
                        detectVerticalDragGestures(
                            onDragStart = {
                                applied = latestIndex
                                dragIndex = applied.toFloat()
                                dragging = true
                                haptics.sliderTick()
                            },
                            onDragEnd = { finish(commit = true) },
                            onDragCancel = { finish(commit = false) },
                            onVerticalDrag = { change, delta ->
                                change.consume()
                                dragIndex = (dragIndex - delta / travel * candidates.lastIndex)
                                    .coerceIn(0f, candidates.lastIndex.toFloat())
                                // Keep the handle responsive without queueing a camera request for every move.
                                if (pending?.isActive != true && applied != dragIndex.roundToInt()) {
                                    pending = launch {
                                        delay(45)
                                        applyLatest()
                                    }
                                }
                            }
                        )
                    } finally {
                        if (dragging) finish(commit = false)
                    }
                }
            }
    ) {
        val x = center.x
        val inset = 18.dp.toPx()
        val position = if (dragging) smoothedDragPosition else releaseIndex ?: settledIndex.value
        val knob = Offset(x, size.height - inset - position / candidates.lastIndex * (size.height - 2 * inset))
        val gap = (12.dp * sunScale).toPx()
        val faded = color.copy(alpha = trackAlpha)
        val trackStroke = (if (dragging) 2.2.dp else 1.4.dp).toPx()
        if (knob.y - gap > inset) drawLine(faded, Offset(x, inset), Offset(x, knob.y - gap), trackStroke, StrokeCap.Round)
        if (knob.y + gap < size.height - inset) {
            drawLine(faded, Offset(x, knob.y + gap), Offset(x, size.height - inset), trackStroke, StrokeCap.Round)
        }
        val haloRadius = (12.dp * sunScale).toPx()
        val coreRadius = (3.8.dp * sunScale).toPx()
        val rayInner = (6.0.dp * sunScale).toPx()
        val rayOuter = (8.8.dp * sunScale).toPx()
        val rayStroke = (if (dragging) 1.65.dp else 1.3.dp).toPx()
        val spin = (position - candidates.lastIndex / 2f) * 0.25f
        drawCircle(Color(0xC8121318), haloRadius, knob)
        drawCircle(color, coreRadius, knob, style = Stroke(rayStroke))
        repeat(8) { ray ->
            val angle = ray * kotlin.math.PI / 4 + spin
            val direction = Offset(kotlin.math.cos(angle).toFloat(), kotlin.math.sin(angle).toFloat())
            drawLine(color, knob + direction * rayInner, knob + direction * rayOuter, rayStroke, StrokeCap.Round)
        }
    }
}

internal const val FocusHoldDurationMillis = 380L
private val FocusAmber = Color(0xFFF3BE66)

internal suspend fun AwaitPointerEventScope.awaitViewfinderTap(down: PointerInputChange): PointerInputChange? {
    while (true) {
        val event = awaitPointerEvent()
        if (event.changes.any { it.id != down.id && it.pressed }) return null
        val change = event.changes.firstOrNull { it.id == down.id } ?: return null
        if (change.isConsumed || (change.position - down.position).getDistance() > viewConfiguration.touchSlop) return null
        if (change.changedToUp()) return change
    }
}

@Composable
internal fun BoxScope.FocusHoldRing(point: NormalizedPoint) {
    val progress = remember(point) { Animatable(0f) }
    LaunchedEffect(point) {
        progress.animateTo(1f, tween(FocusHoldDurationMillis.toInt(), easing = LinearEasing))
    }
    Canvas(Modifier.matchParentSize()) {
        val radius = 28.dp.toPx()
        val center = Offset(size.width * point.x, size.height * point.y)
        val origin = center - Offset(radius, radius)
        val diameter = androidx.compose.ui.geometry.Size(radius * 2, radius * 2)
        val stroke = Stroke(2.dp.toPx(), cap = StrokeCap.Round)
        drawArc(FocusAmber.copy(alpha = .22f), -90f, 360f, false, origin, diameter, style = stroke)
        drawArc(FocusAmber, -90f, 360f * progress.value, false, origin, diameter, style = stroke)
    }
}

/**
 * Face outlines and the native AF target: highlight the selected eye when
 * available, otherwise its face. Taps pass through to tap-to-focus below.
 */
@Composable
internal fun FaceBoxes(faces: List<com.rawr.camera.model.FaceDetection>) {
    if (faces.isEmpty()) return
    // Rawr 17U fork: with the digital zoom the boxes are scaled about the centre, like the picture.
    val zoom = LocalViewfinderZoom.current
    fun zx(v: Float) = if (zoom <= 1.001f) v else .5f + (v - .5f) * zoom
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .clipToBounds()
            .testTag(CaptureTestTags.FACE_BOXES)
            .semantics { contentDescription = "Detected faces, ${faces.size}" }
    ) {
        faces.forEachIndexed { index, face ->
            val eyeTarget = face.afTarget && face.eyeX != null && face.eyeY != null
            val color = if (face.afTarget && !eyeTarget) CaptureColors.Success else Color.White.copy(alpha = .6f)
            if (eyeTarget) {
                Canvas(Modifier.fillMaxSize()) {
                    val side = 16.dp.toPx()
                    drawRect(
                        color = CaptureColors.Success,
                        topLeft = Offset(size.width * zx(face.eyeX!!) - side / 2, size.height * zx(face.eyeY!!) - side / 2),
                        size = androidx.compose.ui.geometry.Size(side, side),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx())
                    )
                }
            }
            Box(
                Modifier
                    .offset(x = maxWidth * zx(face.x), y = maxHeight * zx(face.y))
                    .size(width = maxWidth * face.w * zoom.coerceAtLeast(1f), height = maxHeight * face.h * zoom.coerceAtLeast(1f))
                    .testTag(CaptureTestTags.faceBox(index))
            ) {
                Canvas(Modifier.matchParentSize()) {
                    val corner = (size.minDimension * .28f).coerceAtLeast(8f)
                    val stroke = 3f
                    // Top-left
                    drawLine(color, Offset(0f, corner), Offset(0f, 0f), stroke)
                    drawLine(color, Offset(0f, 0f), Offset(corner, 0f), stroke)
                    // Top-right
                    drawLine(color, Offset(size.width - corner, 0f), Offset(size.width, 0f), stroke)
                    drawLine(color, Offset(size.width, 0f), Offset(size.width, corner), stroke)
                    // Bottom-left
                    drawLine(color, Offset(0f, size.height - corner), Offset(0f, size.height), stroke)
                    drawLine(color, Offset(0f, size.height), Offset(corner, size.height), stroke)
                    // Bottom-right
                    drawLine(
                        color,
                        Offset(size.width - corner, size.height),
                        Offset(size.width, size.height),
                        stroke
                    )
                    drawLine(
                        color,
                        Offset(size.width, size.height - corner),
                        Offset(size.width, size.height),
                        stroke
                    )
                }
            }
        }
    }
}

@Composable
internal fun SpotAeTarget(state: CaptureUiState, dispatch: CaptureDispatch) {
    if (!state.spotAe.active || state.exposureControl.mode != ExposureMode.Auto) return
    val haptics = LocalCaptureHaptics.current
    val zoom = LocalViewfinderZoom.current
    val shown = state.spotAe.target.shownAt(zoom)
    val target = state.spotAe.target
    val color = targetColor(state.spotAe.status)
    val alpha = pulsingAlpha(state.spotAe.status)
    val latestTarget by rememberUpdatedState(target)

    BoxWithConstraints(Modifier.fillMaxSize()) {
        var surfaceSize by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
        var dragTarget by remember { mutableStateOf(target) }

        // Keep the local gesture accumulator synchronized when not actively dragging.
        LaunchedEffect(target) { dragTarget = target }

        Box(
            Modifier
                .matchParentSize()
                .onSizeChanged { surfaceSize = it }
        )

        Box(
            Modifier
                .offset(x = maxWidth * shown.x - 26.dp, y = maxHeight * shown.y - 26.dp)
                // 52dp gesture target around the 44dp visual target makes dragging reliable
                // without making the AE graphic visually larger than the prototype.
                .size(52.dp)
                .testTag(CaptureTestTags.SPOT_AE_TARGET)
                .semantics {
                    contentDescription =
                        "Spot AE target, ${state.spotAe.status.name.lowercase()}. Tap to cancel; draggable."
                }.pointerInput(state.spotAe.active) {
                    detectTapGestures(
                        onTap = {
                            haptics.selection()
                            dispatch(CancelSpotAe)
                        }
                    )
                }.pointerInput(surfaceSize, zoom) {
                    detectDragGestures(
                        onDragStart = {
                            haptics.selection()
                            dragTarget = latestTarget
                        },
                        onDrag = { change, drag ->
                            change.consume()
                            if (surfaceSize.width > 0 && surfaceSize.height > 0) {
                                dragTarget =
                                    NormalizedPoint(
                                        x = dragTarget.x + drag.x / surfaceSize.width / zoom,
                                        y = dragTarget.y + drag.y / surfaceSize.height / zoom
                                    ).clamped()
                                dispatch(MoveSpotAe(dragTarget))
                            }
                        },
                        onDragEnd = { dispatch(FinishSpotAeMove) },
                        onDragCancel = { dispatch(FinishSpotAeMove) }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            Box(
                Modifier
                    .size(44.dp)
                    .border(2.dp, color.copy(alpha = alpha), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "AE",
                    color = color.copy(alpha = alpha),
                    fontFamily = CaptureMono,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 9.sp,
                    modifier = Modifier.uprightInLandscape(state.orientation)
                )
            }
        }
    }
}

internal fun targetColor(status: TargetStatus): Color = when (status) {
    TargetStatus.Settling -> CaptureColors.Accent
    TargetStatus.Settled -> CaptureColors.Success
    TargetStatus.Failed -> CaptureColors.Danger
    TargetStatus.Hidden -> Color.Transparent
}

@Composable
private fun pulsingAlpha(status: TargetStatus): Float {
    if (status != TargetStatus.Settling) return 1f
    val transition = rememberInfiniteTransition(label = "targetPulse")
    return transition
        .animateFloat(
            initialValue = 1f,
            targetValue = .45f,
            animationSpec = infiniteRepeatable(tween(400), RepeatMode.Reverse),
            label = "targetAlpha"
        ).value
}

@Composable
internal fun FocusBottomControls(state: CaptureUiState, dispatch: CaptureDispatch, modifier: Modifier = Modifier) {
    // The laser ToF distance, where the phone has one (rear cameras): a cell that focuses there.
    val aux = LocalAuxSensors.current?.collectAsStateWithLifecycle()?.value
    val tof = aux?.tofDistanceMm?.let { mm ->
        tofFocusNormalized(mm, state.capabilities.manualFocus)?.let { TofFocus(mm, it) }
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(CaptureDimens.ControlGap)) {
        FocusModeSelector(
            selected = state.focus.mode,
            mfSupported = state.capabilities.manualFocus.supported,
            orientation = state.orientation,
            dispatch = dispatch,
            tof = tof,
            modifier = Modifier.fillMaxWidth().height(CaptureDimens.QuickRowHeight)
        )
        MfExposureScrub(state, dispatch, Modifier.fillMaxWidth())
    }
}

/** Where the laser ToF sees the subject, and the MF position that focuses there. */
internal data class TofFocus(val distanceMm: Float, val normalized: Float)

/**
 * The MF position (native scale: 0 = closest, 1 = ∞) for a laser ToF distance, or null when it cannot
 * be used: no distance, or a lens whose focus distance is not calibrated in diopters. Closer than the
 * lens can focus lands on its closest position.
 */
internal fun tofFocusNormalized(distanceMm: Float?, capability: ManualFocusCapability): Float? {
    if (distanceMm == null || !distanceMm.isFinite() || distanceMm <= 0f) return null
    if (!capability.supported || !capability.distanceReadoutTrustworthy) return null
    val normalized = mfNormalizedFromDiopters(1000f / distanceMm, capability.minimumFocusDistance) ?: return null
    return normalized.coerceIn(capability.minNormalized, capability.maxNormalized)
}

/** Short label for the ToF cell: centimetres under a metre, then one decimal. */
internal fun tofFocusLabel(distanceMm: Float): String =
    if (distanceMm < 1000f) "TOF ${(distanceMm / 10f).roundToInt()}cm"
    else "TOF %.1fm".format(java.util.Locale.ROOT, distanceMm / 1000f)

/**
 * Segmented focus-mode bar using the exact same material treatment as the
 * AMSI exposure-mode selector: single clipped bar, shared control surface,
 * hairline dividers, accent-tinted active cell.
 */
@Composable
private fun FocusModeSelector(
    selected: FocusMode,
    mfSupported: Boolean,
    orientation: Orientation,
    dispatch: CaptureDispatch,
    modifier: Modifier = Modifier,
    tof: TofFocus? = null
) {
    val haptics = LocalCaptureHaptics.current
    CaptureSegmentedCapsuleTrack(modifier = modifier.testTag(CaptureTestTags.FOCUS_MODE_BAR)) {
        FocusMode.entries.forEach { mode ->
            val enabled = mode != FocusMode.Mf || mfSupported
            val active = mode == selected
            CaptureSegmentedCapsuleCell(
                selected = active,
                enabled = enabled,
                contentDesc = "Focus mode ${mode.name}",
                modifier = Modifier.weight(1f).testTag(CaptureTestTags.focusMode(mode.name)),
                onClick = {
                    haptics.selection()
                    dispatch(SetFocusMode(mode))
                }
            ) { textColor ->
                Text(
                    text = if (mode == FocusMode.AfLock) "AF LOCK" else mode.name.uppercase(),
                    color = textColor,
                    fontFamily = CaptureMono,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
                    fontSize = 10.sp,
                    modifier = Modifier.uprightInLandscape(orientation)
                )
            }
        }
        // Not a mode: a one-shot MF move to the laser ToF distance (SetManualFocus enters MF).
        if (tof != null) {
            val label = tofFocusLabel(tof.distanceMm)
            // The distance updates ten times a second: the tap reads the latest without restarting the gesture.
            val latestTof by rememberUpdatedState(tof)
            CaptureSegmentedCapsuleCell(
                selected = false,
                enabled = true,
                role = Role.Button,
                contentDesc = "Focus at the laser distance, $label",
                modifier = Modifier.weight(1f).testTag(CaptureTestTags.FOCUS_TOF),
                onClick = {
                    haptics.selection()
                    dispatch(SetManualFocus(latestTof.normalized))
                }
            ) { textColor ->
                // Turned upright in landscape the label runs along the bar's height: "TOF 1.1m" on one line
                // ran past the screen edge (17U), two lines of at most four characters fit.
                Text(
                    text = if (orientation == Orientation.Landscape) label.replaceFirst(' ', '\n') else label,
                    color = textColor,
                    fontFamily = CaptureMono,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 10.sp,
                    lineHeight = 11.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.uprightInLandscape(orientation)
                )
            }
        }
    }
}

/** Rail share at each end that snaps a tap to NEAR / ∞. */
private const val MF_RAIL_END_ZONE = .06f
/** Drag positions this close to a ladder anchor snap onto it. */
private const val MF_RAIL_ANCHOR_SNAP = .015f

/**
 * Manual-focus rail using the exact same reference-rail visuals as the
 * EV/ISO/Shutter scrubs ([ReferenceExposureRail], [ExposureRailMarks]).
 * Drag is continuous and relative: the gesture starts at the current lens
 * distance and applies deltas, so there is no jump to the finger position.
 */
@Composable
private fun MfExposureScrub(state: CaptureUiState, dispatch: CaptureDispatch, modifier: Modifier = Modifier) {
    val haptics = LocalCaptureHaptics.current
    val capability = state.capabilities.manualFocus
    // The rail stays interactive outside MF: touching it auto-enters MF
    // (controller flips the mode on SetManualFocus). Only truly disabled when
    // the camera has no manual focus.
    val interactive = capability.supported
    val mf = state.focus.mfNormalized
    val latestMf by rememberUpdatedState(mf)
    val latestInMf by rememberUpdatedState(state.focus.mode == FocusMode.Mf)
    val liveAppliedDiopters =
        if (state.focus.mode == FocusMode.Mf) null else rememberLiveTelemetry(state).appliedFocusDiopters
    // Drag base when auto-entering from AF: the live lens position, so the first
    // movement continues from current focus instead of jumping to a stale value.
    val latestEntryBase by rememberUpdatedState(
        liveAppliedDiopters?.let {
            mfNormalizedFromDiopters(it, capability.minimumFocusDistance)
        } ?: mf
    )
    val readout = if (state.focus.mode == FocusMode.Mf) {
        state.focusDistanceLabel()
    } else {
        state.copy(focus = state.focus.copy(appliedFocusDiopters = liveAppliedDiopters)).focusDistanceLabel()
    }
    val ladder = FocusLadder.forCapability(capability)

    var railWidthPx by remember { mutableIntStateOf(1) }
    var rawTrackOffsetPx by remember { mutableFloatStateOf(0f) }
    var dragging by remember { mutableStateOf(false) }
    var dragStartValue by remember { mutableFloatStateOf(mf) }
    var accumulatedPx by remember { mutableFloatStateOf(0f) }
    var lastAnchor by remember { mutableStateOf<FocusAnchor?>(null) }
    val animatedTrackOffsetPx by animateFloatAsState(
        targetValue = if (dragging) rawTrackOffsetPx else 0f,
        animationSpec = if (dragging) snap() else spring(dampingRatio = .78f, stiffness = 720f),
        label = "mf-track-snap"
    )
    // Same inverted presentation as the exposure rails: dragging right moves toward
    // far/∞ while the numbered scale travels left underneath the fixed center index.
    val renderedTrackOffsetPx = -(if (dragging) rawTrackOffsetPx else animatedTrackOffsetPx)

    // Detents fire when landing on a ladder anchor (NEAR / hyperfocal / ∞),
    // the same stops the compact focus button snaps to.
    fun setFocus(value: Float) {
        if (!interactive) return
        val clamped = value.coerceIn(capability.minNormalized, capability.maxNormalized)
        val anchor = ladder?.anchorNear(clamped, MF_RAIL_ANCHOR_SNAP)
        if (anchor?.anchor != lastAnchor) {
            lastAnchor = anchor?.anchor
            if (anchor != null) haptics.detent()
        }
        dispatch(SetManualFocus(anchor?.normalized ?: clamped))
    }

    fun elasticVisual(accumulated: Float, start: Float, widthPx: Float): Float {
        if (widthPx <= 0f) return 0f
        val unclamped = start + accumulated / widthPx
        val clamped =
            unclamped.coerceIn(capability.minNormalized, capability.maxNormalized)
        val inRangePx = (clamped - start) * widthPx
        val overshoot = accumulated - inRangePx
        return inRangePx + overshoot * .18f
    }

    Box(
        modifier
            .height(CaptureDimens.ExposureControlHeight)
            .testTag(CaptureTestTags.FOCUS_SCRUB)
            .clip(RoundedCornerShape(CaptureDimens.ExposureCornerRadius))
            .captureControlSurface(
                shape = RoundedCornerShape(CaptureDimens.ExposureCornerRadius),
                textureStrength = .9f
            )
            .then(if (interactive) Modifier else Modifier.graphicsLayer(alpha = .45f))
            .then(
                if (interactive) {
                    Modifier.pointerInput(railWidthPx) {
                        detectTapGestures(
                            onTap = { offset ->
                                if (railWidthPx > 0) {
                                    val fraction = offset.x / railWidthPx
                                    setFocus(
                                        when {
                                            fraction >= 1f - MF_RAIL_END_ZONE -> 1f
                                            fraction <= MF_RAIL_END_ZONE -> 0f
                                            else -> fraction
                                        }
                                    )
                                }
                            }
                        )
                    }
                } else {
                    Modifier
                }
            )
            .then(
                if (interactive) {
                    Modifier.pointerInput(railWidthPx) {
                        detectDragGestures(
                            onDragStart = {
                                dragging = true
                                // Auto-enter base: live lens position when coming
                                // from AF, current value when already in MF.
                                // Mode is read via updated-state because this
                                // pointerInput block does not restart on mode taps.
                                dragStartValue =
                                    if (latestInMf) latestMf else latestEntryBase
                                accumulatedPx = 0f
                                rawTrackOffsetPx = 0f
                                lastAnchor = ladder?.anchorNear(dragStartValue, MF_RAIL_ANCHOR_SNAP)?.anchor
                            },
                            onDrag = { change, drag ->
                                change.consume()
                                if (railWidthPx > 0) {
                                    accumulatedPx += drag.x
                                    setFocus(dragStartValue + accumulatedPx / railWidthPx)
                                    rawTrackOffsetPx =
                                        elasticVisual(accumulatedPx, dragStartValue, railWidthPx.toFloat())
                                }
                            },
                            onDragEnd = {
                                dragging = false
                                rawTrackOffsetPx = 0f
                            },
                            onDragCancel = {
                                dragging = false
                                rawTrackOffsetPx = 0f
                            }
                        )
                    }
                } else {
                    Modifier
                }
            )
            .onSizeChanged { railWidthPx = it.width.coerceAtLeast(1) }
            .semantics {
                contentDescription =
                    "Manual focus scrub. $readout. ${if (state.orientation == Orientation.Portrait) "Right" else "Up"} is far. Drag or tap to focus manually."
            }
    ) {
        ReferenceExposureRail(
            title = "FOCUS",
            current = readout,
            previous = "NEAR",
            next = "∞",
            atMinimum = mf <= capability.minNormalized + 1e-6f,
            atMaximum = mf >= capability.maxNormalized - 1e-6f,
            trackOffsetPx = renderedTrackOffsetPx,
            modifier = Modifier.matchParentSize()
        )
    }
}
