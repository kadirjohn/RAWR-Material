package com.rawr.camera.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import com.rawr.camera.BuildConfig

/**
 * Debug and release-optimized benchmark builds publish every testTag as a `resource-id`, so adb scripts can
 * address controls by tag. Popup windows (dialogs, dropdowns) have their own root and are not covered.
 */
@Composable
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
internal fun ExposeTestTags(content: @Composable () -> Unit) {
    ApplyTouchRefreshRateBoost()
    val boostModifier = Modifier.observeTouchRefreshBoost()
    if (BuildConfig.DEBUG || BuildConfig.BUILD_TYPE == "benchmark") {
        Box(boostModifier.semantics { testTagsAsResourceId = true }) { content() }
    } else {
        Box(boostModifier) { content() }
    }
}

internal fun buildTonalCaptureColorScheme(
    accent: Color,
    accentSoft: Color,
    preset: ThemePreset,
    surfaceStyle: SurfaceStyle = CapturePalette.surface,
    userBgOverride: Color? = null,
    userPanelOverride: Color? = null,
    userChipOverride: Color? = null,
    userTextSecondaryOverride: Color? = null
): ColorScheme {
    fun adjustSurface(base: Color): Color = when (surfaceStyle) {
        SurfaceStyle.Matte -> lerp(base, Color.White, 0.035f)
        SurfaceStyle.MatteDark -> base
        SurfaceStyle.Glass -> lerp(base, Color(0xFF0A0B0F), 0.16f)
    }

    return when (preset) {
        ThemePreset.Leica -> {
            val lowest = adjustSurface(Color(0xFF0D0B0C))
            val low = userPanelOverride ?: adjustSurface(Color(0xFF151213))
            val mid = adjustSurface(Color(0xFF1D191A))
            val high = userChipOverride ?: adjustSurface(Color(0xFF272224))
            val highest = adjustSurface(Color(0xFF332C2F))
            darkColorScheme(
                background = userBgOverride ?: CaptureColors.ViewfinderGround,
                surface = low,
                primary = Color(0xFFFF545B),
                onPrimary = Color(0xFF59000B),
                primaryContainer = Color(0xFF69101A),
                onPrimaryContainer = Color(0xFFFFDAD9),
                secondary = accentSoft,
                onSecondary = Color(0xFF421519),
                secondaryContainer = Color(0xFF382528),
                onSecondaryContainer = Color(0xFFFFDADE),
                tertiary = Color(0xFFE6BE8A),
                onTertiary = Color(0xFF3F2B0D),
                tertiaryContainer = Color(0xFF433120),
                onTertiaryContainer = Color(0xFFFFE4C4),
                surfaceVariant = high,
                onSurfaceVariant = userTextSecondaryOverride ?: Color(0xFFB5A9AC),
                surfaceContainerLowest = lowest,
                surfaceContainerLow = low,
                surfaceContainer = mid,
                surfaceContainerHigh = high,
                surfaceContainerHighest = highest,
                outline = Color(0xFF6B5D60),
                outlineVariant = Color(0x1FFFE0E4),
                error = CaptureColors.Danger,
                onBackground = Color(0xFFF1EBEB),
                onSurface = Color(0xFFF1EBEB)
            )
        }
        ThemePreset.Mono -> {
            val lowest = adjustSurface(Color(0xFF0C0C0C))
            val low = userPanelOverride ?: adjustSurface(Color(0xFF141414))
            val mid = adjustSurface(Color(0xFF1C1C1C))
            val high = userChipOverride ?: adjustSurface(Color(0xFF272727))
            val highest = adjustSurface(Color(0xFF343434))
            darkColorScheme(
                background = userBgOverride ?: CaptureColors.ViewfinderGround,
                surface = low,
                primary = Color(0xFFEDEDED),
                onPrimary = Color(0xFF141414),
                primaryContainer = Color(0xFF3D3D3D),
                onPrimaryContainer = Color.White,
                secondary = Color(0xFFBDBDBD),
                onSecondary = Color(0xFF1A1A1A),
                secondaryContainer = Color(0xFF2E2E2E),
                onSecondaryContainer = Color(0xFFF0F0F0),
                tertiary = Color(0xFFD0D0D0),
                onTertiary = Color(0xFF1A1A1A),
                tertiaryContainer = Color(0xFF2C2C2C),
                onTertiaryContainer = Color(0xFFEFEFEF),
                surfaceVariant = high,
                onSurfaceVariant = userTextSecondaryOverride ?: Color(0xFFAFAFAF),
                surfaceContainerLowest = lowest,
                surfaceContainerLow = low,
                surfaceContainer = mid,
                surfaceContainerHigh = high,
                surfaceContainerHighest = highest,
                outline = Color(0xFF626262),
                outlineVariant = Color(0x1FFFFFFF),
                error = CaptureColors.Danger,
                onBackground = Color(0xFFF2F2F2),
                onSurface = Color(0xFFF2F2F2)
            )
        }
        else -> {
            val lowest = adjustSurface(lerp(Color(0xFF0B0B0D), accent, 0.025f))
            val low = userPanelOverride ?: adjustSurface(lerp(Color(0xFF131315), accent, 0.035f))
            val mid = adjustSurface(lerp(Color(0xFF1B1B1E), accent, 0.045f))
            val high = userChipOverride ?: adjustSurface(lerp(Color(0xFF252529), accent, 0.055f))
            val highest = adjustSurface(lerp(Color(0xFF313136), accent, 0.065f))
            val primary = if (accent.luminance() > 0.45f) accent else lerp(accent, Color.White, 0.28f)
            val onPrimary = if (primary.luminance() > 0.5f) Color(0xFF141414) else Color.White
            val primaryContainer = lerp(Color(0xFF1F1D20), accent, 0.36f)
            val onPrimaryContainer = lerp(Color.White, accent, 0.14f)
            val secondaryContainer = lerp(Color(0xFF222024), accent, 0.18f)
            val onSecondaryContainer = lerp(Color.White, accent, 0.08f)
            darkColorScheme(
                background = userBgOverride ?: CaptureColors.ViewfinderGround,
                surface = low,
                primary = primary,
                onPrimary = onPrimary,
                primaryContainer = primaryContainer,
                onPrimaryContainer = onPrimaryContainer,
                secondary = accentSoft,
                onSecondary = onPrimary,
                secondaryContainer = secondaryContainer,
                onSecondaryContainer = onSecondaryContainer,
                tertiary = lerp(primary, Color.White, 0.18f),
                onTertiary = onPrimary,
                tertiaryContainer = secondaryContainer,
                onTertiaryContainer = onSecondaryContainer,
                surfaceVariant = high,
                onSurfaceVariant = userTextSecondaryOverride ?: lerp(Color(0xFFB0AEB4), accent, 0.06f),
                surfaceContainerLowest = lowest,
                surfaceContainerLow = low,
                surfaceContainer = mid,
                surfaceContainerHigh = high,
                surfaceContainerHighest = highest,
                outline = lerp(Color(0xFF626068), accent, 0.08f),
                outlineVariant = lerp(Color.White, accent, 0.15f).copy(alpha = 0.12f),
                error = CaptureColors.Danger,
                onBackground = Color(0xFFF2F0F2),
                onSurface = Color(0xFFF2F0F2)
            )
        }
    }
}

