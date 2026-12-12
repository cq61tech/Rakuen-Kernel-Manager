package io.github.cq61tech.rkm.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import io.github.cq61tech.rkm.data.ThemeMode

private val FallbackDark = darkColorScheme(
    primary = Color(0xFF9BB8FF),
    onPrimary = Color(0xFF002A78),
    primaryContainer = Color(0xFF1A3A9C),
    onPrimaryContainer = Color(0xFFDBE4FF),
    secondary = Color(0xFFB7C4E6),
    onSecondary = Color(0xFF213050),
    secondaryContainer = Color(0xFF1B337A),
    onSecondaryContainer = Color(0xFFDCE5FF),
    background = Color(0xFF020726),
    onBackground = Color(0xFFE4E8FF),
    surface = Color(0xFF020726),
    onSurface = Color(0xFFE4E8FF),
    surfaceContainerLow = Color(0xFF0A1442),
    surfaceContainer = Color(0xFF0C184D),
    surfaceContainerHigh = Color(0xFF132261),
    surfaceVariant = Color(0xFF1A285B),
    onSurfaceVariant = Color(0xFFAEBAE0),
    outline = Color(0xFF566699)
)

private val FallbackLight = lightColorScheme(
    primary = Color(0xFF2449B8),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDCE5FF),
    onPrimaryContainer = Color(0xFF00164F),
    secondary = Color(0xFF505D7E),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD9E2FF),
    onSecondaryContainer = Color(0xFF0E1B37),
    background = Color(0xFFF6F7FF),
    onBackground = Color(0xFF12182C),
    surface = Color(0xFFF6F7FF),
    onSurface = Color(0xFF12182C),
    surfaceContainerLow = Color(0xFFEDF0FF),
    surfaceContainer = Color(0xFFE6EBFF),
    surfaceContainerHigh = Color(0xFFDCE3FF)
)

@Composable
fun RakuenTheme(
    themeMode: ThemeMode,
    useMonet: Boolean,
    pureBlack: Boolean,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val context = LocalContext.current
    var colors = when {
        useMonet && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> FallbackDark
        else -> FallbackLight
    }

    if (darkTheme && pureBlack) {
        colors = colors.copy(
            background = Color.Black,
            surface = Color.Black,
            surfaceContainerLowest = Color.Black,
            surfaceContainerLow = Color(0xFF0D0D10),
            surfaceContainer = Color(0xFF121216),
            surfaceContainerHigh = Color(0xFF19191F)
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !darkTheme
                WindowCompat.getInsetsController(window, view).isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    MaterialTheme(
        colorScheme = colors,
        content = content
    )
}
