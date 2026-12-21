package com.rawr.camera.ui

import com.rawr.camera.i18n.tr
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.ParentDataModifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rawr.camera.architecture.CaptureQuickEvent
import com.rawr.camera.model.CaptureMode
import com.rawr.camera.model.HighlightQuickMode
import com.rawr.camera.model.HIGHLIGHT_THRESHOLD_DEFAULT
import com.rawr.camera.model.ViewfinderQuickState
import com.rawr.camera.settings.model.CaptureSharpeningLevel
import com.rawr.camera.settings.model.RawrMaxShutter
import com.rawr.camera.settings.model.RawrMetering
import com.rawr.camera.ui.icons.Icons
import com.rawr.camera.ui.icons.outlined.AspectRatio
import com.rawr.camera.ui.icons.outlined.BurstMode
import com.rawr.camera.ui.icons.outlined.CenterFocusStrong
import com.rawr.camera.ui.icons.outlined.Exposure
import com.rawr.camera.ui.icons.outlined.HighQuality
import com.rawr.camera.ui.icons.outlined.MovieFilter
import com.rawr.camera.ui.icons.outlined.ShutterSpeed
import com.rawr.camera.ui.icons.outlined.Visibility
import com.rawr.camera.ui.icons.rounded.CameraAlt
import com.rawr.camera.ui.icons.rounded.Close
import com.rawr.camera.ui.icons.rounded.MonitorHeart
import com.rawr.camera.ui.icons.rounded.RestartAlt
import com.rawr.camera.ui.icons.rounded.Tonality
import com.rawr.camera.ui.icons.rounded.Tune
import com.rawr.camera.ui.icons.rounded.Videocam

private val LocalQuickSheet = staticCompositionLocalOf { false }

@Composable
private fun Modifier.quickCardSurface(active: Boolean = false): Modifier {
    if (!LocalQuickSheet.current) return this.viewfinderChip(active)
    val colorScheme = MaterialTheme.colorScheme
    val corner by androidx.compose.animation.core.animateDpAsState(
        targetValue = if (active) 14.dp else 18.dp,
        animationSpec = expressiveSpatialSpring(),
        label = "quickCardCorner"
    )
    val shape = RoundedCornerShape(corner)
    val fill by androidx.compose.animation.animateColorAsState(
        targetValue = if (active) colorScheme.primaryContainer else colorScheme.surfaceContainerHigh,
        animationSpec = captureColorSpec(),
        label = "quickCardFill"
    )
    return this.background(fill, shape)
}

/** Lower rank = kept first when the rail runs out of height. */
private class RailRank(val rank: Int) : ParentDataModifier {
    override fun Density.modifyParentData(parentData: Any?): Any = this@RailRank
}

private fun Modifier.railRank(rank: Int): Modifier = this.then(RailRank(rank))

/**
 * Right-edge rail above the compact strips, two vertical levels. Level 1 is
 * MTR / AE / HL (MTR only with Rawr AE). Tapping HL swaps the upper chips for
 * HL's own levels, MODE / THR / CMP (THR and CMP only for Opposed), and HL
 * becomes BACK. HL stays at the bottom either way so it never moves. Under
 * height pressure (scopes) chips drop by rank, top-most levels first.
 */
@Composable
internal fun ViewfinderQuickRail(
    quick: ViewfinderQuickState,
    spotActive: Boolean,
    onEvent: (CaptureQuickEvent) -> Unit,
    /** Width of the AF column below; chips are exactly one column wide so they stack over AF. */
    chipWidth: Dp,
    modifier: Modifier = Modifier
) {
    var highlightOpen by remember { mutableStateOf(false) }
    val enabled = !quick.locked
    val highlight = quick.highlight
    // Same inset as the param row, so the chips sit in its last (AF) column.
    RailLayout(modifier.padding(end = CaptureDimens.CompactParamRowEdgeInset)) {
        if (highlightOpen) {
            if (highlight.mode == HighlightQuickMode.Opposed) {
                // Spec ranges mirror the Settings sliders; coarser steps keep a scrub short.
                StripNumericItem(
                    key = "rail_highlight_compression",
                    shortLabel = "CMP",
                    value = highlight.compression,
                    display = highlight.compression.toInt().toString(),
                    isDefault = highlight.compression == highlight.compressionDefault,
                    defaultValue = highlight.compressionDefault,
                    min = 0f, max = 300f, step = 5f, decimals = 0,
                    onScrub = { onEvent(CaptureQuickEvent.SetHighlightCompression(it)) },
                    onReset = { onEvent(CaptureQuickEvent.SetHighlightCompression(highlight.compressionDefault)) },
                    modifier = Modifier.railRank(4).width(chipWidth).alpha(if (enabled) 1f else .4f),
                    testTag = CaptureTestTags.RAIL_HIGHLIGHT_COMPRESSION
                )
                StripNumericItem(
                    key = "rail_highlight_threshold",
                    shortLabel = "THR",
                    value = highlight.threshold,
                    display = "%.2f".format(java.util.Locale.US, highlight.threshold),
                    isDefault = highlight.threshold == HIGHLIGHT_THRESHOLD_DEFAULT,
                    defaultValue = HIGHLIGHT_THRESHOLD_DEFAULT,
                    min = .5f, max = 2f, step = .05f, decimals = 2,
                    onScrub = { onEvent(CaptureQuickEvent.SetHighlightThreshold(it)) },
                    onReset = { onEvent(CaptureQuickEvent.SetHighlightThreshold(HIGHLIGHT_THRESHOLD_DEFAULT)) },
                    modifier = Modifier.railRank(3).width(chipWidth).alpha(if (enabled) 1f else .4f),
                    testTag = CaptureTestTags.RAIL_HIGHLIGHT_THRESHOLD
                )
            }
            val nextMode = HighlightQuickMode.entries[(highlight.mode.ordinal + 1) % HighlightQuickMode.entries.size]
            RailChip(
                value = highlight.mode.railLabel(),
                label = "MODE",
                active = highlight.mode != HighlightQuickMode.Off,
                enabled = enabled,
                description = "Highlight reconstruction ${highlight.mode.name}. Tap to choose.",
                tag = CaptureTestTags.RAIL_HIGHLIGHT_MODE,
                choices = {
                                HighlightQuickMode.entries.map { m ->
                                    ChoiceItem(m.railLabel(), "", m == highlight.mode, "hl_mode_${m.name}") { onEvent(CaptureQuickEvent.SetHighlightMode(m)) }
                                }
                            },
                help = HELP_HL_MODE,
                modifier = Modifier.railRank(2),
                width = chipWidth
            ) { onEvent(CaptureQuickEvent.SetHighlightMode(nextMode)) }
        } else {
            if (quick.rawrAeEnabled) {
                val next = RawrMetering.entries[(quick.metering.ordinal + 1) % RawrMetering.entries.size]
                RailChip(
                    value = if (spotActive) "SPOT" else quick.metering.railLabel(),
                    label = "MTR",
                    active = spotActive,
                    enabled = enabled,
                    description = "Metering ${quick.metering.label}" +
                        (if (spotActive) ", overridden by spot" else "") + ". Tap to choose.",
                    tag = CaptureTestTags.RAIL_METERING,
                            choices = {
                        RawrMetering.entries.map { m ->
                            ChoiceItem(m.railLabel(), "", m == quick.metering, "metering_${m.name}") { onEvent(CaptureQuickEvent.SetMetering(m)) }
                        }
                    },
                help = HELP_METERING,
                    modifier = Modifier.railRank(2),
                    width = chipWidth
                ) { onEvent(CaptureQuickEvent.SetMetering(next)) }
            }
            RailChip(
                value = if (quick.rawrAeEnabled) "RAWR" else "DEVICE",
                label = "AE",
                active = quick.rawrAeEnabled,
                enabled = enabled,
                description = "Auto exposure ${if (quick.rawrAeEnabled) "Rawr" else "Device"}. Tap to switch.",
                tag = CaptureTestTags.RAIL_AE,
                help = HELP_AE,
                modifier = Modifier.railRank(0),
                width = chipWidth
            ) { onEvent(CaptureQuickEvent.ToggleRawrAe) }
        }
        RailChip(
            value = if (highlightOpen) "BACK" else highlight.mode.railLabel(),
            label = "HL",
            active = !highlightOpen && highlight.mode != HighlightQuickMode.Off,
            enabled = true,
            description = if (highlightOpen) "Back from highlight reconstruction."
            else "Highlight reconstruction ${highlight.mode.name}. Tap to adjust.",
            tag = CaptureTestTags.RAIL_HIGHLIGHT,
                help = HELP_HL,
            modifier = Modifier.railRank(1),
            width = chipWidth
        ) { highlightOpen = !highlightOpen }
    }
}

