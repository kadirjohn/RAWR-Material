package com.rawr.camera.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rawr.camera.model.CaptureLiveTelemetry
import com.rawr.camera.model.CaptureUiState
import com.rawr.camera.model.liveTelemetryProjection
import kotlinx.coroutines.flow.Flow

@Stable
internal class CaptureLiveTelemetrySource(
    val flow: Flow<CaptureLiveTelemetry>,
    val current: () -> CaptureLiveTelemetry
)

internal val LocalLiveTelemetrySource = compositionLocalOf<CaptureLiveTelemetrySource?> { null }

@Composable
internal fun rememberLiveTelemetry(fallbackState: CaptureUiState): CaptureLiveTelemetry {
    val source = LocalLiveTelemetrySource.current ?: return fallbackState.liveTelemetryProjection()
    val telemetry by source.flow.collectAsStateWithLifecycle(source.current())
    return telemetry
}
