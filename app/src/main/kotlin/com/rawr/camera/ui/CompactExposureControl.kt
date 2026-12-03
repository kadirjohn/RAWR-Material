package com.rawr.camera.ui

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.size
import com.rawr.camera.ui.icons.Icons
import com.rawr.camera.ui.icons.outlined.Exposure
import com.rawr.camera.ui.icons.outlined.Iso
import com.rawr.camera.ui.icons.outlined.ShutterSpeed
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.rawr.camera.architecture.CaptureDispatch
import com.rawr.camera.architecture.CaptureTransitions
import com.rawr.camera.architecture.ScrubRenderExposure
import com.rawr.camera.architecture.SetExposureCandidate
import com.rawr.camera.architecture.SetExposureMode
import com.rawr.camera.model.CaptureMode
import com.rawr.camera.model.CaptureUiState
import com.rawr.camera.model.ExposureMode
import com.rawr.camera.model.ExposureParameter
import com.rawr.camera.model.TonemapControlContract
import com.rawr.camera.model.capabilityFor
import com.rawr.camera.model.labelsAround
import com.rawr.camera.model.requestedCandidateIdFor
import com.rawr.camera.model.requestedCandidateIndexFor
import com.rawr.camera.model.zeroEvCandidateId

@Composable
internal fun CompactExposureButton(
    parameter: ExposureParameter,
    state: CaptureUiState,
    dispatch: CaptureDispatch,
    modifier: Modifier = Modifier
) {
    if (parameter == ExposureParameter.Ev && CaptureTransitions.evAdjustsRenderExposure(state)) {
        CompactRenderExposureButton(state, dispatch, modifier)
        return
    }
    val capability = state.capabilities.capabilityFor(parameter)
    val requestedId = state.requestedCandidateIdFor(parameter)
    val index = state.requestedCandidateIndexFor(parameter)
    val latestRequestedId by rememberUpdatedState(requestedId)
    val latestMode by rememberUpdatedState(state.exposureControl.mode)
    val haptics = LocalCaptureHaptics.current
    val isEv = parameter == ExposureParameter.Ev
    val isManualMeter = isEv && state.exposureControl.mode == ExposureMode.Manual
    val locked = CaptureTransitions.isParameterLocked(state, parameter)
    val latestLocked by rememberUpdatedState(locked)
    val zeroEvId = if (isEv) capability.zeroEvCandidateId() else null
    val zeroEvIndex = if (isEv && zeroEvId != null) capability.indexOf(zeroEvId).takeIf { it >= 0 } else null
    val supportedModes = state.capabilities.supportedExposureModes
    val latestSupportedModes by rememberUpdatedState(supportedModes)
    // An auto axis with no reachable lock mode (no priority, no Manual) is a
    // read-only readout: scrubbing it could never reach the camera.
    val interactive = !isManualMeter &&
        (isEv || locked || CaptureTransitions.lockModeFor(parameter, state.exposureControl.mode, supportedModes) != null)
    // Live backend readout for this axis. While the axis is auto, the button
    // mirrors it (same source as ExposureMonitor, so the two can never drift
    // apart); the requested value is only shown once locked.
    val liveTelemetry = if ((!locked && !isEv) || isManualMeter) rememberLiveTelemetry(state) else null
    val applied = if (liveTelemetry != null) {
        when (parameter) {
            ExposureParameter.Shutter -> liveTelemetry.exposureApplied.shutter
            ExposureParameter.Iso -> liveTelemetry.exposureApplied.iso
            ExposureParameter.Ev -> liveTelemetry.exposureApplied.evOrMeter
        }
    } else null
    val showApplied = !locked && !isEv
    val seedId =
        if (locked || isEv) {
            requestedId
        } else {
            applied?.sourceCandidateId?.takeIf { capability.candidate(it) != null } ?: requestedId
        }
    val seedIndex = capability.indexOf(seedId).takeIf { it >= 0 } ?: index
    val latestSeedIndex by rememberUpdatedState(seedIndex)
    val requestedLabels = capability.labelsAround(requestedId)
    // In Video the shutter control always speaks in shutter angles, even
    // while unlocked (Auto): show the nearest preset to the live exposure.
    // The ExposureMonitor keeps the exact 1/N telemetry; this button is the
    // control, so it follows the control convention (degrees).
    val isVideoShutter =
        parameter == ExposureParameter.Shutter && state.captureMode == CaptureMode.Video
    val appliedAngleLabel =
        if (isVideoShutter) {
            applied?.sourceCandidateId?.let { capability.candidate(it)?.displayLabel }
        } else {
            null
        }
    val valueText = when {
        isManualMeter -> applied?.displayLabel ?: "—"
        showApplied && isVideoShutter -> appliedAngleLabel ?: requestedLabels.current
        showApplied -> applied?.displayLabel ?: requestedLabels.current
        else -> requestedLabels.current
    }.let { if (isVideoShutter) com.rawr.camera.model.ExposureFormat.videoShutterLabel(it, state.videoFps) else it }

    var rawTrackOffsetPx by remember(parameter) { mutableFloatStateOf(0f) }
    var dragging by remember(parameter) { mutableStateOf(false) }
    var gestureIndex by remember(parameter) { mutableIntStateOf(index) }
    var lastTapMs by remember(parameter) { mutableStateOf(0L) }
    val doubleTapMs = androidx.compose.ui.platform.LocalViewConfiguration.current.doubleTapTimeoutMillis

    val icon = when (parameter) {
        ExposureParameter.Shutter -> Icons.Outlined.ShutterSpeed
        ExposureParameter.Iso -> Icons.Outlined.Iso
        // EV keeps the Exposure glyph (labels + values disambiguate it from ISO).
        ExposureParameter.Ev -> Icons.Outlined.Exposure
    }
    val testTag = when (parameter) {
        ExposureParameter.Shutter -> CaptureTestTags.COMPACT_SS
        ExposureParameter.Iso -> CaptureTestTags.COMPACT_ISO
        ExposureParameter.Ev -> CaptureTestTags.COMPACT_EV
    }
    val title = when (parameter) {
        ExposureParameter.Shutter -> "SS"
        ExposureParameter.Iso -> "ISO"
        ExposureParameter.Ev -> "EV"
    }

    fun ensureLocked() {
        if (isEv || isManualMeter) return
        CaptureTransitions.lockModeFor(parameter, latestMode, latestSupportedModes)?.let {
            haptics.selection()
            dispatch(SetExposureMode(it))
        }
    }

    // Single tap (Settings › Control Style): a horizontal slider bar with this axis's values above the row.
    // For magnetic scales (Photo Shutter / ISO), surface classic conventional 1/3-stop speeds on the
    // slider bar with major tick labels on full stops / 1/50 / 1/60 instead of intermediate 1/24-EV numbers like 1/47.
    val magnetic = capability.magneticSnapAnchorIds.isNotEmpty()
    val allLabels = remember(capability, isVideoShutter, state.videoFps, com.rawr.camera.settings.model.VideoShutterDisplaySettings.showAngle) {
        capability.candidates.map {
            if (isVideoShutter) com.rawr.camera.model.ExposureFormat.videoShutterLabel(it.displayLabel, state.videoFps)
            else it.displayLabel
        }
    }
    val sliderCandidates = remember(capability, isVideoShutter) {
        if (magnetic && !isVideoShutter) {
            capability.candidates.filterIndexed { i, c ->
                c.id in capability.magneticSnapAnchorIds || i == 0 || i == capability.candidates.lastIndex
            }.ifEmpty { capability.candidates }
        } else {
            capability.candidates
        }
    }
    // Rawr 17U fork: the video shutter's angles read as speeds unless Shutter as an angle is on.
    val sliderLabels = remember(sliderCandidates, isVideoShutter, state.videoFps, com.rawr.camera.settings.model.VideoShutterDisplaySettings.showAngle) {
        sliderCandidates.map {
            if (isVideoShutter) com.rawr.camera.model.ExposureFormat.videoShutterLabel(it.displayLabel, state.videoFps)
            else it.displayLabel
        }
    }
    // Rawr 17U fork: the tap handler can outlive this composition; the bar opens with the labels shown now.
    val latestSliderLabels by rememberUpdatedState(sliderLabels)
    val sliderMajors = remember(sliderCandidates, capability.fullStopAnchorIds) {
        if (capability.fullStopAnchorIds.isEmpty()) null
        else sliderCandidates.indices.filterTo(mutableSetOf()) { sliderCandidates[it].id in capability.fullStopAnchorIds }
            .ifEmpty { null }
    }
    val sliderSeedIndex = remember(sliderCandidates, seedId, capability.candidates, seedIndex) {
        val exact = sliderCandidates.indexOfFirst { it.id == seedId }
        if (exact >= 0) exact
        else {
            val origPositions = capability.candidates.indices.associateBy { capability.candidates[it].id }
            sliderCandidates.indices.minByOrNull { idx ->
                kotlin.math.abs((origPositions[sliderCandidates[idx].id] ?: seedIndex) - seedIndex)
            } ?: 0
        }
    }
    val fineStepPx = with(androidx.compose.ui.platform.LocalDensity.current) {
        CaptureDimens.ExposureDetentSpacing.toPx() / if (magnetic) 8f else 1f
    }
    val magneticReleasePx = if (magnetic) fineStepPx * 2.25f else fineStepPx
    val sliderSpacingDp = if (isVideoShutter) 40f else if (magnetic) 22f else 14f
    val sliderSpacingPx = with(androidx.compose.ui.platform.LocalDensity.current) { sliderSpacingDp.dp.toPx() }
    val latestSliderSeedIndex by rememberUpdatedState(sliderSeedIndex)
    val verticalScrubEnabled = com.rawr.camera.settings.model.RedesignControlSettings.verticalSwipeQuickScrub
    val horizontalSliderEnabled = com.rawr.camera.settings.model.RedesignControlSettings.horizontalSwipeQuickSlider
    fun buildBarSpec(): SliderBarSpec {
        var lockedForBar = false
        return SliderBarSpec(
            tag = testTag,
            title = title,
            labels = latestSliderLabels,
            autoLabel = if (isEv) "0.0" else "AUTO",
            onAuto = if (isEv) {
                zeroEvId?.let { id ->
                    fun() {
                        dispatch(SetExposureCandidate(parameter, id))
                        if (zeroEvIndex != null) SliderBar.index = zeroEvIndex
                    }
                }
            } else {
                fun() {
                    CaptureTransitions.unlockModeFor(parameter, latestMode, latestSupportedModes)?.let {
                        dispatch(SetExposureMode(it))
                    }
                    SliderBar.close()
                }
            },
            onSelect = { i ->
                // Lock on the first pick, and again whenever the axis was returned to auto meanwhile:
                // a pick must never be applied to an axis the camera still owns.
                if (!lockedForBar || !latestLocked) {
                    ensureLocked()
                    lockedForBar = true
                }
                sliderCandidates.getOrNull(i)?.let { dispatch(SetExposureCandidate(parameter, it.id)) }
            },
            majors = sliderMajors,
            spacingDp = sliderSpacingDp
        )
    }
    fun openBar() {
        SliderBar.toggle(buildBarSpec(), latestSliderSeedIndex)
    }
    androidx.compose.runtime.SideEffect {
        val open = SliderBar.spec
        if (open?.tag == testTag && open.labels != sliderLabels) SliderBar.close() else SliderBar.sync(testTag, sliderSeedIndex)
    }

    CompactParamShell(
        icon = icon,
        title = title,
        valueText = valueText,
        // EV is always the user's axis outside Manual; mark it (red + dot) only when it is off 0.0.
        locked = (if (isEv) zeroEvId != null && requestedId != zeroEvId else locked) && !isManualMeter,
        testTag = testTag,
        semanticsDescription = compactExposureDescription(title, valueText, locked, isManualMeter),
        scaleLabels = allLabels,
        scaleIndex = if (dragging) gestureIndex else seedIndex,
        fractionalOffset = rawTrackOffsetPx / if (capability.candidates.getOrNull(gestureIndex)?.id in capability.magneticSnapAnchorIds) {
            magneticReleasePx
        } else fineStepPx,
        modifier = modifier
            .then(
                if (isEv && zeroEvId != null && zeroEvIndex != null && !isManualMeter) {
                    Modifier.pointerInput(capability, zeroEvId, CapturePalette.tapSliderBar, doubleTapMs) {
                        fun resetZeroEv() {
                            haptics.selection()
                            gestureIndex = zeroEvIndex
                            rawTrackOffsetPx = 0f
                            if (latestRequestedId != zeroEvId) {
                                dispatch(SetExposureCandidate(parameter, zeroEvId))
                            }
                        }
                        detectTapGestures(
                            onTap = {
                                if (!dragging && CapturePalette.tapSliderBar) {
                                    val now = android.os.SystemClock.uptimeMillis()
                                    if (now - lastTapMs < doubleTapMs) {
                                        lastTapMs = 0L
                                        resetZeroEv()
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
                                if (!dragging) resetZeroEv()
                            },
                            onLongPress = {
                                // EV has no auto/manual mode distinction: long-press
                                // is a haptic confirm only, never a mode change.
                                if (!dragging) haptics.longPress()
                            }
                        )
                    }
                } else if (!isEv && interactive) {
                    Modifier.pointerInput(parameter, capability.candidates.size, CapturePalette.tapSliderBar, doubleTapMs) {
                        fun unlockToAuto() {
                            CaptureTransitions.unlockModeFor(parameter, latestMode, latestSupportedModes)?.let {
                                haptics.selection()
                                dispatch(SetExposureMode(it))
                            }
                        }
                        detectTapGestures(
                            onTap = {
                                if (!dragging && CapturePalette.tapSliderBar) {
                                    val now = android.os.SystemClock.uptimeMillis()
                                    if (now - lastTapMs < doubleTapMs) {
                                        lastTapMs = 0L
                                        unlockToAuto()
                                        SliderBar.close()
                                    } else {
                                        lastTapMs = now
                                        haptics.selection()
                                        openBar()
                                    }
                                }
                            },
                            onDoubleTap = if (CapturePalette.tapSliderBar) null else { _ ->
                                if (!dragging) unlockToAuto()
                            },
                            onLongPress = {
                                if (!dragging) {
                                    CaptureTransitions.lockModeFor(parameter, latestMode, latestSupportedModes)?.let {
                                        haptics.longPress()
                                        dispatch(SetExposureMode(it))
                                    } ?: haptics.longPress()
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
                    Modifier.controlDirectionalScrub(
                        state.orientation,
                        parameter,
                        capability,
                        fineStepPx,
                        sliderSpacingPx,
                        verticalEnabled = verticalScrubEnabled,
                        horizontalEnabled = horizontalSliderEnabled,
                        onVerticalStart = {
                            dragging = true
                            gestureIndex = latestSeedIndex
                            rawTrackOffsetPx = 0f
                            ensureLocked()
                            ScrubReadout.activeTag = testTag
                        },
                        onVerticalDrag = { _, dy ->
                            val result = detentScrub(
                                index = gestureIndex,
                                trackOffsetPx = rawTrackOffsetPx,
                                deltaPx = -dy,
                                lastIndex = capability.candidates.lastIndex,
                                fineStepPx = fineStepPx,
                                magneticReleasePx = magneticReleasePx,
                                magnetic = magnetic,
                                isAnchor = { capability.candidates[it].id in capability.magneticSnapAnchorIds }
                            ) { next, detent ->
                                dispatch(SetExposureCandidate(parameter, capability.candidates[next].id))
                                if (detent) haptics.detent()
                            }
                            gestureIndex = result.index
                            rawTrackOffsetPx = result.trackOffsetPx
                        },
                        onVerticalEnd = {
                            dragging = false
                            rawTrackOffsetPx = 0f
                            if (ScrubReadout.activeTag == testTag) ScrubReadout.activeTag = null
                        },
                        onHorizontalStart = {
                            dragging = true
                            if (ScrubReadout.activeTag == testTag) ScrubReadout.activeTag = null
                            haptics.selection()
                            SliderBar.openForQuickSwipe(buildBarSpec(), latestSliderSeedIndex)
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

/**
 * Full-Manual EV button: SS and ISO are both fixed, so the camera EV axis is a
 * read-only meter. The same button (icon and title unchanged) instead scrubs
 * the active profile's render exposure in 0.1 EV steps. Double-tap resets to
 * +0.0; long-press is haptic-only, like camera EV.
 */
@Composable
private fun CompactRenderExposureButton(
    state: CaptureUiState,
    dispatch: CaptureDispatch,
    modifier: Modifier = Modifier
) {
    val haptics = LocalCaptureHaptics.current
    val tenths = state.renderExposureTenths
    val latestTenths by rememberUpdatedState(tenths)
    var dragging by remember { mutableStateOf(false) }
    val valueText = renderExposureLabel(tenths)
    val minTenths = TonemapControlContract.EXPOSURE_MIN_TENTHS
    val maxTenths = TonemapControlContract.EXPOSURE_MAX_TENTHS
    val renderLabels = remember { (minTenths..maxTenths).map { renderExposureLabel(it) } }
    val renderMajors = remember(renderLabels) { renderLabels.indices.filter { (minTenths + it) % 5 == 0 }.toSet() }
    val renderIndex = (tenths - minTenths).coerceIn(0, renderLabels.lastIndex)
    val latestRenderIndex by rememberUpdatedState(renderIndex)
    val stepPx = with(androidx.compose.ui.platform.LocalDensity.current) {
        CaptureDimens.ExposureDetentSpacing.toPx() / 3f
    }
    val sliderSpacingPx = with(androidx.compose.ui.platform.LocalDensity.current) { 14.dp.toPx() }
    val verticalScrubEnabled = com.rawr.camera.settings.model.RedesignControlSettings.verticalSwipeQuickScrub
    val horizontalSliderEnabled = com.rawr.camera.settings.model.RedesignControlSettings.horizontalSwipeQuickSlider
    var verticalGestureTenths by remember { mutableIntStateOf(tenths) }
    var verticalResidual by remember { mutableFloatStateOf(0f) }
    fun buildRenderSpec(): SliderBarSpec = SliderBarSpec(
        tag = CaptureTestTags.COMPACT_EV,
        title = "EV",
        labels = renderLabels,
        autoLabel = "0.0",
        onAuto = {
            if (latestTenths != 0) dispatch(ScrubRenderExposure(-latestTenths))
            SliderBar.index = (0 - minTenths).coerceIn(0, renderLabels.lastIndex)
        },
        onSelect = { idx ->
            val target = (minTenths + idx).coerceIn(minTenths, maxTenths)
            val delta = target - latestTenths
            if (delta != 0) dispatch(ScrubRenderExposure(delta))
        },
        majors = renderMajors,
        spacingDp = 14f
    )
    CompactParamShell(
        icon = Icons.Outlined.Exposure,
        title = "EV",
        valueText = valueText,
        locked = tenths != 0,
        testTag = CaptureTestTags.COMPACT_EV,
        scaleLabels = renderLabels,
        scaleIndex = if (dragging) (verticalGestureTenths - minTenths).coerceIn(0, renderLabels.lastIndex) else renderIndex,
        fractionalOffset = if (stepPx > 0f) verticalResidual / stepPx else 0f,
        semanticsDescription = "EV render exposure $valueText. Scrub horizontally or vertically to adjust. " +
            "Double tap to reset to zero.",
        modifier = modifier
            .pointerInput(Unit) {
                detectTapGestures(
                    onDoubleTap = {
                        if (!dragging && latestTenths != 0) {
                            haptics.selection()
                            dispatch(ScrubRenderExposure(-latestTenths))
                        }
                    },
                    onLongPress = { if (!dragging) haptics.longPress() }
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
                    verticalGestureTenths = latestTenths
                    verticalResidual = 0f
                    ScrubReadout.activeTag = CaptureTestTags.COMPACT_EV
                },
                onVerticalDrag = { _, dy ->
                    verticalResidual += -dy
                    val steps = (verticalResidual / stepPx).toInt()
                    if (steps == 0) return@controlDirectionalScrub
                    verticalResidual -= steps * stepPx
                    val next = (verticalGestureTenths + steps).coerceIn(minTenths, maxTenths)
                    if (next == verticalGestureTenths) {
                        verticalResidual = 0f
                        return@controlDirectionalScrub
                    }
                    val crossedHalfStop = (minOf(verticalGestureTenths, next) + 1..maxOf(verticalGestureTenths, next)).any { it % 5 == 0 }
                    dispatch(ScrubRenderExposure(next - verticalGestureTenths))
                    verticalGestureTenths = next
                    if (crossedHalfStop) haptics.detent()
                },
                onVerticalEnd = {
                    dragging = false
                    verticalResidual = 0f
                    if (ScrubReadout.activeTag == CaptureTestTags.COMPACT_EV) ScrubReadout.activeTag = null
                },
                onHorizontalStart = {
                    dragging = true
                    if (ScrubReadout.activeTag == CaptureTestTags.COMPACT_EV) ScrubReadout.activeTag = null
                    haptics.selection()
                    SliderBar.openForQuickSwipe(buildRenderSpec(), latestRenderIndex)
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

internal fun renderExposureLabel(tenths: Int): String {
    val sign = if (tenths < 0) "-" else "+"
    val abs = kotlin.math.abs(tenths)
    return "$sign${abs / 10}.${abs % 10}"
}

private fun compactExposureDescription(
    title: String,
    value: String,
    locked: Boolean,
    isMeter: Boolean
): String {
    // Primary axis is horizontal (activity stays portrait-locked); vertical
    // drag mirrors it (up = increase) for edge columns with no outward room.
    val axis = "horizontally or vertically"
    return when {
        isMeter -> "$title meter $value. Read-only in manual mode."
        title == "EV" -> "$title $value, ${if (locked) "active" else "auto"}. Scrub $axis to adjust. Double tap to reset to zero."
        else -> "$title $value, ${if (locked) "locked" else "auto"}. Scrub $axis to adjust and lock. Long press to lock, double tap for auto."
    }
}
