package com.rawr.camera.ui

import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.layout

import com.rawr.camera.i18n.tr
import android.net.Uri
import android.util.Size
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import com.rawr.camera.ui.icons.Icons
import com.rawr.camera.ui.icons.outlined.BurstMode
import com.rawr.camera.ui.icons.outlined.MovieFilter
import com.rawr.camera.ui.icons.rounded.CameraAlt
import com.rawr.camera.ui.icons.rounded.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rawr.camera.architecture.CaptureDispatch
import com.rawr.camera.architecture.SelectLens
import com.rawr.camera.architecture.SetCaptureMode
import com.rawr.camera.architecture.ToggleFilmSim
import com.rawr.camera.architecture.ToggleMultiframe
import com.rawr.camera.architecture.TriggerCapture
import com.rawr.camera.model.CaptureControlLayout
import com.rawr.camera.model.CaptureMode
import com.rawr.camera.model.CaptureSavePhase
import com.rawr.camera.model.CaptureUiState
import com.rawr.camera.model.LongExposureUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun CaptureControls(
    state: CaptureUiState,
    dispatch: CaptureDispatch,
    modifier: Modifier,
    latestImageUri: Uri? = null,
    onOpenLatestImage: () -> Unit = {},
    onOpenRenderer: () -> Unit = {},
    onOpenFilmSimSettings: () -> Unit = {},
    onOpenMultiframeSettings: () -> Unit = {},
    onOpenLensSettings: (String) -> Unit = {},
    dcp: com.rawr.camera.model.DcpQuickState? = null,
    onSelectDcp: (String?) -> Unit = {},
    videoControls: VideoControlState = VideoControlState(),
    onToggleVideoRecording: () -> Unit = {},
    /** Transparent background for floating over a bleeding viewfinder (16:9 video, 3:2/16:9 photo). */
    overlay: Boolean = false,
    /**
     * Rawr 17U fork: smaller gaps around the lens, shutter and mode rows (compact layout), for the layout that keeps
     * the exposure row under the picture (CaptureLayout, ValuesBelowPicture): 20 dp less in all.
     */
    tight: Boolean = false,
    /** Rawr 17U fork, U5: a FILM / LOOK sheet is open in the lens row's room (PanelPlace): the row gives way. */
    panelOpen: Boolean = false,
    /** Lens and mode selectors fade out while recording (17U clean recording view). */
    selectorsAlpha: Float = 1f,
    /** Rawr 17U fork, U6: video whose picture ends at the panel (Open Gate): the panel holds the recording clock. */
    openGatePanel: Boolean = false
) {
    val isVideo = state.captureMode == CaptureMode.Video
    // Lens switching and mode switching are disabled while a video recording
    // is active; the native session must not bounce mid-record.
    val recordingLock = isVideo && (videoControls.recording || videoControls.busy)
    // Rawr 17U fork: the lens changes while recording (the file keeps going; ~0.6 s of still picture at the switch),
    // in HEVC/APV. Not in RAW video; in Open Gate only to lenses whose RAW fills the frame (checked on the tap).
    val lensSwitchWhileRecording = isVideo && videoControls.recording && !videoControls.busy &&
        com.rawr.camera.video.VideoCodecSettings.codec != com.rawr.camera.video.VideoCodecSettings.Codec.Raw
    val lensLock = recordingLock && !lensSwitchWhileRecording
    // Rawr 17U fork: the front lens in use as the main camera leaves no front camera for the box (FrontPip).
    val frontMainLens = state.capabilities.lenses.firstOrNull { it.id == state.selectedLensId }?.isFrontLens() == true
    if (isVideo || state.captureLayout == CaptureControlLayout.Compact) {
        // Shared bottom cluster: identical heights and element positions in
        // both modes. The center swaps photo shutter <-> 70dp record button;
        // video sides stay empty (same row height); the mode strip is always
        // below. No thumbnail, MERGED, or FILM in video mode.
        Column(
            modifier
                .background(if (overlay) Color.Transparent else CaptureColors.Surface)
                // U6: the panel beside the picture is narrow; its rows keep 4 dp from its sides.
                .padding(horizontal = if (PanelPlace.sideways) 4.dp else 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            val lensAlpha by animateFloatAsState(
                if (panelOpen) 0f else 1f, indicatorSpring(), label = "lens visibility"
            )
            Box(
                Modifier.fillMaxWidth()
                    .onGloballyPositioned { if (tight) PanelPlace.lensRowPx = it.size.height }
                    .padding(top = if (tight) 4.dp else 10.dp),
                contentAlignment = Alignment.Center
            ) {
                LensAndDcpSelector(
                    dcp = dcp,
                    onSelectDcp = onSelectDcp,
                    grouped = true,
                    state = state,
                    dispatch = dispatch,
                    onOpenLensSettings = onOpenLensSettings,
                    enabled = !lensLock && !panelOpen,
                    modifier = Modifier.graphicsLayer {
                        alpha = lensAlpha.coerceIn(0f, 1f) * selectorsAlpha
                        scaleX = .95f + lensAlpha * .05f
                        scaleY = scaleX
                    }
                )

            }
            if (PanelPlace.sideways) {
                // U6, the narrow panel beside the picture. Photo: multiframe, FILM and LOOK in one row, then the
                // gallery and the shutter. Open Gate video (Paulo's pick, option B): a large time code with the
                // recording time left, then the sound meter, the record button and LOOK. The PHOTO / VIDEO strip
                // sits lower, the spare length around the shutter row.
                val openGateVideo = isVideo && openGatePanel
                if (!isVideo) {
                    Row(
                        Modifier.fillMaxWidth().padding(top = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PhotoLookToggles(state, dispatch, onOpenFilmSimSettings, onOpenMultiframeSettings)
                        LookSheetButton(Modifier.graphicsLayer { alpha = selectorsAlpha })
                    }
                }
                Spacer(Modifier.weight(1f))
                if (openGateVideo) RecordingClock(videoControls)
                Row(
                    Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 4.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!isVideo) {
                        Thumbnail(state = state, imageUri = latestImageUri, onClick = onOpenLatestImage,
                            onLongClick = onOpenRenderer, modifier = Modifier, size = 48.dp, showCaption = false)
                    } else if (openGateVideo) {
                        Box(Modifier.width(52.dp).height(100.dp), contentAlignment = Alignment.Center) {
                            AudioMeter(videoControls.audio, recording = videoControls.recording,
                                modifier = Modifier.uprightMeter())
                        }
                    }
                    if (isVideo) {
                        VideoRecordButton(state = videoControls, orientation = state.orientation,
                            onClick = onToggleVideoRecording, countingDown = state.selfTimerRemainingMs != null)
                    } else {
                        Shutter(dispatch = dispatch, modifier = Modifier, countingDown = state.selfTimerRemainingMs != null,
                            longExposure = state.longExposure)
                    }
                    if (isVideo) {
                        if (openGateVideo && com.rawr.camera.video.FrontPip.buttonEnabled) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                LookSheetButton(Modifier.graphicsLayer { alpha = selectorsAlpha })
                                FrontPipButton(
                                    locked = recordingLock,
                                    frontMain = frontMainLens,
                                    modifier = Modifier.graphicsLayer { alpha = selectorsAlpha }
                                )
                            }
                        } else {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                LookSheetButton(Modifier.graphicsLayer { alpha = selectorsAlpha })
                                FrontPipButton(
                                    locked = recordingLock,
                                    frontMain = frontMainLens,
                                    modifier = Modifier.graphicsLayer { alpha = selectorsAlpha }
                                )
                            }
                        }
                    } else {
                        Spacer(Modifier.size(48.dp))
                    }
                }
                Spacer(Modifier.weight(1f))
                ModeSelectorStrip(
                    state = state,
                    dispatch = dispatch,
                    enabled = !recordingLock,
                    modifier = Modifier.padding(bottom = 2.dp).graphicsLayer { alpha = selectorsAlpha }
                )
            } else {
            Row(
                Modifier.fillMaxWidth().padding(
                    top = when {
                        PanelPlace.keptLandscape -> 3.dp
                        tight -> 6.dp
                        else -> 12.dp
                    },
                    bottom = when {
                        PanelPlace.keptLandscape -> 2.dp
                        tight -> 4.dp
                        else -> 8.dp
                    }
                ),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    // Rawr 17U fork: LOOK next to the shutter (LookSheet.kt), the gallery further out, mirroring
                    // multiframe and FILM on the other side; video has LOOK alone.
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(if (PanelPlace.keptLandscape) 6.dp else 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (!isVideo) {
                            Thumbnail(
                                state = state,
                                imageUri = latestImageUri,
                                onClick = onOpenLatestImage,
                                onLongClick = onOpenRenderer,
                                modifier = Modifier,
                                size = 48.dp,
                                showCaption = true
                            )
                        }
                        LookSheetButton(Modifier.graphicsLayer { alpha = selectorsAlpha })
                    }
                }
                AnimatedContent(
                    targetState = isVideo,
                    transitionSpec = {
                        (scaleIn(snappySpring(), initialScale = .84f) + fadeIn(tween(140))) togetherWith
                            (scaleOut(tween(110), targetScale = .84f) + fadeOut(tween(110)))
                    },
                    label = "shutter record transition"
                ) { video ->
                    if (video) {
                        VideoRecordButton(
                            state = videoControls,
                            orientation = state.orientation,
                            onClick = onToggleVideoRecording,
                            countingDown = state.selfTimerRemainingMs != null
                        )
                    } else {
                        Shutter(
                            dispatch = dispatch,
                            modifier = Modifier,
                            countingDown = state.selfTimerRemainingMs != null,
                            longExposure = state.longExposure
                        )
                    }
                }
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    if (!isVideo) {
                        PhotoLookToggles(state, dispatch, onOpenFilmSimSettings, onOpenMultiframeSettings)
                    } else {
                        // Rawr 17U fork: the front camera in the video (Settings > Video > Front camera).
                        FrontPipButton(locked = recordingLock, frontMain = frontMainLens, modifier = Modifier.graphicsLayer { alpha = selectorsAlpha })
                    }
                }
            }
            ModeSelectorStrip(
                state = state,
                dispatch = dispatch,
                enabled = !recordingLock,
                modifier = Modifier.padding(bottom = if (tight) 2.dp else 6.dp).graphicsLayer { alpha = selectorsAlpha }
            )
            }
        }
        return
    }
    Box(modifier.background(if (overlay) Color.Transparent else CaptureColors.Surface)) {
        LensAndDcpSelector(
            dcp = dcp,
            onSelectDcp = onSelectDcp,
            state = state,
            dispatch = dispatch,
            onOpenLensSettings = onOpenLensSettings,
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 5.dp)
        )
        Shutter(
            dispatch = dispatch,
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 39.dp),
            countingDown = state.selfTimerRemainingMs != null,
            longExposure = state.longExposure
        )
        ModeSelectorStrip(
            state = state,
            dispatch = dispatch,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp)
        )
        Thumbnail(
            state = state,
            imageUri = latestImageUri,
            onClick = onOpenLatestImage,
            onLongClick = onOpenRenderer,
            modifier = Modifier.align(Alignment.TopStart).padding(start = 34.dp, top = 50.dp)
        )
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(top = 50.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Spacer(Modifier.weight(1f))
            Spacer(Modifier.width(CaptureDimens.ShutterOuter))
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                PhotoLookToggles(state, dispatch, onOpenFilmSimSettings, onOpenMultiframeSettings)
            }
        }
    }
}