/**
 * Children are emitted top to bottom. The best-ranked ones that fit the height
 * are kept, placed bottom-up in emission order and right-aligned.
 */
@Composable
private fun RailLayout(modifier: Modifier, content: @Composable () -> Unit) {
    Layout(content, modifier) { measurables, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0, maxHeight = Constraints.Infinity)
        val placeables = measurables.map { it.measure(loose) }
        val ranks = measurables.mapIndexed { i, m -> (m.parentData as? RailRank)?.rank ?: i }
        // Same gap as between the exposure columns, between chips and under the rail.
        val gap = CaptureDimens.ControlGap.roundToPx()
        val shown = BooleanArray(placeables.size)
        var height = 0
        for (i in placeables.indices.sortedBy { ranks[it] }) {
            if (height + placeables[i].height + gap > constraints.maxHeight) break
            height += placeables[i].height + gap
            shown[i] = true
        }
        val width = placeables.filterIndexed { i, _ -> shown[i] }.maxOfOrNull { it.width } ?: 0
        layout(width, height) {
            var y = height
            for (i in placeables.indices.reversed()) {
                if (!shown[i]) continue
                y -= placeables[i].height + gap
                placeables[i].place(width - placeables[i].width, y)
            }
        }
    }
}

@Composable
private fun RailChip(
    value: String,
    label: String,
    active: Boolean,
    enabled: Boolean,
    description: String,
    tag: String,
    width: Dp,
    help: String,
    modifier: Modifier = Modifier,
    icon: ImageVector = Icons.Rounded.Tune,
    /** Rawr 17U fork: a double tap puts the chip back to its default, as the NIGHT / DRIVE row's keys do. */
    onDoubleClick: (() -> Unit)? = null,
    /** Rawr 17U fork: the chip's values to pick from; a tap opens them (Choices.kt) instead of [onClick]. */
    choices: (() -> List<ChoiceItem>)? = null,
    onClick: () -> Unit
) {
    val haptics = LocalCaptureHaptics.current
    val showHelp = rememberControlHelp()
    val sheet = LocalQuickSheet.current
    val colorScheme = MaterialTheme.colorScheme
    val sheetShape = RoundedCornerShape(if (active) 14.dp else 18.dp)
    var choicesOpen by remember { mutableStateOf(false) }
    Box(
        modifier
            .then(
                if (sheet) Modifier.widthIn(min = 112.dp).height(48.dp)
                else Modifier.width(width).height(StripDimens.ParamRowHeight)
            )
            .alpha(if (enabled) 1f else .4f)
            .testTag(tag)
            .quickCardSurface(active)
            .captureCombinedClickable(
                shape = if (sheet) sheetShape else CaptureTextRippleShape,
                enabled = enabled,
                role = Role.Button,
                onLongClickLabel = "Explain",
                onLongClick = { showHelp(help) },
                onDoubleClick = onDoubleClick?.let { reset -> { haptics.selection(); reset() } }
            ) {
                haptics.selection()
                if (choices != null) {
                    if (openChoices(tag, label, choices())) choicesOpen = true
                } else {
                    onClick()
                }
            }
            .then(if (sheet) Modifier.padding(horizontal = 14.dp) else Modifier)
            .semantics { contentDescription = description },
        contentAlignment = if (sheet) Alignment.CenterStart else Alignment.Center
    ) {
        if (choices != null) {
            ChoiceMenu(
                choicesOpen,
                { choicesOpen = false },
                label,
                choices(),
                com.rawr.camera.model.Orientation.Portrait
            )
        }
        if (sheet) {
            val titleColor = if (active) colorScheme.onPrimaryContainer else colorScheme.onSurface
            val valueColor = if (active) colorScheme.onPrimaryContainer.copy(alpha = .85f) else colorScheme.onSurfaceVariant
            val iconColor = if (active) colorScheme.onPrimaryContainer else colorScheme.onSurfaceVariant
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconColor,
                    modifier = Modifier.size(18.dp)
                )
                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(
                        tr(label),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = titleColor,
                        maxLines = 1
                    )
                    AnimatedTopBarLabel(
                        text = tr(value),
                        color = valueColor,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        } else {
            StripTwoLineItem(
                valueText = value,
                valueColor = if (active) colorScheme.primary else Color.White.copy(alpha = .95f),
                labelText = label
            )
        }
    }
}

