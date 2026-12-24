package id.praytimer.app.ui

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

private val Emerald = Color(0xFF0E7A5F)
private val EmeraldDark = Color(0xFF0A5C48)
private val Sand = Color(0xFFC9A86A)

private val LightColors = lightColorScheme(
    primary = Emerald,
    onPrimary = Color.White,
    secondary = Sand,
    background = Color(0xFFF7F5EF),
    surface = Color.White,
    surfaceVariant = Color(0xFFE8EFEA)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF4CC9A7),
    onPrimary = Color(0xFF00382B),
    secondary = Sand,
    background = Color(0xFF101613),
    surface = Color(0xFF1B2420),
    surfaceVariant = Color(0xFF26312C)
)

@Composable
fun PrayTimerTheme(themeMode: String, content: @Composable () -> Unit) {
    val dark = when (themeMode) {
        "terang" -> false
        "gelap" -> true
        else -> isSystemInDarkTheme()
    }
    val context = LocalContext.current
    val colors = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else if (dark) {
        DarkColors
    } else {
        LightColors
    }
    MaterialTheme(colorScheme = colors, content = content)
}
