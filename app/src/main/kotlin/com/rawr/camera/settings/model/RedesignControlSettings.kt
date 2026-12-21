package com.rawr.camera.settings.model

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit

/**
 * Persisted toggles for RAWR Material capture control gestures and preview tools
 * (Settings > RAWR Material toggles).
 */
object RedesignControlSettings {
    private const val PREFS_NAME = "rawr_redesign_controls"
    private const val KEY_VERTICAL_SCRUB = "vertical_swipe_quick_scrub"
    private const val KEY_HORIZONTAL_SLIDER = "horizontal_swipe_quick_slider"
    private const val KEY_PREVIEW_LOOK_SWITCHER = "preview_look_switcher"

    private var prefs: SharedPreferences? = null

    /** Up/down swipe on exposure, WB, focus, or tele tiles opens the floating slot wheel. */
    var verticalSwipeQuickScrub by mutableStateOf(true)
        private set

    /** Left/right swipe on a control tile opens the horizontal SliderBar until finger release. */
    var horizontalSwipeQuickSlider by mutableStateOf(true)
        private set

    /** Compact `< STD / MIN / CLSC / ORIG >` layout switcher pill at the top-left corner of the preview footage. */
    var previewLookSwitcher by mutableStateOf(true)
        private set

    fun load(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs = p
        verticalSwipeQuickScrub = p.getBoolean(KEY_VERTICAL_SCRUB, true)
        horizontalSwipeQuickSlider = p.getBoolean(KEY_HORIZONTAL_SLIDER, true)
        previewLookSwitcher = p.getBoolean(KEY_PREVIEW_LOOK_SWITCHER, true)
    }

    fun updateVerticalSwipeQuickScrub(enabled: Boolean) {
        verticalSwipeQuickScrub = enabled
        prefs?.edit { putBoolean(KEY_VERTICAL_SCRUB, enabled) }
    }

    fun updateHorizontalSwipeQuickSlider(enabled: Boolean) {
        horizontalSwipeQuickSlider = enabled
        prefs?.edit { putBoolean(KEY_HORIZONTAL_SLIDER, enabled) }
    }

    fun updatePreviewLookSwitcher(enabled: Boolean) {
        previewLookSwitcher = enabled
        prefs?.edit { putBoolean(KEY_PREVIEW_LOOK_SWITCHER, enabled) }
    }
}
