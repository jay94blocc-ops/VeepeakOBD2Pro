package com.veepeak.obd2pro.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val ElectricCyan = Color(0xFF00E5FF)
val SignalAmber = Color(0xFFFF9100)
val AlertRed = Color(0xFFFF5252)
val NominalGreen = Color(0xFF00E676)
val CockpitBackground = Color(0xFF0A0F1A)
val CockpitSurface = Color(0xFF121A2A)
val CockpitSurfaceVariant = Color(0xFF1B263B)

private val VeepeakDarkColorScheme = darkColorScheme(
    primary = ElectricCyan,
    onPrimary = Color(0xFF002026),
    secondary = SignalAmber,
    onSecondary = Color(0xFF2B1700),
    tertiary = NominalGreen,
    error = AlertRed,
    background = CockpitBackground,
    onBackground = Color(0xFFE6EDF7),
    surface = CockpitSurface,
    onSurface = Color(0xFFE6EDF7),
    surfaceVariant = CockpitSurfaceVariant,
    onSurfaceVariant = Color(0xFF9EB0C9)
)

private val VeepeakTypography = Typography(
    displayMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 36.sp,
        lineHeight = 42.sp
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 28.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp
    )
)

@Composable
fun VeepeakOBD2ProTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = VeepeakDarkColorScheme,
        typography = VeepeakTypography,
        content = content
    )
}
