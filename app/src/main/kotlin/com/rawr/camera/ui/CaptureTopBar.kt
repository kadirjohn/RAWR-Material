package com.rawr.camera.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.rawr.camera.architecture.CancelSelfTimer
import com.rawr.camera.architecture.CaptureDispatch
import com.rawr.camera.architecture.CycleOutputFormat
import com.rawr.camera.architecture.CycleSelfTimer
import com.rawr.camera.architecture.CycleVideoFps
import com.rawr.camera.architecture.CycleVideoResolution
import com.rawr.camera.architecture.SetPhotoAspect
import com.rawr.camera.architecture.SetVideoAspect
import com.rawr.camera.architecture.ToggleMonitorPanel
import com.rawr.camera.architecture.ToggleVideoLog
import com.rawr.camera.architecture.ToggleWhiteBalancePanel
import com.rawr.camera.model.CaptureMode
import com.rawr.camera.model.CaptureOutputFormat
import com.rawr.camera.model.CaptureUiState
import com.rawr.camera.model.Orientation
import com.rawr.camera.model.PhotoAspect
import com.rawr.camera.model.PriorityToggleStyle
import com.rawr.camera.model.WhiteBalanceMode
import com.rawr.camera.model.effectiveVideoFps
import com.rawr.camera.settings.SettingsActivity
import com.rawr.camera.settings.model.SelfTimer
import com.rawr.camera.settings.model.SettingsSection
import com.rawr.camera.ui.icons.Icons
import com.rawr.camera.ui.icons.outlined.AspectRatio
import com.rawr.camera.ui.icons.outlined.Hd
import com.rawr.camera.ui.icons.outlined.HighQuality
import com.rawr.camera.ui.icons.outlined.MovieFilter
import com.rawr.camera.ui.icons.outlined.Settings
import com.rawr.camera.ui.icons.outlined.SlowMotionVideo
import com.rawr.camera.ui.icons.outlined.Thermostat
import com.rawr.camera.ui.icons.outlined.Timer
import com.rawr.camera.ui.icons.outlined.TimerOff
import com.rawr.camera.ui.icons.outlined.Visibility
import com.rawr.camera.video.VideoAspect
import com.rawr.camera.video.VideoCodecSettings
import com.rawr.camera.video.VideoResolutionMode

