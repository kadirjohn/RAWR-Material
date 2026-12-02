package com.rawr.camera.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rawr.camera.architecture.CaptureDispatch
import com.rawr.camera.architecture.LockWhiteBalance
import com.rawr.camera.architecture.SetWhiteBalanceMode
import com.rawr.camera.architecture.SetWhiteBalanceTempTint
import com.rawr.camera.architecture.ToggleWhiteBalancePanel
import com.rawr.camera.architecture.ToggleWhiteBalancePick
import com.rawr.camera.model.CaptureUiState
import com.rawr.camera.model.WhiteBalanceMode
import kotlin.math.roundToInt

/**
 * Native Material 3 white-balance bottom sheet opened from the viewfinder top bar (and matching
 * [LookSheetPanel] / [FilmSheetPanel]): drag handle + swipe-down dismiss, header actions (Pick,
 * Sensor CCT, Close), Material 3 mode filter chips, and full-width Temp / Tint sliders.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WhiteBalanceSheet(
    state: CaptureUiState,
    dispatch: CaptureDispatch,
    modifier: Modifier = Modifier
) {
    val haptics = LocalCaptureHaptics.current
    val manualSupported = state.capabilities.manualWhiteBalanceSupported
    val presets = WhiteBalanceMode.entries.filter {
        it != WhiteBalanceMode.Auto && it != WhiteBalanceMode.ManualTempTint &&
            it in state.capabilities.supportedWhiteBalanceModes
    }.sortedBy(WhiteBalanceMode::awbValue)
    val modes = listOf(WhiteBalanceMode.Auto) +
        (if (manualSupported) listOf(WhiteBalanceMode.ManualTempTint) else emptyList()) + presets
    val sensorK = sensorWhiteBalanceK(LocalAuxSensors.current?.collectAsStateWithLifecycle()?.value?.cctK)
        ?.takeIf { manualSupported }
    val inManual = state.whiteBalanceMode == WhiteBalanceMode.ManualTempTint
    val liveTelemetry = if (!inManual) rememberLiveTelemetry(state) else null
    val effectiveTemp = liveTelemetry?.whiteBalanceTemperatureK ?: state.whiteBalanceTemperatureK
    val effectiveTint = liveTelemetry?.whiteBalanceTint ?: state.whiteBalanceTint

    LookModalBottomSheet(
        onDismiss = { dispatch(ToggleWhiteBalancePanel) },
        modifier = modifier.testTag(CaptureTestTags.WB_PANEL),
        containerAlpha = .96f
    ) { dismissAnimated ->
        LookPanelHeader(
            title = if (!inManual) "White balance · ${effectiveTemp}K" else "White balance",
            closeLabel = "Close White balance",
            closeTag = "wb_sheet_close",
            onClose = dismissAnimated
        ) {
            if (manualSupported) {
                LookSheetHeaderButton(
                    label = if (state.whiteBalancePickArmed) "Pick · Tap" else "Pick",
                    tag = CaptureTestTags.whiteBalance("Pick"),
                    onClick = { dispatch(ToggleWhiteBalancePick) }
                )
            }
            if (sensorK != null) {
                LookSheetHeaderButton(
                    label = "${sensorK}K",
                    tag = CaptureTestTags.WB_SENSOR,
                    onClick = { dispatch(LockWhiteBalance(sensorK, 0)) }
                )
            }
        }
        LookPanelChipTabs(
            tabs = modes.map { it.name },
            selectedTab = state.whiteBalanceMode.name,
            tagFor = { CaptureTestTags.whiteBalance(it) },
            labelFor = { name -> WhiteBalanceMode.valueOf(name).shortLabel },
            onSelect = { name ->
                val mode = WhiteBalanceMode.valueOf(name)
                if (mode == WhiteBalanceMode.ManualTempTint) {
                    dispatch(SetWhiteBalanceTempTint(effectiveTemp, effectiveTint))
                } else {
                    dispatch(SetWhiteBalanceMode(mode))
                }
            }
        )
        if (manualSupported) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                LookSheetSliderRow(
                    label = "Temperature",
                    valueLabel = "${effectiveTemp}K",
                    value = effectiveTemp.toFloat(),
                    valueRange = WhiteBalanceMode.TEMP_MIN_K.toFloat()..WhiteBalanceMode.TEMP_MAX_K.toFloat(),
                    steps = 0,
                    modified = inManual,
                    tag = "wb_temp_slider",
                    onValueChange = { raw ->
                        val snapped = ((raw / 25f).roundToInt() * 25)
                            .coerceIn(WhiteBalanceMode.TEMP_MIN_K, WhiteBalanceMode.TEMP_MAX_K)
                        if (snapped != effectiveTemp || !inManual) {
                            if (snapped != effectiveTemp && snapped % 500 == 0) haptics.detent()
                            dispatch(SetWhiteBalanceTempTint(snapped, effectiveTint))
                        }
                    },
                    onReset = {
                        dispatch(SetWhiteBalanceTempTint(5500, effectiveTint))
                    }
                )
                LookSheetSliderRow(
                    label = "Tint",
                    valueLabel = formatTint(effectiveTint),
                    value = effectiveTint.toFloat(),
                    valueRange = WhiteBalanceMode.TINT_MIN.toFloat()..WhiteBalanceMode.TINT_MAX.toFloat(),
                    steps = 0,
                    modified = inManual && effectiveTint != 0,
                    tag = "wb_tint_slider",
                    onValueChange = { raw ->
                        val snapped = raw.roundToInt()
                            .coerceIn(WhiteBalanceMode.TINT_MIN, WhiteBalanceMode.TINT_MAX)
                        if (snapped != effectiveTint || !inManual) {
                            if (snapped != effectiveTint && snapped % 5 == 0) haptics.detent()
                            dispatch(SetWhiteBalanceTempTint(effectiveTemp, snapped))
                        }
                    },
                    onReset = {
                        dispatch(SetWhiteBalanceTempTint(effectiveTemp, 0))
                    }
                )
            }
        }
    }
}
