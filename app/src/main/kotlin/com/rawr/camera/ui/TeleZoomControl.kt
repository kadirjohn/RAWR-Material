package com.rawr.camera.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.dp
import com.rawr.camera.architecture.CaptureDispatch
import com.rawr.camera.architecture.SetTeleZoomMm
import com.rawr.camera.model.CaptureUiState
import com.rawr.camera.model.TeleOpticalZoom
import com.rawr.camera.ui.icons.Icons
import com.rawr.camera.ui.icons.outlined.Tune
import com.rawr.camera.ui.icons.rounded.Check
import com.rawr.camera.ui.icons.rounded.Close

internal const val COMPACT_TELE_ZOOM = "compact_tele_zoom"

/** Rawr 17U fork: the selected lens moves the tele's optics (the 4.3x lenses of the 17 Ultra). */
internal fun CaptureUiState.teleZoomAvailable(): Boolean =
    TeleOpticalZoom.supports(capabilities.lenses.firstOrNull { it.id == selectedLensId })

/**
 * Rawr 17U fork: the tele's optical zoom, 75 to 100 mm: a tap opens the TELE sheet above the row (TeleZoomSheet, in
 * the WB strip's style), and the cell scrubs too. Double tap: 100 mm.
 * The optics move per request (TeleOpticalZoom), with no new camera session.
 */
@Composable
internal fun CompactTeleZoomButton(state: CaptureUiState, dispatch: CaptureDispatch, modifier: Modifier = Modifier) {
    val haptics = LocalCaptureHaptics.current
    val steps = TeleOpticalZoom.steps
    val mm = state.teleZoomMm.coerceIn(TeleOpticalZoom.MIN_MM, TeleOpticalZoom.MAX_MM)
    val index = steps.indexOf(mm)
    val latestIndex by rememberUpdatedState(index)
    var dragging by remember { mutableStateOf(false) }
    var gestureIndex by remember { androidx.compose.runtime.mutableIntStateOf(index) }
    var fractionalOffset by remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    val labels = steps.map { it.toString() }
    val majors = steps.indices.filter { steps[it] in TeleOpticalZoom.presets }.toSet()
    val density = androidx.compose.ui.platform.LocalDensity.current
    val stepPx = with(density) { 5.dp.toPx() }
    val sliderSpacingPx = with(density) { 12.dp.toPx() }
    val verticalScrubEnabled = com.rawr.camera.settings.model.RedesignControlSettings.verticalSwipeQuickScrub
    val horizontalSliderEnabled = com.rawr.camera.settings.model.RedesignControlSettings.horizontalSwipeQuickSlider
    var verticalCurrent by remember { androidx.compose.runtime.mutableIntStateOf(index) }
    var verticalResidual by remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    fun select(i: Int) {
        steps.getOrNull(i)?.let { dispatch(SetTeleZoomMm(it)) }
    }
    fun buildBarSpec(): SliderBarSpec = SliderBarSpec(
        tag = COMPACT_TELE_ZOOM,
        title = "TELE",
        labels = labels.map { "${it}mm" },
        autoLabel = "${TeleOpticalZoom.MIN_MM}mm",
        onAuto = {
            dispatch(SetTeleZoomMm(TeleOpticalZoom.MIN_MM))
            SliderBar.index = 0
        },
        onSelect = { i -> select(i) },
        majors = majors,
        spacingDp = 12f
    )
    fun openBar() {
        // Rawr 17U fork: the TELE sheet (WB strip style) instead of the slider bar.
        TeleZoomSheetState.open = !TeleZoomSheetState.open
        if (TeleZoomSheetState.open) {
            // One sheet above the exposure row at a time.
            SliderBar.close()
            LookSheetState.open = false
            if (state.whiteBalancePanelOpen) dispatch(com.rawr.camera.architecture.ToggleWhiteBalancePanel)
        }
    }
    val valueText = TeleOpticalZoom.label(mm)
    CompactParamShell(
        icon = Icons.Outlined.Tune,
        title = "TELE",
        valueText = valueText,
        locked = mm != TeleOpticalZoom.MIN_MM || TeleZoomSheetState.open || TeleZoomSheetState.alwaysOnNow,
        testTag = COMPACT_TELE_ZOOM,
        semanticsDescription = "Tele optical zoom $valueText. Tap for the zoom sheet, scrub to adjust, " +
            "double tap for ${TeleOpticalZoom.MIN_MM} mm.",
        scaleLabels = labels,
        scaleIndex = if (dragging) gestureIndex else index,
        fractionalOffset = fractionalOffset,
        modifier = modifier
            .onGloballyPositioned { TeleZoomSheetState.cellBounds = it.boundsInRoot() }
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = {
                        if (!dragging) {
                            haptics.selection()
                            openBar()
                        }
                    },
                    onDoubleTap = {
                        if (!dragging) {
                            haptics.selection()
                            dispatch(SetTeleZoomMm(TeleOpticalZoom.MIN_MM))
                        }
                    }
                )
            }
            .controlDirectionalScrub(
                state.orientation,
                stepPx,
                sliderSpacingPx,
                verticalEnabled = verticalScrubEnabled,
                horizontalEnabled = horizontalSliderEnabled,
                onVerticalStart = {
                    dragging = true
                    verticalCurrent = latestIndex
                    gestureIndex = verticalCurrent
                    verticalResidual = 0f
                    fractionalOffset = 0f
                    ScrubReadout.activeTag = COMPACT_TELE_ZOOM
                },
                onVerticalDrag = { _, dy ->
                    verticalResidual += -dy
                    val moved = (verticalResidual / stepPx).toInt()
                    fractionalOffset = verticalResidual / stepPx
                    if (moved == 0) return@controlDirectionalScrub
                    verticalResidual -= moved * stepPx
                    fractionalOffset = verticalResidual / stepPx
                    val next = (verticalCurrent + moved).coerceIn(0, steps.lastIndex)
                    if (next == verticalCurrent) {
                        verticalResidual = 0f
                        fractionalOffset = 0f
                        return@controlDirectionalScrub
                    }
                    val crossedPreset = (minOf(verticalCurrent, next) + 1..maxOf(verticalCurrent, next)).any { it in majors }
                    verticalCurrent = next
                    gestureIndex = next
                    select(next)
                    if (crossedPreset) haptics.detent()
                },
                onVerticalEnd = {
                    dragging = false
                    verticalResidual = 0f
                    fractionalOffset = 0f
                    if (ScrubReadout.activeTag == COMPACT_TELE_ZOOM) ScrubReadout.activeTag = null
                },
                onHorizontalStart = {
                    dragging = true
                    if (ScrubReadout.activeTag == COMPACT_TELE_ZOOM) ScrubReadout.activeTag = null
                    haptics.selection()
                    SliderBar.openForQuickSwipe(buildBarSpec(), latestIndex)
                },
                onHorizontalDrag = { _, dx ->
                    SliderBar.scrubQuickSwipe(dx, sliderSpacingPx) { major ->
                        if (major) haptics.detent() else haptics.sliderTick()
                    }
                },
                onHorizontalEnd = {
                    dragging = false
                    SliderBar.endQuickSwipe()
                }
            )
    )
}