@Composable
private fun PhotoLookToggles(
    state: CaptureUiState,
    dispatch: CaptureDispatch,
    onOpenFilmSimSettings: () -> Unit,
    onOpenMultiframeSettings: () -> Unit
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(if (PanelPlace.sideways || PanelPlace.keptLandscape) 6.dp else 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CompactSidePill(
            icon = Icons.Outlined.BurstMode,
            label = when (state.multiframeAlgorithm) {
                com.rawr.camera.settings.model.MultiframeMergeAlgorithm.HdrPlusQuality -> "HDR+ Q"
                com.rawr.camera.settings.model.MultiframeMergeAlgorithm.HdrPlusBracketed -> "HDR+ B"
                com.rawr.camera.settings.model.MultiframeMergeAlgorithm.Rexture -> "Rexture"
            },
            active = state.experimentalMultiframeEnabled,
            testTag = CaptureTestTags.COMPACT_MULTIFRAME,
            contentDescription = if (state.experimentalMultiframeEnabled) {
                "Multiframe on. Tap to turn off. Long press for settings."
            } else {
                "Multiframe off. Tap to turn on. Long press for settings."
            },
            onClick = { dispatch(ToggleMultiframe) },
            onLongClick = onOpenMultiframeSettings,
            onLongClickLabel = "Multiframe settings",
            modifier = Modifier
        )
        CompactSidePill(
            icon = Icons.Outlined.MovieFilter,
            label = "Film",
            active = state.filmSimEnabled,
            testTag = CaptureTestTags.COMPACT_FILMSIM,
            contentDescription = if (state.filmSimEnabled) {
                "Film simulation on. Tap to turn off. Long press for settings."
            } else {
                "Film simulation off. Tap to turn on. Long press for settings."
            },
            onClick = { dispatch(ToggleFilmSim) },
            onLongClick = onOpenFilmSimSettings,
            onLongClickLabel = "Film simulation settings",
            modifier = Modifier
        )
    }
}