private fun HighlightQuickMode.railLabel(): String = when (this) {
    HighlightQuickMode.Off -> "OFF"
    HighlightQuickMode.Propagation -> "PROP"
    HighlightQuickMode.Opposed -> "OPP"
}

/** Short enough for a 56dp chip at 10sp. */
private fun RawrMaxShutter.railLabel(): String = if (this == RawrMaxShutter.Auto) "AUTO" else label

private fun CaptureSharpeningLevel.railLabel(): String = when (this) {
    CaptureSharpeningLevel.Low -> "LOW"
    CaptureSharpeningLevel.Medium -> "MED"
    CaptureSharpeningLevel.Sharp -> "SHARP"
    CaptureSharpeningLevel.Sharpest -> "MAX"
}

private fun RawrMetering.railLabel(): String = when (this) {
    RawrMetering.Matrix -> "MATRIX"
    RawrMetering.CenterWeighted -> "CENTRE"
    RawrMetering.Average -> "AVG"
    RawrMetering.Highlight -> "HIGH"
    RawrMetering.Spot -> "SPOT"
}

/** Last gyro stabilisation mode picked from the capture screen (-1 = read saved preference). */
internal object CaptureQuickStabilizerState {
    var mode by mutableIntStateOf(-1)
}

private const val HELP_STAB =
    "Gyro stabilisation for video: Off, Standard, or Strong. Locked while recording."

private const val HELP_METERING =
    "Metering: how Rawr AE reads the scene. Matrix weighs the whole frame, Centre favours the middle, " +
        "Avg is a plain average, High protects the highlights. Tap the viewfinder for spot."
private const val HELP_AE =
    "Auto exposure: RAWR solves exposure in the app (with its own metering); DEVICE uses the phone's Camera2 AE."
private const val HELP_HL =
    "Highlight reconstruction: rebuilds clipped highlights. PROP spreads colour from unclipped neighbours, " +
        "OPP estimates the clipped channel from the others. Tap to choose OFF / PROP / OPP; " +
        "OPP shows THR (where clipping starts) and CMP (highlight compression)."
private const val HELP_HL_MODE =
    "Highlight mode: OFF, PROP (propagation from neighbours) or OPP (opposed channels). " +
        "OPP adds THR (where clipping starts) and CMP (highlight compression)."

/** Tabs of the viewfinder top sheet, in order. LENS is photo only; VF follows the "eye controls" setting. */
/** Rawr 17U fork: the focus peaking sensitivity id, mirrored from the settings for the MONITOR tab's chip. */
internal object PeakingLevelState {
    var id by mutableStateOf("peaking.normal")
}

internal enum class QuickSheetTab(val label: String, val icon: ImageVector) {
    Exposure("Exposure", Icons.Outlined.Exposure),
    Highlights("Highlights", Icons.Rounded.Tonality),
    Detail("Detail", Icons.Outlined.HighQuality),
    Lens("Lens", Icons.Rounded.CameraAlt),
    Monitor("Monitor", Icons.Outlined.Visibility),
    Scopes("Scopes", Icons.Rounded.MonitorHeart),
    Vf("Viewfinder", Icons.Outlined.AspectRatio)
}

/**
 * Rawr 17U fork: the viewfinder top sheet. One card docked at the top of the viewfinder, styled like the FILM and
 * LOOK sheets: a row of tabs (✕ first) and one row of chips for the tab. It holds what the swipe-down quick panel
 * and the eye (MONITORING / VF CONTROLS) panels held: EXPO (AE, MTR, SHUT, RESET), HIGHL (HL, THR, CMP),
 * DETAIL (SHARP, NR), LENS (FR, OWN MF, OWN LOOK), MONITOR (overlays), SCOPES and VF. A swipe down from the top third
 * of the viewfinder opens it on the last tab, the eye button on MONITOR; ✕, a swipe up or a tap outside close it.
 */
