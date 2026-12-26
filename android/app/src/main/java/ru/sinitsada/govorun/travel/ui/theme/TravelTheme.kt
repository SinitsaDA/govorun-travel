package ru.sinitsada.govorun.travel.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import ru.sinitsada.govorun.travel.model.ThemeMode

// High-contrast "Paper & Ink / Ocean & Vermilion" palette designed for Sanya sunlight & night taxis
val TravelOceanBlue = Color(0xFF0A5E96)
val TravelChinaCrimson = Color(0xFFB91C1C)
val TravelJadeGreen = Color(0xFF15803D)
val TravelAmber = Color(0xFFD97706)
val TravelInk = Color(0xFF0D131A)

private val TravelDarkColors = darkColorScheme(
    primary = Color(0xFF5CB8FF),
    onPrimary = Color(0xFF031E34),
    primaryContainer = Color(0xFF123654),
    onPrimaryContainer = Color(0xFFD7EEFF),
    secondary = Color(0xFFFF8A80),
    onSecondary = Color(0xFF3E0509),
    secondaryContainer = Color(0xFF4F171C),
    onSecondaryContainer = Color(0xFFFFDAD6),
    tertiary = Color(0xFF4ADE80),
    onTertiary = Color(0xFF052E16),
    tertiaryContainer = Color(0xFF143D24),
    onTertiaryContainer = Color(0xFFDCFCE7),
    background = Color(0xFF0C1016),
    onBackground = Color(0xFFF3F6FA),
    surface = Color(0xFF151B24),
    onSurface = Color(0xFFF3F6FA),
    surfaceVariant = Color(0xFF1F2734),
    onSurfaceVariant = Color(0xFFB0BAC7),
    outline = Color(0xFF344052)
)

private val TravelLightColors = lightColorScheme(
    primary = TravelOceanBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCEEFF),
    onPrimaryContainer = Color(0xFF062E4B),
    secondary = TravelChinaCrimson,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFEE4E2),
    onSecondaryContainer = Color(0xFF551010),
    tertiary = TravelJadeGreen,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFDCFCE7),
    onTertiaryContainer = Color(0xFF0F3D20),
    background = Color(0xFFF6F7F9),
    onBackground = TravelInk,
    surface = Color.White,
    onSurface = TravelInk,
    surfaceVariant = Color(0xFFECEFF4),
    onSurfaceVariant = Color(0xFF475569),
    outline = Color(0xFFCBD5E1)
)

@Composable
fun GovorunTravelTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    MaterialTheme(
        colorScheme = if (darkTheme) TravelDarkColors else TravelLightColors,
        content = content
    )
}
