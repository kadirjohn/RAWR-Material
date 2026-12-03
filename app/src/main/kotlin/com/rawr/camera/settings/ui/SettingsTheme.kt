package com.rawr.camera.settings.ui

import android.content.SharedPreferences
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.edit
import com.rawr.camera.ui.CaptureColors
import com.rawr.camera.ui.CapturePalette
import com.rawr.camera.ui.ExposeTestTags
import com.rawr.camera.ui.ThemeColor
import com.rawr.camera.ui.ThemePreset
import com.rawr.camera.ui.buildTonalCaptureColorScheme

internal class SettingsAppearance(private val preferences: SharedPreferences) {
    var followSystem by mutableStateOf(preferences.getBoolean("followSystem", false))
        private set

    fun setDynamicColor(enabled: Boolean) {
        followSystem = enabled
        preferences.edit { putBoolean("followSystem", enabled) }
        CapturePalette.updateDynamicColors(enabled)
    }
}

internal val LocalSettingsAppearance = staticCompositionLocalOf<SettingsAppearance?> { null }

@Composable
internal fun SettingsTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val appearance = remember(context) {
        SettingsAppearance(context.getSharedPreferences("rawr_settings_appearance", android.content.Context.MODE_PRIVATE))
    }
    CapturePalette.init(context)
    val useDynamic = appearance.followSystem || CapturePalette.isMonetActive
    val dynamicScheme = if (useDynamic) {
        dynamicDarkColorScheme(context).also { CapturePalette.applyMonetScheme(it) }
    } else null
    val custom = CapturePalette.preset == ThemePreset.Custom
    val scheme = dynamicScheme ?: buildTonalCaptureColorScheme(
        accent = CaptureColors.Accent,
        accentSoft = CaptureColors.AccentSoft,
        preset = CapturePalette.preset,
        surfaceStyle = CapturePalette.surface,
        userBgOverride = if (custom) CapturePalette.overrideColor(ThemeColor.Background) else null,
        userPanelOverride = if (custom) CapturePalette.overrideColor(ThemeColor.Panel) else null,
        userChipOverride = if (custom) CapturePalette.overrideColor(ThemeColor.Chip) else null,
        userTextSecondaryOverride = if (custom) CapturePalette.overrideColor(ThemeColor.TextSecondary) else null
    ).let { tonal ->
        tonal.copy(
            background = tonal.surfaceContainerLowest,
            surface = tonal.surfaceContainerLowest
        )
    }
    MaterialTheme(colorScheme = scheme, typography = Typography()) {
        CompositionLocalProvider(LocalSettingsAppearance provides appearance) {
            ExposeTestTags(content)
        }
    }
}
