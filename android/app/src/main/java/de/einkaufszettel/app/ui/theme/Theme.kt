package de.einkaufszettel.app.ui.theme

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

val Green = Color(0xFF1F8A5B)
val TileRed = Color(0xFFE2574C)

internal val LightColors = lightColorScheme(
    primary = Green,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFB6F2D0),
    onPrimaryContainer = Color(0xFF00210F),
    secondary = Color(0xFF4E6355),
    tertiary = TileRed,
    background = Color(0xFFF6F7F5),
    surface = Color(0xFFF6F7F5),
)

internal val DarkColors = darkColorScheme(
    primary = Color(0xFF6BDBA0),
    onPrimary = Color(0xFF00391F),
    primaryContainer = Color(0xFF005230),
    secondary = Color(0xFFB5CCBA),
    tertiary = Color(0xFFFF8A80),
)

@Composable
fun EinkaufszettelTheme(
    dark: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colors = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val ctx = LocalContext.current
            if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        }
        dark -> DarkColors
        else -> LightColors
    }
    MaterialTheme(colorScheme = colors, content = content)
}
