package com.rawr.camera.settings.ui

import android.content.SharedPreferences
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.edit
import com.rawr.camera.ui.CaptureColors
import com.rawr.camera.ui.CapturePalette
import com.rawr.camera.ui.ExposeTestTags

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
    val accent = CaptureColors.Accent
    val scheme = dynamicScheme ?: darkColorScheme(
        primary = lerp(accent, Color.White, .40f),
        onPrimary = Color(0xFF241C1D),
        primaryContainer = lerp(Color(0xFF252228), accent, .32f),
        onPrimaryContainer = Color(0xFFF5EDF0),
        secondaryContainer = lerp(Color(0xFF252228), accent, .20f),
        onSecondaryContainer = Color(0xFFF2E8ED),
        tertiary = lerp(accent, Color.White, .55f),
        background = Color(0xFF141419),
        onBackground = Color(0xFFE8E6ED),
        surface = Color(0xFF141419),
        onSurface = Color(0xFFE8E6ED),
        onSurfaceVariant = Color(0xFFC7C4D0),
        surfaceVariant = Color(0xFF302E3A),
        surfaceContainerLowest = Color(0xFF101015),
        surfaceContainerLow = Color(0xFF1D1D25),
        surfaceContainer = Color(0xFF24242D),
        surfaceContainerHigh = Color(0xFF2D2C37),
        surfaceContainerHighest = Color(0xFF373643),
        outline = Color(0xFF918E9D),
        outlineVariant = Color(0xFF494756)
    )
    MaterialTheme(colorScheme = scheme, typography = Typography()) {
        CompositionLocalProvider(LocalSettingsAppearance provides appearance) {
            ExposeTestTags(content)
        }
    }
}
