package com.rawr.camera.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState

import com.rawr.camera.i18n.tr
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation as GestureOrientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.systemGestureExclusion
import com.rawr.camera.ui.icons.Icons
import com.rawr.camera.ui.icons.rounded.ChevronRight
import com.rawr.camera.ui.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rawr.camera.model.formatFilmStripValue
import com.rawr.camera.ui.controls.GlowBox

@Composable
internal fun StripParamsEntry(onOpen: () -> Unit, modifier: Modifier = Modifier, active: Boolean = false) {
    val haptics = LocalCaptureHaptics.current
    val showHelp = rememberControlHelp()
    Row(
        modifier
            .height(CaptureDimens.CompactParamRowHeight)
            .testTag(CaptureTestTags.FILM_STRIP_PARAMS)
            .captureCombinedClickable(
                shape = CaptureTextRippleShape,
                onLongClickLabel = "Explain",
                onLongClick = {
                    showHelp(
                        "Params: adjust the current look or film - contrast, shadows, highlights, colour and more. " +
                            "Drag a value to change it; double-tap resets it."
                    )
                }
            ) {
                haptics.selection()
                onOpen()
            }.semantics {
                contentDescription = "Parameters. Tap to adjust film settings."
                onClick {
                    haptics.selection()
                    onOpen()
                    true
                }
            }
            .viewfinderChip(active)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        ContrastIcon(Icons.Outlined.Tune, if (active) CaptureColors.Accent else Color.White.copy(alpha = .62f), 14.dp)
        Text(
            tr("PARAMS"),
            color = if (active) CaptureColors.Accent else Color.White.copy(alpha = .62f),
            fontFamily = CaptureMono,
            fontWeight = FontWeight.Bold,
            fontSize = 8.sp,
            letterSpacing = .4.sp,
            maxLines = 1,
            style = ViewfinderTextStyle,
            modifier = Modifier.padding(start = 3.dp)
        )
    }
}

@Composable
internal fun StripNavigationRow(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit
) {
    BoxWithConstraints(
        modifier.fillMaxWidth().padding(horizontal = CaptureDimens.CompactParamRowEdgeInset)
    ) {
        val widths = paramsCellWidths(maxWidth)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            StripBackButton(onBack, Modifier.width(widths[0]))
            content()
        }
    }
}

@Composable
internal fun StripBackButton(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val haptics = LocalCaptureHaptics.current
    Box(
        modifier
            .size(width = 32.dp, height = CaptureDimens.CompactParamRowHeight)
            .viewfinderChip()
            .testTag(CaptureTestTags.FILM_STRIP_BACK)
            .captureClickable(shape = CaptureTextRippleShape) {
                haptics.selection()
                onBack()
            }.semantics {
                contentDescription = "Back"
                onClick {
                    haptics.selection()
                    onBack()
                    true
                }
            },
        contentAlignment = Alignment.Center
    ) {
        ContrastIcon(Icons.Rounded.ChevronRight, Color.White.copy(alpha = .62f), 16.dp)
    }
}

/** Match the five exposure columns, including the wider white-balance column. */
internal fun paramsCellWidths(viewportWidth: Dp): List<Dp> {
    val weights = CaptureDimens.CompactParamColumnWeights
    val unitWidth = ((viewportWidth - CaptureDimens.ControlGap * (weights.size - 1)) /
        weights.sum()).coerceAtLeast(0.dp)
    return weights.map { unitWidth * it }
}

/** Leading padding that parks the first parameter at the thumb edge with a peek of the next. */
internal fun parkedParamsPadding(
    viewportWidth: Dp,
    cellWidth: Dp = StripDimens.ParamMinWidth,
    spacing: Dp = StripDimens.ParamSpacing
): Dp {
    val visible = cellWidth * StripDimens.ParkedVisibleCells + spacing
    return (viewportWidth - visible).coerceAtLeast(0.dp)
}

@Composable
internal fun StripTwoLineItem(
    valueText: String,
    valueColor: Color,
    labelText: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier.padding(horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            valueText,
            color = valueColor,
            fontFamily = CaptureMono,
            fontWeight = FontWeight.SemiBold,
            fontSize = 10.sp,
            lineHeight = 10.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = ViewfinderTextStyle
        )
        Text(
            tr(labelText),
            color = Color.White.copy(alpha = .62f),
            fontFamily = CaptureMono,
            fontWeight = FontWeight.Bold,
            fontSize = 8.sp,
            lineHeight = 8.sp,
            letterSpacing = .4.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = ViewfinderTextStyle
        )
    }
}

