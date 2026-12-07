package com.rawr.camera.ui

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.rawr.camera.architecture.CaptureDispatch
import com.rawr.camera.architecture.SetFocusMode
import com.rawr.camera.architecture.SetManualFocus
import com.rawr.camera.model.CaptureUiState
import com.rawr.camera.model.ExposureFormat
import com.rawr.camera.model.FocusLadder
import com.rawr.camera.model.FocusMode
import com.rawr.camera.model.FocusScrubPosition
import com.rawr.camera.model.focusDistanceLabel
import com.rawr.camera.ui.icons.Icons
import com.rawr.camera.ui.icons.outlined.CenterFocusStrong

/**
 * Compact focus scrub, same gesture grammar as SS/ISO: drag enters MF from
 * the exact live lens position and scrubs the [FocusLadder] continuously
 * (right/up = farther),
 * long-press locks AF (AF-L), double-tap returns to continuous AF.
 */
@Composable
internal fun CompactFocusButton(state: CaptureUiState, dispatch: CaptureDispatch, modifier: Modifier = Modifier) {
    val haptics = LocalCaptureHaptics.current
    val capability = state.capabilities.manualFocus
    val ladder = FocusLadder.forCapability(capability)
    val mode = state.focus.mode
    val latestMode by rememberUpdatedState(mode)
    val liveAppliedDiopters = if (mode == FocusMode.Mf) null else rememberLiveTelemetry(state).appliedFocusDiopters
    // Seed: the requested value once in MF, otherwise the live lens position so
    // grabbing the control never jumps focus.
    val seedDiopters =
        if (mode == FocusMode.Mf || ladder == null) {
            ladder?.dioptersOf(state.focus.mfNormalized) ?: 0f
        } else {
            liveAppliedDiopters?.takeIf { it.isFinite() } ?: ladder.dioptersOf(state.focus.mfNormalized)
        }
    val latestSeedDiopters by rememberUpdatedState(seedDiopters)
    val title = when (mode) {
        FocusMode.Af -> "AF"
        FocusMode.AfLock -> "AF-L"
        FocusMode.Mf -> "MF"
    }
    val valueText = if (mode == FocusMode.Mf) {
        state.focusDistanceLabel()
    } else {
        state.copy(focus = state.focus.copy(appliedFocusDiopters = liveAppliedDiopters)).focusDistanceLabel()
    }
    val locked = mode != FocusMode.Af

    var dragging by remember { mutableStateOf(false) }
    var position by remember { mutableStateOf(FocusScrubPosition(0f)) }
    var lastTapMs by remember { mutableStateOf(0L) }
    val doubleTapMs = androidx.compose.ui.platform.LocalViewConfiguration.current.doubleTapTimeoutMillis

    // Single tap: horizontal slider bar across the focus range (near → far); AUTO returns to continuous AF.
    val barSteps = 60
    val barLabels = remember(ladder) {
        if (ladder == null) emptyList()
        else (0 until barSteps).map { ExposureFormat.formatFocusDistance(ladder.dioptersOf(it / (barSteps - 1f))) }
    }
    val barIndex = (state.focus.mfNormalized * (barSteps - 1)).let { kotlin.math.round(it).toInt() }.coerceIn(0, barSteps - 1)
    // Rawr 17U fork: in AF the tape's mark follows the distance the autofocus is at (instead of staying on MF position).
    val shownIndex = if (mode == FocusMode.Mf || ladder == null) barIndex
        else (ladder.normalizedOf(seedDiopters) * (barSteps - 1)).let { kotlin.math.round(it).toInt() }.coerceIn(0, barSteps - 1)
    val readoutPosition = if (dragging && ladder != null) ladder.normalizedOf(position.diopters) * (barSteps - 1) else shownIndex.toFloat()
    val readoutIndex = kotlin.math.round(readoutPosition).toInt()
    val density = LocalDensity.current
    val sliderSpacingPx = with(density) { 14.dp.toPx() }
    val verticalScrubEnabled = com.rawr.camera.settings.model.RedesignControlSettings.verticalSwipeQuickScrub
    val horizontalSliderEnabled = com.rawr.camera.settings.model.RedesignControlSettings.horizontalSwipeQuickSlider
    androidx.compose.runtime.SideEffect { SliderBar.sync(CaptureTestTags.COMPACT_FOCUS, shownIndex) }
    fun buildBarSpec(): SliderBarSpec? {
        val l = ladder ?: return null
        return SliderBarSpec(
            tag = CaptureTestTags.COMPACT_FOCUS,
            title = "FOCUS",
            labels = barLabels,
            autoLabel = "AF",
            onAuto = {
                dispatch(SetFocusMode(FocusMode.Af))
                SliderBar.close()
            },
            onSelect = { i -> dispatch(SetManualFocus(l.normalizedOf(l.dioptersOf(i / (barSteps - 1f))))) }
        )
    }
    fun currentBarSeedIndex(): Int {
        val l = ladder ?: return 0
        return if (latestMode == FocusMode.Mf) barIndex
        else (l.normalizedOf(latestSeedDiopters) * (barSteps - 1)).let { kotlin.math.round(it).toInt() }.coerceIn(0, barSteps - 1)
    }
    fun openBar() {
        val spec = buildBarSpec() ?: return
        SliderBar.toggle(spec, currentBarSeedIndex())
    }

    CompactParamShell(
        icon = Icons.Outlined.CenterFocusStrong,
        title = title,
        valueText = valueText,
        locked = locked,
        scaleLabels = barLabels,
        scaleIndex = readoutIndex,
        fractionalOffset = readoutPosition - readoutIndex,
        testTag = CaptureTestTags.COMPACT_FOCUS,
        semanticsDescription = "Focus $title $valueText. " +
            if (ladder != null) {
                "Scrub horizontally or vertically for manual focus, right or up is farther. " +
                    "Long press to lock autofocus, double tap for continuous autofocus."
            } else {
                "Manual focus unavailable. Double tap for continuous autofocus."
            },
        modifier = modifier
            .then(if (ladder == null) Modifier.graphicsLayer(alpha = .45f) else Modifier)
            .pointerInput(state.capabilities.tapAfSupported, CapturePalette.tapSliderBar, doubleTapMs) {
                fun resetToAf() {
                    if (latestMode != FocusMode.Af) {
                        haptics.selection()
                        dispatch(SetFocusMode(FocusMode.Af))
                    }
                }
                detectTapGestures(
                    onTap = {
                        if (!dragging && ladder != null && CapturePalette.tapSliderBar) {
                            val now = android.os.SystemClock.uptimeMillis()
                            if (now - lastTapMs < doubleTapMs) {
                                lastTapMs = 0L
                                resetToAf()
                                SliderBar.close()
                            } else {
                                lastTapMs = now
                                haptics.selection()
                                openBar()
                            }
                        }
                    },
                    // Omit onDoubleTap when tapSliderBar is on so onTap fires immediately on release without waiting 300ms.
                    onDoubleTap = if (CapturePalette.tapSliderBar) null else { _ ->
                        if (!dragging) resetToAf()
                    },
                    onLongPress = {
                        if (dragging) return@detectTapGestures
                        if (latestMode == FocusMode.Af && state.capabilities.tapAfSupported) {
                            dispatch(SetFocusMode(FocusMode.AfLock))
                        }
                    }
                )
            }
            .then(
                if (ladder != null) {
                    Modifier.controlDirectionalScrub(
                        state.orientation,
                        ladder,
                        sliderSpacingPx,
                        verticalEnabled = verticalScrubEnabled,
                        horizontalEnabled = horizontalSliderEnabled,
                        onVerticalStart = {
                            dragging = true
                            position = ladder.start(latestSeedDiopters)
                            if (latestMode != FocusMode.Mf) {
                                haptics.selection()
                                dispatch(SetManualFocus(ladder.normalizedOf(position.diopters)))
                            }
                            ScrubReadout.activeTag = CaptureTestTags.COMPACT_FOCUS
                        },
                        onVerticalDrag = { change, dy ->
                            val dragDp = with(density) { (-dy).toDp().value }
                            val dtMs = (change.uptimeMillis - change.previousUptimeMillis).coerceAtLeast(1L)
                            val speedup = FocusLadder.speedup(kotlin.math.abs(dragDp) / dtMs)
                            val (next, landed) = ladder.scrub(position, dragDp * speedup)
                            if (next.diopters != position.diopters) {
                                dispatch(SetManualFocus(ladder.normalizedOf(next.diopters)))
                            }
                            val tickFrom = kotlin.math.floor(ladder.travelDpOf(position.diopters) / FocusLadder.TICK_DP)
                            val tickTo = kotlin.math.floor(ladder.travelDpOf(next.diopters) / FocusLadder.TICK_DP)
                            if (landed) haptics.detent() else if (tickFrom != tickTo) haptics.sliderTick()
                            position = next
                        },
                        onVerticalEnd = {
                            dragging = false
                            if (ScrubReadout.activeTag == CaptureTestTags.COMPACT_FOCUS) ScrubReadout.activeTag = null
                        },
                        onHorizontalStart = {
                            val spec = buildBarSpec() ?: return@controlDirectionalScrub
                            dragging = true
                            if (ScrubReadout.activeTag == CaptureTestTags.COMPACT_FOCUS) ScrubReadout.activeTag = null
                            haptics.selection()
                            SliderBar.openForQuickSwipe(spec, currentBarSeedIndex())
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
                } else {
                    Modifier
                }
            )
    )
}
