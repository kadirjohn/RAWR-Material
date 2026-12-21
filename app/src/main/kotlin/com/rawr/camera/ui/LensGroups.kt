package com.rawr.camera.ui

import android.content.Context
import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.graphics.TransformOrigin
import com.rawr.camera.i18n.tr
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import com.rawr.camera.architecture.CaptureDispatch
import com.rawr.camera.architecture.SelectLens
import com.rawr.camera.model.CaptureMode
import com.rawr.camera.model.CaptureUiState
import com.rawr.camera.model.LensCapability
import com.rawr.camera.settings.model.LensBarGrouping
import com.rawr.camera.settings.model.LensDoubleTapSettings
import com.rawr.camera.ui.icons.Icons
import com.rawr.camera.ui.icons.rounded.Tune
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** "3.2x 50MP": the zoom on top, the rest below. */
internal fun splitLensName(displayName: String): Pair<String, String> {
    val name = displayName.trim()
    val split = name.indexOf(' ')
    return if (split > 0) name.substring(0, split) to name.substring(split + 1).trim() else name to ""
}

/** Lens button content: dynamic M3 Expressive capsule node with animated tonal fill and centered text. */
private val LensVividRed = Color(0xFFE61924)
private val LensTrackDark = Color(0xFF141416)
private val LensVariantDark = Color(0xFF1C1C20)
private val LensSquircleShape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp)
private val LensTrackSquircleShape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp)