/** Rawr 17U fork: the TELE sheet above the exposure row, open or not (one sheet there at a time, like LookSheetState). */
internal object TeleZoomSheetState {
    var open by androidx.compose.runtime.mutableStateOf(false)

    /** The control's look (Settings > Viewfinder & controls > Tele Zoom Control). */
    var style by androidx.compose.runtime.mutableStateOf(com.rawr.camera.model.TeleZoomStyle.BAR)

    /** The TELE cell in root coordinates: a tap there while the WB strip (modal, with its scrim) is open opens this. */
    var cellBounds: androidx.compose.ui.geometry.Rect? = null

    /** Settings > Viewfinder & controls > Tele Zoom Always On: the control stays up while the tele is selected. */
    var alwaysOn by androidx.compose.runtime.mutableStateOf(false)

    /** The lens modes popup is open (it sits where the bar does). */
    var lensPopupOpen by androidx.compose.runtime.mutableStateOf(false)

    /**
     * Rawr 17U fork: Always On as it applies now. Held sideways with the bottom layout kept, an edge style is drawn as
     * the tape under the picture (shownStyle), which would cover it for good: there the tape only opens from the TELE
     * cell, as the other values' tapes.
     */
    val alwaysOnNow: Boolean get() = alwaysOn && !(PanelPlace.keptLandscape && !style.aboveRow)

    /** The bar above the exposure row: opened, or always on while no other slider sits there. */
    val barShown: Boolean get() = (open || (alwaysOnNow && SliderBar.spec == null)) && !lensPopupOpen

