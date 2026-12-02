package com.rawr.camera.settings.model

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Rawr 17U fork: how long a tapped focus point holds in continuous AF before AF goes back to the whole frame
 * (Settings > Capture). Ported from apos-fandango's Rawr X14U (dd8556fa, "Tap focus holds for"), where it lives with
 * the face options; here on its own. Kept across launches; 4 s by default, as before.
 */
object TapFocusSettings {
    /** Choices in ms; 0 = until the next tap. */
    val HOLDS = listOf(2000, 4000, 6000, 10000, 20000, 30000, 0)

    private var prefs: SharedPreferences? = null
    private val flow = MutableStateFlow(4000)
    val holdMs: StateFlow<Int> = flow.asStateFlow()
    private val lockOnHoldFlow = MutableStateFlow(false)
    val lockOnHold: StateFlow<Boolean> = lockOnHoldFlow.asStateFlow()

    fun load(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences("rawr_tap_focus", Context.MODE_PRIVATE)
        prefs = p
        flow.value = p.getInt("holdMs", 4000).takeIf { it in HOLDS } ?: 4000
        lockOnHoldFlow.value = p.getBoolean("lockOnHold", false)
    }

    fun update(holdMs: Int) {
        flow.value = holdMs
        prefs?.edit()?.putInt("holdMs", holdMs)?.apply()
    }

    fun setLockOnHold(enabled: Boolean) {
        lockOnHoldFlow.value = enabled
        prefs?.edit { putBoolean("lockOnHold", enabled) }
    }
}
