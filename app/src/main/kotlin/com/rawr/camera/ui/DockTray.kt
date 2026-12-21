package com.rawr.camera.ui

import com.rawr.camera.i18n.tr

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Rawr 17U fork, dock layout: the tray - what an option cell with a list opens (FORMAT, CODEC), in the place the value
 * tapes open: a row of keys over the picture's foot, above the values (mock-ups F1/F2, Dec 6). It replaces the
 * drop-down lists. A pick closes it, so does a second tap on its cell, an open tape, or a few seconds untouched.
 */
internal object DockTray {
    class Item(val value: String, val label: String, val selected: Boolean, val tag: String, val onPick: () -> Unit)
    class Spec(val id: String, val title: String, val items: List<Item>)

    var spec by mutableStateOf<Spec?>(null)
        private set

    fun toggle(next: Spec) {
        spec = if (spec?.id == next.id) null else next
        if (spec != null) { SliderBar.close(); DockLayout.claim("tray") }
    }

    fun close() { spec = null }

    /** Opens [next], or refreshes it in place when it is already open. */
    fun show(next: Spec) {
        val fresh = spec?.id != next.id
        spec = next
        if (fresh) { SliderBar.close(); DockLayout.claim("tray") }
    }

    /** Its height on screen, for what sits over the picture's foot (the NIGHT row, a scope). */
    val Height = 78.dp
}

@Composable
internal fun DockTrayView(modifier: Modifier = Modifier) {
    val current = DockTray.spec
    var previous by remember { mutableStateOf<DockTray.Spec?>(null) }
    if (current != null) previous = current
    val shown = previous
    val active = current != null
    AnimatedVisibility(
        visible = active,
        modifier = modifier,
        enter = fadeIn(tween(140)) + slideInVertically(panelSpring()) { it / 3 },
        exit = fadeOut(tween(100)) + slideOutVertically(panelSpring()) { it / 3 }
    ) {
        if (shown != null) key(shown.id) { DockTrayContent(shown, active) }
    }
}

@Composable
private fun DockTrayContent(spec: DockTray.Spec, active: Boolean) {
    LaunchedEffect(active, spec) {
        if (!active) return@LaunchedEffect
        kotlinx.coroutines.delay(8_000)
        if (DockTray.spec === spec) DockTray.close()
    }
    val focus = DockLayout.focus
    LaunchedEffect(active, focus) {
        if (active && focus != "tray" && focus.isNotEmpty()) DockTray.close()
    }
    val colorScheme = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 4.dp)
            .swipeDownToDismiss(enabled = active) { DockTray.close() }
            .pointerInput(Unit) { detectTapGestures(onTap = {}) }
            .testTag("dock_tray"),
        shape = RoundedCornerShape(22.dp),
        color = colorScheme.surfaceContainerLow.copy(alpha = 0.96f),
        contentColor = colorScheme.onSurface,
        border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.28f)),
        tonalElevation = 4.dp,
        shadowElevation = 6.dp
    ) {
        Column(Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
            Row(
                Modifier.fillMaxWidth().padding(start = 6.dp, end = 6.dp, bottom = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = tr(spec.title),
                    color = colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.8.sp,
                    maxLines = 1
                )
                Box(
                    Modifier
                        .size(width = 24.dp, height = 3.dp)
                        .background(colorScheme.onSurfaceVariant.copy(alpha = 0.32f), CircleShape)
                )
            }
            val scrolls = spec.items.size > 7
            Row(
                modifier = if (scrolls) Modifier.horizontalScroll(rememberScrollState()) else Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                spec.items.forEach { item ->
                    val itemModifier = if (scrolls) {
                        Modifier.width(if (spec.items.any { it.label.length > 7 }) 68.dp else 56.dp)
                    } else {
                        Modifier.weight(1f)
                    }
                    DockTrayItem(item = item, modifier = itemModifier)
                }
            }
        }
    }
}

@Composable
private fun DockTrayItem(item: DockTray.Item, modifier: Modifier = Modifier) {
    val haptics = LocalCaptureHaptics.current
    val colorScheme = MaterialTheme.colorScheme
    val itemShape = RoundedCornerShape(14.dp)
    val containerColor by animateColorAsState(
        targetValue = if (item.selected) colorScheme.primaryContainer else colorScheme.surfaceContainerHigh,
        animationSpec = captureColorSpec(),
        label = "dockTrayItemBg"
    )
    val contentColor by animateColorAsState(
        targetValue = if (item.selected) colorScheme.onPrimaryContainer else colorScheme.onSurface,
        animationSpec = captureColorSpec(),
        label = "dockTrayItemFg"
    )
    val subLabelColor by animateColorAsState(
        targetValue = if (item.selected) colorScheme.onPrimaryContainer.copy(alpha = 0.78f) else colorScheme.onSurfaceVariant,
        animationSpec = captureColorSpec(),
        label = "dockTrayItemSubFg"
    )
    Box(
        modifier = modifier
            .height(44.dp)
            .testTag(item.tag)
            .captureClickable(shape = itemShape, pressedScale = 0.93f) {
                haptics.selection()
                DockTray.close()
                item.onPick()
            }
            .background(containerColor, itemShape),
        contentAlignment = Alignment.Center
    ) {
        Column(
            Modifier.uprightWhenKept().padding(horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = tr(item.value),
                color = contentColor,
                style = TextStyle(
                    fontFamily = CaptureMono,
                    fontWeight = if (item.selected) FontWeight.Bold else FontWeight.SemiBold,
                    fontSize = if (item.value.length > 5) 11.sp else 13.sp,
                    lineHeight = 15.sp,
                    fontFeatureSettings = "tnum"
                ),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
            if (item.label.isNotEmpty()) {
                Text(
                    text = tr(item.label),
                    color = subLabelColor,
                    style = TextStyle(
                        fontFamily = CaptureMono,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 8.5.sp,
                        lineHeight = 10.sp,
                        letterSpacing = 0.5.sp,
                        fontFeatureSettings = "tnum"
                    ),
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Rawr 17U fork, Studio and Minimal: the DCP key in the Fn row (Paulo, Dec 9). The "DCP · profile" shortcut beside the
 * lenses cut the front camera's key there; the key shows the lens's profile and a tap lists its profiles in the tray.
 * The capture layout keeps [current] on the lens in use and [select] on the quick event (ClassicCaptureLayout).
 */
internal object DockDcp {
    var current by mutableStateOf<com.rawr.camera.model.DcpQuickState?>(null)
    var select: (String?) -> Unit = {}
    /** Classic: Settings > Display & Control > DCP Quick Select is on (the DCP key in the top bar). */
    var classicKey by mutableStateOf(false)

    /** The key's value: the profile's first word, at most 8 letters ("DEFAULT" for the camera's own). */
    fun shortName(name: String?): String =
        name?.trim()?.substringBefore(' ')?.uppercase()?.take(8)?.ifEmpty { null } ?: "DEFAULT"

    /** Under it in the tray: the rest of the name, at most 9 letters. */
    fun restOfName(name: String): String = name.trim().substringAfter(' ', "").uppercase().take(9)
}