    /** The edge control (Wheel / Dial / Rocker): opened, or always on. */
    val edgeShown: Boolean get() = open || alwaysOn

    /**
     * Rawr 17U fork: the style drawn now. Held sideways with the bottom layout kept (PanelPlace.keptLandscape) an edge
     * control would sit along the top of the picture, its scale running the wrong way: the TELE cell's tape under the
     * picture takes its place, as the other values' tapes.
     */
    val shownStyle: com.rawr.camera.model.TeleZoomStyle
        get() = if (PanelPlace.keptLandscape && !style.aboveRow) com.rawr.camera.model.TeleZoomStyle.TAPE else style
}

/**
 * Rawr 17U fork: the tele's optical zoom in the white balance strip's style (WhiteBalanceSheet): a row of chips
 * (✕ and the 75 / 85 / 90 / 100 mm presets) and a FOCAL tape (FocalRail). The Tape style keeps only the FOCAL tape
 * (the TELE cell closes it).
 */
@Composable
internal fun TeleZoomSheet(
    state: CaptureUiState,
    dispatch: CaptureDispatch,
    modifier: Modifier = Modifier
) {
    val mm = state.teleZoomMm.coerceIn(TeleOpticalZoom.MIN_MM, TeleOpticalZoom.MAX_MM)
    val dismissible = !TeleZoomSheetState.alwaysOnNow
    val sheetShape = if (PanelPlace.sideways) {
        RoundedCornerShape(20.dp)
    } else {
        RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 0.dp, bottomEnd = 0.dp)
    }
    Surface(
        modifier = modifier.then(
            if (dismissible) Modifier.swipeDownToDismiss { TeleZoomSheetState.open = false }
            else Modifier
        ),
        shape = sheetShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = .96f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 4.dp,
        shadowElevation = 6.dp
    ) {
        Column(
            Modifier
                .pointerInput(Unit) { detectTapGestures(onTap = {}) } // taps inside never reach the viewfinder
                .testTag("tele_zoom_sheet")
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (TeleZoomSheetState.shownStyle != com.rawr.camera.model.TeleZoomStyle.TAPE) {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TeleOpticalZoom.presets.sorted().forEach { preset ->
                        val active = mm == preset
                        FilterChip(
                            selected = active,
                            onClick = { dispatch(SetTeleZoomMm(preset)) },
                            label = {
                                Text(
                                    "${preset}mm",
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1
                                )
                            },
                            leadingIcon = if (active) {
                                {
                                    Icon(
                                        Icons.Rounded.Check,
                                        contentDescription = null,
                                        modifier = Modifier.size(FilterChipDefaults.IconSize)
                                    )
                                }
                            } else null,
                            shape = CircleShape,
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                selectedContainerColor = CaptureColors.Accent.copy(alpha = .20f),
                                selectedLabelColor = CaptureColors.AccentSoft,
                                selectedLeadingIconColor = CaptureColors.AccentSoft
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = active,
                                borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .5f),
                                selectedBorderColor = CaptureColors.Accent.copy(alpha = .55f)
                            ),
                            modifier = Modifier.testTag("tele_sheet_$preset")
                        )
                    }
                    if (dismissible) {
                        Spacer(Modifier.weight(1f))
                        IconButton(
                            onClick = { TeleZoomSheetState.open = false },
                            modifier = Modifier.size(36.dp).testTag("tele_sheet_close")
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close", modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
            FocalRail(
                mm = mm,
                onSelect = { dispatch(SetTeleZoomMm(it)) },
                modifier = Modifier.fillMaxWidth().height(CaptureDimens.ExposureControlHeight)
            )
        }
    }
}

/**
 * Rawr 17U fork: the FOCAL tape, at the WB rails' height and with their ticks. A scale from 75 to 100 mm (a tick per
 * mm, long and numbered every 5 mm) slides under a fixed red mark in the middle: it follows the finger smoothly (drag
 * left for more zoom, like a lens ring) and settles on the nearest mm when you let go. The focal length and zoom sit
 * above the mark. A tap left or right of the mark steps 1 mm. Detents every 5 mm.
 */
