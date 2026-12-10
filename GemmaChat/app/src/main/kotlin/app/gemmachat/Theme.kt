package app.gemmachat

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Light = lightColorScheme(
    primary = Color(0xFF5B3FD8), onPrimary = Color.White,
    primaryContainer = Color(0xFFE7E1FF), onPrimaryContainer = Color(0xFF1D0F6B),
    secondary = Color(0xFF2979FF),
    background = Color(0xFFFBFBFF), onBackground = Color(0xFF1B1B21),
    surface = Color(0xFFFBFBFF), onSurface = Color(0xFF1B1B21), onSurfaceVariant = Color(0xFF47464F),
    surfaceContainer = Color(0xFFF1F0F7), surfaceContainerHigh = Color(0xFFEBEAF2),
    surfaceContainerHighest = Color(0xFFE4E3EC), outlineVariant = Color(0xFFC8C5D0),
)

private val Dark = darkColorScheme(
    primary = Color(0xFFB7A8FF), onPrimary = Color(0xFF2A1485),
    primaryContainer = Color(0xFF3B2F8F), onPrimaryContainer = Color(0xFFE7E1FF),
    secondary = Color(0xFF8AB4FF),
    background = Color(0xFF101218), onBackground = Color(0xFFE3E4EC),
    surface = Color(0xFF101218), onSurface = Color(0xFFE3E4EC), onSurfaceVariant = Color(0xFFC3C6D2),
    surfaceContainer = Color(0xFF1A1D26), surfaceContainerHigh = Color(0xFF222631),
    surfaceContainerHighest = Color(0xFF2B303C), outlineVariant = Color(0xFF43474F),
)

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, content = content)
}
