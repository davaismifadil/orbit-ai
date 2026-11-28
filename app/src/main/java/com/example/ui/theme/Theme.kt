package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val OrbitDarkColorScheme = darkColorScheme(
    primary = OrbitCyan,
    onPrimary = Color(0xFF001E2E),
    primaryContainer = Color(0xFF0B3550),
    onPrimaryContainer = Color(0xFFC8ECFF),
    secondary = OrbitIndigo,
    onSecondary = Color(0xFF0E1138),
    secondaryContainer = Color(0xFF23285C),
    onSecondaryContainer = Color(0xFFE0E4FF),
    tertiary = OrbitEmerald,
    onTertiary = Color(0xFF002116),
    tertiaryContainer = Color(0xFF0A3A2B),
    onTertiaryContainer = Color(0xFFBDFCE3),
    background = ObsidianBg,
    onBackground = TextPrimaryDark,
    surface = ObsidianSurface,
    onSurface = TextPrimaryDark,
    surfaceVariant = ObsidianSurfaceVariant,
    onSurfaceVariant = TextSecondaryDark,
    surfaceContainerHigh = ObsidianSurfaceHigh,
    outline = OutlineDark,
    error = OrbitCoral,
    onError = Color(0xFF33060E)
)

private val OrbitLightColorScheme = lightColorScheme(
    primary = OrbitBlueLight,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD5EFFF),
    onPrimaryContainer = Color(0xFF002033),
    secondary = OrbitIndigoLight,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE3E5FF),
    onSecondaryContainer = Color(0xFF14184E),
    tertiary = Color(0xFF059669),
    onTertiary = Color.White,
    background = DaylightBg,
    onBackground = TextPrimaryLight,
    surface = DaylightSurface,
    onSurface = TextPrimaryLight,
    surfaceVariant = DaylightSurfaceVariant,
    onSurfaceVariant = TextSecondaryLight,
    outline = OutlineLight,
    error = Color(0xFFDC2626),
    onError = Color.White
)

private val OrbitShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(36.dp)
)

@Composable
fun OrbitAITheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) OrbitDarkColorScheme else OrbitLightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = OrbitTypography,
        shapes = OrbitShapes,
        content = content
    )
}