@Composable
internal fun ViewfinderQuickPanel(
    quick: ViewfinderQuickState,
    spotActive: Boolean,
    onEvent: (CaptureQuickEvent) -> Unit,
    state: com.rawr.camera.model.CaptureUiState,
    dispatch: com.rawr.camera.architecture.CaptureDispatch,
    tab: QuickSheetTab,
    onTab: (QuickSheetTab) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val enabled = !quick.locked
    val highlight = quick.highlight
    val chipWidth = 72.dp
    val gap = CaptureDimens.ControlGap
    val tabs = QuickSheetTab.entries.filter {
        (it != QuickSheetTab.Lens || !quick.isVideo) && (it != QuickSheetTab.Vf || quick.eyeControls)
    }
    val shown = if (tab in tabs) tab else tabs.first()
    val shadeShape = if (PanelPlace.sideways) {
        RoundedCornerShape(20.dp)
    } else {
        RoundedCornerShape(topStart = 0.dp, topEnd = 0.dp, bottomStart = 24.dp, bottomEnd = 24.dp)
    }
    Surface(
        modifier = modifier.swipeDownToDismiss(onDismiss = onClose),
        shape = shadeShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = .95f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 2.dp
    ) {
        CompositionLocalProvider(LocalQuickSheet provides true) {
            Column(
                Modifier
                    .pointerInput(Unit) { detectTapGestures(onTap = {}) } // taps inside never focus the viewfinder
                    .testTag("quick_sheet")
                    .padding(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = shown.icon,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            tr("Viewfinder · ${shown.label}"),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    IconButton(
                        onClick = { onClose() },
                        modifier = Modifier.size(36.dp).testTag("quick_sheet_close")
                    ) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = tr("Close Viewfinder"),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                // The chosen tab is scrolled into view (the eye opens on MONITOR, past the first tabs).
                val tabScroll = rememberScrollState()
                var shownTabX by remember { mutableIntStateOf(-1) }
                var tabsViewport by remember { mutableIntStateOf(0) }
                val tabMarginPx = with(androidx.compose.ui.platform.LocalDensity.current) { 40.dp.roundToPx() }
                // Scrolled only as far as needed for the chosen tab's end to show (avoids scrolling the close button out).
                androidx.compose.runtime.LaunchedEffect(shown, shownTabX, tabsViewport) {
                    if (shownTabX >= 0 && tabsViewport > 0) {
                        tabScroll.animateScrollTo((shownTabX + tabMarginPx * 2 - tabsViewport).coerceAtLeast(0))
                    }
                }
                Row(
                    Modifier.onSizeChanged { tabsViewport = it.width }.horizontalScroll(tabScroll),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    tabs.forEach { t ->
                        val isSelected = t == shown
                        FilterChip(
                            selected = isSelected,
                            onClick = { onTab(t) },
                            label = {
                                Text(
                                    tr(t.label),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                    maxLines = 1
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    t.icon,
                                    contentDescription = null,
                                    modifier = Modifier.size(FilterChipDefaults.IconSize)
                                )
                            },
                            shape = CircleShape,
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                iconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                selectedLeadingIconColor = MaterialTheme.colorScheme.onSecondaryContainer
                            ),
                            border = null,
                            modifier = Modifier
                                .testTag("quick_sheet_tab_${t.name.lowercase()}")
                                .then(
                                    if (isSelected) Modifier.onGloballyPositioned {
                                        shownTabX = it.positionInParent().x.toInt()
                                    } else Modifier
                                )
                        )
                    }
                }
        androidx.compose.runtime.key(shown) {
            androidx.compose.foundation.layout.Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(gap)
            ) {
                when (shown) {
                    QuickSheetTab.Exposure -> {
                        RailChip(
                            value = if (quick.rawrAeEnabled) "Rawr" else "Device",
                            label = "Auto Exp",
                            active = quick.rawrAeEnabled,
                            enabled = enabled,
                            description = "Auto exposure ${if (quick.rawrAeEnabled) "Rawr" else "Device"}. Tap to switch.",
                            tag = CaptureTestTags.RAIL_AE,
                            width = chipWidth,
                            help = HELP_AE,
                            icon = Icons.Outlined.Exposure
                        ) { onEvent(CaptureQuickEvent.ToggleRawrAe) }
                        // MTR depends on Rawr AE: dimmed and inert with Device AE, but it never moves.
                        val next = RawrMetering.entries[(quick.metering.ordinal + 1) % RawrMetering.entries.size]
                        RailChip(
                            value = if (spotActive) "Spot" else quick.metering.railLabel(),
                            label = "Metering",
                            active = spotActive && quick.rawrAeEnabled,
                            enabled = enabled && quick.rawrAeEnabled,
                            description = if (quick.rawrAeEnabled) "Metering ${quick.metering.label}" +
                                (if (spotActive) ", overridden by spot" else "") + ". Tap to choose."
                            else "Metering applies to Rawr AE only.",
                            tag = CaptureTestTags.RAIL_METERING,
                            choices = {
                        RawrMetering.entries.map { m ->
                            ChoiceItem(m.railLabel(), "", m == quick.metering, "metering_${m.name}") { onEvent(CaptureQuickEvent.SetMetering(m)) }
                        }
                    },
                            width = chipWidth,
                            help = HELP_METERING,
                            icon = Icons.Outlined.CenterFocusStrong,
                            onDoubleClick = { onEvent(CaptureQuickEvent.SetMetering(RawrMetering.Matrix)) }
                        ) { onEvent(CaptureQuickEvent.SetMetering(next)) }
                        // SHUT: Rawr AE's slowest auto shutter (photo); dimmed with Device AE or in video.
                        val shutEnabled = enabled && quick.rawrAeEnabled && !quick.isVideo
                        val nextShutter = RawrMaxShutter.entries[(quick.maxShutter.ordinal + 1) % RawrMaxShutter.entries.size]
                        RailChip(
                            value = quick.maxShutter.railLabel(),
                            label = "Max Shut",
                            active = quick.maxShutter != RawrMaxShutter.Auto && shutEnabled,
                            enabled = shutEnabled,
                            description = "Slowest auto shutter ${quick.maxShutter.label}. Tap to choose.",
                            tag = "quick_panel_max_shutter",
                            choices = {
                                RawrMaxShutter.entries.map { s ->
                                    ChoiceItem(s.railLabel(), "", s == quick.maxShutter, "max_shutter_${s.name}") { onEvent(CaptureQuickEvent.SetMaxShutter(s)) }
                                }
                            },
                            width = chipWidth,
                            help = HELP_SHUT,
                            icon = Icons.Outlined.ShutterSpeed,
                            onDoubleClick = { onEvent(CaptureQuickEvent.SetMaxShutter(RawrMaxShutter.Auto)) }
                        ) { onEvent(CaptureQuickEvent.SetMaxShutter(nextShutter)) }
                        val maxFrames = if (quick.frameLimit > 0) quick.frameLimit else 30
                        val defaultFrames = com.rawr.camera.settings.model.MultiframeTuning().maxFrames.coerceIn(1, maxFrames)
                        ResetChip(
                            lensId = quick.lensId.orEmpty(),
                            enabled = enabled,
                            width = chipWidth,
                            onEvent = onEvent,
                            resetFrames = if (quick.multiframeEnabled && !quick.isVideo) defaultFrames else null
                        )
                    }
                    QuickSheetTab.Highlights -> {
                        val nextMode = HighlightQuickMode.entries[(highlight.mode.ordinal + 1) % HighlightQuickMode.entries.size]
                        RailChip(
                            value = highlight.mode.railLabel(),
                            label = "HL Mode",
                            active = highlight.mode != HighlightQuickMode.Off,
                            enabled = enabled,
                            description = "Highlight reconstruction ${highlight.mode.name}. Tap to choose.",
                            tag = CaptureTestTags.RAIL_HIGHLIGHT,
                            choices = {
                                HighlightQuickMode.entries.map { m ->
                                    ChoiceItem(m.railLabel(), "", m == highlight.mode, "hl_mode_${m.name}") { onEvent(CaptureQuickEvent.SetHighlightMode(m)) }
                                }
                            },
                            width = chipWidth,
                            help = HELP_HL,
                            icon = Icons.Rounded.Tonality
                        ) { onEvent(CaptureQuickEvent.SetHighlightMode(nextMode)) }
                        val opp = enabled && highlight.mode == HighlightQuickMode.Opposed
                        StripNumericItem(
                            key = "panel_highlight_threshold",
                            shortLabel = "THR",
                            value = highlight.threshold,
                            display = "%.2f".format(java.util.Locale.US, highlight.threshold),
                            isDefault = highlight.threshold == HIGHLIGHT_THRESHOLD_DEFAULT,
                            defaultValue = HIGHLIGHT_THRESHOLD_DEFAULT,
                            min = .5f, max = 2f, step = .05f, decimals = 2,
                            onScrub = { if (opp) onEvent(CaptureQuickEvent.SetHighlightThreshold(it)) },
                            onReset = { if (opp) onEvent(CaptureQuickEvent.SetHighlightThreshold(HIGHLIGHT_THRESHOLD_DEFAULT)) },
                            modifier = Modifier.width(chipWidth).alpha(if (opp) 1f else .35f),
                            testTag = CaptureTestTags.RAIL_HIGHLIGHT_THRESHOLD,
                            help = HELP_THR
                        )
                        StripNumericItem(
                            key = "panel_highlight_compression",
                            shortLabel = "CMP",
                            value = highlight.compression,
                            display = highlight.compression.toInt().toString(),
                            isDefault = highlight.compression == highlight.compressionDefault,
                            defaultValue = highlight.compressionDefault,
                            min = 0f, max = 300f, step = 5f, decimals = 0,
                            onScrub = { if (opp) onEvent(CaptureQuickEvent.SetHighlightCompression(it)) },
                            onReset = { if (opp) onEvent(CaptureQuickEvent.SetHighlightCompression(highlight.compressionDefault)) },
                            modifier = Modifier.width(chipWidth).alpha(if (opp) 1f else .35f),
                            testTag = CaptureTestTags.RAIL_HIGHLIGHT_COMPRESSION,
                            help = HELP_CMP
                        )
                    }
                    QuickSheetTab.Detail -> {
                        if (!quick.isVideo) {
                            // OFF → LOW → MED → SHARP → MAX → OFF
                            val levels = CaptureSharpeningLevel.entries
                            val (nextOn, nextLevel) = when {
                                !quick.sharpeningEnabled -> true to levels.first()
                                quick.sharpeningLevel == levels.last() -> false to quick.sharpeningLevel
                                else -> true to levels[quick.sharpeningLevel.ordinal + 1]
                            }
                            RailChip(
                                value = if (quick.sharpeningEnabled) quick.sharpeningLevel.railLabel() else "Off",
                                label = "Sharpen",
                                active = quick.sharpeningEnabled,
                                enabled = enabled,
                                description = "Sharpening ${if (quick.sharpeningEnabled) quick.sharpeningLevel.label else "off"}. " +
                                    "Tap for ${if (nextOn) nextLevel.label else "off"}.",
                                tag = "quick_panel_sharpening",
                                width = chipWidth,
                                help = HELP_SHARP,
                                icon = Icons.Outlined.HighQuality
                            ) { onEvent(CaptureQuickEvent.SetSharpening(nextOn, nextLevel)) }
                        }
                        RailChip(
                            value = if (quick.denoiseEnabled) "On" else "Off",
                            label = "Denoise",
                            active = quick.denoiseEnabled,
                            enabled = enabled,
                            description = "Noise reduction ${if (quick.denoiseEnabled) "on" else "off"}. Tap to switch.",
                            tag = "quick_panel_denoise",
                            width = chipWidth,
                            help = HELP_NR,
                            icon = Icons.Rounded.Tune
                        ) { onEvent(CaptureQuickEvent.ToggleDenoise) }
                    }
                    QuickSheetTab.Lens -> {
                        // Frames for the lens in use, capped by its profile limit (a 1-frame lens has nothing to pick).
                        val maxFrames = if (quick.frameLimit > 0) quick.frameLimit else 30
                        val framesEnabled = enabled && quick.multiframeEnabled && maxFrames > 1
                        val frames = quick.frames.coerceIn(1, maxFrames)
                        val defaultFrames = com.rawr.camera.settings.model.MultiframeTuning().maxFrames.coerceIn(1, maxFrames)
                        FrameStepper(
                            frames = frames,
                            min = 1,
                            max = maxFrames,
                            enabled = framesEnabled,
                            width = chipWidth,
                            onChange = { onEvent(CaptureQuickEvent.SetMultiframeFrames(it)) },
                            onReset = { onEvent(CaptureQuickEvent.SetMultiframeFrames(defaultFrames)) }
                        )
                        RailChip(
                            value = if (quick.ownMultiframe) "On" else "Off",
                            label = "Own MF",
                            active = quick.ownMultiframe,
                            enabled = enabled && quick.multiframeEnabled,
                            description = "Own multiframe settings for this lens: ${if (quick.ownMultiframe) "on" else "off"}. Tap to switch.",
                            tag = "quick_panel_own_mf",
                            width = chipWidth,
                            help = HELP_OWN_MF,
                            icon = Icons.Outlined.BurstMode
                        ) { onEvent(CaptureQuickEvent.ToggleOwnMultiframe) }
                        RailChip(
                            value = if (quick.ownLook) "On" else "Off",
                            label = "Own Look",
                            active = quick.ownLook,
                            enabled = enabled,
                            description = "Own look for this lens: ${if (quick.ownLook) "on" else "off"}. Tap to switch.",
                            tag = "quick_panel_own_look",
                            width = chipWidth,
                            help = HELP_OWN_LOOK,
                            icon = Icons.Outlined.MovieFilter
                        ) { onEvent(CaptureQuickEvent.ToggleOwnLook) }
                    }
                    QuickSheetTab.Monitor -> {
                        if (state.captureMode == CaptureMode.Video) {
                            val stabContext = androidx.compose.ui.platform.LocalContext.current
                            var savedStab by remember {
                                mutableIntStateOf(com.rawr.camera.video.StabilizerSensor.mode(stabContext))
                            }
                            androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
                                savedStab = com.rawr.camera.video.StabilizerSensor.mode(stabContext)
                                CaptureQuickStabilizerState.mode = -1
                                onPauseOrDispose { }
                            }
                            val stab = if (CaptureQuickStabilizerState.mode >= 0) CaptureQuickStabilizerState.mode else savedStab
                            // RAW video records sensor frames directly (StabilizerEffect stays off): show RAW, unlit.
                            val stabRaw = stab > 0 &&
                                com.rawr.camera.video.VideoCodecSettings.codec == com.rawr.camera.video.VideoCodecSettings.Codec.Raw
                            val stabLabel = if (stabRaw) "RAW" else listOf("Off", "Std", "Strong")[stab.coerceIn(0, 2)]
                            RailChip(
                                value = stabLabel,
                                label = "Stab",
                                active = stab > 0 && !stabRaw,
                                enabled = enabled,
                                description = if (stabRaw) "Gyro stabilisation off in RAW video. Tap to change."
                                    else "Gyro stabilisation $stabLabel. Tap for Off, Standard, or Strong.",
                                tag = CaptureTestTags.monitorArm("stab"),
                                width = chipWidth,
                                help = HELP_STAB,
                                icon = Icons.Rounded.Videocam
                            ) {
                                val next = (stab + 1) % 3
                                com.rawr.camera.video.StabilizerSensor.setMode(stabContext, next)
                                CaptureQuickStabilizerState.mode = next
                            }
                        }
                        // Same actions as Ed's MONITORING panel (MonitorPanel.kt), as Material 3 Quick-Settings pills.
                        // Rawr 17U fork: PEAKING has three states - OFF, FOCUS (while focusing, as before), ALWAYS.
                        run {
                            val peaking = com.rawr.camera.model.OverlayMode.Peaking in state.armedOverlays
                            val always = peaking && com.rawr.camera.model.OverlayMode.PeakingAlways in state.armedOverlays
                            val value = if (always) "Always" else if (peaking) "Focus" else "Off"
                            RailChip(
                                value = value,
                                label = "Peaking",
                                active = peaking,
                                enabled = true,
                                description = "Peaking $value. Tap for off, while focusing, or always.",
                                tag = CaptureTestTags.monitorArm("peaking"),
                                width = chipWidth,
                                help = HELP_PEAKING,
                                icon = Icons.Outlined.CenterFocusStrong
                            ) {
                                dispatch(com.rawr.camera.architecture.ToggleOverlayArmed(
                                    if (peaking && !always) com.rawr.camera.model.OverlayMode.PeakingAlways
                                    else com.rawr.camera.model.OverlayMode.Peaking))
                            }
                            // Sensitivity, the same setting as Settings > Display.
                            val levels = listOf("peaking.low" to "Low", "peaking.normal" to "Normal", "peaking.high" to "High")
                            val level = levels.indexOfFirst { it.first == PeakingLevelState.id }.coerceAtLeast(0)
                            RailChip(
                                value = levels[level].second,
                                label = "Peak Lvl",
                                active = peaking,
                                enabled = true,
                                description = "Peaking sensitivity ${levels[level].second}. Tap to choose.",
                                tag = CaptureTestTags.monitorArm("peaking_level"),
                                choices = {
                                    levels.mapIndexed { i, l ->
                                        ChoiceItem(l.second, "", i == level, "peaking_level_$i") { onEvent(CaptureQuickEvent.SetPeakingSensitivity(l.first)) }
                                    }
                                },
                                width = chipWidth,
                                help = HELP_PEAK_LEVEL,
                                icon = Icons.Rounded.Tune
                            ) { onEvent(CaptureQuickEvent.SetPeakingSensitivity(levels[(level + 1) % levels.size].first)) }
                        }
                        listOf(
                            Triple("Raw HL", com.rawr.camera.model.OverlayMode.RawHighlights, HELP_RAW_HL),
                            Triple("Shadow", com.rawr.camera.model.OverlayMode.TonemapShadows, HELP_TONEMAP_S)
                        ).forEach { (label, overlay, help) ->
                            val on = overlay in state.armedOverlays
                            RailChip(
                                value = if (on) "On" else "Off",
                                label = label,
                                active = on,
                                enabled = true,
                                description = "$label overlay ${if (on) "armed" else "off"}. Tap to switch.",
                                tag = CaptureTestTags.monitorArm(overlay.name.lowercase()),
                                width = chipWidth,
                                help = help,
                                icon = when (overlay) {
                                    com.rawr.camera.model.OverlayMode.Peaking,
                                    com.rawr.camera.model.OverlayMode.PeakingAlways -> Icons.Outlined.CenterFocusStrong
                                    com.rawr.camera.model.OverlayMode.RawHighlights -> Icons.Rounded.Tonality
                                    com.rawr.camera.model.OverlayMode.TonemapShadows -> Icons.Outlined.Visibility
                                    com.rawr.camera.model.OverlayMode.FalseColor -> Icons.Outlined.Exposure
                                }
                            ) { dispatch(com.rawr.camera.architecture.ToggleOverlayArmed(overlay)) }
                        }
                        RailChip(
                            value = if (state.falseColorManual) "On" else "Off",
                            label = "False Col",
                            active = state.falseColorManual,
                            enabled = true,
                            description = "False colour ${if (state.falseColorManual) "on" else "off"}. Tap to switch.",
                            tag = CaptureTestTags.monitorArm("false_color"),
                            width = chipWidth,
                            help = HELP_FALSE_COLOR,
                            icon = Icons.Outlined.Exposure
                        ) { dispatch(com.rawr.camera.architecture.ToggleFalseColor) }
                    }
                    QuickSheetTab.Scopes -> {
                        listOf(
                            com.rawr.camera.model.ScopeType.Waveform to "Wave",
                            com.rawr.camera.model.ScopeType.Vectorscope to "Vector"
                        ).forEach { (scope, label) ->
                            val on = scope in state.activeScopes
                            RailChip(
                                value = if (on) "On" else "Off",
                                label = label,
                                active = on,
                                enabled = true,
                                description = "$label scope ${if (on) "on" else "off"}. Tap to switch.",
                                tag = CaptureTestTags.scope(scope.name),
                                width = chipWidth,
                                help = HELP_SCOPES,
                                icon = Icons.Rounded.MonitorHeart
                            ) { dispatch(com.rawr.camera.architecture.ToggleScope(scope)) }
                        }
                        val waveOn = com.rawr.camera.model.ScopeType.Waveform in state.activeScopes
                        RailChip(
                            value = when (state.waveformMode) {
                                com.rawr.camera.model.WaveformMode.Luma -> "Luma"
                                com.rawr.camera.model.WaveformMode.RgbOverlay -> "RGB"
                                com.rawr.camera.model.WaveformMode.RgbParade -> "Parade"
                            },
                            label = "Wave Mode",
                            active = false,
                            enabled = waveOn,
                            description = "Waveform mode ${state.waveformMode.name}. Tap to choose.",
                            tag = "quick_sheet_wave_mode",
                            choices = {
                                com.rawr.camera.model.WaveformMode.entries.map { m ->
                                    ChoiceItem(when (m) {
                                        com.rawr.camera.model.WaveformMode.Luma -> "LUMA"
                                        com.rawr.camera.model.WaveformMode.RgbOverlay -> "RGB"
                                        com.rawr.camera.model.WaveformMode.RgbParade -> "PARADE"
                                    }, "", m == state.waveformMode, "wave_mode_${m.name}") { dispatch(com.rawr.camera.architecture.SetWaveformMode(m)) }
                                }
                            },
                            width = chipWidth,
                            help = HELP_SCOPES,
                            icon = Icons.Rounded.Tune
                        ) { dispatch(com.rawr.camera.architecture.ToggleWaveformMode) }
                    }
                    QuickSheetTab.Vf -> {
                        listOf(
                            Triple(com.rawr.camera.settings.model.VfControl.Exposure, "Exposure", quick.showExposure),
                            Triple(com.rawr.camera.settings.model.VfControl.InfoBar, "Info Bar", quick.showInfoBar)
                        ).forEach { (control, label, on) ->
                            RailChip(
                                value = if (on) "Shown" else "Hidden",
                                label = label,
                                active = on,
                                enabled = true,
                                description = "$label controls ${if (on) "shown" else "hidden"}. Tap to switch.",
                                tag = "vf_controls_${control.name.lowercase()}",
                                width = chipWidth,
                                help = HELP_VF,
                                icon = if (control == com.rawr.camera.settings.model.VfControl.Exposure)
                                    Icons.Outlined.Exposure else Icons.Outlined.AspectRatio
                            ) { onEvent(CaptureQuickEvent.SetVfControlVisible(control, !on)) }
                        }
                        val groupings = com.rawr.camera.settings.model.LensBarGrouping.entries
                        val nextGrouping = groupings[(quick.lensBarGrouping.ordinal + 1) % groupings.size]
                        RailChip(
                            value = when (quick.lensBarGrouping) {
                                com.rawr.camera.settings.model.LensBarGrouping.Auto -> "Auto"
                                com.rawr.camera.settings.model.LensBarGrouping.Grouped -> "Grouped"
                                com.rawr.camera.settings.model.LensBarGrouping.Flat -> "All"
                            },
                            label = "Lens Bar",
                            active = false,
                            enabled = true,
                            description = "Lens bar ${quick.lensBarGrouping.name}. Tap to choose.",
                            tag = "lens_bar_grouping_cycle",
                            choices = {
                                groupings.map { g ->
                                    ChoiceItem(when (g) {
                                        com.rawr.camera.settings.model.LensBarGrouping.Auto -> "AUTO"
                                        com.rawr.camera.settings.model.LensBarGrouping.Grouped -> "GROUPED"
                                        com.rawr.camera.settings.model.LensBarGrouping.Flat -> "ALL"
                                    }, "", g == quick.lensBarGrouping, "lens_bar_grouping_${g.name}") { onEvent(CaptureQuickEvent.SetLensBarGrouping(g)) }
                                }
                            },
                            width = chipWidth,
                            help = HELP_VF,
                            icon = Icons.Rounded.CameraAlt
                        ) { onEvent(CaptureQuickEvent.SetLensBarGrouping(nextGrouping)) }
                        val sizes = com.rawr.camera.settings.model.LensBarSize.entries
                        val nextSize = sizes[(quick.lensBarSize.ordinal + 1) % sizes.size]
                        RailChip(
                            value = quick.lensBarSize.label,
                            label = "Btn Size",
                            active = false,
                            enabled = true,
                            description = "Lens button size ${quick.lensBarSize.label}. Tap to choose.",
                            tag = "lens_bar_size_cycle",
                            choices = {
                                sizes.map { s ->
                                    ChoiceItem(s.label.uppercase(), "", s == quick.lensBarSize, "lens_bar_size_${s.name}") { onEvent(CaptureQuickEvent.SetLensBarSize(s)) }
                                }
                            },
                            width = chipWidth,
                            help = HELP_VF,
                            icon = Icons.Outlined.AspectRatio
                        ) { onEvent(CaptureQuickEvent.SetLensBarSize(nextSize)) }
                    }
                }
            }
        }
            }
        }
    }
}