@Composable
internal fun LensSelector(
    state: CaptureUiState,
    dispatch: CaptureDispatch,
    modifier: Modifier,
    enabled: Boolean = true,
    onOpenLensSettings: (String) -> Unit = {},
    /** Boxed two-line buttons (Tele Zoom style); false keeps the bare text row (classic layout). */
    buttons: Boolean = false
) {
    val haptics = LocalCaptureHaptics.current
    val lenses = com.rawr.camera.model.TeleOpticalZoom.visibleLenses(state.capabilities.lenses)
    val indicator = remember { CaptureSelectionIndicator() }
    val buttonShape = RoundedCornerShape(10.dp)
    Row(
        modifier.horizontalScroll(androidx.compose.foundation.rememberScrollState()).captureSelectionTrack(
            indicator,
            lenses.map { it.id },
            state.selectedLensId,
            buttonShape,
            CaptureColors.Accent.copy(alpha = if (buttons) {
                if (enabled) 1f else .45f
            } else .16f),
            if (buttons) CaptureFlat.fill(Color(0xFF141414)) else Color.Transparent
        ),
        horizontalArrangement = Arrangement.spacedBy(if (buttons) 6.dp else 3.dp)
    ) {
        lenses.forEach { lens ->
            val lensSelected = state.selectedLensId == lens.id
            val topColor by animateColorAsState(
                (if (lensSelected) CaptureColors.OnAccent else Color.White).copy(alpha = if (enabled) 1f else .5f),
                captureColorSpec(), label = "lens label"
            )
            val detailColor by animateColorAsState(
                (if (lensSelected) CaptureColors.OnAccentSoft else Color(0xFF8C8C8C)).copy(alpha = if (enabled) 1f else .5f),
                captureColorSpec(), label = "lens detail"
            )
            val bareColor by animateColorAsState(
                if (lensSelected) CaptureColors.Accent.copy(alpha = if (enabled) 1f else .45f)
                else Color.White.copy(alpha = if (enabled) .38f else .18f),
                captureColorSpec(), label = "classic lens label"
            )
            Box(
                Modifier.captureSelectionOption(indicator, lens.id)
                    .widthIn(min = if (buttons) 44.dp else 32.dp)
                    .height(if (buttons) 44.dp else 28.dp)
                    .testTag(CaptureTestTags.lens(lens.id))
                    .then(
                        if (enabled) {
                            // Long press opens this lens's profile in settings.
                            Modifier.captureCombinedClickable(
                                shape = CaptureTextRippleShape,
                                onLongClickLabel = "${lens.displayName} lens settings",
                                onLongClick = {
                                    haptics.selection()
                                    onOpenLensSettings(lens.id)
                                }
                            ) {
                                haptics.selection()
                                dispatch(SelectLens(lens.id))
                            }
                        } else {
                            Modifier
                        }
                    )
                    .semantics {
                        contentDescription = "Lens ${lens.displayName}" +
                            if (enabled) ". Long press for settings." else " (unavailable while recording)"
                        role = Role.RadioButton
                        selected = lensSelected
                        if (!enabled) disabled()
                    }.then(if (buttons) Modifier.padding(horizontal = 8.dp) else Modifier),
                contentAlignment = Alignment.Center
            ) {
                if (buttons) {
                    // "3.2x 50MP": the zoom on top, the rest below in small mono.
                    val name = com.rawr.camera.model.TeleOpticalZoom.displayName(lens, state.teleZoomMm).trim()
                    val split = name.indexOf(' ')
                    val top = if (split > 0) name.substring(0, split) else name
                    val bottom = if (split > 0) name.substring(split + 1).trim() else ""
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.uprightInLandscape(state.orientation)
                    ) {
                        Text(
                            top,
                            color = topColor,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp,
                            lineHeight = 16.sp,
                            maxLines = 1
                        )
                        if (bottom.isNotEmpty()) {
                            Text(
                                bottom,
                                color = detailColor,
                                fontFamily = CaptureMono,
                                fontSize = 9.sp,
                                lineHeight = 11.sp,
                                letterSpacing = .5.sp,
                                maxLines = 1
                            )
                        }
                    }
                } else {
                Text(
                    com.rawr.camera.model.TeleOpticalZoom.displayName(lens, state.teleZoomMm),
                    color = bareColor,
                    fontFamily = CaptureMono,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp,
                    modifier = Modifier.uprightInLandscape(state.orientation)
                )
                }
            }
        }
    }
}

