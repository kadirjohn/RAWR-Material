package com.rawr.camera.ui

import android.content.Context
import android.os.SystemClock
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import com.rawr.camera.architecture.CaptureDispatch
import com.rawr.camera.architecture.SelectLens
import com.rawr.camera.model.CaptureUiState
import com.rawr.camera.model.LensCapability
import com.rawr.camera.settings.model.LensBarGrouping
import com.rawr.camera.settings.model.LensDoubleTapSettings
import com.rawr.camera.ui.icons.Icons
import com.rawr.camera.ui.icons.rounded.ArrowDropDown
import com.rawr.camera.ui.icons.rounded.Check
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

/** Lens button content: native Material 3 pill with Material typography and animated active tint. */
@Composable
internal fun LensButtonFace(
    displayName: String,
    selected: Boolean,
    enabled: Boolean,
    state: CaptureUiState,
    modifier: Modifier = Modifier,
    outlined: Boolean = false,
    moreVariants: Boolean = false,
    variantsExpanded: Boolean = false,
    drawBacking: Boolean = true,
    onVariantSurface: Boolean = false
) {
    val shape = CircleShape
    val filled = selected && !outlined
    val boxed = drawBacking && (CapturePalette.valueBackgrounds || filled || selected)
    val (top, bottom) = splitLensName(displayName)
    val dim = if (enabled) 1f else .5f
    val unselectedContainer = if (onVariantSurface) {
        MaterialTheme.colorScheme.surfaceContainerHighest
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val containerColor by animateColorAsState(
        when {
            !boxed -> Color.Transparent
            filled -> CaptureColors.Accent.copy(alpha = dim)
            selected -> MaterialTheme.colorScheme.secondaryContainer
            else -> unselectedContainer.copy(alpha = if (enabled) .85f else .45f)
        },
        captureColorSpec(),
        label = "group lens container"
    )
    val topColor by animateColorAsState(
        when {
            filled -> CaptureColors.OnAccent
            selected -> CaptureColors.AccentSoft
            else -> MaterialTheme.colorScheme.onSurface
        }.copy(alpha = dim),
        captureColorSpec(),
        label = "group lens label"
    )
    val detailColor by animateColorAsState(
        when {
            filled -> CaptureColors.OnAccentSoft
            selected -> CaptureColors.AccentSoft
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        }.copy(alpha = dim),
        captureColorSpec(),
        label = "group lens detail"
    )
    val elevation by animateDpAsState(
        if (boxed && filled) 2.dp else 0.dp,
        snappySpring(),
        label = "group lens elevation"
    )
    val arrowRotation by animateFloatAsState(
        if (variantsExpanded) 180f else 0f,
        snappySpring(),
        label = "lens variant arrow"
    )
    val scale = state.lensBarSize.scale
    Surface(
        shape = shape,
        color = containerColor,
        contentColor = topColor,
        tonalElevation = if (boxed && !filled) 1.dp else 0.dp,
        shadowElevation = elevation,
        modifier = Modifier
            .widthIn(min = 58.dp * scale)
            .height(40.dp * scale)
            .then(modifier)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .padding(horizontal = 12.dp)
                    .uprightInLandscape(state.orientation)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(1.dp)
                ) {
                    Text(
                        top,
                        color = topColor,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                        fontSize = 13.5.sp,
                        lineHeight = 16.sp,
                        maxLines = 1
                    )
                    if (moreVariants) {
                        Icon(
                            imageVector = Icons.Rounded.ArrowDropDown,
                            contentDescription = null,
                            tint = detailColor,
                            modifier = Modifier
                                .size(15.dp)
                                .graphicsLayer { rotationZ = arrowRotation }
                        )
                    }
                }
                if (bottom.isNotEmpty()) {
                    Text(
                        bottom,
                        color = detailColor,
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 9.sp,
                        lineHeight = 10.sp,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

/**
 * One pill per physical lens (optical group). Uses native Material 3 pills inside a tonal capsule
 * track and a native Material 3 [DropdownMenu] for optical variants, eliminating popup teardown
 * flicker on rapid open/close taps.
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
    val lenses = lensesOnRow(state)
    val maxWidthDp = LocalConfiguration.current.screenWidthDp - 24
    val flatFits = lenses.size * ((58 * state.lensBarSize.scale) + 6) <= maxWidthDp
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

    val trackBoxed = CapturePalette.valueBackgrounds
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = if (trackBoxed) MaterialTheme.colorScheme.surfaceContainer.copy(alpha = .88f) else Color.Transparent,
        tonalElevation = if (trackBoxed) 2.dp else 0.dp
    ) {
        Row(
            Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 4.dp, vertical = 3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            groups.forEach { (key, members) ->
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
                        moreVariants = members.size > 1,
                        variantsExpanded = isTargetOpen,
                        drawBacking = true,
                        modifier = Modifier
                            .testTag(CaptureTestTags.lens(shown.id))
                            .clip(CircleShape)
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
                                                // Already open: close immediately cleanly without blocking rapid re-open.
                                                expandedGroup = null
                                            } else if (tapClock.dismissedAt > 0L && now - tapClock.dismissedAt < 80L) {
                                                // Swallow paired UP from an outside-tap dismissal on the DropdownMenu.
                                                tapClock.dismissedAt = 0L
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
                    if (members.size > 1) {
                        DropdownMenu(
                            expanded = isTargetOpen,
                            onDismissRequest = {
                                tapClock.pending?.cancel()
                                tapClock.dismissedAt = SystemClock.uptimeMillis()
                                expandedGroup = null
                            },
                            shape = RoundedCornerShape(20.dp),
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            tonalElevation = 6.dp,
                            shadowElevation = 8.dp
                        ) {
                            members.forEach { variant ->
                                val current = variant.id == state.selectedLensId
                                val label = com.rawr.camera.model.TeleOpticalZoom.displayName(
                                    variant,
                                    state.teleZoomMm
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            label,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = if (current) FontWeight.SemiBold else FontWeight.Medium,
                                            color = if (current) CaptureColors.AccentSoft
                                            else MaterialTheme.colorScheme.onSurface
                                        )
                                    },
                                    leadingIcon = if (current) {
                                        {
                                            Icon(
                                                imageVector = Icons.Rounded.Check,
                                                contentDescription = null,
                                                tint = CaptureColors.AccentSoft,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    } else null,
                                    trailingIcon = {
                                        IconButton(
                                            onClick = {
                                                haptics.selection()
                                                expandedGroup = null
                                                onOpenLensSettings(variant.id)
                                            },
                                            modifier = Modifier.size(32.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Tune,
                                                contentDescription = "${variant.displayName} settings",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    },
                                    onClick = {
                                        popupTouch++
                                        haptics.selection()
                                        expandedGroup = null
                                        if (!current) dispatch(SelectLens(variant.id))
                                    },
                                    modifier = Modifier.testTag(CaptureTestTags.lens(variant.id) + "_variant")
                                )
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
    val shape = CircleShape
    val containerColor by animateColorAsState(
        if (onFront) CaptureColors.Accent else MaterialTheme.colorScheme.surfaceContainerHigh,
        captureColorSpec(),
        label = "side switch container"
    )
    Surface(
        shape = shape,
        color = containerColor,
        contentColor = if (onFront) CaptureColors.OnAccent else MaterialTheme.colorScheme.onSurface,
        tonalElevation = if (onFront) 0.dp else 2.dp,
        shadowElevation = if (onFront) 2.dp else 0.dp,
        modifier = Modifier
            .size(40.dp)
            .clip(shape)
            .then(
                if (enabled) {
                    val interaction = remember { MutableInteractionSource() }
                    Modifier.combinedClickable(
                        interactionSource = interaction,
                        indication = ripple(bounded = true),
                        onClick = {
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
                tint = when {
                    !enabled -> CaptureColors.Muted
                    onFront -> CaptureColors.OnAccent
                    else -> MaterialTheme.colorScheme.onSurface
                },
                modifier = Modifier.size(22.dp)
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