/** A tab of the top sheet, in the LOOK sheet's chip style. */
@Composable
internal fun SheetTabChip(text: String, active: Boolean, tag: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val haptics = LocalCaptureHaptics.current
    val tint by androidx.compose.animation.animateColorAsState(
        if (active) CaptureColors.OnAccent else Color.White.copy(alpha = .8f),
        captureColorSpec(), label = "sheet tab label"
    )
    Box(
        modifier
            .height(26.dp)
            .animatedCapturePill(active, androidx.compose.foundation.shape.RoundedCornerShape(50))
            .captureClickable(shape = CaptureTextRippleShape, role = Role.Tab) {
                haptics.selection()
                onClick()
            }
            .padding(horizontal = if (text == "✕") 10.dp else 8.dp)
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            tr(text),
            color = tint,
            fontFamily = CaptureMono,
            fontWeight = FontWeight.SemiBold,
            fontSize = if (text == "✕") 11.sp else 10.sp,
            maxLines = 1,
            style = ViewfinderTextStyle
        )
    }
}

/** RESET: this camera back to automatic (UNDO on the card); long-press offers RESET ALL CAMERAS. */
@Composable
private fun ResetChip(
    lensId: String,
    enabled: Boolean,
    width: Dp,
    onEvent: (CaptureQuickEvent) -> Unit,
    resetFrames: Int? = null
) {
    val haptics = LocalCaptureHaptics.current
    val showAction = rememberControlHelpAction()
    val lens = lensId.substringBefore(' ').ifEmpty { "This lens" }
    val undo = { what: String ->
        showAction("Reset: $what back to Auto (exposure, ISO, shutter, EV, WB, focus).", "UNDO") {
            onEvent(CaptureQuickEvent.UndoCameraControlsReset)
        }
    }
    val sheet = LocalQuickSheet.current
    Box(
        Modifier
            .then(
                if (sheet) Modifier.widthIn(min = 112.dp).height(48.dp)
                else Modifier.width(width).height(StripDimens.ParamRowHeight)
            )
            .alpha(if (enabled) 1f else .35f)
            .background(Color.Transparent)
            .quickCardSurface()
            .testTag("quick_panel_reset")
            .captureCombinedClickable(
                shape = if (sheet) RoundedCornerShape(18.dp) else CaptureTextRippleShape,
                enabled = enabled,
                role = Role.Button,
                onLongClickLabel = "Reset all cameras",
                onLongClick = {
                    haptics.longPress()
                    showAction(HELP_RESET, "RESET ALL CAMERAS") {
                        onEvent(CaptureQuickEvent.ResetCameraControls(allCameras = true))
                        undo("every camera")
                    }
                }
            ) {
                haptics.selection()
                onEvent(CaptureQuickEvent.ResetCameraControls(allCameras = false))
                resetFrames?.let { onEvent(CaptureQuickEvent.SetMultiframeFrames(it)) }
                undo(lens)
            }
            .then(if (sheet) Modifier.padding(horizontal = 14.dp) else Modifier)
            .semantics { contentDescription = "Reset $lens exposure, white balance and focus to automatic" },
        contentAlignment = if (sheet) Alignment.CenterStart else Alignment.Center
    ) {
        if (sheet) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.RestartAlt,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(
                        tr("Reset"),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1
                    )
                    Text(
                        "$lens → Auto",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
        } else {
            StripTwoLineItem(valueText = "↺ RESET", valueColor = MaterialTheme.colorScheme.primary, labelText = "$lens → AUTO")
        }
    }
}