@Composable
internal fun CaptureTopBar(
    state: CaptureUiState,
    dispatch: CaptureDispatch,
    onOpenSettings: () -> Unit,
    videoLocked: Boolean = false,
    /** Some viewfinder control group is hidden: the eye stays lit so it is easy to bring them back. */
    vfControlsHidden: Boolean = false,
    /**
     * Rawr 17U fork: the bar is turned as a whole (held sideways, along the top of the picture as the phone is held):
     * its buttons are laid out upright and do not turn on their own.
     */
    turned: Boolean = false,
    background: Color = Color.Unspecified
) {
    val haptics = LocalCaptureHaptics.current
    val o = if (turned) Orientation.Portrait else state.orientation
    val colorScheme = MaterialTheme.colorScheme
    val resolvedBg = if (background != Color.Unspecified) {
        background
    } else if (turned) {
        colorScheme.surfaceContainerLow.copy(alpha = 0.90f)
    } else {
        colorScheme.background
    }
    val pillScroll = rememberScrollState()
    var wbTick by remember { mutableIntStateOf(0) }
    var viewTick by remember { mutableIntStateOf(0) }
    var settingsTick by remember { mutableIntStateOf(0) }

    Row(
        Modifier
            .fillMaxWidth()
            .background(resolvedBg, if (turned) RoundedCornerShape(18.dp) else RectangleShape)
            .height(CaptureDimens.TopBarHeight)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Left zone: mode-specific M3 Expressive tonal pill buttons (scrollable when Video's 6 pills exceed width).
        Row(
            Modifier
                .weight(1f)
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                .drawWithContent {
                    drawContent()
                    val fadePx = 18.dp.toPx()
                    if (pillScroll.canScrollForward && size.width > fadePx) {
                        drawRect(
                            brush = Brush.horizontalGradient(
                                colors = listOf(Color.Black, Color.Transparent),
                                startX = size.width - fadePx,
                                endX = size.width
                            ),
                            topLeft = Offset(size.width - fadePx, 0f),
                            size = Size(fadePx, size.height),
                            blendMode = BlendMode.DstIn
                        )
                    }
                    if (pillScroll.canScrollBackward && size.width > fadePx) {
                        drawRect(
                            brush = Brush.horizontalGradient(
                                colors = listOf(Color.Transparent, Color.Black),
                                startX = 0f,
                                endX = fadePx
                            ),
                            topLeft = Offset.Zero,
                            size = Size(fadePx, size.height),
                            blendMode = BlendMode.DstIn
                        )
                    }
                }
                .horizontalScroll(pillScroll),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (state.captureMode == CaptureMode.Video) {
                val rawCodec = VideoCodecSettings.codec == VideoCodecSettings.Codec.Raw
                val shownResolution = if (rawCodec) VideoResolutionMode.OPEN_GATE else state.videoResolution
                var resTick by remember { mutableIntStateOf(0) }
                TopBarTonalPill(
                    label = shownResolution.topBarLabel(),
                    icon = shownResolution.topBarIcon(),
                    iconModifier = Modifier.animateIconPopOnTap(resTick),
                    active = shownResolution == VideoResolutionMode.OPEN_GATE && !rawCodec,
                    enabled = !videoLocked && !rawCodec,
                    orientation = o,
                    testTag = CaptureTestTags.TOPBAR_VIDEO_RESOLUTION,
                    description = if (rawCodec) "RAW video records Open Gate."
                    else "Video resolution ${state.videoResolution.label}. Tap to change.",
                    onClick = {
                        resTick++
                        haptics.selection()
                        dispatch(CycleVideoResolution)
                    }
                )
                VideoAspectTopBarChoice(state = state, dispatch = dispatch, enabled = !videoLocked, turned = turned)
                var fpsTick by remember { mutableIntStateOf(0) }
                TopBarTonalPill(
                    label = "${state.effectiveVideoFps()}",
                    icon = Icons.Outlined.SlowMotionVideo,
                    iconModifier = Modifier.animateIconPopOnTap(fpsTick),
                    active = false,
                    enabled = !videoLocked,
                    orientation = o,
                    testTag = CaptureTestTags.TOPBAR_VIDEO_FPS,
                    description = "Video frame rate ${state.effectiveVideoFps()} fps. Tap to change.",
                    onClick = {
                        fpsTick++
                        haptics.selection()
                        dispatch(CycleVideoFps)
                    }
                )
                TopBarTonalPill(
                    label = "LOG",
                    active = state.videoLogEnabled,
                    enabled = !videoLocked,
                    orientation = o,
                    testTag = CaptureTestTags.TOPBAR_VIDEO_LOG,
                    description = "LOG recording",
                    extraSemantics = {
                        role = Role.Switch
                        toggleableState = ToggleableState(state.videoLogEnabled)
                    },
                    onClick = {
                        haptics.selection()
                        dispatch(ToggleVideoLog)
                    }
                )
                VideoFormatChoice(videoLocked = videoLocked, orientation = o)
                SelfTimerTopBarChoice(state = state, dispatch = dispatch, orientation = o)
                FlashTopBarButton(state = state, orientation = o)
            } else {
                val dngOnly = state.capabilities.dngOnly
                val format = CaptureOutputFormat.from(state.dngEnabled, state.jpegEnabled, dngOnly)
                val formatLabel = when (format) {
                    CaptureOutputFormat.DngAndJpeg -> "RAW+JPG"
                    CaptureOutputFormat.Dng -> "RAW"
                    CaptureOutputFormat.Jpeg -> "JPG"
                }
                val (formatBg, formatFg) = when (format) {
                    CaptureOutputFormat.DngAndJpeg -> Color(0xFF153D29) to Color(0xFF9BF0BE)
                    CaptureOutputFormat.Dng -> Color(0xFF3F3110) to Color(0xFFFFDF8E)
                    CaptureOutputFormat.Jpeg -> Color(0xFF69101A) to Color(0xFFFFDAD9)
                }
                TopBarTonalPill(
                    label = formatLabel,
                    active = true,
                    enabled = !dngOnly,
                    orientation = o,
                    containerColorOverride = if (dngOnly) formatBg.copy(alpha = 0.55f) else formatBg,
                    contentColorOverride = if (dngOnly) formatFg.copy(alpha = 0.60f) else formatFg,
                    testTag = CaptureTestTags.TOPBAR_JPEG,
                    description = if (dngOnly) "Output format: RAW only on this lens"
                    else "Output format: $formatLabel. Tap to cycle formats",
                    onClick = {
                        haptics.selection()
                        dispatch(CycleOutputFormat)
                    }
                )
                PhotoAspectTopBarChoice(state = state, dispatch = dispatch, turned = turned)
                SelfTimerTopBarChoice(state = state, dispatch = dispatch, orientation = o)
                FlashTopBarButton(state = state, orientation = o)
                if (PriorityToggleState.style == PriorityToggleStyle.TOP_BAR && state.priorityToggleAvailable()) {
                    PriorityToggleTopBarButton(if (turned) state.copy(orientation = o) else state, dispatch)
                }
            }
        }

        // Right pinned zone: 3 circular M3 Expressive icon toggles (WB, View, Settings).
        Row(
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val wbModified = state.whiteBalanceMode != WhiteBalanceMode.Auto
            TopBarIconToggle(
                icon = Icons.Outlined.Thermostat,
                active = state.whiteBalancePanelOpen || wbModified,
                indicatorDot = wbModified && !state.whiteBalancePanelOpen,
                enabled = true,
                orientation = o,
                iconModifier = Modifier.animateIconPopOnTap(wbTick),
                testTag = CaptureTestTags.TOPBAR_WHITE_BALANCE,
                description = "White balance",
                onClick = {
                    wbTick++
                    haptics.selection()
                    dispatch(ToggleWhiteBalancePanel)
                }
            )
            val monitorArmed = state.armedOverlays.isNotEmpty() || state.falseColorManual ||
                state.activeScopes.isNotEmpty() || vfControlsHidden
            TopBarIconToggle(
                icon = Icons.Outlined.Visibility,
                active = state.monitorPanelOpen || monitorArmed,
                indicatorDot = monitorArmed && !state.monitorPanelOpen,
                enabled = true,
                orientation = o,
                iconModifier = Modifier.animateEyeBlinkOnTap(viewTick),
                testTag = CaptureTestTags.TOPBAR_MONITOR,
                description = "Monitoring and overlays",
                onClick = {
                    viewTick++
                    haptics.selection()
                    dispatch(ToggleMonitorPanel)
                }
            )
            TopBarIconToggle(
                icon = Icons.Outlined.Settings,
                active = false,
                indicatorDot = false,
                enabled = !videoLocked,
                orientation = o,
                iconModifier = Modifier.animateGearSpinOnTap(settingsTick),
                testTag = CaptureTestTags.TOPBAR_SETTINGS,
                description = "Open Settings",
                onClick = {
                    settingsTick++
                    haptics.selection()
                    onOpenSettings()
                }
            )
        }
    }
}

/** Shared M3 Expressive tonal pill button for top-bar mode controls. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun TopBarTonalPill(
    label: String,
    active: Boolean,
    enabled: Boolean,
    orientation: Orientation,
    testTag: String,
    description: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    iconModifier: Modifier = Modifier,
    containerColorOverride: Color? = null,
    contentColorOverride: Color? = null,
    onLongClickLabel: String? = null,
    onLongClick: (() -> Unit)? = null,
    extraSemantics: (androidx.compose.ui.semantics.SemanticsPropertyReceiver.() -> Unit)? = null,
    onClick: () -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val landscape = orientation == Orientation.Landscape
    val pillHeight by androidx.compose.animation.core.animateDpAsState(
        targetValue = if (landscape) 44.dp else 34.dp,
        animationSpec = panelSpring(),
        label = "topBarPillHeight"
    )
    val cornerRadius by rememberExpressiveCornerRadius(
        active = active,
        pressed = pressed,
        inactiveRadius = if (landscape) 14.dp else 17.dp,
        activeRadius = 11.dp,
        pressedRadius = 10.dp
    )
    val shape = RoundedCornerShape(cornerRadius)
    val bgColor by animateColorAsState(
        targetValue = containerColorOverride ?: when {
            !enabled -> colorScheme.surfaceContainer.copy(alpha = 0.55f)
            active -> colorScheme.primaryContainer
            else -> colorScheme.surfaceContainerHigh
        },
        animationSpec = captureColorSpec(),
        label = "topBarPillBg"
    )
    val fgColor by animateColorAsState(
        targetValue = contentColorOverride ?: when {
            !enabled -> colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
            active -> colorScheme.onPrimaryContainer
            else -> colorScheme.onSurface
        },
        animationSpec = captureColorSpec(),
        label = "topBarPillFg"
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.93f else 1f,
        animationSpec = expressiveFastSpring(),
        label = "topBarPillScale"
    )
    Box(
        modifier = modifier
            .height(pillHeight)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(bgColor, shape)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true),
                enabled = enabled,
                role = Role.Button,
                onLongClickLabel = onLongClickLabel,
                onLongClick = onLongClick,
                onClick = onClick
            )
            .testTag(testTag)
            .semantics {
                contentDescription = description
                extraSemantics?.invoke(this)
            }
            .padding(horizontal = if (landscape) 8.dp else 10.dp),
        contentAlignment = Alignment.Center
    ) {
        if (landscape) {
            val landscapeLabel = when {
                // Redesign: stacked, the two lines already say "both"; a leading "+" only crowds the narrow pill.
                label == "RAW+JPG" -> "RAW\nJPG"
                label == "DNG+JPG" -> "DNG\nJPG"
                label.contains(' ') -> label.replace(' ', '\n')
                else -> label
            }
            Column(
                modifier = Modifier.uprightPanelInLandscape(orientation),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(1.dp, Alignment.CenterVertically)
            ) {
                if (icon != null) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = fgColor,
                        modifier = Modifier.size(13.dp).then(iconModifier)
                    )
                }
                AnimatedTopBarLabel(
                    text = landscapeLabel,
                    color = fgColor,
                    fontSize = if (icon != null || landscapeLabel.contains('\n')) 9.5.sp else 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = if (landscapeLabel.contains('\n')) 2 else 1
                )
            }
        } else {
            Row(
                modifier = Modifier.uprightInLandscape(orientation),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (icon != null) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = fgColor,
                        modifier = Modifier.size(14.dp).then(iconModifier)
                    )
                }
                AnimatedTopBarLabel(
                    text = label,
                    color = fgColor,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

/** Shared 36dp circular M3 Expressive icon toggle button (morphs to 12dp squircle when active). */
@Composable
private fun TopBarIconToggle(
    icon: ImageVector,
    active: Boolean,
    indicatorDot: Boolean,
    enabled: Boolean,
    orientation: Orientation,
    iconModifier: Modifier,
    testTag: String,
    description: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val cornerRadius by rememberExpressiveCornerRadius(
        active = active,
        pressed = pressed,
        inactiveRadius = 18.dp,
        activeRadius = 12.dp,
        pressedRadius = 10.dp
    )
    val shape = RoundedCornerShape(cornerRadius)
    val bgColor by animateColorAsState(
        targetValue = when {
            !enabled -> colorScheme.surfaceContainer.copy(alpha = 0.55f)
            active -> colorScheme.primaryContainer
            else -> colorScheme.surfaceContainerHigh
        },
        animationSpec = captureColorSpec(),
        label = "topBarIconBg"
    )
    val fgColor by animateColorAsState(
        targetValue = when {
            !enabled -> colorScheme.onSurfaceVariant.copy(alpha = 0.40f)
            active -> colorScheme.onPrimaryContainer
            else -> colorScheme.onSurface
        },
        animationSpec = captureColorSpec(),
        label = "topBarIconFg"
    )
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.90f else 1f,
        animationSpec = expressiveFastSpring(),
        label = "topBarIconScale"
    )
    val dotScale by animateFloatAsState(
        targetValue = if (indicatorDot) 1f else 0f,
        animationSpec = expressiveSpatialSpring(),
        label = "topBarIndicatorDot"
    )

    Box(
        modifier = modifier
            .size(36.dp)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .clip(shape)
            .background(bgColor, shape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true),
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            )
            .testTag(testTag)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = fgColor,
            modifier = Modifier
                .size(19.dp)
                .uprightInLandscape(orientation)
                .then(iconModifier)
        )
        if (dotScale > 0.01f) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp)
                    .size(5.5.dp)
                    .graphicsLayer {
                        scaleX = dotScale
                        scaleY = dotScale
                    }
                    .background(colorScheme.primary, CircleShape)
            )
        }
    }
}

