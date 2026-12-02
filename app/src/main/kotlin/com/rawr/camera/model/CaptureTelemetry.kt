package com.rawr.camera.model

/** Only values displayed in the compact monitor; this stream is collected inside the monitor slot. */
data class CaptureMonitorState(
    val exposureMode: ExposureMode,
    val whiteBalanceTemperatureK: Int,
    val whiteBalanceTint: Int,
    val exposureApplied: ExposureAppliedState,
    val focusDiopters: Float?,
    val rawFps: Double?,
    val viewfinderFps: Double?,
    val sensitivityBoost: Int?
)

fun CaptureUiState.monitorProjection() = CaptureMonitorState(
    exposureControl.mode, whiteBalanceTemperatureK, whiteBalanceTint, exposureApplied,
    focus.appliedFocusDiopters, rawFps, viewfinderFps, sensitivityBoost
)

/** Excludes observation fields that have dedicated render slots. Applied control seeds are retained. */
fun CaptureUiState.controlProjection(): CaptureUiState = copy(
    rawFps = null,
    viewfinderFps = null,
    sensitivityBoost = null,
    faceDetections = emptyList()
)

/** Fast-changing camera telemetry read directly by compact controls and overlays. */
data class CaptureLiveTelemetry(
    val exposureApplied: ExposureAppliedState,
    val appliedExposureTimeNs: Long?,
    val appliedFocusDiopters: Float?,
    val whiteBalanceTemperatureK: Int,
    val whiteBalanceTint: Int,
    val autoWhiteBalanceTemperatureK: Int?,
    val autoWhiteBalanceTint: Int?
)

fun CaptureUiState.liveTelemetryProjection() = CaptureLiveTelemetry(
    exposureApplied = exposureApplied,
    appliedExposureTimeNs = appliedExposureTimeNs,
    appliedFocusDiopters = focus.appliedFocusDiopters,
    whiteBalanceTemperatureK = whiteBalanceTemperatureK,
    whiteBalanceTint = whiteBalanceTint,
    autoWhiteBalanceTemperatureK = autoWhiteBalanceTemperatureK,
    autoWhiteBalanceTint = autoWhiteBalanceTint
)

/**
 * Strips fast-changing AE/AF/AWB telemetry from the root Compose state so 100 ms snapshot polls
 * only update narrow leaf telemetry readers instead of recomposing the full viewfinder tree.
 */
fun CaptureUiState.uiTreeProjection(): CaptureUiState {
    val autoWb = whiteBalanceMode != WhiteBalanceMode.ManualTempTint
    return controlProjection().copy(
        exposureApplied = ExposureAppliedState.pending(),
        appliedExposureTimeNs = null,
        focus = focus.copy(appliedFocusDiopters = null, backendNativeReadout = null),
        whiteBalanceTemperatureK = if (autoWb) WhiteBalanceMode.TEMP_DEFAULT_K else whiteBalanceTemperatureK,
        whiteBalanceTint = if (autoWb) 0 else whiteBalanceTint,
        autoWhiteBalanceTemperatureK = null,
        autoWhiteBalanceTint = null
    )
}
