package com.oscar.lens.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val FallbackLightColorScheme = lightColorScheme(
    primary = Color(0xFF1A73E8),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD3E3FD),
    onPrimaryContainer = Color(0xFF041E49),
    secondary = Color(0xFF445E91),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD8E2FF),
    onSecondaryContainer = Color(0xFF001A41),
    background = Color(0xFFF8F9FC),
    onBackground = Color(0xFF1A1C20),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1A1C20),
    surfaceVariant = Color(0xFFE1E6F0),
    onSurfaceVariant = Color(0xFF44474F),
)

private val FallbackDarkColorScheme = darkColorScheme(
    primary = Color(0xFFA8C7FA),
    onPrimary = Color(0xFF062E6F),
    primaryContainer = Color(0xFF0842A0),
    onPrimaryContainer = Color(0xFFD3E3FD),
    secondary = Color(0xFFB4C5FF),
    onSecondary = Color(0xFF162E5C),
    secondaryContainer = Color(0xFF2C4476),
    onSecondaryContainer = Color(0xFFD8E2FF),
    background = Color(0xFF0F1218),
    onBackground = Color(0xFFE3E5EA),
    surface = Color(0xFF161A22),
    onSurface = Color(0xFFE3E5EA),
    surfaceVariant = Color(0xFF262B36),
    onSurfaceVariant = Color(0xFFC4C6D0),
)

object LensColors {
    val CameraSurface = Color(0xFF0D0F14)
    val CameraControlsScrim = Color(0xB30D0F14)
    val QuadLiveStroke = Color(0xFF34D399)
    val QuadLiveFill = Color(0x3334D399)
    val CropHandle = Color(0xFF38BDF8)
    val FocusRing = Color(0xFFFACC15)
}

@Composable
fun LensTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val colorScheme = when {
        dynamicColor -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> FallbackDarkColorScheme
        else -> FallbackLightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        content = content,
    )
}