private fun VideoResolutionMode.topBarIcon(): ImageVector = when (this) {
    VideoResolutionMode.HD1080 -> Icons.Outlined.Hd
    VideoResolutionMode.UHD4K -> Icons.Outlined.HighQuality
    VideoResolutionMode.OPEN_GATE -> Icons.Outlined.AspectRatio
}

private fun VideoResolutionMode.topBarLabel(): String = when (this) {
    VideoResolutionMode.HD1080 -> "1080p"
    VideoResolutionMode.UHD4K -> "4K"
    VideoResolutionMode.OPEN_GATE -> "OPEN"
}

internal data class AspectChoice(val id: String, val label: String, val shortLabel: String, val group: String)

@Composable
private fun VideoAspectTopBarChoice(state: CaptureUiState, dispatch: CaptureDispatch, enabled: Boolean, turned: Boolean = false) {
    val options = VideoAspect.entries
    val rawCodec = VideoCodecSettings.codec == VideoCodecSettings.Codec.Raw
    val shown = if (rawCodec) VideoAspect.Native else state.videoAspect
    AspectTopBarChoice(
        state = state,
        enabled = enabled && !rawCodec,
        icon = Icons.Outlined.MovieFilter,
        kind = "Video",
        testPrefix = "topbar_video_aspect",
        current = shown.let { AspectChoice(it.id, it.label, it.shortLabel, it.group) },
        defaultId = VideoAspect.Native.id,
        options = options.map { AspectChoice(it.id, it.label, it.shortLabel, it.group) },
        groups = VideoAspect.groups,
        turned = turned
    ) { id -> options.firstOrNull { it.id == id }?.let { dispatch(SetVideoAspect(it)) } }
}

