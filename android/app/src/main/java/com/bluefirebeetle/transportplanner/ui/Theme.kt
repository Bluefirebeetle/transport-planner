package com.bluefirebeetle.transportplanner.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/* Brand: dispatch-office steel and ink with one signal red. Red is kept for the main action and for warnings. */
val Signal = Color(0xFFC8261B)
val Ink = Color(0xFF0D0F11)
val Steel = Color(0xFF4D565E)
val OkGreen = Color(0xFF1D7A55)

private val Light = lightColorScheme(
    primary = Signal,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDAD5),
    onPrimaryContainer = Color(0xFF410001),
    secondary = Steel,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE3E8EC),
    onSecondaryContainer = Ink,
    tertiary = OkGreen,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFD4F0E2),
    onTertiaryContainer = Color(0xFF00210F),
    background = Color(0xFFF6F7F8),
    onBackground = Ink,
    surface = Color(0xFFF6F7F8),
    onSurface = Ink,
    surfaceVariant = Color(0xFFE3E8EC),
    onSurfaceVariant = Color(0xFF454D55),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color.White,
    surfaceContainer = Color(0xFFEEF1F3),
    surfaceContainerHigh = Color(0xFFE6EAED),
    surfaceContainerHighest = Color(0xFFDDE2E6),
    outline = Color(0xFF8D969E),
    outlineVariant = Color(0xFFCBD2D8),
    inverseSurface = Ink,
    inverseOnSurface = Color(0xFFEEF1F3),
    error = Color(0xFFB3261E),
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B),
)

private val Dark = darkColorScheme(
    primary = Color(0xFFFFB4A9),
    onPrimary = Color(0xFF690002),
    primaryContainer = Color(0xFF93000A),
    onPrimaryContainer = Color(0xFFFFDAD5),
    secondary = Color(0xFFBFC8CF),
    secondaryContainer = Color(0xFF3A4249),
    onSecondaryContainer = Color(0xFFE3E8EC),
    tertiary = Color(0xFF8BD6B0),
    tertiaryContainer = Color(0xFF005234),
    onTertiaryContainer = Color(0xFFD4F0E2),
    background = Color(0xFF121416),
    onBackground = Color(0xFFE3E6E9),
    surface = Color(0xFF121416),
    onSurface = Color(0xFFE3E6E9),
    surfaceVariant = Color(0xFF3A4249),
    onSurfaceVariant = Color(0xFFBFC8CF),
    surfaceContainerLowest = Color(0xFF0D0F11),
    surfaceContainerLow = Color(0xFF1A1D20),
    surfaceContainer = Color(0xFF1E2124),
    surfaceContainerHigh = Color(0xFF282C30),
    surfaceContainerHighest = Color(0xFF33383C),
    outline = Color(0xFF8D969E),
    outlineVariant = Color(0xFF3A4249),
    inverseSurface = Color(0xFFE3E6E9),
    inverseOnSurface = Ink,
)

private val AppType = Typography().let { t ->
    t.copy(
        headlineSmall = t.headlineSmall.copy(fontWeight = FontWeight.Bold),
        titleLarge = t.titleLarge.copy(fontWeight = FontWeight.Bold),
        titleMedium = t.titleMedium.copy(fontWeight = FontWeight.SemiBold),
        labelLarge = t.labelLarge.copy(fontWeight = FontWeight.SemiBold),
    )
}

/** Big figures (vehicle counts). */
val BigNumber = TextStyle(fontSize = 44.sp, lineHeight = 46.sp, fontWeight = FontWeight.Bold)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
)

@Composable
fun TransportTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (dark) Dark else Light, typography = AppType, shapes = AppShapes, content = content)
}