/** FR: frames with − / + taps (long-press: help). */
@Composable
private fun FrameStepper(
    frames: Int,
    min: Int,
    max: Int,
    enabled: Boolean,
    width: Dp,
    onChange: (Int) -> Unit,
    onReset: () -> Unit = {}
) {
    val haptics = LocalCaptureHaptics.current
    val showHelp = rememberControlHelp()
    val sheet = LocalQuickSheet.current
    val colorScheme = MaterialTheme.colorScheme
    androidx.compose.foundation.layout.Row(
        Modifier
            .then(
                if (sheet) Modifier.widthIn(min = 128.dp).height(48.dp)
                else Modifier.width(width).height(StripDimens.ParamRowHeight)
            )
            .alpha(if (enabled) 1f else .35f)
            .quickCardSurface()
            .then(if (sheet) Modifier.padding(horizontal = 6.dp) else Modifier)
            .testTag("quick_panel_frames")
            .semantics { contentDescription = "Frames $frames. Use minus and plus to change." },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (sheet) Arrangement.spacedBy(4.dp) else Arrangement.Start
    ) {
        @Composable
        fun StepButton(symbol: String, target: Int) {
            val canStep = enabled && target in min..max && target != frames
            androidx.compose.foundation.layout.Box(
                Modifier
                    .then(
                        if (sheet) Modifier.size(34.dp).background(colorScheme.surfaceContainerHighest, CircleShape)
                        else Modifier.width(22.dp).fillMaxHeight()
                    )
                    .captureCombinedClickable(
                        shape = if (sheet) CircleShape else CaptureTextRippleShape,
                        enabled = canStep,
                        role = Role.Button,
                        onLongClickLabel = "Explain",
                        onLongClick = { showHelp(HELP_FRAMES) }
                    ) {
                        haptics.selection()
                        onChange(target)
                    },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    symbol,
                    color = if (canStep) colorScheme.onSurface else colorScheme.onSurfaceVariant.copy(alpha = .4f),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    style = if (sheet) MaterialTheme.typography.titleMedium else ViewfinderTextStyle
                )
            }
        }
        StepButton("−", frames - 1)
        androidx.compose.foundation.layout.Box(
            Modifier.weight(1f).fillMaxHeight()
                .captureCombinedClickable(
                    shape = if (sheet) RoundedCornerShape(12.dp) else CaptureTextRippleShape,
                    onLongClickLabel = "Explain",
                    onLongClick = { showHelp(HELP_FRAMES) },
                    onDoubleClick = {
                        if (enabled) {
                            haptics.selection()
                            onReset()
                        }
                    }
                ) {},
            contentAlignment = Alignment.Center
        ) {
            if (sheet) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        tr("Frames"),
                        style = MaterialTheme.typography.labelSmall,
                        color = colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                    AnimatedTopBarLabel(
                        text = frames.toString(),
                        color = colorScheme.onSurface,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            } else {
                StripTwoLineItem(valueText = frames.toString(), valueColor = Color.White.copy(alpha = .95f), labelText = "FR")
            }
        }
        StepButton("+", frames + 1)
    }
}

