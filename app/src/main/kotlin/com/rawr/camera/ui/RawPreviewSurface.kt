package com.rawr.camera.ui

import android.graphics.Outline
import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.View
import android.view.ViewOutlineProvider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.rawr.camera.integration.RawPreviewCoordinator

/** Corner radius applied to the viewfinder's hardware SurfaceView when not full-bleed (API 33+). */
internal val LocalViewfinderCornerRadius = staticCompositionLocalOf<Dp> { 0.dp }

/** True when bottom controls float over the live viewfinder bleed rather than sitting on the opaque deck. */
internal val LocalDeckOverlay = staticCompositionLocalOf { false }

@Composable
internal fun RawPreviewSurface(coordinator: RawPreviewCoordinator, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val cornerRadius = LocalViewfinderCornerRadius.current
    val cornerRadiusPx = with(LocalDensity.current) { cornerRadius.toPx() }
    val view = remember { SurfaceView(context).apply { setZOrderOnTop(false) } }
    DisposableEffect(view, coordinator) {
        var lastVotedSurface: Surface? = null
        var lastVotedHz = 0f
        fun votePreviewSurfacePeakHz() {
            val surface = view.holder.surface
            if (!surface.isValid) return
            val rate = TouchRefreshBoost.peakHz(view)
            if (surface === lastVotedSurface && rate == lastVotedHz) return
            runCatching {
                surface.setFrameRate(
                    rate,
                    Surface.FRAME_RATE_COMPATIBILITY_DEFAULT,
                    Surface.CHANGE_FRAME_RATE_ONLY_IF_SEAMLESS
                )
            }.onSuccess {
                lastVotedSurface = surface
                lastVotedHz = rate
            }
        }
        val callback =
            object : SurfaceHolder.Callback {
                override fun surfaceCreated(holder: SurfaceHolder) {
                    votePreviewSurfacePeakHz()
                    coordinator.onSurfaceAvailable(
                        holder.surface,
                        (
                            view.display?.rotation
                                ?: android.view.Surface.ROTATION_0
                            ).toDegrees()
                    )
                }

                override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
                    votePreviewSurfacePeakHz()
                    coordinator.onSurfaceAvailable(
                        holder.surface,
                        (
                            view.display?.rotation
                                ?: android.view.Surface.ROTATION_0
                            ).toDegrees(),
                        width,
                        height
                    )
                }

                override fun surfaceDestroyed(holder: SurfaceHolder) = coordinator.onSurfaceDestroyed()
            }
        view.holder.addCallback(callback)
        PreviewSurfaceRegistry.set(view) // Rawr 17U fork: the watch remote copies frames from it
        onDispose {
            PreviewSurfaceRegistry.clear(view)
            view.holder.removeCallback(callback)
            coordinator.onSurfaceDestroyed()
        }
    }
    AndroidView(
        factory = { view },
        update = { surfaceView ->
            if (cornerRadiusPx > 0.5f) {
                surfaceView.outlineProvider = object : ViewOutlineProvider() {
                    override fun getOutline(v: View, outline: Outline) {
                        outline.setRoundRect(0, 0, v.width, v.height, cornerRadiusPx)
                    }
                }
                surfaceView.clipToOutline = true
            } else if (surfaceView.clipToOutline) {
                surfaceView.clipToOutline = false
                surfaceView.outlineProvider = ViewOutlineProvider.BACKGROUND
            }
        },
        modifier = modifier
    )
}

private fun Int.toDegrees(): Int = when (this) {
    android.view.Surface.ROTATION_0 -> 0
    android.view.Surface.ROTATION_90 -> 90
    android.view.Surface.ROTATION_180 -> 180
    android.view.Surface.ROTATION_270 -> 270
    else -> 0
}
