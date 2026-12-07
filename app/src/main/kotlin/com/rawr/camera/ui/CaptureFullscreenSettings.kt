package com.rawr.camera.ui

import android.content.Context
import androidx.compose.runtime.mutableStateOf

/**
 * Full screen capture toggle (Settings > Display & Control > Full screen):
 * hides the status bar on the capture screen while preserving display-cutout insets.
 */
internal object CaptureFullscreenSettings {
    private const val PREFS = "rawr_dock_layout"
    private const val KEY = "fullscreen"

    private val state = mutableStateOf(false)
    val fullscreen: Boolean get() = state.value

    fun load(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        state.value = prefs.getBoolean(KEY, false)
    }

    fun setFullscreen(context: Context, value: Boolean) {
        state.value = value
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY, value)
            .apply()
    }
}
