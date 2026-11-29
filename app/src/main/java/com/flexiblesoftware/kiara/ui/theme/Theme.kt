package com.flexiblesoftware.kiara.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

enum class ThemeMode { DARK, AMOLED, LIGHT }

data class KiaraThemeConfig(
    val mode: ThemeMode = ThemeMode.DARK,
    val accentHex: Long = 0xFF22D3EE,
    val secondaryAccentHex: Long = 0xFF8B5CF6,
    val fontScale: Float = 1.0f,
    val fontFamily: String = "Default",
    val cornerRadiusDp: Int = 18,
    val highContrast: Boolean = false,
    val reducedMotion: Boolean = false,
    val lowEffectsMode: Boolean = false
)

@Composable
fun KiaraTheme(
    config: KiaraThemeConfig = KiaraThemeConfig(),
    content: @Composable () -> Unit
) {
    val primary = Color(config.accentHex)
    val secondary = Color(config.secondaryAccentHex)

    val colorScheme = when (config.mode) {
        ThemeMode.LIGHT -> lightColorScheme(
            primary = if (config.highContrast) Color(0xFF0284C7) else primary,
            secondary = secondary,
            tertiary = KiaraPalette.Pink,
            background = KiaraPalette.LightBackground,
            surface = KiaraPalette.LightSurface,
            surfaceVariant = Color(0xFFE2E8F0),
            onPrimary = Color.White,
            onBackground = KiaraPalette.TextLightPrimary,
            onSurface = KiaraPalette.TextLightPrimary,
            onSurfaceVariant = KiaraPalette.TextLightSecondary,
            error = KiaraPalette.Error
        )
        ThemeMode.AMOLED -> darkColorScheme(
            primary = primary,
            secondary = secondary,
            tertiary = KiaraPalette.Pink,
            background = KiaraPalette.AmoledBackground,
            surface = KiaraPalette.AmoledSurface,
            surfaceVariant = Color(0xFF111827),
            onPrimary = Color(0xFF04101A),
            onBackground = KiaraPalette.TextPrimary,
            onSurface = KiaraPalette.TextPrimary,
            onSurfaceVariant = if (config.highContrast) Color(0xFFCBD5E1) else KiaraPalette.TextSecondary,
            error = KiaraPalette.Error
        )
        ThemeMode.DARK -> darkColorScheme(
            primary = primary,
            secondary = secondary,
            tertiary = KiaraPalette.Pink,
            background = KiaraPalette.Background,
            surface = KiaraPalette.Surface,
            surfaceVariant = KiaraPalette.SurfaceElevated,
            onPrimary = Color(0xFF04101A),
            onBackground = KiaraPalette.TextPrimary,
            onSurface = KiaraPalette.TextPrimary,
            onSurfaceVariant = if (config.highContrast) Color(0xFFCBD5E1) else KiaraPalette.TextSecondary,
            error = KiaraPalette.Error
        )
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = buildKiaraTypography(config.fontScale, config.fontFamily),
        content = content
    )
}
