package cz.recapp.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import cz.recapp.ui.theme.recordLight

private val DarkColorScheme = darkColorScheme(
    primary = inkDark,
    onPrimary = onInkDark,
    background = surfaceDark,
    onSurface = inkDark,
    onSurfaceVariant = inkMutedDark,
    outline = borderStrongDark,
    outlineVariant = hairlineDark,
    error = recordDark,
    onError = onRecordDark,
    secondary = pendingDark,
    tertiary = recordDark

)

private val LightColorScheme = lightColorScheme(
    primary = inkLight,
    onPrimary = onInkLight,
    background = surfaceLight,
    surface = surfaceLight,
    onSurface = inkLight,
    onSurfaceVariant = inkMutedLight,
    outline = borderStrongLight,
    outlineVariant = hairlineLight,
    error = recordLight,
    onError = onRecordLight,
    secondary = pendingLight,
    tertiary = recordLight
)
@Composable
fun RecappTheme(
    darkTheme: Boolean = false,
    // Dynamic color is available on Android 12+
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when { // why not kotlin, why not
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