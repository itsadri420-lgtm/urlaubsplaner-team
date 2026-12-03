package de.urlaubsplaner.app.ui.theme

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

private val HellFarben = lightColorScheme(
    primary = Color(0xFF2563EB),
    onPrimary = Color.White,
    secondary = Color(0xFFF59E0B),
    tertiary = Color(0xFF10B981)
)

private val DunkelFarben = darkColorScheme(
    primary = Color(0xFF8AB4FF),
    onPrimary = Color(0xFF0B2A66),
    secondary = Color(0xFFFFC857),
    tertiary = Color(0xFF6EE7B7)
)

/** Material-3-Design, Hell/Dunkel folgt dem System, ab Android 12 mit dynamischen Farben. */
@Composable
fun UrlaubsplanerTheme(
    dunkel: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val farben = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (dunkel) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dunkel -> DunkelFarben
        else -> HellFarben
    }
    MaterialTheme(colorScheme = farben, content = content)
}

