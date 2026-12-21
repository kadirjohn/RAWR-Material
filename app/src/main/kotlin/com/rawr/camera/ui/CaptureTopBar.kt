package com.rawr.camera.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.rawr.camera.architecture.CancelSelfTimer
import com.rawr.camera.architecture.CaptureDispatch
import com.rawr.camera.architecture.SetOutputFormat
import com.rawr.camera.architecture.SetPhotoAspect
import com.rawr.camera.architecture.SetVideoAspect
import com.rawr.camera.architecture.SetVideoFps
import com.rawr.camera.architecture.SetVideoResolution
import com.rawr.camera.architecture.ToggleMonitorPanel
import com.rawr.camera.architecture.ToggleVideoLog
import com.rawr.camera.architecture.ToggleWhiteBalancePanel
import com.rawr.camera.i18n.tr
import com.rawr.camera.model.CaptureMode
import com.rawr.camera.model.CaptureOutputFormat
import com.rawr.camera.model.CaptureUiState
import com.rawr.camera.model.Orientation
import com.rawr.camera.model.PhotoAspect
import com.rawr.camera.model.PriorityToggleStyle
import com.rawr.camera.model.WhiteBalanceMode
import com.rawr.camera.model.effectiveVideoFps
import com.rawr.camera.model.videoFpsChoices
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
    background: Color = Color.Unspecified,
    /**
     * Rawr 17U fork, dock layout: 0 the whole bar (M3E / Classic), 1 the pinned options row above the picture,
     * 2 the Fn row over the picture's foot.
     */
    dockPart: Int = 0
) {
    if (DockLayout.on && dockPart != 0) {
        DockCaptureTopBar(
            state = state,
            dispatch = dispatch,
            onOpenSettings = onOpenSettings,
            videoLocked = videoLocked,
            vfControlsHidden = vfControlsHidden,
            turned = turned,
            background = background,
            dockPart = dockPart
        )
        return
    }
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
        // Left zone: mode-specific M3 Expressive tonal pill buttons (cheap edge-scrim horizontal scroll, zero offscreen DstIn pass).
        Box(Modifier.weight(1f)) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(pillScroll),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
            if (state.captureMode == CaptureMode.Video) {
                val rawCodec = VideoCodecSettings.codec == VideoCodecSettings.Codec.Raw
                val shownResolution = if (rawCodec) VideoResolutionMode.OPEN_GATE else state.videoResolution
                var resTick by remember { mutableIntStateOf(0) }
                var resOpen by remember { mutableStateOf(false) }
                val resChoices = {
                    VideoResolutionMode.entries.map { r ->
                        ChoiceItem(r.topBarLabel(), "", r == state.videoResolution, "video_res_${r.name}") {
                            dispatch(SetVideoResolution(r))
                        }
                    }
                }
                Box {
                    TopBarTonalPill(
                        label = shownResolution.topBarLabel(),
                        icon = shownResolution.topBarIcon(),
                        iconModifier = Modifier.animateIconPopOnTap(resTick),
                        active = (shownResolution == VideoResolutionMode.OPEN_GATE && !rawCodec) || resOpen,
                        enabled = !videoLocked && !rawCodec,
                        orientation = o,
                        testTag = CaptureTestTags.TOPBAR_VIDEO_RESOLUTION,
                        description = if (rawCodec) "RAW video records Open Gate."
                        else "Video resolution ${state.videoResolution.label}. Tap to choose.",
                        onClick = {
                            resTick++
                            haptics.selection()
                            if (openChoices("video_res", "RES", resChoices())) resOpen = true
                        }
                    )
                    ChoiceMenu(resOpen, { resOpen = false }, "RES", resChoices(), o)
                }
                VideoAspectTopBarChoice(state = state, dispatch = dispatch, enabled = !videoLocked, turned = turned)
                var fpsTick by remember { mutableIntStateOf(0) }
                var fpsOpen by remember { mutableStateOf(false) }
                val fpsChoices = {
                    state.videoFpsChoices().map { f ->
                        ChoiceItem("$f", "FPS", f == state.effectiveVideoFps(), "video_fps_$f") {
                            dispatch(SetVideoFps(f))
                        }
                    }
                }
                Box {
                    TopBarTonalPill(
                        label = "${state.effectiveVideoFps()}",
                        icon = Icons.Outlined.SlowMotionVideo,
                        iconModifier = Modifier.animateIconPopOnTap(fpsTick),
                        active = fpsOpen,
                        enabled = !videoLocked,
                        orientation = o,
                        testTag = CaptureTestTags.TOPBAR_VIDEO_FPS,
                        description = "Video frame rate ${state.effectiveVideoFps()} fps. Tap to choose.",
                        onClick = {
                            fpsTick++
                            haptics.selection()
                            if (openChoices("video_fps", "FPS", fpsChoices())) fpsOpen = true
                        }
                    )
                    ChoiceMenu(fpsOpen, { fpsOpen = false }, "FPS", fpsChoices(), o)
                }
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
                var fileOpen by remember { mutableStateOf(false) }
                val fileChoices = {
                    CaptureOutputFormat.entries.map { f ->
                        ChoiceItem(
                            value = when (f) {
                                CaptureOutputFormat.DngAndJpeg -> "RAW+JPG"
                                CaptureOutputFormat.Jpeg -> "JPG"
                                CaptureOutputFormat.Dng -> "RAW"
                            },
                            name = if (f == CaptureOutputFormat.DngAndJpeg) "DNG + JPEG" else "",
                            selected = f == format,
                            tag = "file_${f.name}"
                        ) { dispatch(SetOutputFormat(f)) }
                    }
                }
                Box {
                    TopBarTonalPill(
                        label = formatLabel,
                        active = true,
                        enabled = !dngOnly,
                        orientation = o,
                        containerColorOverride = if (dngOnly) formatBg.copy(alpha = 0.55f) else formatBg,
                        contentColorOverride = if (dngOnly) formatFg.copy(alpha = 0.60f) else formatFg,
                        testTag = CaptureTestTags.TOPBAR_JPEG,
                        description = if (dngOnly) "Output format: RAW only on this lens"
                        else "Output format: $formatLabel. Tap to choose",
                        onClick = {
                            haptics.selection()
                            if (openChoices("file_format", "FILE", fileChoices())) fileOpen = true
                        }
                    )
                    ChoiceMenu(fileOpen, { fileOpen = false }, "FILE", fileChoices(), o)
                }
                PhotoAspectTopBarChoice(state = state, dispatch = dispatch, turned = turned)
                val nightTab by com.rawr.camera.night.NightSettings.modeOn.collectAsState()
                val panoTab by com.rawr.camera.pano.PanoMode.on.collectAsState()
                if (!nightTab && !panoTab) {
                    DriveTopBarChoice(orientation = o)
                }
                SelfTimerTopBarChoice(state = state, dispatch = dispatch, orientation = o)
                FlashTopBarButton(state = state, orientation = o)
                if (PriorityToggleState.style == PriorityToggleStyle.TOP_BAR && state.priorityToggleAvailable()) {
                    PriorityToggleTopBarButton(if (turned) state.copy(orientation = o) else state, dispatch)
                }
            }
            if (DockDcp.classicKey) {
                DockDcp.current?.takeIf { it.profiles.isNotEmpty() }?.let { dcp ->
                    DcpTopBarPill(dcp = dcp, orientation = o)
                }
            }
            }
            if (pillScroll.canScrollBackward) {
                Box(
                    Modifier
                        .align(Alignment.CenterStart)
                        .width(20.dp)
                        .height(44.dp)
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(resolvedBg, resolvedBg.copy(alpha = 0f))
                            )
                        )
                )
            }
            if (pillScroll.canScrollForward) {
                Box(
                    Modifier
                        .align(Alignment.CenterEnd)
                        .width(20.dp)
                        .height(44.dp)
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(resolvedBg.copy(alpha = 0f), resolvedBg)
                            )
                        )
                )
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

