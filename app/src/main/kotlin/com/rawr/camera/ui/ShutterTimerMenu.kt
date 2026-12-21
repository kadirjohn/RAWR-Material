package com.rawr.camera.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.rawr.camera.architecture.CaptureDispatch
import com.rawr.camera.architecture.SetCaptureSelfTimer
import com.rawr.camera.i18n.tr
import com.rawr.camera.model.AutoTriggerSetting
import com.rawr.camera.model.CaptureMode
import com.rawr.camera.model.CaptureUiState
import com.rawr.camera.model.Orientation
import com.rawr.camera.settings.model.SelfTimer
import com.rawr.camera.ui.icons.Icons
import com.rawr.camera.ui.icons.rounded.Check

/**
 * Rawr 17U fork: the TIMER button's menu - the two ways the photo takes itself, side by side: the self-timer and
 * AUTO TRIGGER (capture/single/AutoTrigger.cpp). Opens like the format menu: a drop-down held upright, the app's
 * own turned panel held sideways, the tray of keys in the Dock layout.
 */
internal object AutoTriggerControl {
    /** The saved setting (AutoTriggerSetting id), kept by MainActivity. */
    var setting by mutableStateOf(0)
    /** Saves a new setting; set by MainActivity. */
    var onSet: (Int) -> Unit = {}
}

private val TimerChoices = listOf(SelfTimer.Off, SelfTimer.ThreeSeconds, SelfTimer.FiveSeconds, SelfTimer.TenSeconds)

private class MenuOption(val label: String, val selected: Boolean, val tag: String, val pick: () -> Unit)

private fun menuGroups(state: CaptureUiState, dispatch: CaptureDispatch): List<Pair<String, List<MenuOption>>> {
    val auto = AutoTriggerSetting.fromId(AutoTriggerControl.setting)
    val timer = "Timer" to TimerChoices.map { t ->
        MenuOption(t.label, t == state.selfTimer, "topbar_timer_${t.name}") { dispatch(SetCaptureSelfTimer(t)) }
    }
    // AUTO TRIGGER works in Photo only: video's TIMER menu holds the timer alone.
    if (state.captureMode != CaptureMode.Photo) return listOf(timer)
    return listOf(
        timer,
        "Auto Trigger" to AutoTriggerSetting.entries.map { a ->
            MenuOption(a.label, a == auto, "topbar_auto_${a.name}") { AutoTriggerControl.onSet(a.id) }
        }
    )
}

/**
 * Opens the menu (Dock: its tray). Returns true when the caller should show [ShutterTimerMenu] itself.
 * Dock (Dec 19, Paulo: two OFF keys, cut names, a tray wider than the screen): two trays of keys that fit - TIMER's
 * OFF, 3s, 5s, 10s and AUTO, whose key opens AUTO's own: OFF, then LOW / MED / HIGH for Motion and for Lightning.
 */
internal fun openShutterTimerMenu(state: CaptureUiState, dispatch: CaptureDispatch): Boolean {
    if (!DockLayout.active) return true
    val timerKeys = TimerChoices.map { t ->
        DockTray.Item(t.shortLabel, "", t == state.selfTimer, "topbar_timer_${t.name}") { dispatch(SetCaptureSelfTimer(t)) }
    }
    val auto = AutoTriggerSetting.fromId(AutoTriggerControl.setting)
    val autoKey = if (state.captureMode == CaptureMode.Photo) listOf(
        DockTray.Item("AUTO", if (auto == AutoTriggerSetting.Off) "Trigger" else auto.kindName(), auto != AutoTriggerSetting.Off,
            "topbar_auto") { DockTray.show(autoTray()) }
    ) else emptyList()
    DockTray.toggle(DockTray.Spec("timer_auto", "TIMER", timerKeys + autoKey))
    return false
}

private fun AutoTriggerSetting.kindName(): String = if (nativeMode == 2) "Lightning" else "Motion"

private fun AutoTriggerSetting.levelKey(): String = when (sensitivity) {
    0 -> "LOW"
    1 -> "MED"
    else -> "HIGH"
}