@Composable
internal fun LensButtonFace(
    displayName: String,
    selected: Boolean,
    enabled: Boolean,
    state: CaptureUiState,
    modifier: Modifier = Modifier,
    outlined: Boolean = false,
    drawBacking: Boolean = true,
    onVariantSurface: Boolean = false
) {
    val shape = LensSquircleShape
    val filled = selected && !outlined
    val boxed = drawBacking && (CapturePalette.valueBackgrounds || filled || selected)
    val (top, bottom) = splitLensName(displayName)
    val dim = if (enabled) 1f else .5f
    val containerColor by animateColorAsState(
        when {
            !boxed -> Color.Transparent
            filled -> LensVividRed.copy(alpha = dim)
            selected -> LensVividRed.copy(alpha = .28f * dim)
            onVariantSurface -> Color.Transparent
            else -> Color.Transparent
        },
        captureColorSpec(),
        label = "group lens container"
    )
    val topColor by animateColorAsState(
        when {
            filled -> Color.White
            selected -> Color.White
            else -> Color.White.copy(alpha = .92f)
        }.copy(alpha = dim),
        captureColorSpec(),
        label = "group lens label"
    )
    val detailColor by animateColorAsState(
        when {
            filled -> Color.White.copy(alpha = .94f)
            selected -> Color.White.copy(alpha = .90f)
            else -> Color.White.copy(alpha = .78f)
        }.copy(alpha = dim),
        captureColorSpec(),
        label = "group lens detail"
    )
    val scale = state.lensBarSize.scale
    val landscape = state.orientation == com.rawr.camera.model.Orientation.Landscape
    val hPad by animateDpAsState(
        targetValue = when {
            landscape -> 5.dp
            selected -> 13.dp
            else -> 9.dp
        },
        animationSpec = expressiveSpatialSpring(),
        label = "group lens padding"
    )
    val pillMinWidth by animateDpAsState(
        targetValue = (if (landscape) 42.dp else 44.dp) * scale,
        animationSpec = panelSpring(),
        label = "group lens width"
    )
    val pillHeight by animateDpAsState(
        targetValue = (if (landscape) 44.dp else 36.dp) * scale,
        animationSpec = panelSpring(),
        label = "group lens height"
    )
    val topFontSp = if (scale > 1.05f) 14.sp else 13.sp
    val bottomFontSp = if (scale > 1.05f) 9.5.sp else 9.sp
    Surface(
        shape = shape,
        color = containerColor,
        contentColor = topColor,
        border = if (selected && outlined) BorderStroke(1.5.dp, LensVividRed.copy(alpha = dim)) else null,
        modifier = Modifier
            .widthIn(min = pillMinWidth)
            .height(pillHeight)
            .then(modifier)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(0.5.dp, Alignment.CenterVertically),
                modifier = Modifier
                    .uprightPanelInLandscape(state.orientation)
                    .padding(horizontal = hPad)
            ) {
                Text(
                    tr(top),
                    color = topColor,
                    style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                    fontSize = topFontSp,
                    lineHeight = (topFontSp.value + 1.5f).sp,
                    textAlign = TextAlign.Center,
                    maxLines = 1
                )
                if (bottom.isNotEmpty()) {
                    Text(
                        tr(bottom),
                        color = detailColor,
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.SemiBold,
                        fontSize = bottomFontSp,
                        lineHeight = (bottomFontSp.value + 1f).sp,
                        textAlign = TextAlign.Center,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

/**
 * One Material 3 squircle button per physical lens (optical group). Optical variants open in a
 * horizontal Material 3 strip above the lens bar (never a vertical menu) with rapid open/close stability.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun LensGroupSelector(
    state: CaptureUiState,
    dispatch: CaptureDispatch,
    modifier: Modifier,
    enabled: Boolean = true,
    onOpenLensSettings: (String) -> Unit = {}
) {
    val haptics = LocalCaptureHaptics.current
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("rawr_lens_groups", Context.MODE_PRIVATE) }
    remember(context) {
        LensDoubleTapSettings.load(context)
        true
    }
    val doubleTapVariants = LensDoubleTapSettings.enabled
    val singleTapVariants = LensDoubleTapSettings.singleTap
    // Rawr 17U fork: one tele button - the 3.2x lenses are the 4.3x ones at 75 mm (TeleOpticalZoom).
    // Rawr 17U fork, U6: held sideways only the lenses of the side in use (back or front) are on the row; the camera
    // switch at its end (LensAndDcpSelector) changes side.
    val lenses = lensesOnRow(state)
    val density = LocalDensity.current
    val containerWidthPx = LocalWindowInfo.current.containerSize.width
    val maxWidthDp = (with(density) { containerWidthPx.toDp().value.toInt() } - 24).coerceAtLeast(120)
    // Rawr 17U fork: the MULTI button takes a slot on the 17 Ultra's photo row.
    val extraSlots = if (android.os.Build.DEVICE == "nezha" && state.captureMode == CaptureMode.Photo) 1 else 0
    val flatFits = (lenses.size + extraSlots) * ((58 * state.lensBarSize.scale) + 6) <= maxWidthDp
    val flat = when (state.lensBarGrouping) {
        LensBarGrouping.Flat -> true
        LensBarGrouping.Grouped -> false
        LensBarGrouping.Auto -> flatFits
    }
    val groups: List<Pair<String, List<LensCapability>>> = remember(lenses, flat) {
        if (flat) lenses.map { ("lens:" + it.id) to listOf(it) }
        else lenses.groupBy { it.group.ifBlank { "lens:" + it.id } }.toList()
    }
    val selectedGroup = groups.firstOrNull { (_, members) -> members.any { it.id == state.selectedLensId } }?.first
    LaunchedEffect(state.selectedLensId, selectedGroup) {
        if (selectedGroup != null) prefs.edit { putString(selectedGroup, state.selectedLensId) }
    }
    var expandedGroup by remember { mutableStateOf<String?>(null) }
    val tapScope = rememberCoroutineScope()
    var popupTouch by remember { mutableIntStateOf(0) }
    LaunchedEffect(expandedGroup, popupTouch) {
        if (expandedGroup != null) {
            delay(3500)
            expandedGroup = null
        }
    }
    if (!enabled && expandedGroup != null) expandedGroup = null
    LaunchedEffect(expandedGroup) {
        TeleZoomSheetState.lensPopupOpen = expandedGroup != null
        if (expandedGroup != null) {
            SliderBar.close()
            TeleZoomSheetState.open = false
        }
    }

    val colorScheme = MaterialTheme.colorScheme
    val landscape = state.orientation == com.rawr.camera.model.Orientation.Landscape
    val nodeShape = LensSquircleShape
    val trackShape = LensTrackSquircleShape
    val trackColor = if (LocalDeckOverlay.current) {
        LensTrackDark.copy(alpha = 0.88f)
    } else {
        LensTrackDark
    }
    val buttonHeight = (if (landscape) 44.dp else 36.dp) * state.lensBarSize.scale
    val variantRowOffsetPx = with(LocalDensity.current) {
        (buttonHeight + 14.dp).roundToPx()
    }
    var renderedGroup by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(expandedGroup) {
        if (expandedGroup != null) {
            renderedGroup = expandedGroup
        } else if (renderedGroup != null) {
            delay(130L)
            renderedGroup = null
        }
    }
    // Customised viewfinder (dock layout): the lenses in the order set with EDIT, the hidden ones left out - the
    // lens in use stays on the row even when hidden.
    val nightOn by com.rawr.camera.night.NightSettings.modeOn.collectAsState()
    val lensMode = DockLayout.modeKey(state.captureMode == CaptureMode.Video, nightOn)
    val groupMap = groups.toMap()
    val multiOn = android.os.Build.DEVICE == "nezha" && state.captureMode == CaptureMode.Photo
    val entries = groups.map { it.first } + (if (multiOn) listOf("multi") else emptyList())
    val visibleIds = (if (DockLayout.on) DockLayout.ordered(lensMode, "lens", entries) { it } else entries)
        .filter { !DockLayout.on || DockLayout.editing || it == selectedGroup || !DockLayout.isHidden(lensMode, it) }
    Surface(
        shape = trackShape,
        color = trackColor,
        border = BorderStroke(1.dp, Color.White.copy(alpha = .12f)),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()).padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            visibleIds.forEach { key ->
                androidx.compose.runtime.key(key) {
                    DockEditable(lensMode, "lens", key, visibleIds) {
                        if (key == "multi") {
                            // Rawr 17U fork: MULTI opens the multi-lens camera (0.6x, 1x and 3.2x at once, a DNG from each). Photo only,
                            // Xiaomi 17 Ultra only. Idea from Tadi Channel (Telegram) and Google's android/camera-samples.
                            val multiInteraction = remember { MutableInteractionSource() }
                            LensButtonFace(
                                displayName = "Multi 3 lenses",
                                selected = false,
                                enabled = enabled,
                                state = state,
                                modifier = Modifier
                                    .testTag("capture_multi_lens")
                                    .clip(nodeShape)
                                    .capturePressDim(multiInteraction, pressedScale = 0.91f)
                                    .then(
                                        if (enabled) Modifier.combinedClickable(
                                            interactionSource = multiInteraction,
                                            indication = ripple(bounded = true),
                                            onClick = {
                                                haptics.selection()
                                                context.startActivity(
                                                    android.content.Intent(context, com.rawr.camera.multi.MultiLensActivity::class.java)
                                                )
                                            }
                                        ) else Modifier
                                    )
                                    .semantics { contentDescription = "Multi-lens camera" }
                            )
                        } else {
            val members = groupMap.getValue(key)
            val isActive = key == selectedGroup
            val isTargetOpen = expandedGroup == key
            val tapClock = remember(key) { LensTapClock() }
            val interactionSource = remember(key) { MutableInteractionSource() }
            val shown = members.firstOrNull { it.id == state.selectedLensId }
                ?: members.firstOrNull { it.id == prefs.getString(key, null) }
                ?: members.first()
            Box {
                LensButtonFace(
                    displayName = com.rawr.camera.model.TeleOpticalZoom.displayName(shown, state.teleZoomMm),
                    selected = isActive,
                    enabled = enabled,
                    state = state,
                    drawBacking = true,
                    modifier = Modifier
                        .testTag(CaptureTestTags.lens(shown.id))
                        .clip(nodeShape)
                        .capturePressDim(interactionSource, pressedScale = 0.91f)
                        .then(
                            if (enabled) {
                                Modifier.combinedClickable(
                                    interactionSource = interactionSource,
                                    indication = ripple(bounded = true),
                                    onLongClickLabel = "${shown.displayName} lens settings",
                                    onLongClick = {
                                        tapClock.pending?.cancel()
                                        haptics.selection()
                                        expandedGroup = null
                                        onOpenLensSettings(shown.id)
                                    },
                                    onClick = {
                                        haptics.selection()
                                        val now = SystemClock.uptimeMillis()
                                        val gap = now - tapClock.last
                                        tapClock.pending?.cancel()
                                        if (expandedGroup == key) {
                                            expandedGroup = null
                                        } else if (tapClock.dismissedAt > 0L && now - tapClock.dismissedAt < 140L) {
                                            tapClock.dismissedAt = 0L
                                        } else if (isActive && singleTapVariants && members.size > 1) {
                                            // Rawr 17U fork (Oppo style; option off by default): a tap on the lens in
                                            // use steps to its next variant at once, no list.
                                            expandedGroup = null
                                            if (now - tapClock.selectedAt < DOUBLE_TAP_MS) {
                                                tapClock.selectedAt = 0L
                                            } else {
                                                val i = members.indexOfFirst { it.id == state.selectedLensId }
                                                dispatch(SelectLens(members[(i + 1).mod(members.size)].id))
                                            }
                                        } else if (isActive && doubleTapVariants && members.size > 1) {
                                            if (now - tapClock.selectedAt < DOUBLE_TAP_MS) {
                                                tapClock.selectedAt = 0L
                                            } else if (gap < DOUBLE_TAP_MS) {
                                                tapClock.last = 0L
                                                expandedGroup = null
                                                val i = members.indexOfFirst { it.id == state.selectedLensId }
                                                dispatch(SelectLens(members[(i + 1).mod(members.size)].id))
                                            } else {
                                                tapClock.last = now
                                                tapClock.pending = tapScope.launch {
                                                    delay(DOUBLE_TAP_MS)
                                                    if (expandedGroup != key) expandedGroup = key
                                                }
                                            }
                                        } else if (isActive) {
                                            if (members.size > 1) expandedGroup = key
                                        } else {
                                            tapClock.last = 0L
                                            tapClock.selectedAt = now
                                            expandedGroup = null
                                            dispatch(SelectLens(shown.id))
                                        }
                                    }
                                )
                            } else {
                                Modifier
                            }
                        )
                        .semantics {
                            contentDescription = "Lens ${shown.displayName}" +
                                (if (members.size > 1) ", ${members.size} variants" else "") +
                                if (enabled) ". Long press for settings." else " (unavailable while recording)"
                            role = Role.RadioButton
                            selected = isActive
                            if (!enabled) disabled()
                        }
                )
                if (members.size > 1 && renderedGroup == key) {
                    val variantTrayShape = LensTrackSquircleShape
                    Popup(
                        alignment = Alignment.BottomCenter,
                        offset = IntOffset(0, -variantRowOffsetPx),
                        properties = PopupProperties(focusable = true),
                        onDismissRequest = {
                            tapClock.pending?.cancel()
                            tapClock.dismissedAt = SystemClock.uptimeMillis()
                            expandedGroup = null
                        }
                    ) {
                        ApplyWindowPeakRefreshRate()
                        androidx.compose.animation.AnimatedVisibility(
                            visible = isTargetOpen,
                            enter = fadeIn(tween(150)) +
                                scaleIn(
                                    expressiveSpatialSpring(),
                                    initialScale = .88f,
                                    transformOrigin = TransformOrigin(0.5f, 1f)
                                ) +
                                expandHorizontally(expressiveSpatialSpring(), expandFrom = Alignment.CenterHorizontally),
                            exit = fadeOut(tween(110)) +
                                scaleOut(
                                    tween(110),
                                    targetScale = .92f,
                                    transformOrigin = TransformOrigin(0.5f, 1f)
                                )
                        ) {
                            var tuneTick by remember { mutableIntStateOf(0) }
                            Surface(
                                shape = variantTrayShape,
                                color = LensVariantDark.copy(alpha = .98f),
                                tonalElevation = 0.dp,
                                shadowElevation = 8.dp,
                                border = BorderStroke(1.dp, Color.White.copy(alpha = .16f))
                            ) {
                                Row(
                                    modifier = Modifier
                                        .horizontalScroll(rememberScrollState())
                                        .padding(5.dp),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    members.forEach { variant ->
                                        val current = variant.id == state.selectedLensId
                                        val label = com.rawr.camera.model.TeleOpticalZoom.displayName(
                                            variant,
                                            state.teleZoomMm
                                        )
                                        val variantInteraction = remember(variant.id) { MutableInteractionSource() }
                                        LensButtonFace(
                                            displayName = label,
                                            selected = current,
                                            enabled = true,
                                            state = state,
                                            drawBacking = true,
                                            onVariantSurface = true,
                                            modifier = Modifier
                                                .testTag(CaptureTestTags.lens(variant.id) + "_variant")
                                                .clip(nodeShape)
                                                .capturePressDim(variantInteraction, pressedScale = 0.91f)
                                                .combinedClickable(
                                                    interactionSource = variantInteraction,
                                                    indication = ripple(bounded = true),
                                                    onLongClickLabel = "${variant.displayName} lens settings",
                                                    onLongClick = {
                                                        popupTouch++
                                                        haptics.selection()
                                                        expandedGroup = null
                                                        onOpenLensSettings(variant.id)
                                                    },
                                                    onClick = {
                                                        popupTouch++
                                                        haptics.selection()
                                                        expandedGroup = null
                                                        if (!current) dispatch(SelectLens(variant.id))
                                                    }
                                                )
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            tuneTick++
                                            popupTouch++
                                            haptics.selection()
                                            expandedGroup = null
                                            onOpenLensSettings(shown.id)
                                        },
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Tune,
                                            contentDescription = "${shown.displayName} settings",
                                            tint = colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp).animateIconPopOnTap(tuneTick)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
                        }
                    }
                }
            }
        }
    }
}

/** Rawr 17U fork: front lenses by the same rule the grip zoom uses (id starting "Front" or group "front"). */
internal fun LensCapability.isFrontLens(): Boolean =
    id.startsWith("Front", ignoreCase = true) || group.equals("front", ignoreCase = true)

/** Rawr 17U fork, U6: held sideways the lens row splits by side when the phone has lenses on both. */
internal fun lensSideSplit(state: CaptureUiState): Boolean {
    val all = com.rawr.camera.model.TeleOpticalZoom.visibleLenses(state.capabilities.lenses)
    return PanelPlace.sideways && all.any { it.isFrontLens() } && all.any { !it.isFrontLens() }
}

internal fun lensesOnRow(state: CaptureUiState): List<LensCapability> {
    val all = com.rawr.camera.model.TeleOpticalZoom.visibleLenses(state.capabilities.lenses)
    if (!lensSideSplit(state)) return all
    val onFront = all.firstOrNull { it.id == state.selectedLensId }?.isFrontLens() ?: false
    return all.filter { it.isFrontLens() == onFront }
}

/**
 * Rawr 17U fork, U6: the camera switch at the end of the lens row held sideways. Each side remembers the lens it was
 * left on; with two or more front entries the row then shows them all.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun CameraSideSwitch(state: CaptureUiState, dispatch: CaptureDispatch, enabled: Boolean) {
    val haptics = LocalCaptureHaptics.current
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("rawr_lens_groups", Context.MODE_PRIVATE) }
    val all = com.rawr.camera.model.TeleOpticalZoom.visibleLenses(state.capabilities.lenses)
    val current = all.firstOrNull { it.id == state.selectedLensId }
    val onFront = current?.isFrontLens() ?: false
    LaunchedEffect(state.selectedLensId) {
        if (current != null) prefs.edit { putString(if (onFront) "side:front" else "side:back", current.id) }
    }
    val colorScheme = MaterialTheme.colorScheme
    var flipTick by remember { mutableIntStateOf(0) }
    val interaction = remember { MutableInteractionSource() }
    val shape = androidx.compose.foundation.shape.CircleShape
    val containerColor by animateColorAsState(
        if (onFront) colorScheme.primaryContainer else colorScheme.surfaceContainerHigh,
        captureColorSpec(),
        label = "side switch container"
    )
    val iconColor by animateColorAsState(
        when {
            !enabled -> colorScheme.onSurfaceVariant.copy(alpha = 0.40f)
            onFront -> colorScheme.onPrimaryContainer
            else -> colorScheme.onSurface
        },
        captureColorSpec(),
        label = "side switch icon"
    )
    Surface(
        shape = shape,
        color = containerColor,
        contentColor = iconColor,
        modifier = Modifier
            .size(40.dp)
            .clip(shape)
            .capturePressDim(interaction, pressedScale = 0.90f)
            .then(
                if (enabled) {
                    Modifier.combinedClickable(
                        interactionSource = interaction,
                        indication = ripple(bounded = true),
                        onClick = {
                            flipTick++
                            haptics.selection()
                            val other = all.filter { it.isFrontLens() != onFront }
                            val target = other.firstOrNull {
                                it.id == prefs.getString(if (onFront) "side:back" else "side:front", null)
                            } ?: other.firstOrNull { it.id.startsWith("1x") } ?: other.firstOrNull()
                            if (target != null) dispatch(SelectLens(target.id))
                        }
                    )
                } else Modifier
            )
            .semantics { contentDescription = if (onFront) "Switch to the back camera" else "Switch to the front camera" }
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                CameraSwitchIcon,
                contentDescription = null,
                tint = iconColor,
                modifier = Modifier.size(21.dp).animateFlip180OnTap(flipTick)
            )
        }
    }
}

/** Material "cameraswitch" (outlined, 24 dp): a camera body between two turning arrows. */
private val CameraSwitchIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "CameraSwitch",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).addPath(
        pathData = addPathNodes(
            "M16,7h-1l-1,-1h-4L9,7H8C6.9,7 6,7.9 6,9v6c0,1.1 0.9,2 2,2h8c1.1,0 2,-0.9 2,-2V9C18,7.9 17.1,7 16,7z" +
                "M16,15H8V9h1.83l1,-1h2.34l1,1H16V15z" +
                "M12,14c1.1,0 2,-0.9 2,-2c0,-1.1 -0.9,-2 -2,-2s-2,0.9 -2,2C10,13.1 10.9,14 12,14z" +
                "M8.57,0.52L13.05,5l1.41,-1.41l-1.54,-1.54C17.7,2.46 21.53,6.24 21.94,11h1.5C22.93,4.33 16.06,-0.48 8.57,0.52z" +
                "M9.54,20.41l1.54,1.54C6.3,21.54 2.47,17.76 2.06,13H0.56c0.51,6.67 7.38,11.48 14.87,10.48L10.95,19L9.54,20.41z"
        ),
        fill = SolidColor(Color.Black)
    ).build()
}

/** Rawr 17U fork: the lens button's double-tap timing, kept outside the click modifier (see LensGroupSelector). */
private class LensTapClock {
    var last = 0L
    var selectedAt = 0L
    var dismissedAt = 0L
    var pending: Job? = null
}

private const val DOUBLE_TAP_MS = 300L