/**
 * Two-line scrubbable film param (value above, short label below). VERTICAL
 * drag adjusts by spec steps with detent haptics (up = increase); double-tap
 * resets to the spec default. Vertical-only keeps edge items fully usable and
 * never fights the parent LazyRow's horizontal scroll. Zero-lag local readout
 * while dragging; committed value flows back through [value]/[display].
 */
@Composable
internal fun StripNumericItem(
    key: String,
    shortLabel: String,
    value: Float,
    display: String,
    isDefault: Boolean,
    defaultValue: Float,
    min: Float,
    max: Float,
    step: Float,
    decimals: Int,
    onScrub: (Float) -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String = CaptureTestTags.filmParam(key),
    format: (Float) -> String = { formatFilmStripValue(it, min, decimals) },
    onDragStarted: () -> Unit = {},
    onDragStopped: () -> Unit = {},
    /** Long-press explanation (the help card); null keeps long-press inert. */
    help: String? = null
) {
    val haptics = LocalCaptureHaptics.current
    val showHelp = rememberControlHelp()
    var accumulated by remember(key) { mutableFloatStateOf(0f) }
    var gestureValue by remember(key) { mutableFloatStateOf(value) }
    var dragging by remember(key) { mutableStateOf(false) }
    var lastHaptic by remember(key) { mutableFloatStateOf(value) }
    val latestValue by rememberUpdatedState(value)
    val latestOnScrub by rememberUpdatedState(onScrub)
    val latestOnDragStarted by rememberUpdatedState(onDragStarted)
    val latestOnDragStopped by rememberUpdatedState(onDragStopped)
    val stepPx = with(LocalDensity.current) { 2.dp.toPx() }
    // Coarse enough to feel mechanical, fine enough to reach every detent:
    // at least 5 spec steps, at most ~40 detents across the range.
    val hapticThreshold = maxOf(step * 5f, (max - min) / 40f).takeIf { it > 0f } ?: step

    val shownDisplay = if (dragging) format(gestureValue) else display
    val shownDefault = if (dragging) {
        val epsilon = 0.5f / Math.pow(10.0, decimals.coerceIn(0, 3).toDouble()).toFloat()
        kotlin.math.abs(gestureValue - defaultValue) <= epsilon
    } else {
        isDefault
    }
    val valueColor = if (!shownDefault) CaptureColors.AccentSoft else Color.White.copy(alpha = .95f)
    if (dragging) {
        androidx.compose.runtime.SideEffect {
            // Scale ticks ~1/8 of the range apart (whole steps), clamped to the range.
            val span = (kotlin.math.round(((max - min) / 8f) / step) * step).coerceAtLeast(step)
            val labels = (-3..3).mapNotNull { k ->
                val v = gestureValue + k * span
                if (v < min - step / 2f || v > max + step / 2f) null else k to format(v.coerceIn(min, max))
            }
            ScrubReadout.publish(
                testTag, shortLabel, shownDisplay,
                labels.map { it.second }, labels.indexOfFirst { it.first == 0 },
                accumulated / (stepPx * (span / step))
            )
        }
    }

    val dragState = rememberDraggableState { delta ->
        // Vertical orientation reports down-positive; invert so up increases.
        accumulated += -delta
        val steps = (accumulated / stepPx).toInt()
        if (steps != 0) {
            val next = (gestureValue + steps * step).coerceIn(min, max)
            if (next != gestureValue) {
                gestureValue = next
                latestOnScrub(next)
                if (kotlin.math.abs(next - lastHaptic) >= hapticThreshold) {
                    lastHaptic = next
                    haptics.detent()
                }
            }
            accumulated -= steps * stepPx
        }
    }

    Box(
        modifier
            .widthIn(min = StripDimens.ParamMinWidth)
            .height(StripDimens.ParamRowHeight)
            .viewfinderChip(active = dragging)
            .testTag(testTag)
            .systemGestureExclusion()
            .captureCombinedClickable(
                shape = CaptureTextRippleShape,
                onClick = {},
                onLongClickLabel = help?.let { "Explain" },
                onLongClick = help?.let { text -> { showHelp(text) } },
                onDoubleClick = {
                    gestureValue = latestValue
                    haptics.selection()
                    onReset()
                }
            ).draggable(
                state = dragState,
                orientation = GestureOrientation.Vertical,
                onDragStarted = {
                    accumulated = 0f
                    gestureValue = latestValue
                    lastHaptic = latestValue
                    dragging = true
                    latestOnDragStarted()
                },
                onDragStopped = {
                    dragging = false
                    if (ScrubReadout.activeTag == testTag) ScrubReadout.activeTag = null
                    latestOnDragStopped()
                }
            ).semantics {
                contentDescription = "$shortLabel $shownDisplay. Scrub vertically to adjust; double tap to reset."
            },
        contentAlignment = Alignment.Center
    ) {
        StripTwoLineItem(
            valueText = shownDisplay,
            valueColor = valueColor,
            labelText = shortLabel
        )
        if (!shownDefault) {
            // Rawr 17U fork: a dot on a changed value, so it shows in every theme (in Mono the changed colour is white).
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 5.dp, end = 5.dp)
                    .size(4.dp)
                    .background(CaptureColors.AccentSoft, androidx.compose.foundation.shape.CircleShape)
            )
        }
    }
}

