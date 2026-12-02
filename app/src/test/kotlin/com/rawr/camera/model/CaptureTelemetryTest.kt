package com.rawr.camera.model

import com.rawr.camera.fixtures.CaptureFixtures
import kotlin.test.*

class CaptureTelemetryTest {
    @Test fun monitorAndFaceUpdatesLeaveTheControlProjectionUnchanged() {
        val state = CaptureUiState(CaptureFixtures.baseline())
        val observed = state.copy(rawFps = 29.8, viewfinderFps = 30.0, sensitivityBoost = 150,
            faceDetections = listOf(FaceDetection(.1f, .2f, .3f, .4f, 90)))
        assertEquals(state.controlProjection(), observed.controlProjection())
        assertNotEquals(state.monitorProjection(), observed.monitorProjection())
    }

    @Test fun appliedExposureSeedsRemainAvailableToAutomaticControlGestures() {
        val applied = ExposureAppliedState(AppliedExposureReadout("1/60"), AppliedExposureReadout("800"), null)
        val state = CaptureUiState(CaptureFixtures.baseline(), exposureApplied = applied)
        assertEquals(applied, state.controlProjection().exposureApplied)
        assertEquals(applied, state.monitorProjection().exposureApplied)
    }

    @Test fun uiTreeProjectionIsolatesFastChangingLiveTelemetry() {
        val base = CaptureUiState(CaptureFixtures.baseline(), whiteBalanceMode = WhiteBalanceMode.Auto)
        val updated = base.copy(
            exposureApplied = ExposureAppliedState(AppliedExposureReadout("1/20"), AppliedExposureReadout("3200"), null),
            appliedExposureTimeNs = 50_000_000L,
            focus = base.focus.copy(appliedFocusDiopters = 2.5f, backendNativeReadout = "0.40 m"),
            whiteBalanceTemperatureK = 6400,
            whiteBalanceTint = 12,
            autoWhiteBalanceTemperatureK = 6400,
            autoWhiteBalanceTint = 12,
            rawFps = 16.6,
            viewfinderFps = 16.5,
            faceDetections = listOf(FaceDetection(.1f, .2f, .3f, .4f, 90))
        )
        assertEquals(base.uiTreeProjection(), updated.uiTreeProjection())
        assertNotEquals(base.liveTelemetryProjection(), updated.liveTelemetryProjection())

        val manual = updated.copy(whiteBalanceMode = WhiteBalanceMode.ManualTempTint)
        assertEquals(6400, manual.uiTreeProjection().whiteBalanceTemperatureK)
        assertEquals(12, manual.uiTreeProjection().whiteBalanceTint)
    }
}
