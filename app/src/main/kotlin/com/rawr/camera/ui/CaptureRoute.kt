package com.rawr.camera.ui

import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rawr.camera.architecture.CaptureFilmEvent
import com.rawr.camera.architecture.CaptureQuickEvent
import com.rawr.camera.model.ViewfinderQuickState
import com.rawr.camera.architecture.CaptureScreenController
import com.rawr.camera.architecture.SetOrientation
import com.rawr.camera.integration.RawPreviewCoordinator
import com.rawr.camera.model.FilmSimQuickState
import com.rawr.camera.model.RenderProfileQuickState
import com.rawr.camera.model.controlProjection
import com.rawr.camera.model.liveTelemetryProjection
import com.rawr.camera.model.effectiveVideoFps
import com.rawr.camera.model.monitorProjection
import com.rawr.camera.model.uiTreeProjection
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import com.rawr.camera.ui.controls.VideoControlState
import com.rawr.camera.ui.viewfinder.ExposureMonitor
import com.rawr.camera.ui.viewfinder.FaceBoxes

@Composable
fun CaptureRoute(
    controller: CaptureScreenController,
    previewCoordinator: RawPreviewCoordinator,
    renderProfiles: RenderProfileQuickState,
    onSelectRenderProfile: (com.rawr.camera.model.RenderProfileSelection) -> Unit,
    onOpenSettings: () -> Unit,
    latestImageUri: Uri? = null,
    onOpenLatestImage: () -> Unit,
    onOpenRenderer: () -> Unit,
    onOpenFilmSimSettings: () -> Unit,
    onOpenMultiframeSettings: () -> Unit = {},
    onOpenRextone: () -> Unit = {},
    onOpenLensSettings: (String) -> Unit = {},
    filmQuick: FilmSimQuickState? = null,
    onFilmEvent: (CaptureFilmEvent) -> Unit,
    quick: ViewfinderQuickState = ViewfinderQuickState(),
    onQuickEvent: (CaptureQuickEvent) -> Unit = {},
    videoControls: VideoControlState = VideoControlState(),
    onToggleVideoRecording: () -> Unit,
    /** Rear light sensor readings for the light meter; null = not available. */
    auxSensors: kotlinx.coroutines.flow.StateFlow<com.rawr.camera.integration.AuxSensorReading?>? = null
) {
    // Rawr 17U fork: Original (Ed's screen, #193) reads live readouts from LocalLiveReadouts; Classic, Studio
    // and Minimal isolate 120 Hz telemetry through uiTreeProjection() + LocalLiveTelemetrySource.
    val edUi = DockLayout.edUi
    val controlFlow = androidx.compose.runtime.remember(controller, edUi) {
        controller.state.map { if (edUi) it.controlProjection().withoutLiveReadouts() else it.uiTreeProjection() }
            .distinctUntilChanged()
    }
    val initialControls = androidx.compose.runtime.remember(controller, edUi) {
        controller.state.value.let { if (edUi) it.controlProjection().withoutLiveReadouts() else it.uiTreeProjection() }
    }
    val state by controlFlow.collectAsStateWithLifecycle(initialControls)
    val liveTelemetrySource = androidx.compose.runtime.remember(controller) {
        CaptureLiveTelemetrySource(
            flow = controller.state.map { it.liveTelemetryProjection() }.distinctUntilChanged(),
            current = { controller.state.value.liveTelemetryProjection() }
        )
    }
    // Read only by the controls that show them (Original / Ed's screen), so a camera result does not recompose the screen.
    // Skip collecting entirely in Classic / Studio / Minimal (which read LocalLiveTelemetrySource instead).
    val live: androidx.compose.runtime.State<LiveReadouts>? = if (edUi) {
        val liveFlow = androidx.compose.runtime.remember(controller) {
            controller.state.map { it.liveReadouts() }.distinctUntilChanged()
        }
        val initialLive = androidx.compose.runtime.remember(controller) {
            controller.state.value.liveReadouts()
        }
        liveFlow.collectAsStateWithLifecycle(initialLive)
    } else {
        null
    }
    val monitor: @Composable () -> Unit = androidx.compose.runtime.remember(controller) {
        {
            val monitorFlow = androidx.compose.runtime.remember(controller) {
                controller.state.map { it.monitorProjection() }.distinctUntilChanged()
            }
            val initialMonitor = androidx.compose.runtime.remember(controller) { controller.state.value.monitorProjection() }
            val readouts by monitorFlow.collectAsStateWithLifecycle(initialMonitor)
            // Rawr 17U fork: Original (Ed's screen) takes his monitor; Classic, Studio and Minimal this fork's.
            if (DockLayout.edUi) ExposureMonitor(readouts) else com.rawr.camera.ui.ExposureMonitor(readouts)
        }
    }
    var deviceRotationDegrees by androidx.compose.runtime.remember {
        androidx.compose.runtime.mutableIntStateOf(previewCoordinator.captureDeviceRotationDegrees)
    }
    val preview = androidx.compose.runtime.remember(previewCoordinator, deviceRotationDegrees) {
        CapturePreview(
            nativeContent = true,
            deviceRotationDegrees = deviceRotationDegrees,
            content = { modifier ->
                // Rawr 17U fork: RAW video shows the camera's own picture while it records (RawVideoMonitorSurface).
                androidx.compose.foundation.layout.Box(modifier) {
                    RawPreviewSurface(previewCoordinator, androidx.compose.ui.Modifier.matchParentSize())
                    val rawVideo = state.captureMode == com.rawr.camera.model.CaptureMode.Video &&
                        com.rawr.camera.video.VideoCodecSettings.codec == com.rawr.camera.video.VideoCodecSettings.Codec.Raw
                    if (rawVideo) {
                        RawVideoMonitorSurface(previewCoordinator, state.effectiveVideoFps(),
                            androidx.compose.ui.Modifier.matchParentSize())
                    }
                }
            },
            faceOverlay = {
                val faceFlow = androidx.compose.runtime.remember(controller) {
                    controller.state.map { it.faceDetections }.distinctUntilChanged()
                }
                val initialFaces = androidx.compose.runtime.remember(controller) { controller.state.value.faceDetections }
                val faces by faceFlow.collectAsStateWithLifecycle(initialFaces)
                if (DockLayout.edUi) FaceBoxes(faces) else com.rawr.camera.ui.FaceBoxes(faces)
            },
            onScopePresentation = { scopes ->
                val types = IntArray(3)
                val modes = IntArray(3)
                val rotations = IntArray(3)
                val rects = FloatArray(15)
                scopes.take(3).forEachIndexed { index, scope ->
                    types[index] = if (scope.type == com.rawr.camera.model.ScopeType.Waveform) 1 else 2
                    modes[index] = if (scope.type != com.rawr.camera.model.ScopeType.Waveform) 0 else when (scope.mode) {
                        com.rawr.camera.model.WaveformMode.Luma -> 0
                        com.rawr.camera.model.WaveformMode.RgbOverlay -> 1
                        com.rawr.camera.model.WaveformMode.RgbParade -> 2
                    }
                    rotations[index] = scope.quarterTurns
                    rects[index * 5] = scope.x
                    rects[index * 5 + 1] = scope.y
                    rects[index * 5 + 2] = scope.width
                    rects[index * 5 + 3] = scope.height
                    rects[index * 5 + 4] = scope.cornerFraction
                }
                previewCoordinator.setScopePresentationState(types, modes, rotations, rects)
            }
        )
    }
    DeviceOrientationEffect(
        onOrientationChanged = { orientation -> controller.dispatch(SetOrientation(orientation)) },
        onDeviceRotationChanged = {
            previewCoordinator.setCaptureDeviceRotationDegrees(it)
            deviceRotationDegrees = it
            DeviceLandscapeSide.rotationDegrees = it
        }
    )
    androidx.compose.runtime.CompositionLocalProvider(
        LocalAuxSensors provides auxSensors,
        LocalLiveTelemetrySource provides liveTelemetrySource,
        LocalLiveReadouts provides live
    ) {
        CaptureScreen(
            state = state,
            dispatch = controller::dispatch,
            preview = preview,
            monitor = monitor,
            renderProfiles = renderProfiles,
            onSelectRenderProfile = onSelectRenderProfile,
            onOpenSettings = onOpenSettings,
            latestImageUri = latestImageUri,
            onOpenLatestImage = onOpenLatestImage,
            onOpenRenderer = onOpenRenderer,
            onOpenFilmSimSettings = onOpenFilmSimSettings,
            onOpenMultiframeSettings = onOpenMultiframeSettings,
            onOpenRextone = onOpenRextone,
            onOpenLensSettings = onOpenLensSettings,
            filmQuick = filmQuick,
            onFilmEvent = onFilmEvent,
            quick = quick,
            onQuickEvent = onQuickEvent,
            videoControls = videoControls,
            onToggleVideoRecording = onToggleVideoRecording
        )
    }
}