/**
 * PHOTO | VIDEO text strip below the shutter, in the render-profile strip
 * language (bare mono text, accent = active). Shared by both modes; locked
 * (with lens selection) while a video recording is active.
 */
@Composable
internal fun ModeSelectorStrip(
    state: CaptureUiState,
    dispatch: CaptureDispatch,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val haptics = LocalCaptureHaptics.current
    val colorScheme = MaterialTheme.colorScheme
    val indicator = remember { CaptureSelectionIndicator() }
    val nightOn by com.rawr.camera.night.NightSettings.modeOn.collectAsState()
    val nightRun by com.rawr.camera.night.NightRun.run.collectAsState()
    val canSwitch = enabled && nightRun == null
    val entries = remember {
        listOf(
            Triple("Photo", CaptureMode.Photo, false),
            Triple("Video", CaptureMode.Video, false),
            Triple("Night", CaptureMode.Photo, true)
        )
    }
    val selectedKey = when {
        state.captureMode == CaptureMode.Video -> "Video"
        nightOn -> "Night"
        else -> "Photo"
    }
    val pillShape = CircleShape
    val activePillColor = colorScheme.secondaryContainer.copy(alpha = if (canSwitch) 1f else .5f)
    val activeIconColor = colorScheme.onSecondaryContainer
    val trackColor = if (LocalDeckOverlay.current) {
        colorScheme.surfaceContainer.copy(alpha = .84f)
    } else {
        colorScheme.surfaceContainer
    }
    val sideways = PanelPlace.sideways
    val selectEntry: (Triple<String, CaptureMode, Boolean>) -> Unit = { (_, targetMode, targetNight) ->
        haptics.selection()
        com.rawr.camera.night.NightSettings.setMode(targetNight)
        if (state.captureMode != targetMode) dispatch(SetCaptureMode(targetMode))
    }
    Surface(
        modifier = modifier
            .testTag(CaptureTestTags.MODE_SELECTOR)
            .then(
                if (canSwitch) {
                    Modifier.pointerInput(selectedKey) {
                        var dragX = 0f
                        var switched = false
                        detectHorizontalDragGestures(
                            onDragStart = {
                                dragX = 0f
                                switched = false
                            },
                            onHorizontalDrag = { change, amount ->
                                dragX += amount
                                if (!switched) {
                                    val threshold = 22.dp.toPx()
                                    val idx = entries.indexOfFirst { it.first == selectedKey }.coerceAtLeast(0)
                                    val targetIdx = when {
                                        dragX <= -threshold -> (idx + 1).coerceAtMost(entries.lastIndex)
                                        dragX >= threshold -> (idx - 1).coerceAtLeast(0)
                                        else -> idx
                                    }
                                    if (targetIdx != idx) {
                                        switched = true
                                        selectEntry(entries[targetIdx])
                                    }
                                }
                                change.consume()
                            }
                        )
                    }
                } else Modifier
            ),
        shape = pillShape,
        color = trackColor,
        tonalElevation = 0.dp
    ) {
        Row(
            Modifier
                .padding(if (sideways) 3.dp else 4.dp)
                .captureSelectionTrack(
                    indicator,
                    entries.map { it.first },
                    selectedKey,
                    pillShape,
                    activePillColor
                ),
            horizontalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            entries.forEach { entry ->
                val (key, mode, nightTab) = entry
                val isSelected = key == selectedKey
                val label = tr(key)
                val iconTint by animateColorAsState(
                    if (isSelected) activeIconColor.copy(alpha = if (canSwitch) 1f else .6f)
                    else colorScheme.onSurfaceVariant.copy(alpha = if (canSwitch) 1f else .4f),
                    captureColorSpec(),
                    label = "mode icon"
                )
                Box(
                    Modifier
                        .height(if (sideways) 34.dp else 38.dp)
                        .widthIn(min = if (sideways) 56.dp else 68.dp)
                        .captureSelectionOption(indicator, key)
                        .testTag(CaptureTestTags.captureMode(key))
                        .then(
                            if (canSwitch) {
                                Modifier.captureClickable(shape = pillShape, pressedScale = .95f) {
                                    if (!isSelected) selectEntry(entry)
                                }
                            } else {
                                Modifier
                            }
                        )
                        .semantics {
                            contentDescription = "$label mode" +
                                (if (isSelected) ", active" else "") +
                                (if (canSwitch) "" else " (unavailable while active)")
                            role = Role.Tab
                            selected = isSelected
                            if (!canSwitch) disabled()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = if (sideways) 6.dp else 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(if (sideways) 3.dp else 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = when {
                                nightTab -> NightModeIcon
                                mode == CaptureMode.Photo -> Icons.Rounded.CameraAlt
                                else -> Icons.Rounded.Videocam
                            },
                            contentDescription = null,
                            tint = iconTint,
                            modifier = Modifier.size(if (sideways) 14.dp else 16.dp)
                        )
                        Text(
                            text = label,
                            color = iconTint,
                            style = if (sideways) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

private val NightModeIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "NightMode",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).addPath(
        pathData = addPathNodes(
            "M12,3a9,9 0 1,0 9,9c0,-0.46 -0.04,-0.92 -0.1,-1.36a5.389,5.389 0 0,1 -4.4,2.26a5.403,5.403 0 0,1 -3.14,-9.8c-0.44,-0.06 -0.9,-0.1 -1.36,-0.1z"
        ),
        fill = SolidColor(Color.Black)
    ).build()
}

@Composable
internal fun Shutter(
    dispatch: CaptureDispatch,
    modifier: Modifier,
    countingDown: Boolean = false,
    longExposure: LongExposureUiState = LongExposureUiState()
) {
    val haptics = LocalCaptureHaptics.current
    // Rawr 17U fork, NIGHT (from apos-fandango's rawr-xiaomi14u): the shutter plans and takes the Night shot; during a
    // run it is a stop square (the frames in are merged).
    val night by com.rawr.camera.night.NightSettings.modeOn.collectAsState()
    val nightRun by com.rawr.camera.night.NightRun.run.collectAsState()
    // The ring runs from the press over queue + exposure + readout: the HAL
    // can report capture start a full exposure late, so waiting for it would
    // show a spinner through the whole exposure and flash the ring.
    val exposing = longExposure.active
    var exposureProgress by remember(longExposure.startMs, longExposure.activeNs) {
        mutableStateOf(longExposure.progressAt(android.os.SystemClock.uptimeMillis()))
    }
    if (exposing && !longExposure.waiting) {
        LaunchedEffect(longExposure.startMs, longExposure.activeNs) {
            while (true) {
                exposureProgress = longExposure.progressAt(android.os.SystemClock.uptimeMillis())
                withFrameMillis { }
            }
        }
    }
    var pressed by remember { mutableStateOf(false) }
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) .90f else 1f,
        animationSpec = expressiveFastSpring(),
        label = "shutterPressScale"
    )
    Box(
        modifier
            .size(CaptureDimens.ShutterOuter)
            .testTag(CaptureTestTags.SHUTTER)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .background(Color.White.copy(alpha = .08f), CircleShape)
            .border(3.dp, Color.White.copy(alpha = .92f), CircleShape)
            .semantics {
                role = Role.Button
                contentDescription = when {
                    countingDown -> "Cancel self timer"
                    night && nightRun != null -> "Stop night exposure"
                    else -> "Shutter"
                }
                onClick {
                    haptics.capture()
                    dispatch(if (night) com.rawr.camera.night.NightControl.pressAction() else TriggerCapture)
                    true
                }
            }.pointerInput(night) {
                detectTapGestures(onPress = {
                    pressed = true
                    haptics.shutterTouch()
                    val released = try {
                        tryAwaitRelease()
                    } finally {
                        pressed = false
                    }
                    if (released) {
                        haptics.capture()
                        dispatch(if (night) com.rawr.camera.night.NightControl.pressAction() else TriggerCapture)
                    }
                })
            },
        contentAlignment = Alignment.Center
    ) {
        if (night && nightRun != null) {
            Box(Modifier.size(28.dp).background(CaptureColors.Danger, RoundedCornerShape(6.dp)))
        } else Box(
            Modifier.size(CaptureDimens.ShutterInner)
                .background(Color(0xFFF5F5F5).copy(alpha = if (exposing) .35f else 1f), CircleShape)
        )
        if (exposing) {
            // Pending sensor start and very short waits (full-size switch at the
            // viewfinder exposure) use an indeterminate arc; real deferred
            // exposures fill the timed ring. See LongExposureUiState.waiting.
            val waiting = longExposure.waiting
            if (waiting) {
                val spin by rememberInfiniteTransition(label = "shutterWait").animateFloat(
                    initialValue = 0f,
                    targetValue = 360f,
                    animationSpec = infiniteRepeatable(tween(durationMillis = 900, easing = LinearEasing)),
                    label = "shutterWaitAngle"
                )
                androidx.compose.foundation.Canvas(Modifier.matchParentSize()) {
                    val stroke = 4.dp.toPx()
                    drawArc(
                        color = Color.White,
                        startAngle = spin - 90f,
                        sweepAngle = 90f,
                        useCenter = false,
                        topLeft = androidx.compose.ui.geometry.Offset(stroke / 2f, stroke / 2f),
                    size = androidx.compose.ui.geometry.Size(size.width - stroke, size.height - stroke),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = stroke)
                )
                }
            } else {
                androidx.compose.foundation.Canvas(Modifier.matchParentSize()) {
                    val stroke = 4.dp.toPx()
                    drawArc(
                        color = Color.White,
                        startAngle = -90f,
                        sweepAngle = 360f * exposureProgress,
                        useCenter = false,
                        topLeft = androidx.compose.ui.geometry.Offset(stroke / 2f, stroke / 2f),
                        size = androidx.compose.ui.geometry.Size(size.width - stroke, size.height - stroke),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = stroke)
                    )
                }
            }
        }
    }
}

@Composable
internal fun Thumbnail(
    state: CaptureUiState,
    imageUri: Uri?,
    onClick: () -> Unit,
    modifier: Modifier,
    onLongClick: () -> Unit = {},
    /** Rawr 17U fork: 48 dp circle beside the morphing Look, multiframe and Film toggles. */
    size: Dp = CaptureDimens.Thumbnail,
    showCaption: Boolean = false
) {
    val context = LocalContext.current
    val colorScheme = MaterialTheme.colorScheme
    var thumbnail by remember(imageUri) { mutableStateOf<android.graphics.Bitmap?>(null) }
    LaunchedEffect(imageUri) {
        thumbnail =
            imageUri?.let { uri ->
                withContext(Dispatchers.IO) {
                    // DNG-only captures: the platform thumbnailer cannot decode most RAWs.
                    if (com.rawr.camera.storage.GalleryMediaStore(context).isDng(uri)) {
                        com.rawr.camera.renderer.library.DngLibrary.get(context).thumbnail(uri)
                    } else {
                        runCatching { context.contentResolver.loadThumbnail(uri, Size(256, 256), null) }.getOrNull()
                    }
                }
            }
    }
    // Native circular gallery well by default; respects explicit Square override.
    val shape = if (CapturePalette.buttonShape == ButtonShapeStyle.Square) {
        CapturePalette.shape(12.dp)
    } else {
        CircleShape
    }
    val isProcessing =
        (state.bracketHoldPresses > 0 && !state.bracketHoldActive && !state.longExposure.active) ||
            state.pendingCaptures.any {
                it.phase == CaptureSavePhase.DngProcessing || it.phase == CaptureSavePhase.JpegProcessing
            }
    val hasFailed =
        !isProcessing &&
            state.pendingCaptures.any {
                it.phase == CaptureSavePhase.DngFailed || it.phase == CaptureSavePhase.JpegFailed
            }
    val isSaved =
        !isProcessing &&
            !hasFailed &&
            state.pendingCaptures.any {
                it.phase == CaptureSavePhase.DngSaved || it.phase == CaptureSavePhase.JpegSaved
            }
    val borderColor by animateColorAsState(
        targetValue =
            when {
                hasFailed -> CaptureColors.Danger
                isSaved -> CaptureColors.Success
                isProcessing -> colorScheme.primary
                else -> Color.White.copy(alpha = .22f)
            },
        animationSpec = tween<Color>(durationMillis = 250),
        label = "thumbnailBorderColor"
    )
    val borderWidth by animateDpAsState(
        targetValue = if (hasFailed || isProcessing || isSaved) 2.5.dp else 2.dp,
        animationSpec = tween<Dp>(durationMillis = 250),
        label = "thumbnailBorderWidth"
    )

    val compactThumb = PanelPlace.keptLandscape
    val resolvedSize by animateDpAsState(
        targetValue = if (compactThumb) minOf(size, 44.dp) else size,
        animationSpec = panelSpring(),
        label = "thumbnailSize"
    )
    val thumbContentScale by animateFloatAsState(
        targetValue = if (isProcessing) 0.86f else 1f,
        animationSpec = expressiveSpatialSpring(),
        label = "thumbnailProcessingInset"
    )
    Column(
        modifier = modifier.uprightPanelWhenKept(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(if (compactThumb) 2.dp else 3.dp)
    ) {
        Box(
            Modifier
                .size(resolvedSize)
                .animatePhotoBoothPop(if (isSaved || imageUri != null) Pair(imageUri, isSaved) else null),
            contentAlignment = Alignment.Center
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = thumbContentScale
                        scaleY = thumbContentScale
                    }
                    .testTag(CaptureTestTags.THUMBNAIL)
                    .clip(shape)
                    .background(colorScheme.surfaceContainerHigh, shape)
                    .border(
                        width = if (isProcessing) 0.dp else borderWidth,
                        color = if (isProcessing) Color.Transparent else borderColor,
                        shape = shape
                    )
                    .captureCombinedClickable(
                        shape = shape,
                        onClick = { if (imageUri != null) onClick() },
                        onLongClickLabel = "Open Renderer",
                        onLongClick = onLongClick
                    )
                    .semantics {
                        role = Role.Button
                        contentDescription =
                            when {
                                isProcessing -> "Processing image"
                                hasFailed -> "Last save failed"
                                isSaved -> "Image saved"
                                imageUri != null -> "Open last image"
                                else -> "No captured image yet"
                            }
                    }
            ) {
                thumbnail?.let { bitmap ->
                    Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
            androidx.compose.animation.AnimatedVisibility(
                visible = isProcessing,
                enter = fadeIn(tween(250)),
                exit = fadeOut(tween(300)),
                modifier = Modifier.fillMaxSize()
            ) {
                ThumbnailProcessingGlow()
            }
            androidx.compose.animation.AnimatedVisibility(
                visible = isSaved,
                enter = fadeIn(tween(250)),
                exit = fadeOut(tween(300)),
                modifier = Modifier.fillMaxSize()
            ) {
                ThumbnailSuccessGlow()
            }
        }
        if (showCaption) {
            Text(
                text = tr("Gallery"),
                color = colorScheme.onSurfaceVariant,
                fontSize = if (compactThumb) 10.sp else 10.5.sp,
                lineHeight = if (compactThumb) 11.5.sp else 12.sp,
                fontWeight = FontWeight.SemiBold,
                style = androidx.compose.ui.text.TextStyle(
                    platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false)
                ),
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.height(if (compactThumb) 13.dp else 14.dp)
            )
        }
    }
}

/**
 * Material 3 Expressive geometric wavy circular loading ring around the gallery thumbnail:
 * an 8-lobe sinusoidal scalloped arc that continuously rotates, ripples, and breathes
 * between compact and sweeping arcs without allocating per frame.
 */
@Composable
private fun ThumbnailProcessingGlow() {
    val colorScheme = MaterialTheme.colorScheme
    val transition = rememberInfiniteTransition(label = "thumbnailProcessing")
    val baseRotationDeg by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(animation = tween(durationMillis = 2400, easing = LinearEasing)),
        label = "thumbnailBaseRotation"
    )
    val sweepCycle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1350, easing = androidx.compose.animation.core.FastOutSlowInEasing),
            repeatMode = androidx.compose.animation.core.RepeatMode.Reverse
        ),
        label = "thumbnailSweepCycle"
    )
    val wavePhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * kotlin.math.PI).toFloat(),
        animationSpec = infiniteRepeatable(animation = tween(durationMillis = 1700, easing = LinearEasing)),
        label = "thumbnailWavePhase"
    )
    val wavyPath = remember { Path() }
    val haloColor = colorScheme.primary.copy(alpha = .26f)
    val activeColor = colorScheme.primary
    Box(
        Modifier
            .fillMaxSize()
            .testTag(CaptureTestTags.THUMBNAIL_PROCESSING)
            .drawBehind {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val baseRadius = size.minDimension / 2f - 1.5.dp.toPx()
                val waveAmp = (1.35f + 0.55f * sweepCycle).dp.toPx()
                val lobes = 8f
                val sweepDeg = 95f + 175f * sweepCycle
                val startDeg = baseRotationDeg + 110f * sweepCycle
                val startRad = startDeg * (kotlin.math.PI.toFloat() / 180f)
                val sweepRad = sweepDeg * (kotlin.math.PI.toFloat() / 180f)

                // Pure floating M3 Expressive wavy geometric arc (no static background ring).
                wavyPath.reset()
                val steps = 64
                for (i in 0..steps) {
                    val t = i.toFloat() / steps
                    val theta = startRad + t * sweepRad
                    // Taper wave slightly near the round caps so endpoints look crisp.
                    val capEnvelope = kotlin.math.sin(t * kotlin.math.PI.toFloat()).coerceIn(0f, 1f)
                    val envelope = 0.35f + 0.65f * capEnvelope
                    val r = baseRadius + waveAmp * envelope * kotlin.math.sin(lobes * theta - wavePhase)
                    val x = cx + r * kotlin.math.cos(theta)
                    val y = cy + r * kotlin.math.sin(theta)
                    if (i == 0) wavyPath.moveTo(x, y) else wavyPath.lineTo(x, y)
                }

                drawPath(
                    path = wavyPath,
                    color = haloColor,
                    style = Stroke(
                        width = 5.5.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = androidx.compose.ui.graphics.StrokeJoin.Round
                    )
                )
                drawPath(
                    path = wavyPath,
                    color = activeColor,
                    style = Stroke(
                        width = 2.6.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = androidx.compose.ui.graphics.StrokeJoin.Round
                    )
                )
            }
    )
}

