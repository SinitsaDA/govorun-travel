package ru.sinitsada.govorun.travel.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

val TravelOceanBlue = Color(0xFF0E6BA8)
val TravelChinaCrimson = Color(0xFFC81D25)
val TravelJadeGreen = Color(0xFF15803D)
val TravelAmber = Color(0xFFD97706)

private val TravelDarkColors = darkColorScheme(
    primary = Color(0xFF56B4FF),
    onPrimary = Color(0xFF042038),
    primaryContainer = Color(0xFF133A5C),
    onPrimaryContainer = Color(0xFFD6EEFF),
    secondary = Color(0xFFFF8A80),
    onSecondary = Color(0xFF42060A),
    secondaryContainer = Color(0xFF5C151B),
    onSecondaryContainer = Color(0xFFFFDAD6),
    tertiary = Color(0xFF4ADE80),
    background = Color(0xFF0E1116),
    onBackground = Color(0xFFF3F5F8),
    surface = Color(0xFF161B22),
    onSurface = Color(0xFFF3F5F8),
    surfaceVariant = Color(0xFF232A35),
    onSurfaceVariant = Color(0xFFAEB7C4),
    outline = Color(0xFF3A4454)
)

private val TravelLightColors = lightColorScheme(
    primary = TravelOceanBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD8EEFF),
    onPrimaryContainer = Color(0xFF073252),
    secondary = TravelChinaCrimson,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFE2E0),
    onSecondaryContainer = Color(0xFF5B0B10),
    tertiary = TravelJadeGreen,
    background = Color(0xFFF4F7FA),
    onBackground = Color(0xFF10151C),
    surface = Color.White,
    onSurface = Color(0xFF10151C),
    surfaceVariant = Color(0xFFE7EDF4),
    onSurfaceVariant = Color(0xFF4B5565),
    outline = Color(0xFFC5CFDC)
)

@Composable
fun GovorunTravelTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val colors = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> TravelDarkColors
        else -> TravelLightColors
    }
    MaterialTheme(
        colorScheme = colors,
        content = content
    )
}