@Composable
private fun FocalRail(mm: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val haptics = LocalCaptureHaptics.current
    val latestMm by rememberUpdatedState(mm)
    val latestOnSelect by rememberUpdatedState(onSelect)
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    // The scale position under the mark, in mm (fractional while dragging or settling).
    val pos = remember { androidx.compose.animation.core.Animatable(mm.toFloat()) }
    var dragging by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(mm) { if (!dragging && !pos.isRunning) pos.snapTo(mm.toFloat()) }
    val measurer = rememberTextMeasurer()
    val accent = CaptureColors.Accent
    val numberStyle = TextStyle(color = Color.White.copy(alpha = .5f), fontSize = 8.sp, fontFamily = CaptureMono)
    val valueStyle = TextStyle(color = Color.White.copy(alpha = .98f), fontSize = 10.sp, fontFamily = CaptureMono,
        fontWeight = FontWeight.SemiBold)
    val shape = RoundedCornerShape(CaptureDimens.ExposureCornerRadius)
    val min = TeleOpticalZoom.MIN_MM.toFloat()
    val max = TeleOpticalZoom.MAX_MM.toFloat()
    // 75 to 100 mm spans about 60 % of the rail: a short swipe goes end to end.
    fun spacing(width: Float) = width * .6f / (max - min)
    fun select(v: Int) {
        if (v != latestMm) {
            latestOnSelect(v)
            if (v % 5 == 0) haptics.detent()
        }
    }
    Box(
        modifier
            .clip(shape)
            .captureControlSurface(shape = shape, textureStrength = .9f)
            .testTag("tele_sheet_focal")
            .pointerInput(Unit) {
                detectTapGestures(onTap = { at ->
                    val step = if (at.x > size.width / 2f) 1 else -1
                    val next = (latestMm + step).coerceIn(TeleOpticalZoom.MIN_MM, TeleOpticalZoom.MAX_MM)
                    select(next)
                    scope.launch { pos.animateTo(next.toFloat()) }
                })
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = {
                        dragging = true
                        scope.launch { pos.stop(); pos.snapTo(latestMm.toFloat()) }
                    },
                    onDragEnd = {
                        dragging = false
                        val settle = pos.value.roundToInt().coerceIn(TeleOpticalZoom.MIN_MM, TeleOpticalZoom.MAX_MM)
                        select(settle)
                        scope.launch { pos.animateTo(settle.toFloat(), androidx.compose.animation.core.spring(stiffness = 700f)) }
                    },
                    onDragCancel = { dragging = false },
                    onHorizontalDrag = { change, amount ->
                        change.consume()
                        val next = (pos.value - amount / spacing(size.width.toFloat())).coerceIn(min, max)
                        scope.launch { pos.snapTo(next) }
                        select(next.roundToInt())
                    }
                )
            }
            .semantics { contentDescription = "Tele focal length, $mm millimetres. Drag the scale to adjust." }
    ) {
        Canvas(Modifier.matchParentSize()) {
            val cx = size.width / 2f
            val stepPx = spacing(size.width)
            val tickY = size.height * .58f
            val shown = pos.value
            for (v in TeleOpticalZoom.MIN_MM..TeleOpticalZoom.MAX_MM) {
                val x = cx + (v - shown) * stepPx
                if (x < -4f || x > size.width + 4f) continue
                val major = v % 5 == 0
                val h = (if (major) CaptureDimens.ExposureMajorTickHeight else CaptureDimens.ExposureMinorTickHeight).toPx()
                drawRoundRect(
                    color = Color.White.copy(alpha = if (major) .72f else .38f),
                    topLeft = Offset(x - .45.dp.toPx(), tickY - h / 2f),
                    size = Size(.9.dp.toPx(), h),
                    cornerRadius = CornerRadius(.45.dp.toPx())
                )
                if (major && kotlin.math.abs(x - cx) > 10.dp.toPx()) {
                    val n = measurer.measure("$v", numberStyle)
                    drawText(n, topLeft = Offset(x - n.size.width / 2f, tickY + h / 2f + 1.dp.toPx()))
                }
            }
            val markerH = 16.dp.toPx()
            drawRoundRect(accent, topLeft = Offset(cx - 1.dp.toPx(), tickY - markerH / 2f), size = Size(2.dp.toPx(), markerH),
                cornerRadius = CornerRadius(1.dp.toPx()))
            val shownMm = shown.roundToInt()
            val value = measurer.measure("${TeleOpticalZoom.label(shownMm)} · ${TeleOpticalZoom.zoomLabel(shownMm)}", valueStyle)
            drawText(value, topLeft = Offset(cx - value.size.width / 2f, 1.dp.toPx()))
        }
    }
}
