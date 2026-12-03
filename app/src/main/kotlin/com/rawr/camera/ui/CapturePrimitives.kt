package com.rawr.camera.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rawr.camera.model.Orientation
import com.rawr.camera.ui.icons.Icons
import com.rawr.camera.ui.icons.rounded.Close
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Shared capture-screen UI primitives.
 *
 * Small stateless atoms (choice chip, top-bar panel, orientation modifier)
 * reused across control bars, monitor panels and settings surfaces.
 * Feature compositions (CaptureControls, QuickControls, MonitorPanel, ...)
 * live in their own files.
 */

/**
 * Dismisses floating sliders and mini popups when swiped downward without interfering with
 * horizontal slider drags or taps inside the control.
 */
@Composable
internal fun Modifier.swipeDownToDismiss(
    enabled: Boolean = true,
    canStart: () -> Boolean = { true },
    onDismiss: () -> Unit
): Modifier {
    val latestEnabled by rememberUpdatedState(enabled)
    val latestCanStart by rememberUpdatedState(canStart)
    val latestOnDismiss by rememberUpdatedState(onDismiss)
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val offsetY = remember { Animatable(0f) }
    val dismissThresholdPx = with(density) { 24.dp.toPx() }
    val dismissVelocityPx = with(density) { 280.dp.toPx() }
    val slideOutPx = with(density) { 64.dp.toPx() }

    LaunchedEffect(enabled) {
        if (enabled) {
            offsetY.snapTo(0f)
        } else {
            // Keep the dismissed offset until AnimatedVisibility exit completes so it never blinks back.
            delay(260)
            offsetY.snapTo(0f)
        }
    }

    // Apply pointerInput BEFORE graphicsLayer so translationY never shifts the coordinate space
    // of incoming pointer deltas or velocity tracking.
    return this
        .pointerInput(dismissThresholdPx) {
            val tracker = VelocityTracker()
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                if (!latestEnabled) return@awaitEachGesture
                tracker.resetTracking()
                tracker.addPosition(down.uptimeMillis, down.position)
                var totalDx = 0f
                var totalDy = 0f
                var dragY = 0f
                var lockedDown = false
                var abandoned = false
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) {
                        if (lockedDown) {
                            change.consume()
                            val vy = tracker.calculateVelocity().y
                            if (dragY >= dismissThresholdPx || vy >= dismissVelocityPx) {
                                scope.launch {
                                    offsetY.animateTo(slideOutPx, tween(90))
                                    latestOnDismiss()
                                }
                            } else {
                                scope.launch { offsetY.animateTo(0f, snappySpring()) }
                            }
                        }
                        break
                    }
                    tracker.addPosition(change.uptimeMillis, change.position)
                    val delta = change.positionChange()
                    if (lockedDown) {
                        change.consume()
                        dragY = (dragY + delta.y).coerceAtLeast(0f)
                        val targetY = dragY
                        scope.launch { offsetY.snapTo(targetY) }
                    } else if (!abandoned) {
                        totalDx += delta.x
                        totalDy += delta.y
                        val slop = viewConfiguration.touchSlop
                        when {
                            abs(totalDx) > slop && abs(totalDx) >= abs(totalDy) * .9f -> abandoned = true
                            totalDy < -slop -> abandoned = true
                            totalDy > slop && totalDy > abs(totalDx) * 1.15f -> {
                                if (latestCanStart()) {
                                    lockedDown = true
                                    change.consume()
                                    dragY = (totalDy - slop).coerceAtLeast(0f)
                                    val targetY = dragY
                                    scope.launch { offsetY.snapTo(targetY) }
                                } else {
                                    abandoned = true
                                }
                            }
                        }
                    }
                }
            }
        }
        .graphicsLayer {
            val y = offsetY.value
            if (y > 0f) {
                translationY = y
                alpha = (1f - (y / slideOutPx) * .45f).coerceIn(.35f, 1f)
            }
        }
}

@Composable
internal fun SmallChoice(
    label: String,
    active: Boolean,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    orientation: Orientation = Orientation.Portrait,
    testTag: String? = null,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit
) {
    // Route through rememberUpdatedState so the clickable modifier keeps stable
    // keys: per-frame snapshot recompositions must not restart gesture
    // detection mid-tap and swallow the tap.
    val latestOnClick by rememberUpdatedState(onClick)
    val latestOnLongClick by rememberUpdatedState(onLongClick)
    val shape = CircleShape
    val container = if (active) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = .92f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = .85f)
    }
    val textColor = if (active) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        modifier =
            modifier
                .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
                .captureCombinedClickable(
                    shape = shape,
                    enabled = enabled,
                    onClick = { latestOnClick() },
                    onLongClick = latestOnLongClick?.let { cb -> { cb() } }
                ),
        shape = shape,
        color = container,
        border = BorderStroke(
            width = if (active) 1.dp else 0.75.dp,
            color = if (active) {
                MaterialTheme.colorScheme.primary.copy(alpha = .72f)
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = .32f)
            }
        )
    ) {
        Box(Modifier.fillMaxSize().padding(horizontal = 6.dp), contentAlignment = Alignment.Center) {
            Text(
                text = label,
                color = textColor.copy(alpha = if (enabled) 1f else .4f),
                fontFamily = CaptureMono,
                fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .uprightInLandscape(orientation)
            )
        }
    }
}

