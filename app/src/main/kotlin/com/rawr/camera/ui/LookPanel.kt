package com.rawr.camera.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.SheetState
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rawr.camera.i18n.tr
import com.rawr.camera.ui.icons.Icons
import com.rawr.camera.ui.icons.rounded.Check
import com.rawr.camera.ui.icons.rounded.Close
import kotlinx.coroutines.launch

internal val LocalLookPanel = staticCompositionLocalOf { false }

/**
 * Native Material 3 ModalBottomSheet container for Look / Film sheets (matching Ritimcraw's
 * bottom-sheet ergonomics, with a light scrim so the live camera viewfinder stays visible).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LookModalBottomSheet(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    sheetState: SheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    scrimAlpha: Float = .16f,
    containerAlpha: Float = 1f,
    onBackIntercept: (() -> Boolean)? = null,
    content: @Composable ColumnScope.(dismissAnimated: () -> Unit) -> Unit
) {
    val scope = rememberCoroutineScope()
    fun dismissAnimated() {
        scope.launch { sheetState.hide() }.invokeOnCompletion {
            if (!sheetState.isVisible) onDismiss()
        }
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        modifier = modifier,
        scrimColor = Color.Black.copy(alpha = scrimAlpha),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = containerAlpha),
        contentColor = MaterialTheme.colorScheme.onSurface,
        dragHandle = { BottomSheetDefaults.DragHandle() },
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = onBackIntercept == null)
    ) {
        if (onBackIntercept != null) {
            BackHandler {
                if (!onBackIntercept()) dismissAnimated()
            }
        }
        ExposeTestTags {
            CompositionLocalProvider(LocalLookPanel provides true) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(bottom = 12.dp)
                ) {
                    content(::dismissAnimated)
                }
            }
        }
    }
}

@Composable
internal fun LookPanel(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    if (LocalLookPanel.current) {
        Column(modifier.fillMaxWidth(), content = content)
        return
    }
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 4.dp,
        shadowElevation = 4.dp
    ) {
        CompositionLocalProvider(LocalLookPanel provides true) {
            Column(Modifier.padding(top = 6.dp, bottom = 10.dp), content = content)
        }
    }
}

@Composable
internal fun LookPanelHeader(
    title: String,
    closeLabel: String,
    closeTag: String,
    onClose: () -> Unit,
    actions: @Composable RowScope.() -> Unit = {}
) {
    val haptics = LocalCaptureHaptics.current
    Row(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            tr(title),
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        actions()
        IconButton(
            onClick = { haptics.selection(); onClose() },
            modifier = Modifier.size(48.dp).testTag(closeTag)
        ) {
            Icon(Icons.Rounded.Close, contentDescription = tr(closeLabel))
        }
    }
}

@Composable
internal fun LookSheetHeaderButton(
    label: String,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = LocalCaptureHaptics.current
    FilledTonalButton(
        onClick = { haptics.selection(); onClick() },
        modifier = modifier.height(36.dp).testTag(tag),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
        shape = CircleShape,
        colors = ButtonDefaults.filledTonalButtonColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = CaptureColors.AccentSoft
        )
    ) {
        Text(
            tr(label),
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1
        )
    }
}

@Composable
internal fun LookPanelChipTabs(
    tabs: List<String>,
    selectedTab: String,
    tagFor: (String) -> String,
    labelFor: (String) -> String = { it },
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = LocalCaptureHaptics.current
    LazyRow(
        modifier = modifier.fillMaxWidth().padding(bottom = 8.dp),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        items(tabs.size, key = { tabs[it] }) { index ->
            val option = tabs[index]
            val isSelected = option == selectedTab
            FilterChip(
                selected = isSelected,
                onClick = {
                    haptics.selection()
                    onSelect(option)
                },
                label = {
                    Text(
                        tr(labelFor(option)),
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1
                    )
                },
                leadingIcon = if (isSelected) {
                    {
                        Icon(
                            Icons.Rounded.Check,
                            contentDescription = null,
                            modifier = Modifier.size(FilterChipDefaults.IconSize)
                        )
                    }
                } else null,
                shape = CircleShape,
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    selectedContainerColor = CaptureColors.Accent.copy(alpha = .20f),
                    selectedLabelColor = CaptureColors.AccentSoft,
                    selectedLeadingIconColor = CaptureColors.AccentSoft
                ),
                border = FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = isSelected,
                    borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .5f),
                    selectedBorderColor = CaptureColors.Accent.copy(alpha = .55f)
                ),
                modifier = Modifier.testTag(tagFor(option))
            )
        }
    }
}

/** Ritimcraw-style Material 3 parameter slider row with tabular value readout and double-tap reset. */
@Composable
internal fun LookSheetSliderRow(
    label: String,
    valueLabel: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int,
    modified: Boolean,
    tag: String,
    onValueChange: (Float) -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = LocalCaptureHaptics.current
    Column(
        modifier = modifier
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
                style = MaterialTheme.typography.labelLarge.copy(fontFamily = CaptureMono),
                fontWeight = if (modified) FontWeight.SemiBold else FontWeight.Medium,
                color = if (modified) CaptureColors.AccentSoft else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange,
            steps = steps.coerceAtLeast(0),
            colors = SliderDefaults.colors(
                thumbColor = CaptureColors.Accent,
                activeTrackColor = CaptureColors.Accent,
                inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                activeTickColor = Color.Transparent,
                inactiveTickColor = Color.Transparent
            ),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(2.dp))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LookPanelTabs(selectedIndex: Int, tabs: @Composable () -> Unit) {
    PrimaryScrollableTabRow(
        selectedTabIndex = selectedIndex,
        edgePadding = 8.dp,
        containerColor = Color.Transparent,
        contentColor = CaptureColors.AccentSoft,
        tabs = tabs
    )
}

/** Flat, ripple-enabled header action or tab, with the existing hold-to-explain affordance. */
@Composable
internal fun LookPanelAction(
    label: String,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tabSelected: Boolean? = null,
    onHelp: (() -> Unit)? = null
) {
    val haptics = LocalCaptureHaptics.current
    Box(
        modifier.heightIn(min = 48.dp)
            .then(if (tabSelected != null) Modifier.widthIn(min = 64.dp) else Modifier)
            .testTag(tag)
            .combinedClickable(
                role = if (tabSelected == null) Role.Button else Role.Tab,
                onLongClickLabel = onHelp?.let { tr("Explain") },
                onLongClick = onHelp,
                onClick = { haptics.selection(); onClick() }
            )
            .padding(horizontal = 12.dp)
            .semantics { if (tabSelected != null) selected = tabSelected },
        contentAlignment = Alignment.Center
    ) {
        Text(
            tr(label),
            color = if (tabSelected != false) CaptureColors.AccentSoft else MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1
        )
    }
}

@Composable
internal fun LookPanelChoiceLabel(name: String, category: String, selected: Boolean) {
    val containerColor by animateColorAsState(
        if (selected) CaptureColors.Accent.copy(alpha = .16f) else MaterialTheme.colorScheme.surfaceContainerHigh,
        captureColorSpec(),
        label = "look choice container"
    )
    val borderColor by animateColorAsState(
        if (selected) CaptureColors.Accent else MaterialTheme.colorScheme.outlineVariant.copy(alpha = .45f),
        captureColorSpec(),
        label = "look choice border"
    )
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = if (selected) 0.dp else 2.dp,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, borderColor),
        modifier = Modifier.widthIn(min = 118.dp, max = 166.dp).heightIn(min = 68.dp)
    ) {
        Column(
            Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)
        ) {
            if (category.isNotEmpty()) {
                Text(
                    tr(category),
                    color = if (selected) CaptureColors.AccentSoft else MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                if (selected) {
                    Icon(Icons.Rounded.Check, null, Modifier.size(16.dp), tint = CaptureColors.AccentSoft)
                }
                Text(
                    tr(name),
                    color = if (selected) CaptureColors.AccentSoft else MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
            }
        }
    }
}
