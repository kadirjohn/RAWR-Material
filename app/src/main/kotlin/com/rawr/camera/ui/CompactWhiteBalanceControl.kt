package com.rawr.camera.ui

import androidx.compose.foundation.gestures.detectTapGestures
import com.rawr.camera.ui.icons.Icons
import com.rawr.camera.ui.icons.outlined.Thermostat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.rawr.camera.architecture.CaptureDispatch
import com.rawr.camera.architecture.CaptureTransitions
import com.rawr.camera.architecture.LockWhiteBalance
import com.rawr.camera.architecture.SetWhiteBalanceMode
import com.rawr.camera.architecture.SetWhiteBalanceTempTint
import com.rawr.camera.model.CaptureUiState
import com.rawr.camera.model.WhiteBalanceMode

@Composable
internal fun CompactWbButton(state: CaptureUiState, dispatch: CaptureDispatch, modifier: Modifier = Modifier) {
    val haptics = LocalCaptureHaptics.current
    val manualSupported = state.capabilities.manualWhiteBalanceSupported
    val locked = CaptureTransitions.isWhiteBalanceLocked(state)
    val autoWb = state.whiteBalanceMode != WhiteBalanceMode.ManualTempTint
    val liveTelemetry = if (autoWb) rememberLiveTelemetry(state) else null
    val effectiveTemp = liveTelemetry?.whiteBalanceTemperatureK ?: state.whiteBalanceTemperatureK
    val effectiveTint = liveTelemetry?.whiteBalanceTint ?: state.whiteBalanceTint
    // Tap callbacks below run inside pointerInput blocks keyed only on
    // capability flags, so plain vals would go stale across mode changes.
    // Always read the fresh value through these holders.
    val latestLocked by rememberUpdatedState(locked)
    val latestTemp by rememberUpdatedState(effectiveTemp)
    val latestTint by rememberUpdatedState(effectiveTint)
    val tempText = "${effectiveTemp}K"
    val tintText = if (effectiveTint >= 0) "+$effectiveTint" else "$effectiveTint"
    val valueText = "$tempText $tintText"
    val stepPxTint = with(LocalDensity.current) { 8.dp.toPx() }
    val sliderSpacingPx = with(LocalDensity.current) { 14.dp.toPx() }
    val verticalScrubEnabled = com.rawr.camera.settings.model.RedesignControlSettings.verticalSwipeQuickScrub
    val horizontalSliderEnabled = com.rawr.camera.settings.model.RedesignControlSettings.horizontalSwipeQuickSlider
    var dragging by remember { mutableStateOf(false) }
    var gestureTemp by remember { mutableIntStateOf(effectiveTemp) }
    var gestureTint by remember { mutableIntStateOf(effectiveTint) }
    var accumulatedTintPx by remember { mutableFloatStateOf(0f) }
    var lastTintBucket by remember { mutableIntStateOf(latestTint / 5) }
    var lastTapMs by remember { mutableStateOf(0L) }
    val doubleTapMs = LocalViewConfiguration.current.doubleTapTimeoutMillis

    fun enterManualIfNeeded() {
        if (!manualSupported || latestLocked) return
        haptics.selection()
        dispatch(LockWhiteBalance(latestTemp, latestTint))
    }

    // Single tap / horizontal swipe: horizontal slider bar of temperatures (100 K steps); AUTO returns to auto WB.
    val barTemps = remember {
        (WhiteBalanceMode.TEMP_MIN_K..WhiteBalanceMode.TEMP_MAX_K step 100).toList()
    }
    val barLabels = remember(barTemps) { barTemps.map { "${it}K" } }
    val tintLabels = remember { (WhiteBalanceMode.TINT_MIN..WhiteBalanceMode.TINT_MAX).map { formatTint(it) } }
    val barIndex = barTemps.indexOfFirst { it >= effectiveTemp }.let { if (it < 0) barTemps.lastIndex else it }
    val latestBarIndex by rememberUpdatedState(barIndex)
    androidx.compose.runtime.SideEffect { SliderBar.sync(CaptureTestTags.COMPACT_WB, barIndex) }
    fun buildBarSpec(): SliderBarSpec = SliderBarSpec(
        tag = CaptureTestTags.COMPACT_WB,
        title = "WB",
        labels = barLabels,
        autoLabel = "AUTO",
        onAuto = {
            dispatch(SetWhiteBalanceMode(WhiteBalanceMode.Auto))
            SliderBar.close()
        },
        onSelect = { i ->
            val temp = barTemps[i]
            if (!latestLocked) dispatch(LockWhiteBalance(temp, latestTint))
            else dispatch(SetWhiteBalanceTempTint(temp, latestTint))
        }
    )
    fun openBar() {
        SliderBar.toggle(buildBarSpec(), latestBarIndex)
    }

    CompactParamShell(
        icon = Icons.Outlined.Thermostat,
        title = "WB",
        valueText = valueText,
        locked = locked,
        scaleLabels = tintLabels,
        scaleIndex = (if (dragging) gestureTint else effectiveTint) - WhiteBalanceMode.TINT_MIN,
        fractionalOffset = accumulatedTintPx / stepPxTint,
        testTag = CaptureTestTags.COMPACT_WB,
        semanticsDescription =
            "White balance, $tempText tint $tintText, ${if (locked) "locked" else "auto"}. " +
                "Scrub horizontally for temperature slider, vertically for tint wheel. " +
                "Long press to lock, double tap for auto.",
        modifier = modifier
            .pointerInput(manualSupported, CapturePalette.tapSliderBar, doubleTapMs) {
                fun resetToAuto() {
                    if (latestLocked) {
                        haptics.selection()
                        dispatch(SetWhiteBalanceMode(WhiteBalanceMode.Auto))
                    }
                }
                detectTapGestures(
                    onTap = {
                        if (!dragging && manualSupported && CapturePalette.tapSliderBar) {
                            val now = android.os.SystemClock.uptimeMillis()
                            if (now - lastTapMs < doubleTapMs) {
                                lastTapMs = 0L
                                resetToAuto()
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
                        if (!dragging) resetToAuto()
                    },
                    onLongPress = {
                        if (!dragging && manualSupported && !latestLocked) {
                            haptics.longPress()
                            dispatch(LockWhiteBalance(latestTemp, latestTint))
                        } else if (!dragging) {
                            haptics.longPress()
                        }
                    }
                )
            }
            .then(
                if (manualSupported) {
                    Modifier.controlDirectionalScrub(
                        stepPxTint,
                        sliderSpacingPx,
                        verticalEnabled = verticalScrubEnabled,
                        horizontalEnabled = horizontalSliderEnabled,
                        onVerticalStart = {
                            dragging = true
                            gestureTemp = latestTemp
                            gestureTint = latestTint
                            accumulatedTintPx = 0f
                            lastTintBucket = Math.floorDiv(gestureTint, 5)
                            enterManualIfNeeded()
                            ScrubReadout.activeTag = CaptureTestTags.COMPACT_WB
                        },
                        onVerticalDrag = { _, dy ->
                            accumulatedTintPx += -dy
                            var tintSteps = (accumulatedTintPx / stepPxTint).toInt()
                            while (tintSteps != 0) {
                                val direction = if (tintSteps > 0) 1 else -1
                                val next = (gestureTint + direction)
                                    .coerceIn(WhiteBalanceMode.TINT_MIN, WhiteBalanceMode.TINT_MAX)
                                if (next == gestureTint) break
                                gestureTint = next
                                dispatch(SetWhiteBalanceTempTint(gestureTemp, next))
                                val bucket = Math.floorDiv(next, 5)
                                if (bucket != lastTintBucket) {
                                    lastTintBucket = bucket
                                    haptics.detent()
                                }
                                accumulatedTintPx -= direction * stepPxTint
                                tintSteps -= direction
                            }
                        },
                        onVerticalEnd = {
                            dragging = false
                            accumulatedTintPx = 0f
                            if (ScrubReadout.activeTag == CaptureTestTags.COMPACT_WB) ScrubReadout.activeTag = null
                        },
                        onHorizontalStart = {
                            dragging = true
                            if (ScrubReadout.activeTag == CaptureTestTags.COMPACT_WB) ScrubReadout.activeTag = null
                            haptics.selection()
                            SliderBar.openForQuickSwipe(buildBarSpec(), latestBarIndex)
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
