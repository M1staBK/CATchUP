package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val LightColorScheme = lightColorScheme(
    primary = BerryCoral,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFD9E0),
    onPrimaryContainer = DeepPlumInk,
    secondary = SunnyMarigold,
    onSecondary = DeepPlumInk,
    secondaryContainer = SunnyMarigoldLight,
    onSecondaryContainer = DeepPlumInk,
    tertiary = MintTurf,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFCCF5F0),
    onTertiaryContainer = DeepPlumInk,
    background = WonderCream,
    onBackground = DeepPlumInk,
    surface = WonderWhite,
    onSurface = DeepPlumInk,
    surfaceVariant = WonderCardAlt,
    onSurfaceVariant = PlumMuted,
    outline = OutlineLavender,
    error = DangerCrimson,
    onError = Color.White,
)

private val DarkColorScheme = darkColorScheme(
    primary = BerryCoral,
    onPrimary = Color.White,
    primaryContainer = BerryCoralDark,
    onPrimaryContainer = Color.White,
    secondary = SunnyMarigold,
    onSecondary = DeepPlumInk,
    secondaryContainer = Color(0xFF5A4000),
    onSecondaryContainer = SunnyMarigoldLight,
    tertiary = MintTurf,
    onTertiary = DeepPlumInk,
    background = DarkPlumBg,
    onBackground = WonderCream,
    surface = DarkPlumSurface,
    onSurface = WonderCream,
    surfaceVariant = DarkPlumCard,
    onSurfaceVariant = OutlineLavender,
    outline = PlumMuted,
    error = DangerCrimson,
    onError = Color.White,
)

val WonderShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun CATchUPTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = WonderShapes,
        content = content,
    )
}