/** Dark drop shadow keeps viewfinder glyphs legible on bright and dark scenes alike. */
private val ViewfinderGlyphShadow =
    Shadow(color = Color.Black.copy(alpha = .85f), offset = Offset(1.5f, 1.5f), blurRadius = 5f)

internal val ViewfinderTextStyle = TextStyle(shadow = ViewfinderGlyphShadow)

@Composable
internal fun ContrastIcon(icon: ImageVector, tint: Color, size: Dp, modifier: Modifier = Modifier) {
    Box(modifier.size(size)) {
        Icon(
            icon,
            contentDescription = null,
            tint = Color.Black.copy(alpha = .8f),
            modifier = Modifier.matchParentSize().offset(1.dp, 1.dp)
        )
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.matchParentSize())
    }
}

/** 17U: exposure cells as one thin line (value only; ISO keeps its tag). */
internal val LocalCompactParamOneLine = staticCompositionLocalOf { false }

@Composable
internal fun CompactParamShell(
    icon: ImageVector,
    title: String,
    valueText: String,
    locked: Boolean,
    testTag: String,
    semanticsDescription: String,
    modifier: Modifier = Modifier,
    scaleLabels: List<String> = emptyList(),
    scaleIndex: Int = -1,
    fractionalOffset: Float = 0f
) {
    val scrubbing = ScrubReadout.activeTag == testTag
    if (scrubbing) {
        androidx.compose.runtime.SideEffect {
            ScrubReadout.publish(testTag, tr(title), valueText, scaleLabels, scaleIndex, fractionalOffset)
        }
    }
    val colorScheme = androidx.compose.material3.MaterialTheme.colorScheme
    var pressed by remember { mutableStateOf(false) }
    val active = scrubbing || SliderBar.spec?.tag == testTag
    val emphasis by animateFloatAsState(
        if (active) 1f else if (pressed) .60f else 0f,
        expressiveFastSpring(), label = "camera value emphasis"
    )
    val pressScale by animateFloatAsState(
        if (pressed) 0.94f else 1f,
        expressiveFastSpring(), label = "camera cell press scale"
    )
    val oneLine = LocalCompactParamOneLine.current
    val labelled = ValuesBelowPicture.enabled && oneLine
    val slim = labelled && DockLayout.slimValues
    val cellShape = androidx.compose.foundation.shape.RoundedCornerShape(if (slim) 11.dp else 14.dp)
    val cellBg by animateColorAsState(
        when {
            !labelled -> Color.Transparent
            active -> colorScheme.primaryContainer
            locked -> colorScheme.secondaryContainer
            pressed -> colorScheme.surfaceContainerHigh
            slim -> colorScheme.surfaceContainerHigh.copy(alpha = 0.36f)
            else -> Color.Transparent
        }, captureColorSpec(), label = "camera parameter bg"
    )
    val slimBorder by animateColorAsState(
        when {
            !slim -> Color.Transparent
            active -> colorScheme.primary.copy(alpha = 0.42f)
            locked -> colorScheme.primary.copy(alpha = 0.24f)
            pressed -> colorScheme.outlineVariant.copy(alpha = 0.6f)
            else -> Color.Transparent
        }, captureColorSpec(), label = "camera parameter border"
    )
    val labelColor by animateColorAsState(
        when {
            labelled && active -> colorScheme.onPrimaryContainer
            labelled && locked -> colorScheme.primary
            labelled -> colorScheme.onSurfaceVariant
            active || pressed -> Color.White.copy(alpha = .87f)
            locked -> CaptureColors.AccentSoft
            else -> Color.White.copy(alpha = .54f)
        }, captureColorSpec(), label = "camera parameter label"
    )
    val valueColor by animateColorAsState(
        when {
            labelled && active -> colorScheme.onPrimaryContainer
            labelled && locked -> colorScheme.onSecondaryContainer
            labelled && pressed -> colorScheme.onSurface
            labelled -> colorScheme.onSurface.copy(alpha = .92f)
            active || pressed -> Color.White
            locked -> Color.White.copy(alpha = .94f)
            else -> Color.White.copy(alpha = .78f)
        }, captureColorSpec(), label = "camera parameter value"
    )
    val lockDot by animateFloatAsState(if (locked) 1f else 0f, expressiveSpatialSpring(), label = "camera parameter lock")
    var cellWidthPx by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    val narrow = with(LocalDensity.current) { cellWidthPx > 0 && cellWidthPx.toDp() < 68.dp }
    val valueMotion = Modifier.graphicsLayer {
        scaleX = 1f + emphasis * .08f
        scaleY = scaleX
        translationY = -0.5.dp.toPx() * emphasis
    }
    val cellTextStyle = if (labelled) {
        TextStyle(
            platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false),
            fontFeatureSettings = "tnum"
        )
    } else {
        ViewfinderTextStyle
    }
    val cleanTitle = when (title.uppercase()) {
        "SS", "SHUTTER" -> "Shutter"
        "ISO" -> "ISO"
        "EV" -> "EV"
        "WB" -> "WB"
        "TELE" -> "Tele"
        else -> title
    }

    Box(
        modifier
            .graphicsLayer {
                if (labelled) {
                    scaleX = pressScale
                    scaleY = pressScale
                }
            }
            .then(
                if (labelled) {
                    Modifier
                        .background(cellBg, cellShape)
                        .then(if (slim) Modifier.border(0.75.dp, slimBorder, cellShape) else Modifier)
                } else {
                    Modifier
                }
            )
            .testTag(testTag)
            .systemGestureExclusion()
            .observeScrub(testTag) { pressed = it }
            .then(if (labelled) Modifier.onSizeChanged { cellWidthPx = it.width } else Modifier)
            .semantics { contentDescription = semanticsDescription },
        contentAlignment = Alignment.Center
    ) {
        if (slim) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp)
            ) {
                Text(
                    tr(cleanTitle),
                    color = labelColor.copy(alpha = if (active || locked) 1f else 0.85f),
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 8.sp,
                    letterSpacing = 0.2.sp,
                    maxLines = 1,
                    softWrap = false,
                    style = cellTextStyle
                )
                Spacer(Modifier.width(2.5.dp))
                Text(
                    valueText,
                    color = valueColor,
                    fontWeight = if (active || locked) FontWeight.Bold else FontWeight.SemiBold,
                    fontSize = if (narrow && valueText.length > 7) 9.5.sp else 11.sp,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    style = cellTextStyle,
                    modifier = valueMotion
                )
            }
            if (locked || lockDot > 0.01f) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 2.5.dp, end = 3.5.dp)
                        .size(3.5.dp)
                        .graphicsLayer { scaleX = lockDot; scaleY = lockDot }
                        .background(colorScheme.primary, androidx.compose.foundation.shape.CircleShape)
                )
            }
        } else if (labelled) {
            val kept = PanelPlace.keptLandscape && valueText.contains(' ') && valueText.length > 5
            val splitParts = if (kept) valueText.split(' ', limit = 2) else null
            val keptRotation by animateFloatAsState(
                targetValue = if (PanelPlace.keptLandscape) DeviceLandscapeSide.turnDegrees else 0f,
                animationSpec = panelSpring(),
                label = "compactCellRotation"
            )
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = if (PanelPlace.keptLandscape) {
                    Modifier.fillMaxSize().turnedPanel(angle = keptRotation).padding(horizontal = 2.dp)
                } else {
                    Modifier.graphicsLayer { rotationZ = keptRotation }.padding(horizontal = 3.dp)
                }
            ) {
                Text(
                    tr(cleanTitle),
                    color = labelColor,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = if (PanelPlace.keptLandscape) 11.sp else 9.5.sp,
                    lineHeight = if (PanelPlace.keptLandscape) 12.5.sp else 11.sp,
                    maxLines = 1,
                    style = cellTextStyle
                )
                if (splitParts != null && splitParts.size == 2) {
                    Text(
                        splitParts[0],
                        color = valueColor,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
                        fontSize = 12.sp,
                        lineHeight = 13.sp,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        maxLines = 1,
                        softWrap = false,
                        style = cellTextStyle,
                        modifier = valueMotion
                    )
                    Text(
                        splitParts[1],
                        color = valueColor.copy(alpha = .90f),
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.sp,
                        lineHeight = 12.sp,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        maxLines = 1,
                        softWrap = false,
                        style = cellTextStyle,
                        modifier = valueMotion
                    )
                } else {
                    Text(
                        valueText,
                        color = valueColor,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
                        fontSize = when {
                            narrow && valueText.length > 7 -> 9.5.sp
                            PanelPlace.keptLandscape -> 13.sp
                            else -> 12.sp
                        },
                        lineHeight = if (PanelPlace.keptLandscape) 14.5.sp else 14.sp,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        style = cellTextStyle,
                        modifier = valueMotion
                    )
                }
            }
            if (locked || lockDot > 0.01f) {
                Box(
                    Modifier.align(Alignment.TopEnd).padding(top = 4.dp, end = 4.dp).size(4.5.dp)
                        .graphicsLayer { scaleX = lockDot; scaleY = lockDot }
                        .background(colorScheme.primary, androidx.compose.foundation.shape.CircleShape)
                )
            }
        } else if (oneLine) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier.padding(horizontal = 3.dp)
            ) {
                if (title == "ISO") {
                    Text(
                        tr("ISO") + " ",
                        color = labelColor,
                        fontFamily = CaptureMono,
                        fontWeight = FontWeight.Bold,
                        fontSize = 8.sp,
                        maxLines = 1,
                        style = ViewfinderTextStyle
                    )
                }
                Text(
                    valueText,
                    color = valueColor,
                    fontFamily = CaptureMono,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = ViewfinderTextStyle,
                    modifier = valueMotion
                )
                if (locked) {
                    Box(
                        Modifier.padding(start = 3.dp).size(4.dp)
                            .background(CaptureColors.AccentSoft, androidx.compose.foundation.shape.CircleShape)
                    )
                }
            }
        } else {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.padding(horizontal = 4.dp)
            ) {
                Text(
                    valueText,
                    color = valueColor,
                    fontFamily = CaptureMono,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
                    fontSize = 10.sp,
                    lineHeight = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = ViewfinderTextStyle,
                    modifier = valueMotion
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    ContrastIcon(icon, labelColor, 14.dp)
                    Text(
                        tr(title),
                        color = labelColor,
                        fontFamily = CaptureMono,
                        fontWeight = FontWeight.Medium,
                        fontSize = 8.sp,
                        lineHeight = 10.sp,
                        letterSpacing = .4.sp,
                        maxLines = 1,
                        style = ViewfinderTextStyle,
                        modifier = Modifier.padding(start = 3.dp)
                    )
                    if (locked) {
                        Box(
                            Modifier.padding(start = 3.dp).size(4.dp)
                                .background(CaptureColors.AccentSoft, androidx.compose.foundation.shape.CircleShape)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Shared Material 3 Expressive morphing capture toggle button used by Look, HDR+, and Film
 * flanking the shutter: full circle (idle) ↔ 15dp squircle (active), bounded ripple, spring
 * press squish, tap icon micro-pop, and clean caption underneath.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ExpressiveCaptureToggleButton(
    icon: ImageVector,
    caption: String,
    active: Boolean,
    testTag: String,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    modifiedDot: Boolean = false,
    enabled: Boolean = true,
    semanticsRole: Role = Role.Button,
    onLongClick: (() -> Unit)? = null,
    onLongClickLabel: String? = null
) {
    val haptics = LocalCaptureHaptics.current
    val colorScheme = androidx.compose.material3.MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    var tapTick by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    val compactToggle = PanelPlace.sideways || PanelPlace.keptLandscape
    val boxSize by androidx.compose.animation.core.animateDpAsState(
        targetValue = if (compactToggle) 44.dp else 48.dp,
        animationSpec = panelSpring(),
        label = "expressiveToggleSize"
    )
    val cornerRadius by rememberExpressiveCornerRadius(
        active = active,
        pressed = pressed,
        inactiveRadius = boxSize / 2,
        activeRadius = if (compactToggle) 13.dp else 15.dp,
        pressedRadius = if (compactToggle) 11.dp else 13.dp
    )
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(cornerRadius)
    val containerColor by animateColorAsState(
        targetValue = when {
            !enabled -> colorScheme.surfaceContainer.copy(alpha = 0.55f)
            active -> colorScheme.primaryContainer
            else -> colorScheme.surfaceContainerHigh
        },
        animationSpec = captureColorSpec(),
        label = "expressiveToggleBg"
    )
    val iconColor by animateColorAsState(
        targetValue = when {
            !enabled -> colorScheme.onSurfaceVariant.copy(alpha = 0.40f)
            active -> colorScheme.onPrimaryContainer
            else -> colorScheme.onSurface
        },
        animationSpec = captureColorSpec(),
        label = "expressiveToggleIcon"
    )
    val captionColor by animateColorAsState(
        targetValue = when {
            !enabled -> colorScheme.onSurfaceVariant.copy(alpha = 0.40f)
            active -> colorScheme.primary
            else -> colorScheme.onSurfaceVariant
        },
        animationSpec = captureColorSpec(),
        label = "expressiveToggleCaption"
    )
    val pressScale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.90f else 1f,
        animationSpec = expressiveFastSpring(),
        label = "expressiveToggleScale"
    )
    val dotScale by animateFloatAsState(
        targetValue = if (modifiedDot) 1f else 0f,
        animationSpec = expressiveSpatialSpring(),
        label = "expressiveToggleDot"
    )

    Column(
        modifier = modifier.uprightPanelWhenKept(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(if (compactToggle) 2.dp else 3.dp)
    ) {
        Box(
            modifier = Modifier
                .size(boxSize)
                .graphicsLayer {
                    scaleX = pressScale
                    scaleY = pressScale
                }
                .clip(shape)
                .background(containerColor, shape)
                .testTag(testTag)
                .combinedClickable(
                    interactionSource = interactionSource,
                    indication = androidx.compose.material3.ripple(bounded = true),
                    enabled = enabled,
                    role = semanticsRole,
                    onClick = {
                        tapTick++
                        haptics.selection()
                        onClick()
                    },
                    onLongClickLabel = onLongClickLabel,
                    onLongClick = onLongClick?.let { action ->
                        {
                            haptics.longPress()
                            action()
                        }
                    }
                )
                .semantics {
                    this.contentDescription = contentDescription
                    role = semanticsRole
                    if (enabled) {
                        onClick {
                            tapTick++
                            haptics.selection()
                            onClick()
                            true
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconColor,
                modifier = Modifier
                    .size(if (compactToggle) 18.dp else 20.dp)
                    .animateIconPopOnTap(tapTick)
            )
            if (dotScale > 0.01f) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(6.dp)
                        .graphicsLayer {
                            scaleX = dotScale
                            scaleY = dotScale
                        }
                        .background(
                            if (active) colorScheme.onPrimaryContainer else colorScheme.primary,
                            androidx.compose.foundation.shape.CircleShape
                        )
                )
            }
        }
        Text(
            text = tr(caption),
            color = captionColor,
            fontSize = if (compactToggle) 10.sp else 10.5.sp,
            lineHeight = if (compactToggle) 11.5.sp else 12.sp,
            fontWeight = FontWeight.SemiBold,
            style = TextStyle(platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false)),
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .widthIn(max = if (compactToggle) 54.dp else 62.dp)
                .height(if (compactToggle) 13.dp else 14.dp)
        )
    }
}

@Composable
internal fun CompactSidePill(
    icon: ImageVector,
    label: String,
    active: Boolean,
    testTag: String,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    onLongClickLabel: String? = null
) {
    ExpressiveCaptureToggleButton(
        icon = icon,
        caption = label,
        active = active,
        testTag = testTag,
        contentDescription = contentDescription,
        onClick = onClick,
        modifier = modifier,
        semanticsRole = Role.Switch,
        onLongClick = onLongClick,
        onLongClickLabel = onLongClickLabel
    )
}

// Ed's capture elements UI (#188, Original): his param cell and toggle key, beside this fork's ones.
@Composable
internal fun ParamShell(
    icon: ImageVector,
    title: String,
    /** Read where the text is drawn and in the semantics block, so a live value re-runs those and not the control. */
    valueText: () -> String,
    locked: Boolean,
    testTag: String,
    semanticsDescription: () -> String,
    modifier: Modifier = Modifier
) {
    val contentColor = if (locked) CaptureColors.Accent else Color.White.copy(alpha = .62f)
    val valueColor = if (locked) CaptureColors.AccentSoft else Color.White.copy(alpha = .95f)
    // Bare instrument styling (mirrors LensSelector): no card, no border —
    // icon + text only, accent carries the locked state.
    // Gesture exclusion keeps edge columns (ISO left, Focus right) scrubbing
    // instead of losing outward strokes to system navigation.
    Box(
        modifier
            .testTag(testTag)
            .systemGestureExclusion()
            .semantics { contentDescription = semanticsDescription() },
        contentAlignment = Alignment.Center
    ) {
        // Two-line stacked cell: value above, icon + title below.
        // Never rotated: keeps its orientation in every device posture.
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 4.dp)
        ) {
            ParamValue(valueText, valueColor)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                ContrastIcon(icon, contentColor, 14.dp)
                Text(
                    tr(title),
                    color = contentColor,
                    fontFamily = CaptureMono,
                    fontWeight = FontWeight.Bold,
                    fontSize = 8.sp,
                    lineHeight = 10.sp,
                    letterSpacing = .4.sp,
                    maxLines = 1,
                    style = ViewfinderTextStyle,
                    modifier = Modifier.padding(start = 3.dp)
                )
                if (locked) {
                    Box(
                        Modifier
                            .padding(start = 3.dp)
                            .size(4.dp)
                            .background(CaptureColors.Accent, androidx.compose.foundation.shape.CircleShape)
                    )
                }
            }
        }
    }
}

