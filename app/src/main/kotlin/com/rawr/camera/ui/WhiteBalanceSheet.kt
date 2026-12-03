package com.rawr.camera.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rawr.camera.architecture.CaptureDispatch
import com.rawr.camera.architecture.LockWhiteBalance
import com.rawr.camera.architecture.SetWhiteBalanceMode
import com.rawr.camera.architecture.SetWhiteBalanceTempTint
import com.rawr.camera.architecture.ToggleWhiteBalancePanel
import com.rawr.camera.architecture.ToggleWhiteBalancePick
import com.rawr.camera.i18n.tr
import com.rawr.camera.model.CaptureUiState
import com.rawr.camera.model.WhiteBalanceMode
import kotlin.math.roundToInt

private val TempSpectrumColors = listOf(
    Color(0xFF3B82F6), // Cool tungsten blue (2000K)
    Color(0xFF7CC0FF), // Crisp sky cool
    Color(0xFFF3F4F6), // Neutral daylight (~5500K)
    Color(0xFFFCD34D), // Warm golden
    Color(0xFFF97316)  // Deep warm amber (10000K)
)

private val TintSpectrumColors = listOf(
    Color(0xFF22C55E), // Emerald green (-50)
    Color(0xFFEAE8EC), // Neutral (0)
    Color(0xFFEC4899)  // Vivid magenta (+50)
)

/**
 * Native Material 3 white-balance bottom sheet opened from the viewfinder top bar (and matching
 * [LookSheetPanel] / [FilmSheetPanel]): drag handle + swipe-down dismiss, header actions (Pick,
 * Sensor CCT, Close), Material 3 mode filter chips, and spectrum Temp / Tint sliders.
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
            val tempValueColor = when {
                !inManual -> MaterialTheme.colorScheme.onSurfaceVariant
                effectiveTemp < 4500 -> Color(0xFF7CC0FF)
                effectiveTemp > 6200 -> Color(0xFFFCD34D)
                else -> MaterialTheme.colorScheme.onSurface
            }
            val tintValueColor = when {
                !inManual || effectiveTint == 0 -> MaterialTheme.colorScheme.onSurfaceVariant
                effectiveTint < 0 -> Color(0xFF6EE7B7)
                else -> Color(0xFFF9A8D4)
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                WhiteBalanceSpectrumSliderRow(
                    label = "Temperature",
                    valueLabel = "${effectiveTemp}K",
                    valueColor = tempValueColor,
                    leftHint = "Cool",
                    rightHint = "Warm",
                    leftHintColor = Color(0xFF7CC0FF),
                    rightHintColor = Color(0xFFFCD34D),
                    value = effectiveTemp.toFloat(),
                    valueRange = WhiteBalanceMode.TEMP_MIN_K.toFloat()..WhiteBalanceMode.TEMP_MAX_K.toFloat(),
                    neutralValue = 5500f,
                    spectrumColors = TempSpectrumColors,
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
                WhiteBalanceSpectrumSliderRow(
                    label = "Tint",
                    valueLabel = formatTint(effectiveTint),
                    valueColor = tintValueColor,
                    leftHint = "Green",
                    rightHint = "Magenta",
                    leftHintColor = Color(0xFF6EE7B7),
                    rightHintColor = Color(0xFFF9A8D4),
                    value = effectiveTint.toFloat(),
                    valueRange = WhiteBalanceMode.TINT_MIN.toFloat()..WhiteBalanceMode.TINT_MAX.toFloat(),
                    neutralValue = 0f,
                    spectrumColors = TintSpectrumColors,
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WhiteBalanceSpectrumSliderRow(
    label: String,
    valueLabel: String,
    valueColor: Color,
    leftHint: String,
    rightHint: String,
    leftHintColor: Color,
    rightHintColor: Color,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    neutralValue: Float,
    spectrumColors: List<Color>,
    modified: Boolean,
    tag: String,
    onValueChange: (Float) -> Unit,
    onReset: () -> Unit
) {
    val haptics = LocalCaptureHaptics.current
    val neutralFraction = ((neutralValue - valueRange.start) / (valueRange.endInclusive - valueRange.start))
        .coerceIn(0f, 1f)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(tag)
            .pointerInput(label) {
                detectTapGestures(onDoubleTap = {
                    haptics.selection()
                    onReset()
                })
            }
            .padding(horizontal = 20.dp, vertical = 2.dp)
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 22.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                tr(label),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                valueLabel,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontFamily = CaptureMono,
                    fontFeatureSettings = "tnum"
                ),
                fontWeight = if (modified) FontWeight.SemiBold else FontWeight.Medium,
                color = valueColor
            )
        }
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange,
            thumb = {
                Box(
                    Modifier
                        .size(width = 7.dp, height = 28.dp)
                        .shadow(4.dp, CircleShape)
                        .clip(CircleShape)
                        .background(Color.White, CircleShape)
                        .border(1.5.dp, Color(0xCC121011), CircleShape)
                )
            },
            track = {
                Canvas(
                    Modifier
                        .fillMaxWidth()
                        .height(14.dp)
                ) {
                    val radius = CornerRadius(size.height / 2f, size.height / 2f)
                    drawRoundRect(
                        brush = Brush.horizontalGradient(spectrumColors),
                        cornerRadius = radius
                    )
                    // Subtle inner sheen border so the spectrum bar feels recessed into the M3 dark sheet.
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.14f),
                        cornerRadius = radius,
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.dp.toPx())
                    )
                    // Neutral reference notch (5500K daylight / 0 tint).
                    val nx = size.width * neutralFraction
                    drawLine(
                        color = Color(0x99121011),
                        start = Offset(nx, 3.dp.toPx()),
                        end = Offset(nx, size.height - 3.dp.toPx()),
                        strokeWidth = 1.5.dp.toPx(),
                        cap = androidx.compose.ui.graphics.StrokeCap.Round
                    )
                }
            },
            modifier = Modifier.fillMaxWidth()
        )
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                tr(leftHint),
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                color = leftHintColor.copy(alpha = 0.85f)
            )
            Text(
                tr(rightHint),
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                color = rightHintColor.copy(alpha = 0.85f)
            )
        }
        Spacer(Modifier.height(2.dp))
    }
}