/**
 * Static success glow with the same geometry as the thumbnail outline: 2dp
 * bright core over a 5dp soft halo. Appearance/disappearance is handled by
 * the AnimatedVisibility crossfade at the call site.
 */
@Composable
private fun ThumbnailSuccessGlow() {
    Box(
        Modifier
            .fillMaxSize()
            .testTag(CaptureTestTags.THUMBNAIL_SUCCESS)
            .drawBehind {
                val corner = if (CapturePalette.buttonShape == ButtonShapeStyle.Square) {
                    CapturePalette.cornerPx(12.dp.toPx(), 16.dp.toPx(), size.minDimension)
                } else {
                    size.minDimension / 2f
                }
                val cornerRadius = CornerRadius(corner, corner)
                drawRoundRect(
                    color = CaptureColors.Success.copy(alpha = .22f),
                    cornerRadius = cornerRadius,
                    style = Stroke(width = 5.dp.toPx())
                )
                drawRoundRect(
                    color = CaptureColors.Success,
                    cornerRadius = cornerRadius,
                    style = Stroke(width = 2.dp.toPx())
                )
            }
    )
}


/**
 * Rawr 17U fork, U6 (Paulo's option B for Open Gate video): the time code, large, and how long the free storage
 * lasts at this video's data rate (VideoControlState.dataMbps; RAW has none and shows the free space instead).
 */