private const val HELP_PEAKING =
    "Peaking: outlines what is in focus. FOCUS shows it while you focus; ALWAYS keeps it on, also in auto focus, to see what the camera is focusing on."
private const val HELP_PEAK_LEVEL =
    "Peaking sensitivity: LOW outlines only the sharpest edges, HIGH outlines more. Same setting as Settings > Display."
private const val HELP_RAW_HL =
    "Raw highlights: marks the areas clipped in the RAW, before any tone mapping."
private const val HELP_TONEMAP_S =
    "Tonemap shadows: marks where the tone mapping crushes the shadows."
private const val HELP_FALSE_COLOR =
    "False colour: paints the image by exposure level, to judge exposure at a glance."
private const val HELP_SCOPES =
    "Scopes: waveform and vectorscope in the corner of the viewfinder. WAVE MODE cycles luma, RGB and parade."
private const val HELP_VF =
    "Viewfinder controls: which control groups show (EXPO, INFO), the lens bar layout and its button size. " +
        "Also in Settings > Display."
private const val HELP_OWN_MF =
    "Own multiframe: ON gives this lens its own merge settings and frame count (FR then changes only this " +
        "lens); OFF uses the shared ones. FR is capped by the lens limit (200 MP: 3)."
private const val HELP_RESET =
    "Reset: tap puts this camera back to Auto - exposure mode, ISO, shutter, EV, WB and focus - and the row's MTR " +
        "to Matrix and SHUT to Auto. Other cameras keep what they had. Every camera reopens as you left it, even " +
        "after closing the app."