/** AUTO TRIGGER's tray: OFF, then Motion's and Lightning's three sensitivities, the kind named under each. */
private fun autoTray(): DockTray.Spec {
    val auto = AutoTriggerSetting.fromId(AutoTriggerControl.setting)
    return DockTray.Spec("timer_auto_trigger", "AUTO TRIGGER", AutoTriggerSetting.entries.map { a ->
        DockTray.Item(if (a == AutoTriggerSetting.Off) "OFF" else a.levelKey(), if (a == AutoTriggerSetting.Off) "" else a.kindName(),
            a == auto, "topbar_auto_${a.name}") { AutoTriggerControl.onSet(a.id) }
    })
}

@Composable
internal fun ShutterTimerMenu(open: Boolean, onDismiss: () -> Unit, state: CaptureUiState, dispatch: CaptureDispatch) {
    val haptics = LocalCaptureHaptics.current
    val colorScheme = MaterialTheme.colorScheme
    val groups = menuGroups(state, dispatch)
    if (state.orientation == Orientation.Landscape) {
        // The Activity stays portrait: a drop-down would read sideways, so the app's own turned panel opens instead.
        if (!open) return
        val gap = with(LocalDensity.current) { 52.dp.roundToPx() }
        Popup(
            alignment = Alignment.TopStart,
            offset = IntOffset(0, gap),
            onDismissRequest = onDismiss,
            properties = PopupProperties(focusable = true)
        ) {
            ApplyWindowPeakRefreshRate()
            Surface(
                modifier = Modifier.uprightPanelInLandscape(state.orientation),
                shape = RoundedCornerShape(18.dp),
                color = colorScheme.surfaceContainerHigh.copy(alpha = 0.97f),
                contentColor = colorScheme.onSurface,
                border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.30f)),
                shadowElevation = 6.dp
            ) {
                Row(
                    Modifier.padding(6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    groups.forEach { (group, options) ->
                        Column(
                            Modifier.width(IntrinsicSize.Max),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                tr(group),
                                color = colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 0.6.sp,
                                modifier = Modifier.padding(start = 10.dp, end = 10.dp, top = 2.dp, bottom = 4.dp)
                            )
                            options.forEach { o ->
                                val itemShape = RoundedCornerShape(12.dp)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag(o.tag)
                                        .captureClickable(shape = itemShape, pressedScale = 0.96f) {
                                            haptics.selection()
                                            onDismiss()
                                            o.pick()
                                        }
                                        .background(
                                            if (o.selected) colorScheme.primaryContainer else Color.Transparent,
                                            itemShape
                                        )
                                        .padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        tr(o.label),
                                        color = if (o.selected) colorScheme.onPrimaryContainer else colorScheme.onSurface,
                                        fontWeight = if (o.selected) FontWeight.Bold else FontWeight.Medium,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        modifier = Modifier.padding(end = if (o.selected) 8.dp else 0.dp)
                                    )
                                    if (o.selected) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = null,
                                            tint = colorScheme.onPrimaryContainer,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    } else {
        DropdownMenu(
            expanded = open,
            onDismissRequest = onDismiss,
            shape = RoundedCornerShape(18.dp),
            containerColor = colorScheme.surfaceContainerHigh
        ) {
            ApplyWindowPeakRefreshRate()
            groups.forEachIndexed { idx, (group, options) ->
                if (idx > 0) {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                        color = colorScheme.outlineVariant.copy(alpha = 0.35f)
                    )
                }
                Text(
                    tr(group),
                    color = colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.6.sp,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                )
                options.forEach { o ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                tr(o.label),
                                color = if (o.selected) colorScheme.onPrimaryContainer else colorScheme.onSurface,
                                fontWeight = if (o.selected) FontWeight.Bold else FontWeight.Normal,
                                fontSize = 13.sp,
                                maxLines = 1
                            )
                        },
                        trailingIcon = if (o.selected) {
                            {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        } else null,
                        onClick = {
                            haptics.selection()
                            onDismiss()
                            o.pick()
                        },
                        modifier = Modifier
                            .padding(horizontal = 6.dp, vertical = 1.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (o.selected) colorScheme.primaryContainer else Color.Transparent)
                            .testTag(o.tag)
                    )
                }
            }
        }
    }
}