@Composable
internal fun CompactTopBarPalette(
    title: String,
    orientation: Orientation,
    modifier: Modifier = Modifier,
    leadingWeight: Float,
    trailingWeight: Float,
    leading: @Composable BoxScope.() -> Unit,
    trailing: @Composable BoxScope.() -> Unit,
    bodyHeight: Dp = CaptureDimens.TopBarPaletteBodyHeight,
    onClose: (() -> Unit)? = null
) {
    val width =
        if (orientation == Orientation.Landscape) {
            CaptureDimens.TopBarPaletteLandscapeWidth
        } else {
            CaptureDimens.TopBarPalettePortraitWidth
        }
    CaptureTopPanel(
        title = title,
        orientation = orientation,
        modifier = modifier.width(width),
        onClose = onClose
    ) {
        Row(
            Modifier.fillMaxWidth().height(bodyHeight),
            horizontalArrangement = Arrangement.spacedBy(CaptureDimens.TopBarPaletteSplitGap),
            verticalAlignment = Alignment.Top
        ) {
            Box(Modifier.weight(leadingWeight).fillMaxHeight(), content = leading)
            Box(
                Modifier
                    .width(1.dp)
                    .fillMaxHeight()
                    .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = .4f))
            )
            Box(Modifier.weight(trailingWeight).fillMaxHeight(), content = trailing)
        }
    }
}

/**
 * Rawr 17U fork: the physical landscape side (DeviceOrientationEffect's display rotation, set by CaptureRoute). Turned
 * to the right (270) the controls' text turns the other way: always +90 left it upside down (report by @kavascript).
 */
internal object DeviceLandscapeSide {
    var rotationDegrees by androidx.compose.runtime.mutableIntStateOf(0)
    val turnDegrees: Float get() = if (rotationDegrees == 270) -90f else 90f
}

// Smoothly animates orientation rotation in the draw layer across portrait ↔ landscape transitions.
@Composable
internal fun Modifier.uprightInLandscape(orientation: Orientation): Modifier {
    val target = if (orientation == Orientation.Landscape) DeviceLandscapeSide.turnDegrees else 0f
    val angle by androidx.compose.animation.core.animateFloatAsState(
        targetValue = target,
        animationSpec = panelSpring(),
        label = "uprightInLandscape"
    )
    return graphicsLayer { rotationZ = angle }
}

/**
 * As uprightInLandscape, but the turned size is what the parent reserves so stacked or side-by-side
 * elements never overlap after rotation, while still animating rotation smoothly.
 */
@Composable
internal fun Modifier.uprightPanelInLandscape(orientation: Orientation): Modifier {
    val target = if (orientation == Orientation.Landscape) DeviceLandscapeSide.turnDegrees else 0f
    val angle by androidx.compose.animation.core.animateFloatAsState(
        targetValue = target,
        animationSpec = panelSpring(),
        label = "uprightPanelInLandscape"
    )
    return if (orientation != Orientation.Landscape) {
        graphicsLayer { rotationZ = angle }
    } else {
        layout { measurable, constraints ->
            val placeable = measurable.measure(constraints)
            layout(placeable.height, placeable.width) {
                placeable.place(
                    x = (placeable.height - placeable.width) / 2,
                    y = (placeable.width - placeable.height) / 2
                )
            }
        }.graphicsLayer { rotationZ = angle }
    }
}

@Composable
internal fun CaptureTopPanel(
    title: String,
    orientation: Orientation,
    modifier: Modifier = Modifier,
    onClose: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier =
            modifier
                .padding(10.dp)
                .widthIn(max = 360.dp)
                .uprightPanelInLandscape(orientation)
                .then(
                    if (onClose != null) Modifier.swipeDownToDismiss(onDismiss = onClose)
                    else Modifier
                ),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = .96f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = .24f)),
        tonalElevation = 4.dp,
        shadowElevation = 6.dp
    ) {
        Column(Modifier.padding(start = 14.dp, end = 8.dp, top = 8.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (onClose != null) {
                    IconButton(onClick = onClose, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", modifier = Modifier.size(18.dp))
                    }
                }
            }
            content()
        }
    }
}

/** Shared Material 3 pill track for segmented camera mode selectors (`AMSI`, `AF / AF LOCK / MF`). */
@Composable
internal fun CaptureSegmentedCapsuleTrack(
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit
) {
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = .90f),
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = .28f))
    ) {
        Row(
            modifier = Modifier.fillMaxSize().padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = content
        )
    }
}

/** Individual Material 3 capsule cell inside [CaptureSegmentedCapsuleTrack]. */
@Composable
internal fun CaptureSegmentedCapsuleCell(
    selected: Boolean,
    enabled: Boolean,
    contentDesc: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    role: Role = Role.RadioButton,
    content: @Composable BoxScope.(Color) -> Unit
) {
    val interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val container by androidx.compose.animation.animateColorAsState(
        if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
        captureColorSpec(),
        label = "segmentedCellBg"
    )
    val contentColor by androidx.compose.animation.animateColorAsState(
        when {
            selected -> MaterialTheme.colorScheme.onPrimaryContainer
            enabled -> MaterialTheme.colorScheme.onSurfaceVariant
            else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = .38f)
        },
        captureColorSpec(),
        label = "segmentedCellFg"
    )
    Box(
        modifier = modifier
            .fillMaxHeight()
            .clip(CircleShape)
            .capturePressDim(interactionSource, pressedScale = .94f)
            .background(container, CircleShape)
            .semantics {
                contentDescription = contentDesc
                if (role == Role.RadioButton) this.selected = selected
            }
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(bounded = true),
                enabled = enabled,
                role = role,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        content(contentColor)
    }
}