private const val HELP_SHUT =
    "Shutter: the slowest shutter Rawr AE picks before raising ISO. AUTO uses 1/15 s (OIS keeps it sharp); " +
        "faster limits freeze motion at higher ISO. Needs Rawr AE."
private const val HELP_SHARP =
    "Sharpening: capture sharpening applied to photos (JPEG). OFF, LOW, MED, SHARP or MAX; tap to cycle."
private const val HELP_NR =
    "Noise reduction: wavelet denoise for the current mode (photo or video). Strength and detail are in Settings."
private const val HELP_OWN_LOOK =
    "Own look: ON keeps a separate profile, tone, AgX choice and film look for this lens (it starts from the " +
        "current look); OFF returns the lens to the shared look."
private const val HELP_THR =
    "Threshold: how bright a pixel must be before highlight reconstruction treats it as clipped. Lower catches " +
        "more of the highlights; 1.00 is the sensor clip point. Drag up/down; double-tap resets. Active with OPP."
private const val HELP_CMP =
    "Compression: how strongly rebuilt highlights are rolled off into white. Higher keeps more highlight " +
        "detail but flatter. Drag up/down; double-tap resets. Active with OPP."
private const val HELP_FRAMES =
    "Frames merged per multiframe photo on this lens, capped by the lens limit (200 MP: 3). With OWN MF on the " +
        "count is this lens's own; off, it is shared by the lenses without their own settings. Double-tap: default."