/** M3 Expressive tonal pill for Photo DRIVE mode (SINGLE / BURST / INTERVAL / BRACKET / DOUBLE / SPLIT). */
@Composable
private fun DriveTopBarChoice(orientation: Orientation) {
    val haptics = LocalCaptureHaptics.current
    val context = LocalContext.current
    val burstOn by com.rawr.camera.burst.BurstDrive.on.collectAsState()
    val intervalOn by com.rawr.camera.burst.BurstDrive.intervalOn.collectAsState()
    val bracketOn by com.rawr.camera.burst.BurstDrive.bracketOn.collectAsState()
    val combineKind by com.rawr.camera.burst.BurstDrive.combineKind.collectAsState()
    var driveOpen by remember { mutableStateOf(false) }
    val label = if (!burstOn) "SINGLE"
    else if (combineKind != 0) com.rawr.camera.burst.CombineDrive.name(combineKind)
    else if (bracketOn) "BRACKET"
    else if (intervalOn) "INTERVAL"
    else "BURST"
    val driveChoices = {
        val drive = com.rawr.camera.burst.BurstDrive
        val current = drive.mode()
        drive.MODES.map { m ->
            ChoiceItem(
                value = m,
                name = when (m) {
                    "SINGLE" -> "1 photo"
                    "BURST" -> "RAW"
                    "INTERVAL" -> "Timed"
                    "BRACKET" -> "Exposures"
                    "DOUBLE" -> "Blend"
                    else -> "Halves"
                },
                selected = m == current,
                tag = "drive_$m"
            ) { drive.select(m) }
        }
    }
    Box {
        TopBarTonalPill(
            label = label,
            active = burstOn || driveOpen,
            enabled = true,
            orientation = orientation,
            testTag = "topbar_drive",
            description = "Drive mode $label. Tap to choose, long press for burst viewer.",
            onLongClickLabel = "Burst viewer",
            onLongClick = {
                haptics.longPress()
                com.rawr.camera.burst.BurstViewerActivity.open(context)
            },
            onClick = {
                haptics.selection()
                if (openChoices("drive", "DRIVE", driveChoices())) driveOpen = true
            }
        )
        ChoiceMenu(driveOpen, { driveOpen = false }, "DRIVE", driveChoices(), orientation)
    }
}

