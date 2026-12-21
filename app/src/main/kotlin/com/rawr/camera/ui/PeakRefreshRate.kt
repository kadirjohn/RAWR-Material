package com.rawr.camera.ui

import android.app.Activity
import android.view.Display
import android.view.MotionEvent

/**
 * Selects the highest refresh-rate display mode matching the active physical resolution,
 * preferring exact non-downswitching peak modes (`alternativeRefreshRates.isEmpty()`) on
 * HyperOS / Android 15+ so active camera SurfaceView streams or idle UI windows do not
 * drag the interface down to 60 Hz.
 */
internal fun Activity.configurePeakDisplayMode() {
    val currentDisplay = display ?: return
    val active = currentDisplay.mode
    val best = currentDisplay.supportedModes
        .filter { it.physicalWidth == active.physicalWidth && it.physicalHeight == active.physicalHeight }
        // Prefer exact non-downswitching peak modes (alternativeRefreshRates empty) on HyperOS/Android 15+
        // so active camera SurfaceView streams do not drag the viewfinder UI down to 60 Hz.
        .maxWithOrNull(
            compareBy<Display.Mode> { it.refreshRate }
                .thenBy { it.alternativeRefreshRates.isEmpty() }
        ) ?: return
    val lp = window.attributes
    if (lp.preferredDisplayModeId != best.modeId || lp.preferredRefreshRate != best.refreshRate) {
        lp.preferredDisplayModeId = best.modeId
        lp.preferredRefreshRate = best.refreshRate
        window.attributes = lp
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
