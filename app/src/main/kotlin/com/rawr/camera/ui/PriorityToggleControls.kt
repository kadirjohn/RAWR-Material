package com.rawr.camera.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rawr.camera.architecture.CaptureDispatch
import com.rawr.camera.architecture.TogglePriority
import com.rawr.camera.model.CaptureMode
import com.rawr.camera.model.CaptureUiState
import com.rawr.camera.model.ExposureMode
import com.rawr.camera.model.ExposureParameter
import com.rawr.camera.model.PriorityTogglePresets
import com.rawr.camera.model.PriorityToggleStyle

/** Rawr 17U fork: the S/I priority switch's settings (Settings > Photo > Capture > S/I Toggle), for the capture UI. */
internal object PriorityToggleState {
    var style by mutableStateOf(PriorityToggleStyle.OFF)
    var isoValue by mutableStateOf(PriorityTogglePresets.DEFAULT_ISO)
    var shutterNs by mutableStateOf(PriorityTogglePresets.DEFAULT_SHUTTER_NS)
}

/** The switch can run here: Photo mode and both priority modes available on this lens. */
internal fun CaptureUiState.priorityToggleAvailable(): Boolean =
    captureMode == CaptureMode.Photo &&
        // Not while the camera opens (the placeholder lists every mode): the switch would show, then go.
        capabilities.shutter.initialCandidateId != "pending" &&
        ExposureMode.ShutterPriority in capabilities.supportedExposureModes &&
        ExposureMode.IsoPriority in capabilities.supportedExposureModes

/** Top bar: "S 1/250" or "I 100" ("S⇄I" when Auto). Tap switches S <-> I, long press goes back to Auto. */
@Composable
internal fun PriorityToggleTopBarButton(state: CaptureUiState, dispatch: CaptureDispatch) {
    val haptics = LocalCaptureHaptics.current
    val mode = state.exposureControl.mode
    val active = mode == ExposureMode.ShutterPriority || mode == ExposureMode.IsoPriority
    val (letter, value) = when (mode) {
        ExposureMode.ShutterPriority -> "S" to PriorityTogglePresets.shutterLabel(PriorityToggleState.shutterNs)
        ExposureMode.IsoPriority -> "I" to PriorityTogglePresets.isoLabel(PriorityToggleState.isoValue)
        else -> "S⇄I" to "AUTO"
    }
    val label = if (active) "$letter $value" else "S⇄I"
    TopBarTonalPill(
        label = label,
        active = active,
        enabled = true,
        orientation = state.orientation,
        testTag = CaptureTestTags.TOPBAR_PRIORITY_TOGGLE,
        description = "Priority switch, now $letter $value. Tap to switch between shutter and ISO " +
            "priority, long press for Auto.",
        onLongClickLabel = "Return to Auto exposure",
        onLongClick = {
            haptics.longPress()
            dispatch(TogglePriority(toAuto = true))
        },
        onClick = {
            haptics.selection()
            dispatch(TogglePriority())
        }
    )
}

/**
 * Exposure cell: an "S" (shutter cell, in S) or "I" (ISO cell, in I) tab standing on the cell's top-left edge, or "S⇄I" on the
 * shutter cell in Auto or Manual. Tap switches to the other side (from Auto or Manual: to S); the rest of the cell keeps its
 * own gestures (tap: slider, double tap: auto, long press: lock).
 */
@Composable
internal fun PriorityToggleBadge(
    parameter: ExposureParameter,
    state: CaptureUiState,
    dispatch: CaptureDispatch,
    modifier: Modifier = Modifier
) {
    if (PriorityToggleState.style != PriorityToggleStyle.EXPOSURE_CELL || !state.priorityToggleAvailable()) return
    val mode = state.exposureControl.mode
    val letter = when {
        parameter == ExposureParameter.Shutter && mode == ExposureMode.ShutterPriority -> "S"
        parameter == ExposureParameter.Iso && mode == ExposureMode.IsoPriority -> "I"
        parameter == ExposureParameter.Shutter && (mode == ExposureMode.Auto || mode == ExposureMode.Manual) -> "S⇄I"
        else -> return
    }
    val haptics = LocalCaptureHaptics.current
    val colorScheme = MaterialTheme.colorScheme
    val active = letter.length == 1
    Box(
        modifier
            .offset(x = 4.dp, y = (-18).dp)
            .defaultMinSize(minWidth = 26.dp, minHeight = 26.dp)
            .combinedClickableTap {
                haptics.selection()
                dispatch(TogglePriority())
            }
            .testTag(CaptureTestTags.PRIORITY_TOGGLE_BADGE)
            .semantics {
                contentDescription = when (letter) {
                    "S" -> "Shutter priority. Tap for ISO priority."
                    "I" -> "ISO priority. Tap for shutter priority."
                    else -> "Tap for shutter priority."
                }
            },
        contentAlignment = Alignment.BottomStart
    ) {
        val badgeShape = RoundedCornerShape(7.dp)
        Box(
            Modifier
                .background(if (active) colorScheme.primaryContainer else colorScheme.surfaceContainerHighest, badgeShape)
                .border(1.dp, colorScheme.outlineVariant, badgeShape)
                .padding(horizontal = 5.dp, vertical = 1.dp)
                .uprightInLandscape(state.orientation)
        ) {
            Text(
                letter,
                color = if (active) colorScheme.onPrimaryContainer else colorScheme.primary,
                fontFamily = CaptureMono,
                fontSize = if (active) 11.sp else 9.sp,
                lineHeight = 12.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
private fun Modifier.combinedClickableTap(onTap: () -> Unit): Modifier = combinedClickable(onClick = onTap)