/** Photo aspect ratio: crops the JPEG only (the DNG stays full); the viewfinder shows it. */
@Composable
private fun PhotoAspectTopBarChoice(state: CaptureUiState, dispatch: CaptureDispatch, turned: Boolean = false) {
    val options = PhotoAspect.entries
    AspectTopBarChoice(
        state = state,
        enabled = true,
        icon = Icons.Outlined.AspectRatio,
        kind = "Photo",
        testPrefix = "topbar_photo_aspect",
        current = state.photoAspect.let { AspectChoice(it.id, it.label, it.shortLabel, it.group) },
        defaultId = options.first().id,
        options = options.map { AspectChoice(it.id, it.label, it.shortLabel, it.group) },
        groups = PhotoAspect.groups,
        turned = turned
    ) { id -> options.firstOrNull { it.id == id }?.let { dispatch(SetPhotoAspect(it)) } }
}

/**
 * Aspect ratio picker: tap for the formats, grouped. Portrait opens an M3 tonal dropdown;
 * landscape opens a turned panel aligned beside the bar.
 */
@Composable
private fun AspectTopBarChoice(
    state: CaptureUiState,
    enabled: Boolean,
    icon: ImageVector,
    kind: String,
    testPrefix: String,
    current: AspectChoice,
    defaultId: String,
    options: List<AspectChoice>,
    groups: List<String>,
    turned: Boolean = false,
    onSelect: (String) -> Unit
) {
    val haptics = LocalCaptureHaptics.current
    val colorScheme = MaterialTheme.colorScheme
    var open by remember { mutableStateOf(false) }
    var tapTick by remember { mutableIntStateOf(0) }
    val aspect = current
    val cropped = aspect.id != defaultId

    Box {
        TopBarTonalPill(
            label = aspect.shortLabel,
            icon = icon,
            iconModifier = Modifier.animateIconPopOnTap(tapTick),
            active = cropped || open,
            enabled = enabled,
            orientation = if (turned) Orientation.Portrait else state.orientation,
            testTag = testPrefix,
            description = "$kind aspect ratio ${aspect.label}. Tap to choose.",
            onClick = {
                tapTick++
                haptics.selection()
                open = true
            }
        )
        if (state.orientation == Orientation.Landscape) {
            if (open && enabled) {
                val gap = with(LocalDensity.current) { 52.dp.roundToPx() }
                Popup(
                    alignment = Alignment.TopStart,
                    offset = IntOffset(0, gap),
                    onDismissRequest = { open = false },
                    properties = PopupProperties(focusable = true)
                ) {
                    val shape = RoundedCornerShape(18.dp)
                    val maxAlong = LocalConfiguration.current.screenWidthDp.dp - 24.dp
                    Row(
                        Modifier
                            .uprightPanelInLandscape(state.orientation)
                            .background(colorScheme.surfaceContainerHighest.copy(alpha = .96f), shape)
                            .border(1.dp, colorScheme.outlineVariant, shape)
                            .heightIn(max = maxAlong)
                            .verticalScroll(rememberScrollState())
                            .padding(vertical = 6.dp, horizontal = 4.dp)
                    ) {
                        listOf(groups.take(3), groups.drop(3)).forEach { columnGroups ->
                            Column(Modifier.width(IntrinsicSize.Max)) {
                                columnGroups.forEach { group ->
                                    val items = options.filter { it.group == group }
                                    if (items.isEmpty()) return@forEach
                                    Text(
                                        group,
                                        color = colorScheme.onSurfaceVariant,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.padding(start = 10.dp, end = 10.dp, top = 4.dp, bottom = 2.dp)
                                    )
                                    items.forEach { option ->
                                        val selected = option.id == aspect.id
                                        Text(
                                            option.label,
                                            color = if (selected) colorScheme.onPrimaryContainer else colorScheme.onSurface,
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                            fontSize = 12.sp,
                                            maxLines = 1,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 4.dp, vertical = 1.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(if (selected) colorScheme.primaryContainer else Color.Transparent)
                                                .clickable {
                                                    haptics.selection()
                                                    open = false
                                                    onSelect(option.id)
                                                }
                                                .padding(horizontal = 8.dp, vertical = 5.dp)
                                                .testTag("${testPrefix}_${option.id}")
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            DropdownMenu(
                expanded = open && enabled,
                onDismissRequest = { open = false },
                containerColor = colorScheme.surfaceContainerHigh,
                shape = RoundedCornerShape(20.dp)
            ) {
                groups.forEach { group ->
                    val items = options.filter { it.group == group }
                    if (items.isEmpty()) return@forEach
                    Text(
                        group,
                        color = colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                    )
                    items.forEach { option ->
                        val selected = option.id == aspect.id
                        DropdownMenuItem(
                            text = {
                                Text(
                                    option.label,
                                    color = if (selected) colorScheme.onPrimaryContainer else colorScheme.onSurface,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                )
                            },
                            onClick = {
                                haptics.selection()
                                open = false
                                onSelect(option.id)
                            },
                            modifier = Modifier
                                .padding(horizontal = 6.dp, vertical = 1.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (selected) colorScheme.primaryContainer else Color.Transparent)
                                .testTag("${testPrefix}_${option.id}")
                        )
                    }
                }
            }
        }
    }
}

/**
 * Self-timer pill in both Photo and Video modes. Cycles Off → 3s → 5s → 10s;
 * while counting down it shows remaining whole seconds and a tap cancels.
 */
@Composable
private fun SelfTimerTopBarChoice(
    state: CaptureUiState,
    dispatch: CaptureDispatch,
    orientation: Orientation
) {
    val haptics = LocalCaptureHaptics.current
    var timerTick by remember { mutableIntStateOf(0) }
    val remaining = state.selfTimerRemainingMs
    val counting = remaining != null
    val label = if (counting) {
        "${((remaining + 999) / 1000).toInt().coerceAtLeast(1)}s"
    } else {
        state.selfTimer.shortLabel
    }
    val armed = counting || state.selfTimer != SelfTimer.Off
    val description = if (counting) {
        "Self timer counting down $label. Tap to cancel."
    } else {
        "Self timer ${state.selfTimer.label}. Tap to change."
    }
    TopBarTonalPill(
        label = label,
        icon = if (armed) Icons.Outlined.Timer else Icons.Outlined.TimerOff,
        iconModifier = Modifier.animateTimerWiggleOnTap(timerTick),
        active = armed,
        enabled = true,
        orientation = orientation,
        testTag = CaptureTestTags.TOPBAR_SELF_TIMER,
        description = description,
        onClick = {
            timerTick++
            haptics.selection()
            dispatch(if (counting) CancelSelfTimer else CycleSelfTimer)
        }
    )
}


/**
 * Rawr 17U fork: the codec button. A tap opens the list of formats (VideoCodecSettings.Format); picking HDR10 or DV
 * also sets the picture (LOG with a PQ or HLG profile, CaptureViewModel), and HEVC or APV from those turns LOG off.
 * Styled as an M3 Expressive tonal pill with a tonal dropdown / turned landscape popup.
 */
@Composable
private fun VideoFormatChoice(
    videoLocked: Boolean,
    orientation: Orientation
) {
    val haptics = LocalCaptureHaptics.current
    val context = LocalContext.current
    val colorScheme = MaterialTheme.colorScheme
    val format = VideoCodecSettings.format
    var open by remember { mutableStateOf(false) }
    val pick: (VideoCodecSettings.Format) -> Unit = {
        haptics.selection()
        open = false
        if (it != format) VideoCodecSettings.requestFormat(context, it)
    }
    val formats = VideoCodecSettings.availableFormats()
    Box {
        TopBarTonalPill(
            label = format.label,
            active = (format != VideoCodecSettings.Format.Hevc || open) && !videoLocked,
            enabled = !videoLocked,
            orientation = orientation,
            testTag = "topbar_video_codec",
            description = "Video format ${format.label}. Tap to choose, long press for settings.",
            onLongClickLabel = "Video encoder settings",
            onLongClick = {
                haptics.selection()
                context.startActivity(SettingsActivity.openIntent(context, SettingsSection.VideoEncoder))
            },
            onClick = {
                haptics.selection()
                open = true
            }
        )
        if (orientation == Orientation.Landscape) {
            if (open && !videoLocked) {
                val gap = with(LocalDensity.current) { 52.dp.roundToPx() }
                Popup(
                    alignment = Alignment.TopStart,
                    offset = IntOffset(0, gap),
                    onDismissRequest = { open = false },
                    properties = PopupProperties(focusable = true)
                ) {
                    val panel = RoundedCornerShape(18.dp)
                    Column(
                        Modifier
                            .uprightPanelInLandscape(orientation)
                            .background(colorScheme.surfaceContainerHighest.copy(alpha = .96f), panel)
                            .border(1.dp, colorScheme.outlineVariant, panel)
                            .width(IntrinsicSize.Max)
                            .padding(vertical = 6.dp, horizontal = 4.dp)
                    ) {
                        formats.forEach { option ->
                            val selected = option == format
                            Text(
                                option.label,
                                color = if (selected) colorScheme.onPrimaryContainer else colorScheme.onSurface,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                fontSize = 12.sp,
                                maxLines = 1,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp, vertical = 1.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) colorScheme.primaryContainer else Color.Transparent)
                                    .clickable { pick(option) }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                                    .testTag("topbar_video_format_${option.name}")
                            )
                        }
                    }
                }
            }
        } else {
            DropdownMenu(
                expanded = open && !videoLocked,
                onDismissRequest = { open = false },
                containerColor = colorScheme.surfaceContainerHigh,
                shape = RoundedCornerShape(20.dp)
            ) {
                formats.forEach { option ->
                    val selected = option == format
                    DropdownMenuItem(
                        text = {
                            Text(
                                option.label,
                                color = if (selected) colorScheme.onPrimaryContainer else colorScheme.onSurface,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                            )
                        },
                        onClick = { pick(option) },
                        modifier = Modifier
                            .padding(horizontal = 6.dp, vertical = 1.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (selected) colorScheme.primaryContainer else Color.Transparent)
                            .testTag("topbar_video_format_${option.name}")
                    )
                }
            }
        }
    }
}

/**
 * Rawr 17U fork: the flash button beside the timer - Photo: OFF / AUTO / ON / TORCH (kept across launches), Video: the
 * torch (off at each launch). What the camera runs is sent from CaptureLayout (FlashEffect). From apos-fandango's
 * rawr-xiaomi14u (Dec 5 flash). Styled as an M3 Expressive tonal pill.
 */
@Composable
private fun FlashTopBarButton(state: CaptureUiState, orientation: Orientation) {
    val haptics = LocalCaptureHaptics.current
    val video = state.captureMode == CaptureMode.Video
    val mode by com.rawr.camera.flash.FlashSettings.mode.collectAsState()
    val torch by com.rawr.camera.flash.FlashSettings.torch.collectAsState()
    val night by com.rawr.camera.night.NightSettings.modeOn.collectAsState()
    if (night && !video) return // NIGHT: no flash
    var tapTick by remember { mutableIntStateOf(0) }
    val active = if (video) torch else mode != com.rawr.camera.flash.FlashMode.Off
    val icon = when {
        video -> FlashIcons.Torch
        mode == com.rawr.camera.flash.FlashMode.Off -> FlashIcons.BoltOff
        mode == com.rawr.camera.flash.FlashMode.Torch -> FlashIcons.Torch
        else -> FlashIcons.Bolt
    }
    val label = if (video) (if (torch) "TORCH" else "OFF") else mode.label
    val description = if (video) "Torch ${if (torch) "on" else "off"}. Tap to switch."
    else "Flash ${mode.label.lowercase()}. Tap to change."
    TopBarTonalPill(
        label = label,
        icon = icon,
        iconModifier = Modifier.animateIconPopOnTap(tapTick),
        active = active,
        enabled = true,
        orientation = orientation,
        testTag = "capture_topbar_flash",
        description = description,
        onClick = {
            tapTick++
            haptics.selection()
            if (video) com.rawr.camera.flash.FlashSettings.toggleTorch()
            else com.rawr.camera.flash.FlashSettings.cycle()
        }
    )
}