/** M3 Expressive tonal pill for quick DCP profile selection in the top bar. */
@Composable
private fun DcpTopBarPill(
    dcp: com.rawr.camera.model.DcpQuickState,
    orientation: Orientation
) {
    val haptics = LocalCaptureHaptics.current
    val context = LocalContext.current
    val colorScheme = MaterialTheme.colorScheme
    var expanded by remember(dcp.lensId) { mutableStateOf(false) }
    val selected = dcp.profiles.firstOrNull { it.file == dcp.selectedFile }
    val shortName = DockDcp.shortName(selected?.name)
    Box {
        TopBarTonalPill(
            label = if (selected != null) "DCP $shortName" else "DCP",
            active = selected != null || expanded,
            enabled = true,
            orientation = orientation,
            testTag = CaptureTestTags.DCP_PROFILE,
            description = "DCP profile: ${selected?.name ?: "Default"}. Tap to choose, long press for lens settings.",
            onLongClickLabel = "DCP settings",
            onLongClick = {
                haptics.longPress()
                context.startActivity(SettingsActivity.openIntent(context, SettingsSection.Lens))
            },
            onClick = {
                haptics.selection()
                expanded = true
            }
        )
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            containerColor = colorScheme.surfaceContainerHigh,
            shape = RoundedCornerShape(20.dp)
        ) {
            (listOf(null to "Camera default") + dcp.profiles.map { it.file to it.name }).forEach { (file, name) ->
                val isSelected = file == dcp.selectedFile
                DropdownMenuItem(
                    text = {
                        Text(
                            tr(name),
                            color = if (isSelected) colorScheme.onPrimaryContainer else colorScheme.onSurface,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                            fontSize = 12.sp
                        )
                    },
                    modifier = Modifier
                        .padding(horizontal = 6.dp, vertical = 1.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isSelected) colorScheme.primaryContainer else Color.Transparent)
                        .testTag(CaptureTestTags.dcpOption(file)),
                    onClick = { expanded = false; haptics.selection(); DockDcp.select(file) }
                )
            }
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

// Rawr 17U fork (Paulo, Dec 8): one short name under every ratio in the FORMAT tray (the 1.85 alone showed ":1 FLAT",
// cut from its full label, the others nothing).
private val AspectTrayNames = mapOf(
    "1.43" to "IMAX", "1.66" to "EUROPEAN", "1.85" to "FLAT", "1.90" to "DCI", "2.00" to "UNIVISIUM",
    "2.20" to "TODD-AO", "2.39" to "SCOPE", "2.76" to "PANAVISION", "3:2" to "35MM", "1:1" to "SQUARE"
)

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
 * landscape opens a turned panel aligned beside the bar; Dock mode opens DockTray.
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
    useDockFace: Boolean = false,
    onSelect: (String) -> Unit
) {
    val haptics = LocalCaptureHaptics.current
    val colorScheme = MaterialTheme.colorScheme
    var open by remember { mutableStateOf(false) }
    var tapTick by remember { mutableIntStateOf(0) }
    val aspect = current
    val cropped = aspect.id != defaultId
    val o = if (turned) Orientation.Portrait else state.orientation
    val onOpenClick = {
        tapTick++
        haptics.selection()
        if (useDockFace && DockLayout.active) {
            DockTray.toggle(DockTray.Spec("format_$testPrefix", "FORMAT", options.map { option ->
                DockTray.Item(
                    option.shortLabel,
                    AspectTrayNames[option.id].orEmpty(),
                    option.id == aspect.id,
                    "${testPrefix}_${option.id}"
                ) { onSelect(option.id) }
            }))
        } else {
            open = true
        }
    }

    Box {
        if (useDockFace) {
            DockKeyButton(
                label = "FORMAT",
                value = aspect.shortLabel,
                active = cropped || open,
                enabled = enabled,
                orientation = o,
                testTag = testPrefix,
                description = "$kind aspect ratio ${aspect.label}. Tap to choose.",
                onClick = onOpenClick
            )
        } else {
            TopBarTonalPill(
                label = aspect.shortLabel,
                icon = icon,
                iconModifier = Modifier.animateIconPopOnTap(tapTick),
                active = cropped || open,
                enabled = enabled,
                orientation = o,
                testTag = testPrefix,
                description = "$kind aspect ratio ${aspect.label}. Tap to choose.",
                onClick = onOpenClick
            )
        }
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
                                        tr(group),
                                        color = colorScheme.onSurfaceVariant,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.padding(start = 10.dp, end = 10.dp, top = 4.dp, bottom = 2.dp)
                                    )
                                    items.forEach { option ->
                                        val selected = option.id == aspect.id
                                        Text(
                                            tr(option.label),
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
                        tr(group),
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
                                    tr(option.label),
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
 * Self-timer & Auto Trigger pill in both Photo and Video modes. Opens ShutterTimerMenu
 * (or DockTray in Dock mode); while counting down it shows remaining whole seconds and a tap cancels.
 */
@Composable
private fun SelfTimerTopBarChoice(
    state: CaptureUiState,
    dispatch: CaptureDispatch,
    orientation: Orientation,
    useDockFace: Boolean = false
) {
    val haptics = LocalCaptureHaptics.current
    var timerTick by remember { mutableIntStateOf(0) }
    val remaining = state.selfTimerRemainingMs
    val counting = remaining != null
    // Rawr 17U fork: the button opens the menu of the self-timer and AUTO TRIGGER (ShutterTimerMenu.kt); AUTO on
    // shows as AUTO while no timer is set. A countdown still cancels with a tap.
    val autoOn = AutoTriggerControl.setting != 0 && state.captureMode == CaptureMode.Photo
    var menuOpen by remember { mutableStateOf(false) }
    val label = if (counting) {
        "${((remaining + 999) / 1000).toInt().coerceAtLeast(1)}s"
    } else if (state.selfTimer == SelfTimer.Off && autoOn) {
        "AUTO"
    } else {
        state.selfTimer.shortLabel
    }
    val armed = counting || state.selfTimer != SelfTimer.Off || autoOn
    val description = if (counting) {
        "Self timer counting down $label. Tap to cancel."
    } else {
        "Self timer ${state.selfTimer.label}. Tap to choose the timer or Auto Trigger."
    }
    Box {
        ShutterTimerMenu(menuOpen, { menuOpen = false }, state, dispatch)
        if (useDockFace) {
            DockKeyButton(
                label = "TIMER",
                value = label,
                active = armed || menuOpen,
                enabled = true,
                orientation = orientation,
                testTag = CaptureTestTags.TOPBAR_SELF_TIMER,
                description = description,
                onClick = {
                    timerTick++
                    haptics.selection()
                    if (counting) dispatch(CancelSelfTimer)
                    else if (openShutterTimerMenu(state, dispatch)) menuOpen = true
                }
            )
        } else {
            TopBarTonalPill(
                label = label,
                icon = if (armed) Icons.Outlined.Timer else Icons.Outlined.TimerOff,
                iconModifier = Modifier.animateTimerWiggleOnTap(timerTick),
                active = armed || menuOpen,
                enabled = true,
                orientation = orientation,
                testTag = CaptureTestTags.TOPBAR_SELF_TIMER,
                description = description,
                onClick = {
                    timerTick++
                    haptics.selection()
                    if (counting) dispatch(CancelSelfTimer)
                    else if (openShutterTimerMenu(state, dispatch)) menuOpen = true
                }
            )
        }
    }
}

/**
 * Rawr 17U fork: the codec button. A tap opens the list of formats (VideoCodecSettings.Format); picking HDR10 or DV
 * also sets the picture (LOG with a PQ or HLG profile, CaptureViewModel), and HEVC or APV from those turns LOG off.
 * Styled as an M3 Expressive tonal pill with a tonal dropdown / turned landscape popup.
 */
@Composable
private fun VideoFormatChoice(
    videoLocked: Boolean,
    orientation: Orientation,
    useDockFace: Boolean = false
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
    val onOpenClick = {
        haptics.selection()
        if (useDockFace && DockLayout.active) {
            DockTray.toggle(DockTray.Spec("codec", "CODEC", formats.map { option ->
                DockTray.Item(option.label, "", option == format, "topbar_video_format_${option.name}") { pick(option) }
            }))
        } else {
            open = true
        }
    }
    Box {
        if (useDockFace) {
            DockKeyButton(
                label = "CODEC",
                value = format.label,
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
                onClick = onOpenClick
            )
        } else {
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
                onClick = onOpenClick
            )
        }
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
                                tr(option.label),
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
                                tr(option.label),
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
 * torch (off at each launch). Long press in Photo jumps straight to TORCH and back.
 * Styled as an M3 Expressive tonal pill (or Dock cell in Dock mode).
 */
@Composable
private fun FlashTopBarButton(
    state: CaptureUiState,
    orientation: Orientation,
    useDockFace: Boolean = false
) {
    val haptics = LocalCaptureHaptics.current
    val video = state.captureMode == CaptureMode.Video
    val mode by com.rawr.camera.flash.FlashSettings.mode.collectAsState()
    val torch by com.rawr.camera.flash.FlashSettings.torch.collectAsState()
    val night by com.rawr.camera.night.NightSettings.modeOn.collectAsState()
    if (night && !video) return // NIGHT / LONG: no flash
    var tapTick by remember { mutableIntStateOf(0) }
    val active = if (video) torch else mode != com.rawr.camera.flash.FlashMode.Off
    val icon = when {
        video -> FlashIcons.Torch
        mode == com.rawr.camera.flash.FlashMode.Off -> FlashIcons.BoltOff
        mode == com.rawr.camera.flash.FlashMode.Torch -> FlashIcons.Torch
        else -> FlashIcons.Bolt
    }
    val label = if (video) (if (torch) "TORCH" else "OFF") else mode.label
    if (useDockFace) {
        if (!video) {
            DockToggleCell("FLASH", label, active, orientation, onLongClick = { com.rawr.camera.flash.FlashSettings.toggleStillTorch() }) {
                com.rawr.camera.flash.FlashSettings.cycle()
            }
        } else {
            DockToggleCell("TORCH", label, active, orientation, onLongClick = {}) {
                com.rawr.camera.flash.FlashSettings.toggleTorch()
            }
        }
        return
    }
    val description = if (video) "Torch ${if (torch) "on" else "off"}. Tap to switch."
    else "Flash ${mode.label.lowercase()}. Tap to change, long press for torch."
    TopBarTonalPill(
        label = label,
        icon = icon,
        iconModifier = Modifier.animateIconPopOnTap(tapTick),
        active = active,
        enabled = true,
        orientation = orientation,
        testTag = "capture_topbar_flash",
        description = description,
        onLongClickLabel = if (!video) "Toggle torch" else null,
        onLongClick = if (!video) ({
            haptics.longPress()
            com.rawr.camera.flash.FlashSettings.toggleStillTorch()
        }) else null,
        onClick = {
            tapTick++
            haptics.selection()
            if (video) com.rawr.camera.flash.FlashSettings.toggleTorch()
            else com.rawr.camera.flash.FlashSettings.cycle()
        }
    )
}

/**
 * Upstream Dock layout split bar (Studio / Minimal): part 1 is the pinned options row above the picture,
 * part 2 is the Fn drawer row over the picture's foot with EDIT / RESET customization.
 */
@Composable
private fun DockCaptureTopBar(
    state: CaptureUiState,
    dispatch: CaptureDispatch,
    onOpenSettings: () -> Unit,
    videoLocked: Boolean,
    vfControlsHidden: Boolean,
    turned: Boolean,
    background: Color,
    dockPart: Int
) {
    val haptics = LocalCaptureHaptics.current
    val o = if (turned) Orientation.Portrait else state.orientation
    val dockVideo = state.captureMode == CaptureMode.Video
    fun part(id: String): Boolean = (dockPart == 1) == DockLayout.isPinned(dockVideo, id)
    val dockContext = LocalContext.current
    val memHelp = LocalControlHelp.current
    val nightOn by com.rawr.camera.night.NightSettings.modeOn.collectAsState()
    val dockMode = DockLayout.modeKey(dockVideo, nightOn)
    val dockRow = if (dockPart == 1) "opt1" else "opt2"
    val cells = mutableListOf<Pair<String, @Composable () -> Unit>>()
    fun cell(id: String, content: @Composable () -> Unit) {
        if (!part(id)) return
        if (!DockLayout.editing && DockLayout.isHidden(dockMode, id)) return
        cells += id to content
    }
    val dockPeaking: @Composable () -> Unit = {
        val peaking = com.rawr.camera.model.OverlayMode.Peaking in state.armedOverlays
        val always = peaking && com.rawr.camera.model.OverlayMode.PeakingAlways in state.armedOverlays
        DockToggleCell("PEAKING", if (always) "ALWAYS" else if (peaking) "FOCUS" else "OFF", peaking, o,
            onLongClick = { dispatch(ToggleMonitorPanel) }
        ) {
            dispatch(com.rawr.camera.architecture.ToggleOverlayArmed(
                if (peaking && !always) com.rawr.camera.model.OverlayMode.PeakingAlways
                else com.rawr.camera.model.OverlayMode.Peaking))
        }
    }
    val dockWave: @Composable () -> Unit = {
        val on = com.rawr.camera.model.ScopeType.Waveform in state.activeScopes
        DockToggleCell("SCOPE", if (on) "ON" else "OFF", on, o, onLongClick = { dispatch(ToggleMonitorPanel) }) {
            dispatch(com.rawr.camera.architecture.ToggleScope(com.rawr.camera.model.ScopeType.Waveform))
        }
    }
    val colorScheme = MaterialTheme.colorScheme
    val dockColors = rememberDockTonalColors()
    val relief = DockLayout.relief
    val dockReversed = state.orientation == Orientation.Landscape && DeviceLandscapeSide.turnDegrees == 90f
    val isFnBar = dockPart == 2
    val barShape = when {
        isFnBar -> RoundedCornerShape(if (relief) 16.dp else 12.dp)
        turned -> RoundedCornerShape(if (relief) 16.dp else 10.dp)
        else -> RectangleShape
    }
    val resolvedBg = if (background != Color.Unspecified) background
    else if (isFnBar) colorScheme.surfaceContainerLow.copy(alpha = 0.94f)
    else if (turned) colorScheme.surfaceContainerLow.copy(alpha = 0.90f)
    else colorScheme.background

    CompositionLocalProvider(
        LocalLayoutDirection provides if (dockReversed) LayoutDirection.Rtl else LocalLayoutDirection.current
    ) {
        cells.clear()
        Row(
            Modifier
                .fillMaxWidth()
                .background(resolvedBg, barShape)
                .then(
                    if (isFnBar) {
                        Modifier.border(0.75.dp, colorScheme.outlineVariant.copy(alpha = 0.36f), barShape)
                    } else {
                        Modifier
                    }
                )
                .height(CaptureDimens.TopBarHeight)
                .then(if (relief) Modifier.padding(horizontal = 4.dp) else Modifier)
                .dockRow(dockColors)
                .occupies(if (dockPart == 1) "top" else "fn"),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (state.captureMode == CaptureMode.Video) {
                cell("res") {
                    val rawCodec = VideoCodecSettings.codec == VideoCodecSettings.Codec.Raw
                    val shownResolution = if (rawCodec) VideoResolutionMode.OPEN_GATE else state.videoResolution
                    var resOpen by remember { mutableStateOf(false) }
                    val resChoices = {
                        VideoResolutionMode.entries.map { r ->
                            ChoiceItem(r.topBarLabel(), "", r == state.videoResolution, "video_res_${r.name}") {
                                dispatch(SetVideoResolution(r))
                            }
                        }
                    }
                    Box(Modifier.fillMaxSize()) {
                        DockKeyButton(
                            label = "RES",
                            value = shownResolution.topBarLabel(),
                            active = resOpen,
                            enabled = !videoLocked && !rawCodec,
                            orientation = o,
                            testTag = CaptureTestTags.TOPBAR_VIDEO_RESOLUTION,
                            description = if (rawCodec) "RAW video records Open Gate."
                            else "Video resolution ${state.videoResolution.label}. Tap to choose."
                        ) {
                            haptics.selection()
                            if (openChoices("video_res", "RES", resChoices())) resOpen = true
                        }
                        ChoiceMenu(resOpen, { resOpen = false }, "RES", resChoices(), o)
                    }
                }
                cell("aspect") {
                    val options = VideoAspect.entries
                    val rawCodec = VideoCodecSettings.codec == VideoCodecSettings.Codec.Raw
                    val shown = if (rawCodec) VideoAspect.Native else state.videoAspect
                    AspectTopBarChoice(
                        state = state,
                        enabled = !videoLocked && !rawCodec,
                        icon = Icons.Outlined.MovieFilter,
                        kind = "Video",
                        testPrefix = "topbar_video_aspect",
                        current = shown.let { AspectChoice(it.id, it.label, it.shortLabel, it.group) },
                        defaultId = VideoAspect.Native.id,
                        options = options.map { AspectChoice(it.id, it.label, it.shortLabel, it.group) },
                        groups = VideoAspect.groups,
                        turned = turned,
                        useDockFace = true
                    ) { id -> options.firstOrNull { it.id == id }?.let { dispatch(SetVideoAspect(it)) } }
                }
                cell("fps") {
                    var fpsOpen by remember { mutableStateOf(false) }
                    val fpsChoices = {
                        state.videoFpsChoices().map { f ->
                            ChoiceItem("$f", "FPS", f == state.effectiveVideoFps(), "video_fps_$f") {
                                dispatch(SetVideoFps(f))
                            }
                        }
                    }
                    Box(Modifier.fillMaxSize()) {
                        DockKeyButton(
                            label = "FPS",
                            value = "${state.effectiveVideoFps()}",
                            active = fpsOpen,
                            enabled = !videoLocked,
                            orientation = o,
                            testTag = CaptureTestTags.TOPBAR_VIDEO_FPS,
                            description = "Video frame rate ${state.effectiveVideoFps()} fps. Tap to choose."
                        ) {
                            haptics.selection()
                            if (openChoices("video_fps", "FPS", fpsChoices())) fpsOpen = true
                        }
                        ChoiceMenu(fpsOpen, { fpsOpen = false }, "FPS", fpsChoices(), o)
                    }
                }
                cell("log") {
                    DockKeyButton(
                        label = "LOG",
                        value = if (state.videoLogEnabled) "ON" else "OFF",
                        active = state.videoLogEnabled,
                        enabled = !videoLocked,
                        orientation = o,
                        testTag = CaptureTestTags.TOPBAR_VIDEO_LOG,
                        description = "LOG recording",
                        role = Role.Switch,
                        extraSemantics = {
                            toggleableState = ToggleableState(state.videoLogEnabled)
                        }
                    ) {
                        haptics.selection()
                        dispatch(ToggleVideoLog)
                    }
                }
                cell("codec") { VideoFormatChoice(videoLocked, o, useDockFace = true) }
                cell("timer") { SelfTimerTopBarChoice(state, dispatch, o, useDockFace = true) }
                cell("torch") { FlashTopBarButton(state, o, useDockFace = true) }
                if (!DockLayout.fnShowsLook && !DockLayout.lookUnderFn) cell("look") { DockLookCell(o, dockContext) }
                remember { com.rawr.camera.video.FrontPip.load(dockContext) }
                if (com.rawr.camera.video.FrontPip.buttonEnabled) cell("front") {
                    FrontPipButton(
                        locked = videoLocked,
                        frontMain = state.capabilities.lenses.firstOrNull { it.id == state.selectedLensId }?.isFrontLens() == true
                    )
                }
                cell("stab") {
                    var saved by remember { mutableIntStateOf(com.rawr.camera.video.StabilizerSensor.mode(dockContext)) }
                    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
                        saved = com.rawr.camera.video.StabilizerSensor.mode(dockContext)
                        DockLayout.stabMode = -1
                        onPauseOrDispose { }
                    }
                    val stab = if (DockLayout.stabMode >= 0) DockLayout.stabMode else saved
                    val stabRaw = stab > 0 && VideoCodecSettings.codec == VideoCodecSettings.Codec.Raw
                    DockToggleCell(
                        "STAB", if (stabRaw) "RAW" else listOf("OFF", "STD", "STRONG")[stab], stab > 0 && !stabRaw, o,
                        onLongClick = {
                            dockContext.startActivity(SettingsActivity.openIntent(dockContext, SettingsSection.VideoEncoder))
                        }
                    ) {
                        if (!videoLocked) {
                            val next = (stab + 1) % 3
                            com.rawr.camera.video.StabilizerSensor.setMode(dockContext, next)
                            DockLayout.stabMode = next
                        }
                    }
                }
                cell("film") {
                    val filmOut = if (state.videoLogEnabled) "LOG" else if (state.videoFps > 30) "30+"
                    else if (DockDcp.current?.selectedFile != null) "DCP" else null
                    DockToggleCell("FILM", if (!state.filmSimEnabled) "OFF" else filmOut ?: "ON",
                        state.filmSimEnabled && filmOut == null, o,
                        onLongClick = {
                            dockContext.startActivity(SettingsActivity.openIntent(dockContext, SettingsSection.FilmSim))
                        }
                    ) { if (!videoLocked) dispatch(com.rawr.camera.architecture.ToggleFilmSim) }
                }
            } else {
                cell("file") {
                    val dngOnly = state.capabilities.dngOnly
                    val format = CaptureOutputFormat.from(state.dngEnabled, state.jpegEnabled, dngOnly)
                    val (fmtBg, fmtFg, fmtBorder) = when (format) {
                        CaptureOutputFormat.DngAndJpeg -> Triple(
                            Color(0xFF153D29), Color(0xFF9BF0BE), Color(0xFF39A96B).copy(alpha = 0.42f)
                        )
                        CaptureOutputFormat.Dng -> Triple(
                            Color(0xFF3F3110), Color(0xFFFFDF8E), Color(0xFFD9A441).copy(alpha = 0.42f)
                        )
                        CaptureOutputFormat.Jpeg -> Triple(
                            Color(0xFF5A1520), Color(0xFFFFD5D9), Color(0xFFE05263).copy(alpha = 0.42f)
                        )
                    }
                    var fileOpen by remember { mutableStateOf(false) }
                    val fileChoices = {
                        CaptureOutputFormat.entries.map { f ->
                            ChoiceItem(when (f) {
                                CaptureOutputFormat.DngAndJpeg -> "BOTH"
                                CaptureOutputFormat.Jpeg -> "JPEG"
                                CaptureOutputFormat.Dng -> "DNG"
                            }, if (f == CaptureOutputFormat.DngAndJpeg) "DNG + JPEG" else "", f == format,
                                "file_${f.name}") { dispatch(SetOutputFormat(f)) }
                        }
                    }
                    Box(Modifier.fillMaxSize()) {
                        if (fileOpen) ChoiceMenu(true, { fileOpen = false }, "FILE", fileChoices(), o)
                        DockKeyButton(
                            label = "FILE",
                            value = when (format) {
                                CaptureOutputFormat.Dng -> "DNG"
                                CaptureOutputFormat.DngAndJpeg -> "DNG+JPG"
                                CaptureOutputFormat.Jpeg -> "JPEG"
                            },
                            active = fileOpen,
                            enabled = !dngOnly,
                            orientation = o,
                            testTag = CaptureTestTags.TOPBAR_JPEG,
                            description = if (dngOnly) "Output format: DNG only on this lens"
                            else "Output format: ${format.label}. Tap to choose",
                            containerColorOverride = if (relief) {
                                if (dngOnly) fmtBg.copy(alpha = 0.55f) else fmtBg
                            } else null,
                            contentColorOverride = if (dngOnly) fmtFg.copy(alpha = 0.58f) else fmtFg,
                            labelColorOverride = if (dngOnly) fmtFg.copy(alpha = 0.45f) else fmtFg.copy(alpha = 0.72f),
                            borderColorOverride = if (relief) {
                                if (dngOnly) fmtBorder.copy(alpha = 0.25f) else fmtBorder
                            } else null,
                            indicatorColorOverride = if (dngOnly) fmtFg.copy(alpha = 0.4f) else fmtFg
                        ) {
                            haptics.selection()
                            if (openChoices("file_format", "FILE", fileChoices())) fileOpen = true
                        }
                    }
                }
                cell("format") {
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
                        turned = turned,
                        useDockFace = true
                    ) { id -> options.firstOrNull { it.id == id }?.let { dispatch(SetPhotoAspect(it)) } }
                }
                cell("timer") { SelfTimerTopBarChoice(state, dispatch, o, useDockFace = true) }
                val nightTab by com.rawr.camera.night.NightSettings.modeOn.collectAsState()
                val panoTab by com.rawr.camera.pano.PanoMode.on.collectAsState()
                if (!nightTab && !panoTab) cell("drive") {
                    val burstOn by com.rawr.camera.burst.BurstDrive.on.collectAsState()
                    val intervalOn by com.rawr.camera.burst.BurstDrive.intervalOn.collectAsState()
                    val bracketOn by com.rawr.camera.burst.BurstDrive.bracketOn.collectAsState()
                    val combineKind by com.rawr.camera.burst.BurstDrive.combineKind.collectAsState()
                    DockToggleCell(
                        "DRIVE",
                        if (!burstOn) "SINGLE" else if (combineKind != 0) com.rawr.camera.burst.CombineDrive.name(combineKind)
                        else if (bracketOn) "BRACKET" else if (intervalOn) "INTERVAL" else "BURST",
                        burstOn,
                        o,
                        containerColorOverride = if (relief && burstOn) colorScheme.secondaryContainer else null,
                        contentColorOverride = if (burstOn) (if (relief) colorScheme.onSecondaryContainer else colorScheme.secondary) else null,
                        indicatorColorOverride = if (burstOn) colorScheme.secondary else null,
                        onLongClick = {
                            com.rawr.camera.burst.BurstViewerActivity.open(dockContext)
                        }
                    ) {
                        val drive = com.rawr.camera.burst.BurstDrive
                        val current = drive.mode()
                        DockTray.toggle(DockTray.Spec("drive", "DRIVE", drive.MODES.map { m ->
                            DockTray.Item(m, when (m) {
                                "SINGLE" -> "1 photo"
                                "BURST" -> "RAW"
                                "INTERVAL" -> "Timed"
                                "BRACKET" -> "Exposures"
                                "DOUBLE" -> "Blend"
                                else -> "Halves"
                            }, m == current, "drive_$m") { drive.select(m) }
                        }))
                    }
                }
                if (!nightTab) cell("flash") { FlashTopBarButton(state, o, useDockFace = true) }
                if (!DockLayout.fnShowsLook && !DockLayout.lookUnderFn) cell("look") { DockLookCell(o, dockContext) }
                cell("film") {
                    DockToggleCell("FILM", if (state.filmSimEnabled) "ON" else "OFF", state.filmSimEnabled, o,
                        onLongClick = {
                            dockContext.startActivity(SettingsActivity.openIntent(dockContext, SettingsSection.FilmSim))
                        }
                    ) { dispatch(com.rawr.camera.architecture.ToggleFilmSim) }
                }
                cell("multif") {
                    val mfActive = state.experimentalMultiframeEnabled
                    DockToggleCell(
                        "MULTI-F",
                        if (!mfActive) "OFF" else when (state.multiframeAlgorithm) {
                            com.rawr.camera.settings.model.MultiframeMergeAlgorithm.HdrPlusQuality -> "HDR+ Q"
                            com.rawr.camera.settings.model.MultiframeMergeAlgorithm.HdrPlusBracketed -> "HDR+ B"
                            com.rawr.camera.settings.model.MultiframeMergeAlgorithm.Rexture -> "REXTURE"
                        },
                        mfActive, o,
                        containerColorOverride = if (relief && mfActive) colorScheme.tertiaryContainer else null,
                        contentColorOverride = if (mfActive) (if (relief) colorScheme.onTertiaryContainer else colorScheme.tertiary) else null,
                        indicatorColorOverride = if (mfActive) colorScheme.tertiary else null,
                        onLongClick = {
                            dockContext.startActivity(SettingsActivity.openIntent(dockContext, SettingsSection.Multiframe))
                        }
                    ) { dispatch(com.rawr.camera.architecture.ToggleMultiframe) }
                }
                if (!nightTab) cell("mem") {
                    remember(MemSlots.session) { MemSlots.load(dockContext) }
                    val memValue = MemSlots.keyValue(state)
                    DockToggleCell("MEM", memValue, memValue != "—" || MemSlots.open, o, onLongClick = {
                        val back = MemSlots.back(state, MemSlots.profiles)
                        memHelp?.show(if (back != null) "MEM: back to the settings before" else "MEM: nothing to go back to")
                    }) {
                        MemSlots.toggle()
                    }
                }
                cell("frames") {
                    val frameRevision = com.rawr.camera.frame.FrameStore.revision.intValue
                    val frame = remember(frameRevision) { com.rawr.camera.frame.FrameStore.load(dockContext) }
                    DockToggleCell("P.FRAME", if (frame.enabled) frame.style.label else "OFF", frame.enabled, o, onLongClick = {
                        com.rawr.camera.frame.FrameStore.save(dockContext, frame.copy(enabled = !frame.enabled))
                        memHelp?.show(if (frame.enabled) "Photo frame: off" else "Photo frame: on")
                    }) {
                        dockContext.startActivity(com.rawr.camera.frame.FrameActivity.openIntent(dockContext))
                    }
                }
                cell("dcp") {
                    val dcp = DockDcp.current
                    val profiles = dcp?.profiles.orEmpty()
                    val selected = profiles.firstOrNull { it.file == dcp?.selectedFile }
                    DockToggleCell("DCP", if (profiles.isEmpty()) "—" else DockDcp.shortName(selected?.name), selected != null, o,
                        onLongClick = {
                            dockContext.startActivity(SettingsActivity.openIntent(dockContext, SettingsSection.Lens))
                        }
                    ) {
                        if (dcp == null || profiles.isEmpty()) {
                            memHelp?.show("DCP: no profiles for this lens (Settings > Lens)")
                        } else {
                            DockTray.toggle(DockTray.Spec("dcp_${dcp.lensId}", "DCP PROFILE",
                                listOf(DockTray.Item("DEFAULT", "CAMERA", dcp.selectedFile == null, "dock_dcp_default") {
                                    DockDcp.select(null)
                                }) + profiles.map { profile ->
                                    DockTray.Item(DockDcp.shortName(profile.name), DockDcp.restOfName(profile.name),
                                        profile.file == dcp.selectedFile, "dock_dcp_${profile.file}") { DockDcp.select(profile.file) }
                                }))
                        }
                    }
                }
                if (PriorityToggleState.style == PriorityToggleStyle.TOP_BAR && state.priorityToggleAvailable()) {
                    cell("si") { PriorityToggleTopBarButton(if (turned) state.copy(orientation = o) else state, dispatch) }
                }
            }
            cell("peaking") { dockPeaking() }
            cell("scope") { dockWave() }
            cell("view") {
                val viewActive = state.monitorPanelOpen || state.armedOverlays.isNotEmpty() ||
                    state.falseColorManual || state.activeScopes.isNotEmpty() || vfControlsHidden
                DockKeyButton(
                    label = "VIEW",
                    value = "\u00B7\u00B7\u00B7",
                    active = viewActive,
                    enabled = true,
                    orientation = o,
                    testTag = CaptureTestTags.TOPBAR_MONITOR,
                    description = "Monitoring and overlays",
                    role = Role.Switch,
                    extraSemantics = {
                        toggleableState = ToggleableState(viewActive)
                    }
                ) {
                    haptics.selection()
                    dispatch(ToggleMonitorPanel)
                }
            }
            cell("setup") {
                DockKeyButton(
                    label = "SETUP",
                    value = "\u00B7\u00B7\u00B7",
                    active = false,
                    enabled = !videoLocked,
                    orientation = o,
                    testTag = CaptureTestTags.TOPBAR_SETTINGS,
                    description = "Open Settings"
                ) {
                    haptics.selection()
                    onOpenSettings()
                }
            }
            val slotModifier = if (relief) Modifier else Modifier.dockCell(false, dockColors)
            val shownCells = DockLayout.ordered(dockMode, dockRow, cells) { it.first }
            val shownIds = shownCells.map { it.first }
            shownCells.forEach { (id, content) ->
                androidx.compose.runtime.key(id) {
                    DockEditable(dockMode, dockRow, id, shownIds,
                        Modifier.weight(1f).fillMaxHeight().then(slotModifier),
                        hideable = id != "setup",
                        onTap = { haptics.selection(); DockLayout.togglePin(dockContext, dockVideo, id) }
                    ) { content() }
                }
            }
            if (dockPart == 2) {
                if (DockLayout.editing) TopBarSlot(dockColors) {
                    DockToggleCell("RESET", "ALL", false, o, onLongClick = {}) {
                        DockLayout.reset(dockContext, dockMode, dockVideo)
                    }
                }
                TopBarSlot(dockColors) {
                    DockToggleCell("EDIT", if (DockLayout.editing) "DONE" else "\u00B7\u00B7\u00B7", DockLayout.editing, o, onLongClick = {}) {
                        DockLayout.editing = !DockLayout.editing
                    }
                }
            }
        }
    }
}

@Composable
private fun RowScope.TopBarSlot(dockColors: DockTonalColors, content: @Composable () -> Unit) {
    Box(
        Modifier.weight(1f).fillMaxHeight().then(if (DockLayout.relief) Modifier else Modifier.dockCell(false, dockColors)),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

/**
 * M3 Expressive tonal key container for Studio / Minimal Dock top-bar & Fn cells.
 * Relief mode renders smooth tonal key surfaces (`surfaceContainerHigh` idle, `primaryContainer` + `onPrimaryContainer`
 * active) with bounded ripple and `0.93f` spring press squish; Flat mode keeps the bare hairline/dot language.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DockKeyButton(
    label: String,
    value: String,
    active: Boolean,
    enabled: Boolean,
    orientation: Orientation,
    testTag: String,
    description: String,
    modifier: Modifier = Modifier,
    role: Role = Role.Button,
    containerColorOverride: Color? = null,
    contentColorOverride: Color? = null,
    labelColorOverride: Color? = null,
    borderColorOverride: Color? = null,
    indicatorColorOverride: Color? = null,
    onLongClickLabel: String? = null,
    onLongClick: (() -> Unit)? = null,
    extraSemantics: (SemanticsPropertyReceiver.() -> Unit)? = null,
    onClick: () -> Unit
) {
    val relief = DockLayout.relief
    val colorScheme = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val cornerRadius by rememberExpressiveCornerRadius(
        active = active,
        pressed = pressed && enabled,
        inactiveRadius = 11.dp,
        activeRadius = 14.dp,
        pressedRadius = 8.dp
    )
    val shape = if (relief) RoundedCornerShape(cornerRadius) else CaptureTextRippleShape
    val bgColor by animateColorAsState(
        targetValue = containerColorOverride ?: when {
            !relief -> Color.Transparent
            !enabled -> colorScheme.surfaceContainer.copy(alpha = 0.55f)
            active -> colorScheme.primaryContainer
            else -> colorScheme.surfaceContainerHigh
        },
        animationSpec = captureColorSpec(),
        label = "dockKeyBg"
    )
    val borderColor by animateColorAsState(
        targetValue = borderColorOverride ?: when {
            !relief -> Color.Transparent
            !enabled -> colorScheme.outlineVariant.copy(alpha = 0.45f)
            active -> colorScheme.primary.copy(alpha = 0.35f)
            else -> colorScheme.outlineVariant
        },
        animationSpec = captureColorSpec(),
        label = "dockKeyBorder"
    )
    val indicatorColor by animateColorAsState(
        targetValue = indicatorColorOverride ?: colorScheme.primary,
        animationSpec = captureColorSpec(),
        label = "dockKeyIndicatorColor"
    )
    val indicatorProgress by animateFloatAsState(
        targetValue = if (relief && active && enabled) 1f else 0f,
        animationSpec = expressiveSpatialSpring(),
        label = "dockKeyIndicator"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .then(if (relief) Modifier.padding(horizontal = 2.dp, vertical = 3.dp) else Modifier)
            .capturePressDim(interactionSource, pressedScale = if (enabled) 0.93f else 1f)
            .clip(shape)
            .then(
                if (relief) {
                    Modifier
                        .background(bgColor, shape)
                        .border(0.75.dp, borderColor, shape)
                } else {
                    Modifier
                }
            )
            .testTag(testTag)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true),
                enabled = enabled,
                role = role,
                onLongClickLabel = onLongClickLabel,
                onLongClick = onLongClick,
                onClick = onClick
            )
            .semantics {
                contentDescription = description
                extraSemantics?.invoke(this)
            },
        contentAlignment = Alignment.Center
    ) {
        if (indicatorProgress > 0.01f) {
            Box(
                Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 3.5.dp)
                    .size(width = 14.dp, height = 2.dp)
                    .graphicsLayer {
                        scaleX = indicatorProgress
                        alpha = indicatorProgress.coerceIn(0f, 1f)
                    }
                    .background(indicatorColor, CircleShape)
            )
        }
        DockFace(
            label = label,
            value = value,
            active = active,
            enabled = enabled,
            orientation = orientation,
            labelColorOverride = labelColorOverride,
            valueColorOverride = contentColorOverride,
            indicatorColorOverride = indicatorColorOverride
        )
    }
}

/**
 * Rawr 17U fork, dock layout: an option's face - its name over its value, with M3E tonal colors in Relief mode,
 * smooth animated value transitions, and classic accent dot/text in Flat mode.
 */
@Composable
private fun DockFace(
    label: String,
    value: String,
    active: Boolean,
    enabled: Boolean,
    orientation: Orientation,
    labelColorOverride: Color? = null,
    valueColorOverride: Color? = null,
    indicatorColorOverride: Color? = null
) {
    val relief = DockLayout.relief
    val colorScheme = MaterialTheme.colorScheme
    val dockColors = rememberDockTonalColors()
    val turned = orientation == Orientation.Landscape
    val labelColor by animateColorAsState(
        targetValue = labelColorOverride ?: when {
            relief && !enabled -> colorScheme.onSurfaceVariant.copy(alpha = 0.40f)
            relief && active -> colorScheme.onPrimaryContainer.copy(alpha = 0.78f)
            relief -> colorScheme.onSurfaceVariant
            active -> colorScheme.onSurface.copy(alpha = 0.80f)
            else -> colorScheme.onSurfaceVariant
        },
        animationSpec = captureColorSpec(),
        label = "dockFaceLabel"
    )
    val valueColor by animateColorAsState(
        targetValue = valueColorOverride ?: when {
            !enabled -> colorScheme.onSurfaceVariant.copy(alpha = 0.42f)
            relief && active -> colorScheme.onPrimaryContainer
            relief -> colorScheme.onSurface
            active -> colorScheme.primary
            else -> colorScheme.onSurface.copy(alpha = 0.88f)
        },
        animationSpec = captureColorSpec(),
        label = "dockFaceValue"
    )
    val dotColors = if (indicatorColorOverride != null) dockColors.copy(primary = indicatorColorOverride) else dockColors
    Column(
        Modifier
            .uprightInLandscape(orientation)
            .then(if (!relief) Modifier.dockDot(active, dotColors) else Modifier)
            .padding(horizontal = 3.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            tr(label),
            color = labelColor,
            fontFamily = CaptureMono,
            fontSize = 7.5.sp,
            lineHeight = 9.sp,
            letterSpacing = .8.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip
        )
        AnimatedContent(
            targetState = value,
            transitionSpec = {
                (slideInVertically(expressiveFastSpring()) { it / 2 } + fadeIn(tween(150))) togetherWith
                    (slideOutVertically(tween(110)) { -it / 2 } + fadeOut(tween(100)))
            },
            contentAlignment = Alignment.Center,
            label = "dockFaceValueAnim"
        ) { currentVal ->
            val joined = !turned && currentVal.count { it == '+' } == 1 && currentVal.length > 5
            val valueFontSize = if (turned) {
                if (currentVal.split(' ').maxOf { it.length } > 5) 8.5.sp else 10.5.sp
            } else if (joined) {
                if (currentVal.length >= 7) 7.8.sp else 8.8.sp
            } else if (currentVal.length > 8) {
                9.sp
            } else if (currentVal.length > 5) {
                10.sp
            } else {
                11.5.sp
            }
            val valueLineHeight = if (turned) 11.sp else 14.sp
            Text(
                if (joined) buildAnnotatedString {
                    val (left, right) = currentVal.split('+')
                    append(left)
                    withStyle(SpanStyle(fontSize = 6.sp, color = labelColor)) { append("+") }
                    append(right)
                } else AnnotatedString(if (turned) tr(currentVal).replace(' ', '\n') else tr(currentVal)),
                color = valueColor,
                fontFamily = CaptureMono,
                style = TextStyle(
                    fontSize = valueFontSize,
                    lineHeight = valueLineHeight,
                    letterSpacing = if (joined) (-0.3).sp else 0.sp,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    fontFeatureSettings = "tnum"
                ),
                maxLines = if (turned) 2 else 1,
                softWrap = false,
                overflow = TextOverflow.Clip
            )
        }
    }
}

/** Dock layout: a cell that switches something on and off at a tap; a long press opens its settings. */
@Composable
private fun DockToggleCell(
    label: String,
    value: String,
    active: Boolean,
    o: Orientation,
    containerColorOverride: Color? = null,
    contentColorOverride: Color? = null,
    indicatorColorOverride: Color? = null,
    onLongClick: () -> Unit,
    onClick: () -> Unit
) {
    val haptics = LocalCaptureHaptics.current
    DockKeyButton(
        label = label,
        value = value,
        active = active,
        enabled = true,
        orientation = o,
        testTag = "dock_cell_$label",
        description = "$label $value. Tap to switch, long press for settings.",
        containerColorOverride = containerColorOverride,
        contentColorOverride = contentColorOverride,
        indicatorColorOverride = indicatorColorOverride,
        onLongClickLabel = "$label settings",
        onLongClick = {
            haptics.longPress()
            onLongClick()
        },
        onClick = {
            haptics.selection()
            onClick()
        }
    )
}

/** Dock layout: the look in use; a tap opens the look sheet (the film sheet with Film on), a long press its settings. */
@Composable
private fun DockLookCell(o: Orientation, context: android.content.Context) {
    DockToggleCell(
        "LOOK", LookSheetState.label.uppercase(), LookSheetState.open, o,
        onLongClick = {
            val section = if (LookSheetState.film) SettingsSection.FilmSim
            else SettingsSection.LookHub
            context.startActivity(SettingsActivity.openIntent(context, section))
        }
    ) {
        LookSheetState.open = !LookSheetState.open
    }
}
