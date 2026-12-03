package de.urlaubsplaner.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** Markenfarben: tiefes Blau, kräftiges Gelb, kühle Akzente. */
object Marke {
    val Navy = Color(0xFF060C22)
    val Navy2 = Color(0xFF0B1638)
    val Flaeche = Color(0xFF111D45)
    val FlaecheHoch = Color(0xFF18275A)
    val Blau = Color(0xFF2F6BFF)
    val BlauHell = Color(0xFF7EA4FF)
    val Gelb = Color(0xFFFFD200)
    val Cyan = Color(0xFF22D3EE)
    val Gruen = Color(0xFF22C55E)
    val Rot = Color(0xFFFF5A5F)
    val Lila = Color(0xFF8B5CF6)
    val Orange = Color(0xFFF97316)
    val Text = Color(0xFFE8EEFF)
    val TextLeise = Color(0xFFA3B1D6)
}

private val Farben = darkColorScheme(
    primary = Marke.Blau,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF173A8A),
    onPrimaryContainer = Color.White,
    secondary = Marke.Gelb,
    onSecondary = Color(0xFF1A1500),
    secondaryContainer = Color(0xFF2E2A10),
    onSecondaryContainer = Color(0xFFFFF0A0),
    tertiary = Marke.Cyan,
    onTertiary = Color(0xFF00242B),
    background = Marke.Navy,
    onBackground = Marke.Text,
    surface = Marke.Navy2,
    onSurface = Marke.Text,
    surfaceVariant = Marke.FlaecheHoch,
    onSurfaceVariant = Marke.TextLeise,
    surfaceContainer = Marke.Flaeche,
    surfaceContainerHigh = Marke.FlaecheHoch,
    surfaceContainerHighest = Color(0xFF1F3170),
    outline = Color(0xFF2E4180),
    outlineVariant = Color(0xFF223366),
    error = Marke.Rot,
    onError = Color.White,
    errorContainer = Color(0xFF4A1520),
    onErrorContainer = Color(0xFFFFD7D9)
)

private val basis = Typography()

private val Schrift = basis.copy(
    displayMedium = basis.displayMedium.copy(fontWeight = FontWeight.Black, letterSpacing = (-1).sp),
    displaySmall = basis.displaySmall.copy(fontWeight = FontWeight.Black),
    headlineLarge = basis.headlineLarge.copy(fontWeight = FontWeight.ExtraBold),
    headlineMedium = basis.headlineMedium.copy(fontWeight = FontWeight.ExtraBold),
    headlineSmall = basis.headlineSmall.copy(fontWeight = FontWeight.Bold),
    titleLarge = basis.titleLarge.copy(fontWeight = FontWeight.Bold),
    titleMedium = basis.titleMedium.copy(fontWeight = FontWeight.SemiBold),
    labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
)

/** Dunkles, futuristisches Design in Blau und Gelb. */
@Composable
fun UrlaubsplanerTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Farben, typography = Schrift, content = content)
}


