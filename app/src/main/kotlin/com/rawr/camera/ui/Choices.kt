package com.rawr.camera.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.rawr.camera.i18n.tr
import com.rawr.camera.model.Orientation
import com.rawr.camera.ui.icons.Icons
import com.rawr.camera.ui.icons.rounded.Check

/**
 * Rawr 17U fork (Paulo, Dec 19: one logic for every control): a key with several values
 * opens them to pick from, as FORMAT does, instead of stepping to the next value on each tap. In the Dock layout the
 * choices open in the tray of keys; elsewhere in a drop-down at the key (held sideways, the app's turned panel).
 */
internal class ChoiceItem(
    /** As the key shows it ("30", "10 FPS", "MATRIX"). */
    val value: String,
    /** A short name under it in the tray, and beside it in the drop-down; "" for none. */
    val name: String,
    val selected: Boolean,
    val tag: String,
    val pick: () -> Unit
)

/** Opens [items]: the Dock tray (returns false), or tells the key to show its [ChoiceMenu] (returns true). */
internal fun openChoices(id: String, title: String, items: List<ChoiceItem>): Boolean {
    if (!DockLayout.active) return true
    DockTray.toggle(DockTray.Spec(id, title, items.map { DockTray.Item(it.value, it.name, it.selected, it.tag, it.pick) }))
    return false
}

/** The drop-down for the layouts without the tray; host it inside the key's own box so it opens at the key. */
@Composable
internal fun ChoiceMenu(open: Boolean, onDismiss: () -> Unit, title: String, items: List<ChoiceItem>, orientation: Orientation) {
    if (!open) return
    val haptics = LocalCaptureHaptics.current
    val colorScheme = MaterialTheme.colorScheme
    fun label(i: ChoiceItem) = if (i.name.isEmpty()) tr(i.value) else tr(i.value) + "  ·  " + tr(i.name)
    if (orientation == Orientation.Landscape) {
        // The Activity stays portrait: a drop-down would read sideways, so the app's own turned panel opens instead.
        val gap = with(LocalDensity.current) { 52.dp.roundToPx() }
        Popup(
            alignment = Alignment.TopStart,
            offset = IntOffset(0, gap),
            onDismissRequest = onDismiss,
            properties = PopupProperties(focusable = true)
        ) {
            ApplyWindowPeakRefreshRate()
            val maxAlong = LocalConfiguration.current.screenWidthDp.dp - 24.dp
            Surface(
                modifier = Modifier.uprightPanelInLandscape(orientation),
                shape = RoundedCornerShape(18.dp),
                color = colorScheme.surfaceContainerHigh.copy(alpha = 0.97f),
                contentColor = colorScheme.onSurface,
                border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.30f)),
                shadowElevation = 6.dp
            ) {
                Column(
                    Modifier
                        .heightIn(max = maxAlong)
                        .verticalScroll(rememberScrollState())
                        .width(IntrinsicSize.Max)
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        tr(title),
                        color = colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.6.sp,
                        modifier = Modifier.padding(start = 10.dp, end = 10.dp, top = 2.dp, bottom = 4.dp)
                    )
                    items.forEach { i ->
                        val itemShape = RoundedCornerShape(12.dp)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag(i.tag)
                                .captureClickable(shape = itemShape, pressedScale = 0.96f) {
                                    haptics.selection()
                                    onDismiss()
                                    i.pick()
                                }
                                .background(
                                    if (i.selected) colorScheme.primaryContainer else Color.Transparent,
                                    itemShape
                                )
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                label(i),
                                color = if (i.selected) colorScheme.onPrimaryContainer else colorScheme.onSurface,
                                fontWeight = if (i.selected) FontWeight.Bold else FontWeight.Medium,
                                fontSize = 12.sp,
                                maxLines = 1,
                                modifier = Modifier.padding(end = if (i.selected) 8.dp else 0.dp)
                            )
                            if (i.selected) {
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
    } else {
        DropdownMenu(
            expanded = true,
            onDismissRequest = onDismiss,
            shape = RoundedCornerShape(18.dp),
            containerColor = colorScheme.surfaceContainerHigh
        ) {
            ApplyWindowPeakRefreshRate()
            Text(
                tr(title),
                color = colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.6.sp,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
            )
            items.forEach { i ->
                DropdownMenuItem(
                    text = {
                        Text(
                            label(i),
                            color = if (i.selected) colorScheme.onPrimaryContainer else colorScheme.onSurface,
                            fontWeight = if (i.selected) FontWeight.Bold else FontWeight.Normal,
                            fontSize = 13.sp,
                            maxLines = 1
                        )
                    },
                    trailingIcon = if (i.selected) {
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
                        i.pick()
                    },
                    modifier = Modifier
                        .padding(horizontal = 6.dp, vertical = 1.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (i.selected) colorScheme.primaryContainer else Color.Transparent)
                        .testTag(i.tag)
                )
            }
        }
    }
}
