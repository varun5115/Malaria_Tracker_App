package com.varun.malariatracker.ui.theme

import android.app.Activity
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

private val DarkColorScheme = darkColorScheme(
    primary = Teal80,
    primaryContainer = TealContainer80,
    onPrimaryContainer = OnTealContainer80,
    secondary = Slate80,
    secondaryContainer = SlateContainer80,
    tertiary = Amber80,
    tertiaryContainer = AmberContainer80,
    background = Background80,
    surface = Background80,
    surfaceContainerLowest = Color(0xFF0A0F0F),
    surfaceContainerLow = Color(0xFF171D1D),
    surfaceContainer = Color(0xFF1B2121),
    surfaceContainerHigh = Color(0xFF252B2B),
    surfaceContainerHighest = Color(0xFF303636)
)

private val LightColorScheme = lightColorScheme(
    primary = Teal40,
    primaryContainer = TealContainer40,
    onPrimaryContainer = OnTealContainer40,
    secondary = Slate40,
    secondaryContainer = SlateContainer40,
    tertiary = Amber40,
    tertiaryContainer = AmberContainer40,
    background = Background40,
    surface = Background40,
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFEFF5F4),
    surfaceContainer = Color(0xFFE9EFEE),
    surfaceContainerHigh = Color(0xFFE3E9E8),
    surfaceContainerHighest = Color(0xFFDDE4E3)
)

@Composable
fun MalariaTrackerTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    // Off: the app uses its own brand colours (light and dark) rather than the wallpaper's.
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }

        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}