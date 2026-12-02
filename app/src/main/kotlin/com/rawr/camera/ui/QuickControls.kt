package com.rawr.camera.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.rawr.camera.architecture.CaptureDispatch
import com.rawr.camera.architecture.SetExposureMode
import com.rawr.camera.model.CaptureUiState
import com.rawr.camera.model.ExposureMode

/**
 * Classic (V1) viewfinder-bottom controls.
 *
 * The regular tonemap sliders belong to the capture strip / Settings Tone
 * group, so this row only carries the exposure-mode selector; the freed half
 * keeps the AMSI group the same size as the compact layout.
 */
@Composable
internal fun QuickControlsRow(state: CaptureUiState, dispatch: CaptureDispatch) {
    Row(
        Modifier.fillMaxWidth().height(CaptureDimens.QuickRowHeight),
        horizontalArrangement = Arrangement.spacedBy(CaptureDimens.ControlGap)
    ) {
        ExposureModeSelector(
            selected = state.exposureControl.mode,
            supported = state.capabilities.supportedExposureModes,
            onSelect = { dispatch(SetExposureMode(it)) },
            modifier = Modifier.weight(1f).fillMaxHeight()
        )
        Spacer(Modifier.weight(1f))
    }
}

@Composable
private fun ExposureModeSelector(
    selected: ExposureMode,
    supported: Set<ExposureMode>,
    onSelect: (ExposureMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = LocalCaptureHaptics.current
    CaptureSegmentedCapsuleTrack(modifier = modifier.testTag(CaptureTestTags.EXPOSURE_MODE_BAR)) {
        ExposureMode.entries.forEach { mode ->
            val enabled = mode in supported
            val active = mode == selected
            CaptureSegmentedCapsuleCell(
                selected = active,
                enabled = enabled,
                contentDesc = "Exposure mode ${mode.name}",
                modifier = Modifier.weight(1f).testTag(CaptureTestTags.exposureMode(mode.name)),
                onClick = {
                    haptics.selection()
                    onSelect(mode)
                }
            ) { textColor ->
                Text(
                    text = mode.shortLabel,
                    color = textColor,
                    fontFamily = CaptureMono,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
                    fontSize = 10.sp
                )
            }
        }
    }
}
