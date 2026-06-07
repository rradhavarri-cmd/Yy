package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val DarkColorScheme = darkColorScheme(
    primary = PrimIndigo,
    secondary = SecTeal,
    tertiary = TriCoral,
    background = NavyDarkBg,
    surface = NavySurface,
    surfaceVariant = NavySurfaceVariant,
    onBackground = TextPrimaryDark,
    onSurface = TextPrimaryDark,
    onPrimary = TextPrimaryDark,
    onSecondary = NavyDarkBg,
    onTertiary = TextPrimaryDark
)

private val LightColorScheme = lightColorScheme(
    primary = PrimIndigoLight,
    secondary = SecTealLight,
    tertiary = TriCoral,
    background = SoftBgLight,
    surface = SoftCardLight,
    surfaceVariant = SoftBgLight,
    onBackground = DarkTextLight,
    onSurface = DarkTextLight,
    onPrimary = TextPrimaryDark,
    onSecondary = TextPrimaryDark,
    onTertiary = TextPrimaryDark
)

@Composable
fun LearnLensTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            window.statusBarColor = colorScheme.background.toArgb()
            window.navigationBarColor = colorScheme.background.toArgb()
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !darkTheme
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