@Composable
fun CaptureTheme(content: @Composable () -> Unit) {
    ApplyTouchRefreshRateBoost()
    val context = LocalContext.current
    CapturePalette.init(context)
    val dynamicScheme = if (CapturePalette.isMonetActive) {
        dynamicDarkColorScheme(context).also { CapturePalette.applyMonetScheme(it) }
    } else null
    val custom = CapturePalette.preset == ThemePreset.Custom
    val colorScheme = dynamicScheme ?: buildTonalCaptureColorScheme(
        accent = CaptureColors.Accent,
        accentSoft = CaptureColors.AccentSoft,
        preset = CapturePalette.preset,
        surfaceStyle = CapturePalette.surface,
        userBgOverride = if (custom) CapturePalette.overrideColor(ThemeColor.Background) else null,
        userPanelOverride = if (custom) CapturePalette.overrideColor(ThemeColor.Panel) else null,
        userChipOverride = if (custom) CapturePalette.overrideColor(ThemeColor.Chip) else null,
        userTextSecondaryOverride = if (custom) CapturePalette.overrideColor(ThemeColor.TextSecondary) else null
    )
    val baseTypography = Typography()
    val typography = if (ValuesBelowPicture.enabled) {
        baseTypography
    } else {
        baseTypography.copy(
            labelSmall = baseTypography.labelSmall.copy(fontFamily = CaptureMono),
            labelMedium = baseTypography.labelMedium.copy(fontFamily = CaptureMono),
            bodySmall = baseTypography.bodySmall.copy(fontFamily = CaptureMono)
        )
    }
    MaterialTheme(
        colorScheme = colorScheme,
        typography = typography,
        content = { ExposeTestTags(content) }
    )
}