@Composable
internal fun RecordingClock(state: com.rawr.camera.model.VideoControlState) {
    val figures = rememberRecordingFigures()
    val time = if (state.recording) state.status.removePrefix("REC ").substringBefore(" ·") else "00:00"
    val left = figures.freeGb?.let { gb ->
        if (state.dataMbps > 0) {
            val minutes = (gb * 8000f / state.dataMbps / 60f).toInt()
            if (minutes >= 60) "~${minutes / 60}h ${minutes % 60}m left" else "~${minutes}m left"
        } else "%.0f GB free".format(java.util.Locale.ROOT, gb)
    } ?: ""
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            time,
            color = if (state.recording) CaptureColors.Danger else Color.White,
            fontFamily = CaptureMono,
            fontWeight = FontWeight.Bold,
            fontSize = 30.sp,
            maxLines = 1
        )
        if (left.isNotEmpty()) {
            Text(left, color = CaptureColors.Muted, fontSize = 11.sp, maxLines = 1)
        }
    }
}

/** Rawr 17U fork, U6: the horizontal sound meter stood upright (its box turned with it). */
private fun Modifier.uprightMeter(): Modifier = this.then(
    Modifier.layout { measurable, _ ->
        val p = measurable.measure(androidx.compose.ui.unit.Constraints())
        layout(p.height, p.width) { p.place((p.height - p.width) / 2, (p.width - p.height) / 2) }
    }.graphicsLayer { rotationZ = -90f }
)
