package com.example.mobilki.ui.theme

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

private val LightColorScheme = lightColorScheme(
    primary = PitchGreen,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE0F0E4),
    onPrimaryContainer = Color(0xFF123B29),
    secondary = Color(0xFF526658),
    secondaryContainer = Color(0xFFE4EDE3),
    onSecondaryContainer = Ink,
    background = LightCanvas,
    onBackground = Ink,
    surface = Color(0xFFFCFDFB),
    onSurface = Ink,
    surfaceVariant = Color(0xFFE9EDE7),
    onSurfaceVariant = Color(0xFF536058),
    surfaceContainer = Color(0xFFEDF1EB),
    surfaceContainerLow = Color(0xFFF0F4EE),
    surfaceContainerHigh = Color(0xFFE7EDE5),
    outline = Color(0xFF7B887D),
    outlineVariant = Color(0xFFDCE3D9),
)

private val DarkColorScheme = darkColorScheme(
    primary = Mint,
    onPrimary = Color(0xFF083822),
    primaryContainer = Color(0xFF203F2E),
    onPrimaryContainer = Color(0xFFD2EFD9),
    secondary = Color(0xFFB6CBB9),
    secondaryContainer = Color(0xFF2D4032),
    onSecondaryContainer = Color(0xFFDBE9DC),
    background = DarkCanvas,
    onBackground = Color(0xFFE1EAE0),
    surface = Color(0xFF17201A),
    onSurface = Color(0xFFE1EAE0),
    surfaceVariant = Color(0xFF2B362E),
    onSurfaceVariant = Color(0xFFB6C4B8),
    surfaceContainer = Color(0xFF1D2820),
    surfaceContainerLow = Color(0xFF19231C),
    surfaceContainerHigh = Color(0xFF28342B),
    outline = Color(0xFF87998A),
    outlineVariant = Color(0xFF3B493E),
)

@Composable
fun MobilkiTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }
    MaterialTheme(colorScheme = colorScheme, typography = Typography, content = content)
}