/** The value line of a param cell, its own scope so a live value recomposes this text and nothing around it. */
@Composable
private fun ParamValue(valueText: () -> String, color: Color) {
    Text(
        tr(valueText()),
        color = color,
        fontFamily = CaptureMono,
        fontWeight = FontWeight.SemiBold,
        fontSize = 10.sp,
        lineHeight = 12.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        style = ViewfinderTextStyle
    )
}

@Composable
internal fun ToggleKey(
    icon: ImageVector?,
    label: String,
    active: Boolean,
    testTag: String,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    onLongClickLabel: String? = null
) {
    val haptics = LocalCaptureHaptics.current
    val contentColor = if (icon == null) {
        if (active) CaptureColors.Accent else Color.White.copy(alpha = .66f)
    } else {
        if (active) CaptureColors.Accent else Color.White.copy(alpha = .55f)
    }
    Box(
        modifier
            .widthIn(min = if (icon == null) 48.dp else CaptureDimens.CompactPillMinWidth)
            .height(if (icon == null) 46.dp else CaptureDimens.PillHeight)
            .testTag(testTag)
            .captureCombinedClickable(
                shape = CapturePillRippleShape,
                role = Role.Button,
                onClick = {
                    haptics.selection()
                    onClick()
                },
                onLongClickLabel = onLongClickLabel,
                onLongClick =
                    onLongClick?.let { action ->
                        {
                            haptics.longPress()
                            action()
                        }
                    }
            )
            .semantics {
                this.contentDescription = contentDescription
                role = Role.Switch
                onClick {
                    haptics.selection()
                    onClick()
                    true
                }
            },
        contentAlignment = Alignment.Center
    ) {
        if (icon == null) {
            // A longer label at a larger font shrinks a step at a time rather than ending in an ellipsis.
            var fitScale by remember(label) { mutableFloatStateOf(1f) }
            // The glow draws the label several times in one pass; each copy steps from the same scale, so it is one step.
            val scale = fitScale
            GlowBox(active) { tint ->
                Text(
                    tr(label),
                    onTextLayout = { if (it.hasVisualOverflow && scale > .55f) fitScale = minOf(fitScale, scale * .9f) },
                    color = tint ?: contentColor,
                    style = CaptureLabelStyle.copy(fontSize = (11 * fitScale).sp, letterSpacing = .6.sp, fontFeatureSettings = null),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        } else {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Icon(icon, contentDescription = null, tint = contentColor, modifier = Modifier.size(20.dp))
                Text(
                    tr(label),
                    color = contentColor,
                    fontFamily = CaptureMono,
                    fontWeight = FontWeight.Bold,
                    fontSize = 7.sp,
                    letterSpacing = .5.sp,
                    maxLines = 1
                )
            }
        }
    }
}
