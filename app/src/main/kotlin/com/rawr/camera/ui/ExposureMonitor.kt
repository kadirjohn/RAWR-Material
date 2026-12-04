package com.rawr.camera.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rawr.camera.model.CaptureMonitorState
import com.rawr.camera.model.ExposureFormat
import com.rawr.camera.model.ExposureMode

/** Rawr 17U fork, regrouped capture screen: only what the value tiles do not already show (FPS, BST). */
internal val LocalMonitorShort = androidx.compose.runtime.staticCompositionLocalOf { false }

/** Rawr 17U fork, U6: in the narrow panel beside the picture the read-out takes two lines. */
internal val LocalMonitorTwoRows = androidx.compose.runtime.staticCompositionLocalOf { false }

@Composable
internal fun ExposureMonitor(state: CaptureMonitorState) {
    val meterLabel = if (state.exposureMode == ExposureMode.Manual) "METER" else "EV"
    // Same WB source as the compact strip and drawer rails
    // (live HAL estimate in auto/preset, requested sliders in manual),
    // so the three can never drift apart.
    val wbTint = state.whiteBalanceTint
    val wbValue = "${state.whiteBalanceTemperatureK}K ${if (wbTint >= 0) "+$wbTint" else "$wbTint"}"
    // Focus is always meters in the monitor (calibration flag only gates the
    // MF rail fallback); null before the first CaptureResult.
    val focusValue = state.focusDiopters?.let(ExposureFormat::formatFocusDistance) ?: "—"
    val fpsValue =
        when {
            state.rawFps != null && state.viewfinderFps != null ->
                "%.2f/%.2f".format(state.rawFps, state.viewfinderFps)
            state.rawFps != null -> "%.2f".format(state.rawFps)
            state.viewfinderFps != null -> "%.2f".format(state.viewfinderFps)
            else -> "—"
        }
    val boost = state.sensitivityBoost
    val boostValue = boost?.let { "×%.2f".format(it / 100f) } ?: "—"
    val boostActive = boost != null && boost > 100
    // Fixed slots are sized for these glyphs: the system font size must not grow them into each other.
    val density = androidx.compose.ui.platform.LocalDensity.current
    androidx.compose.runtime.CompositionLocalProvider(
        androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(density.density, fontScale = 1f)
    ) {
    val colorScheme = androidx.compose.material3.MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .testTag(CaptureTestTags.EXPOSURE_MONITOR)
            .background(colorScheme.surfaceContainerLow)
            .height(if (LocalMonitorTwoRows.current) CaptureDimens.MonitorHeight * 2 - 4.dp else CaptureDimens.MonitorHeight),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Fixed slots sized for each metric's widest value ("4870K +12", "1/8000", "12800", "29.97/29.97"...):
        // a value changing width never pushes the others, so the bar stays still.
        val short = LocalMonitorShort.current
        if (LocalMonitorTwoRows.current) {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(Modifier.fillMaxWidth().height(CaptureDimens.MonitorHeight - 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                    MonitorMetric("WB", wbValue)
                    MonitorMetric("SS", state.exposureApplied.shutter?.displayLabel ?: "—")
                    MonitorMetric("ISO", state.exposureApplied.iso?.displayLabel ?: "—")
                }
                Row(Modifier.fillMaxWidth().height(CaptureDimens.MonitorHeight - 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                    MonitorMetric(meterLabel, state.exposureApplied.evOrMeter?.displayLabel ?: "—")
                    MonitorMetric("FOC", focusValue)
                    MonitorMetric("FPS", fpsValue)
                    MonitorMetric("BST", boostValue, valueColor = if (boostActive) Color.White else Color.White.copy(alpha = .45f))
                }
            }
            return@Row
        }
        if (!short) {
            Spacer(Modifier.width(2.dp))
            MonitorMetric("WB", wbValue, modifier = Modifier.weight(12f))
            MonitorMetric("SS", state.exposureApplied.shutter?.displayLabel ?: "—", modifier = Modifier.weight(8.5f))
            MonitorMetric("ISO", state.exposureApplied.iso?.displayLabel ?: "—", modifier = Modifier.weight(8.5f))
            MonitorMetric(meterLabel, state.exposureApplied.evOrMeter?.displayLabel ?: "—", modifier = Modifier.weight(9f))
            MonitorMetric("FOC", focusValue, modifier = Modifier.weight(8.5f))
        } else {
            Spacer(Modifier.weight(10f))
        }
        MonitorMetric("FPS", fpsValue, modifier = Modifier.weight(14f))
        MonitorMetric(
            "BST",
            boostValue,
            valueColor = if (boostActive) Color.White else Color.White.copy(alpha = .45f),
            modifier = Modifier.weight(8f)
        )
        if (short) Spacer(Modifier.weight(10f)) else Spacer(Modifier.width(2.dp))
    }
    }
}

@Composable
internal fun MonitorMetric(
    label: String,
    value: String,
    valueColor: Color = Color.Unspecified,
    modifier: Modifier = Modifier,
    /**
     * Redesign: the widest value this metric can show. Its width is kept even when a narrower value is shown, so a
     * word value switching mid-recording (GYRO / OIS) doesn't shift the centred line. `tnum` only steadies digits;
     * `padEnd` can't do it for letters in a proportional font.
     */
    reserve: String? = null
) {
    val colorScheme = androidx.compose.material3.MaterialTheme.colorScheme
    val resolvedValueColor = if (valueColor == Color.Unspecified) {
        colorScheme.onSurface.copy(alpha = .86f)
    } else {
        valueColor
    }
    val compact = LocalMonitorTwoRows.current
    val tight = TextStyle(
        platformStyle = PlatformTextStyle(includeFontPadding = false),
        fontFeatureSettings = "tnum"
    )
    val valueText: @Composable (String, Color, Modifier) -> Unit = { text, color, textModifier ->
        Text(
            " $text",
            modifier = textModifier,
            maxLines = 1,
            softWrap = false,
            color = color,
            fontSize = if (compact) 9.sp else 10.sp,
            lineHeight = if (compact) 10.sp else 11.sp,
            fontWeight = FontWeight.Medium,
            style = tight
        )
    }
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        MonitorLabel(label)
        if (reserve == null) {
            valueText(value, resolvedValueColor, Modifier)
        } else {
            androidx.compose.foundation.layout.Box(contentAlignment = Alignment.CenterStart) {
                valueText(reserve, Color.Transparent, Modifier.clearAndSetSemantics {})
                valueText(value, resolvedValueColor, Modifier)
            }
        }
    }
}

@Composable
internal fun MonitorLabel(label: String) {
    val colorScheme = androidx.compose.material3.MaterialTheme.colorScheme
    val compact = LocalMonitorTwoRows.current
    Text(
        label,
        color = colorScheme.onSurfaceVariant.copy(alpha = .78f),
        fontSize = if (compact) 7.5.sp else 8.5.sp,
        lineHeight = if (compact) 8.5.sp else 9.5.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = .3.sp,
        style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false))
    )
}
