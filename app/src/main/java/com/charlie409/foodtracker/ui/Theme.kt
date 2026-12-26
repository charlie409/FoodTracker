package com.charlie409.foodtracker.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Ink = Color(0xFF1C1917)
private val Clay = Color(0xFFC4622D)
private val ClaySoft = Color(0xFFF3D2C1)
private val Sand = Color(0xFFF6F1EA)
private val Paper = Color(0xFFFFFBF7)
private val Slate = Color(0xFF6F675F)

private val LightColors = lightColorScheme(
    primary = Clay,
    onPrimary = Color.White,
    primaryContainer = ClaySoft,
    onPrimaryContainer = Color(0xFF4A2412),
    secondary = Color(0xFF3F4C5A),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE4E8ED),
    onSecondaryContainer = Color(0xFF1E2832),
    background = Sand,
    onBackground = Ink,
    surface = Paper,
    onSurface = Ink,
    surfaceVariant = Color(0xFFEFE7DE),
    onSurfaceVariant = Slate,
    outline = Color(0xFFD8CFC5),
    error = Color(0xFFB42318),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFF0A36B),
    onPrimary = Color(0xFF3A1C0C),
    primaryContainer = Color(0xFF5A3118),
    onPrimaryContainer = Color(0xFFFFDCC8),
    secondary = Color(0xFFB7C2CE),
    onSecondary = Color(0xFF1B242E),
    background = Color(0xFF141210),
    onBackground = Color(0xFFF6F1EA),
    surface = Color(0xFF1C1916),
    onSurface = Color(0xFFF6F1EA),
    surfaceVariant = Color(0xFF2A2521),
    onSurfaceVariant = Color(0xFFC9BFB4),
    outline = Color(0xFF4A433C),
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(14.dp),
    small = RoundedCornerShape(18.dp),
    medium = RoundedCornerShape(22.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

private val AppTypography = Typography(
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 30.sp,
        lineHeight = 36.sp,
        letterSpacing = (-0.4).sp,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 17.sp,
        lineHeight = 22.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 21.sp,
    ),
)

@Composable
fun FoodTrackerTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors,
        shapes = AppShapes,
        typography = AppTypography,
        content = content,
    )
}
