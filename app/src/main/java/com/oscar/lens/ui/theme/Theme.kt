package com.oscar.lens.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import com.oscar.lens.core.config.UiConfigCodec
import com.oscar.lens.domain.model.DarkStyleOption
import com.oscar.lens.domain.model.RemoteUiConfig
import com.oscar.lens.domain.model.ThemeModeOption
import com.oscar.lens.domain.model.ThemeUiConfig

val LocalLensUiConfig = staticCompositionLocalOf { RemoteUiConfig() }

fun parseConfigColor(hex: String?, fallback: Color): Color {
    val argb = UiConfigCodec.parseHexArgbOrNull(hex) ?: return fallback
    return Color(argb)
}

private fun contrastOnColor(background: Color): Color {
    return if (background.luminance() > 0.45f) Color(0xFF0F172A) else Color.White
}

private fun buildCustomLightColorScheme(theme: ThemeUiConfig): ColorScheme {
    val primary = parseConfigColor(theme.primaryHex, Color(0xFF0D9488))
    val secondary = parseConfigColor(theme.secondaryHex, Color(0xFF475569))
    val background = parseConfigColor(theme.lightBackgroundHex, Color(0xFFF6F8FA))
    val primaryContainer = lerp(primary, Color.White, 0.84f)
    val secondaryContainer = lerp(secondary, Color.White, 0.86f)
    return lightColorScheme(
        primary = primary,
        onPrimary = contrastOnColor(primary),
        primaryContainer = primaryContainer,
        onPrimaryContainer = lerp(primary, Color.Black, 0.65f),
        secondary = secondary,
        onSecondary = contrastOnColor(secondary),
        secondaryContainer = secondaryContainer,
        onSecondaryContainer = lerp(secondary, Color.Black, 0.65f),
        background = background,
        onBackground = Color(0xFF0F172A),
        surface = Color(0xFFFFFFFF),
        onSurface = Color(0xFF0F172A),
        surfaceContainerLow = Color(0xFFFFFFFF),
        surfaceContainerHigh = lerp(background, Color(0xFF94A3B8), 0.16f),
        surfaceVariant = lerp(background, Color(0xFF94A3B8), 0.24f),
        onSurfaceVariant = Color(0xFF475569),
        outlineVariant = Color(0xFFCBD5E1),
    )
}

private fun buildCustomDarkColorScheme(theme: ThemeUiConfig): ColorScheme {
    val primary = parseConfigColor(theme.primaryDarkHex, Color(0xFF2DD4BF))
    val secondary = parseConfigColor(theme.secondaryHex, Color(0xFF94A3B8))
    val background = parseConfigColor(theme.darkBackgroundHex, Color(0xFF0B0F14))
    val surface = lerp(background, Color.White, 0.04f)
    val primaryContainer = lerp(primary, Color.Black, 0.68f)
    return darkColorScheme(
        primary = primary,
        onPrimary = contrastOnColor(primary),
        primaryContainer = primaryContainer,
        onPrimaryContainer = lerp(primary, Color.White, 0.82f),
        secondary = secondary,
        onSecondary = contrastOnColor(secondary),
        secondaryContainer = lerp(background, Color.White, 0.10f),
        onSecondaryContainer = Color(0xFFE2E8F0),
        background = background,
        onBackground = Color(0xFFE2E8F0),
        surface = surface,
        onSurface = Color(0xFFE2E8F0),
        surfaceContainerLow = lerp(background, Color.White, 0.06f),
        surfaceContainerHigh = lerp(background, Color.White, 0.11f),
        surfaceVariant = lerp(background, Color.White, 0.14f),
        onSurfaceVariant = Color(0xFF94A3B8),
        outlineVariant = Color(0xFF2A3444),
    )
}

private fun ColorScheme.applyMatteBlack(): ColorScheme = copy(
    background = Color(0xFF000000),
    surface = Color(0xFF000000),
    surfaceContainerLowest = Color(0xFF000000),
    surfaceContainerLow = Color(0xFF0C0C0C),
    surfaceContainer = Color(0xFF111111),
    surfaceContainerHigh = Color(0xFF171717),
    surfaceContainerHighest = Color(0xFF1E1E1E),
    surfaceVariant = Color(0xFF181818),
    outlineVariant = Color(0xFF262626),
)

object LensColors {
    val CameraSurface = Color(0xFF0D0F14)
    val CameraControlsScrim = Color(0xB30D0F14)
    val QuadLiveStroke = Color(0xFF2DD4BF)
    val QuadLiveFill = Color(0x3314B8A6)
    val CropHandle = Color(0xFF2DD4BF)
    val FocusRing = Color(0xFFFACC15)
}

@Composable
fun LensTheme(
    uiConfig: RemoteUiConfig = RemoteUiConfig(),
    darkTheme: Boolean = when (uiConfig.theme.themeMode) {
        ThemeModeOption.SYSTEM -> isSystemInDarkTheme()
        ThemeModeOption.LIGHT -> false
        ThemeModeOption.DARK -> true
    },
    dynamicColor: Boolean = uiConfig.theme.useDynamicColor,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val colorScheme = if (darkTheme) {
        val baseDark = if (dynamicColor) {
            dynamicDarkColorScheme(context)
        } else {
            buildCustomDarkColorScheme(uiConfig.theme)
        }
        if (uiConfig.theme.darkStyle == DarkStyleOption.MATTE_BLACK) {
            baseDark.applyMatteBlack()
        } else {
            baseDark
        }
    } else {
        if (dynamicColor) {
            dynamicLightColorScheme(context)
        } else {
            buildCustomLightColorScheme(uiConfig.theme)
        }
    }

    CompositionLocalProvider(LocalLensUiConfig provides uiConfig) {
        MaterialTheme(
            colorScheme = colorScheme,
            content = content,
        )
    }
}
