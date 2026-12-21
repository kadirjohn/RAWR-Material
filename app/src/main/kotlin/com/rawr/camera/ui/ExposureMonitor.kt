package com.rawr.camera.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
        val boostColor = if (boostActive) colorScheme.onSurface else colorScheme.onSurfaceVariant.copy(alpha = .58f)
        val twoRows = LocalMonitorTwoRows.current
        val short = LocalMonitorShort.current
        BoxWithConstraints(
            Modifier
                .fillMaxWidth()
                .testTag(CaptureTestTags.EXPOSURE_MONITOR)
                .background(colorScheme.surfaceContainerLow)
                .height(if (twoRows) CaptureDimens.MonitorHeight * 2 - 4.dp else CaptureDimens.MonitorHeight),
            contentAlignment = Alignment.Center
        ) {
            val narrow = maxWidth < 395.dp
            if (twoRows) {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        Modifier.fillMaxWidth().height(CaptureDimens.MonitorHeight - 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MonitorMetric("WB", wbValue, compactTight = true)
                        MonitorMetric("SS", state.exposureApplied.shutter?.displayLabel ?: "—", compactTight = true)
                        MonitorMetric("ISO", state.exposureApplied.iso?.displayLabel ?: "—", compactTight = true)
                    }
                    Row(
                        Modifier.fillMaxWidth().height(CaptureDimens.MonitorHeight - 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MonitorMetric(meterLabel, state.exposureApplied.evOrMeter?.displayLabel ?: "—", compactTight = true)
                        MonitorMetric("FOC", focusValue, compactTight = true)
                        MonitorMetric("FPS", fpsValue, compactTight = true)
                        MonitorMetric("BST", boostValue, valueColor = boostColor, compactTight = true)
                    }
                }
            } else {
                // Balanced slot weights sized for each metric's widest value ("7050K +50", "1/8000", "12800", "29.97/29.97")
                // so nothing clips at 360dp–412dp widths and changing digits never shift neighboring labels.
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = if (narrow) 4.dp else 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(if (narrow) 2.dp else 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!short) {
                        MonitorMetric("WB", wbValue, modifier = Modifier.weight(17.5f), compactTight = narrow)
                        MonitorMetric("SS", state.exposureApplied.shutter?.displayLabel ?: "—", modifier = Modifier.weight(10.5f), compactTight = narrow)
                        MonitorMetric("ISO", state.exposureApplied.iso?.displayLabel ?: "—", modifier = Modifier.weight(10f), compactTight = narrow)
                        MonitorMetric(meterLabel, state.exposureApplied.evOrMeter?.displayLabel ?: "—", modifier = Modifier.weight(11.5f), compactTight = narrow)
                        MonitorMetric("FOC", focusValue, modifier = Modifier.weight(13.5f), compactTight = narrow)
                    } else {
                        Spacer(Modifier.weight(10f))
                    }
                    MonitorMetric("FPS", fpsValue, modifier = Modifier.weight(19f), compactTight = narrow)
                    MonitorMetric("BST", boostValue, valueColor = boostColor, modifier = Modifier.weight(10.5f), compactTight = narrow)
                    if (short) Spacer(Modifier.weight(10f))
                }
            }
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
    reserve: String? = null,
    compactTight: Boolean = false
) {
    val colorScheme = androidx.compose.material3.MaterialTheme.colorScheme
    val resolvedValueColor = if (valueColor == Color.Unspecified) {
        colorScheme.onSurface.copy(alpha = .86f)
    } else {
        valueColor
    }
    val compact = LocalMonitorTwoRows.current || compactTight
    val tight = TextStyle(
        platformStyle = PlatformTextStyle(includeFontPadding = false),
        fontFeatureSettings = "tnum"
    )
    val valueText: @Composable (String, Color, Modifier) -> Unit = { text, color, textModifier ->
        Text(
            text = " $text",
            modifier = textModifier,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip,
            color = color,
            fontSize = if (compact) 8.2.sp else 9.5.sp,
            lineHeight = if (compact) 9.5.sp else 11.sp,
            letterSpacing = if (compact) (-0.15).sp else 0.sp,
            fontWeight = FontWeight.Medium,
            style = tight
        )
    }
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        MonitorLabel(label, compactTight = compact)
        if (reserve == null) {
            valueText(value, resolvedValueColor, Modifier)
        } else {
            Box(contentAlignment = Alignment.CenterStart) {
                valueText(reserve, Color.Transparent, Modifier.clearAndSetSemantics {})
                valueText(value, resolvedValueColor, Modifier)
            }
        }
    }
}

@Composable
internal fun MonitorLabel(label: String, compactTight: Boolean = false) {
    val colorScheme = androidx.compose.material3.MaterialTheme.colorScheme
    val compact = LocalMonitorTwoRows.current || compactTight
    Text(
        label,
        color = colorScheme.onSurfaceVariant.copy(alpha = .78f),
        fontSize = if (compact) 7.sp else 8.sp,
        lineHeight = if (compact) 8.5.sp else 9.5.sp,
        letterSpacing = if (compact) 0.1.sp else .3.sp,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        softWrap = false,
        style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false))
    )
}
