package com.rawr.camera.ui

import android.app.Activity
import android.os.Build
import android.view.Display
import android.view.MotionEvent
import android.view.View
import android.view.ViewParent
import android.view.Window
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import androidx.lifecycle.compose.LifecycleResumeEffect

/**
 * Selects the highest refresh-rate display mode matching the active physical resolution,
 * preferring exact non-downswitching peak modes (`alternativeRefreshRates.isEmpty()`) on
 * HyperOS / Android 15+ so active camera SurfaceView streams or idle UI windows do not
 * drag the interface down to 60 Hz.
 */
internal fun Window.configurePeakDisplayMode() {
    val currentDisplay = decorView.display ?: runCatching { context.display }.getOrNull() ?: return
    val active = currentDisplay.mode
    val best = currentDisplay.supportedModes
        .filter { it.physicalWidth == active.physicalWidth && it.physicalHeight == active.physicalHeight }
        // Prefer exact non-downswitching peak modes (alternativeRefreshRates empty) on HyperOS/Android 15+
        // so active camera SurfaceView streams do not drag the viewfinder UI down to 60 Hz.
        .maxWithOrNull(
            compareBy<Display.Mode> { it.refreshRate }
                .thenBy { it.alternativeRefreshRates.isEmpty() }
        ) ?: return
    val lp = attributes
    if (lp.preferredDisplayModeId != best.modeId || lp.preferredRefreshRate != best.refreshRate) {
        lp.preferredDisplayModeId = best.modeId
        lp.preferredRefreshRate = best.refreshRate
        attributes = lp
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM &&
        decorView.requestedFrameRate != best.refreshRate
    ) {
        decorView.requestedFrameRate = best.refreshRate
        decorView.invalidate()
    }
}

internal fun Activity.configurePeakDisplayMode() {
    window?.configurePeakDisplayMode()
}

private fun findDialogWindow(view: View): Window? {
    var current: ViewParent? = view.parent
    while (current != null) {
        if (current is DialogWindowProvider) return current.window
        current = current.parent
    }
    return null
}

/**
 * Locks a Compose Dialog / ModalBottomSheet / Popup / DropdownMenu window to the display's peak
 * refresh rate while resumed, preventing secondary windows from dragging the compositor down to
 * 60 Hz or 24 Hz on HyperOS / Android 15+.
 */
@Composable
internal fun ApplyWindowPeakRefreshRate() {
    val view = LocalView.current
    LifecycleResumeEffect(view) {
        findDialogWindow(view)?.configurePeakDisplayMode()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            val peak = TouchRefreshBoost.peakHz(view)
            if (view.requestedFrameRate != peak) {
                view.requestedFrameRate = peak
                view.invalidate()
            }
        }
        onPauseOrDispose {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM &&
                view.requestedFrameRate != 0f
            ) {
                view.requestedFrameRate = 0f
            }
        }
    }
}

/**
 * Keeps [TouchRefreshBoost] active across touch-down, move, and release events so Android 15+
 * ViewRootImpl stays voted at peak refresh rate through drags, flings, and spring settles.
 */
internal fun pokeTouchRefreshBoost(ev: MotionEvent) {
    when (ev.actionMasked) {
        MotionEvent.ACTION_DOWN,
        MotionEvent.ACTION_POINTER_DOWN,
        MotionEvent.ACTION_MOVE,
        MotionEvent.ACTION_UP -> TouchRefreshBoost.poke()
    }
}
