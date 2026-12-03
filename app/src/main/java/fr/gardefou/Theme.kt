package fr.gardefou

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

object Brand {
    val MintTop = Color(0xFF34E0C4)
    val MintBottom = Color(0xFF0E9F8E)
    val Navy = Color(0xFF1E3A8A)
    val Amber = Color(0xFFF59E0B)
    val Rose = Color(0xFFF43F5E)

    val iconGradient = Brush.linearGradient(listOf(MintTop, MintBottom))
    val calmGradient = Brush.linearGradient(listOf(MintBottom, Navy))
    val partyGradient = Brush.linearGradient(listOf(Amber, Rose))
}

private val LightColors = lightColorScheme(
    primary = Color(0xFF0E9F8E),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCCFBF1),
    onPrimaryContainer = Color(0xFF042F2E),
    secondary = Color(0xFFD97706),
    secondaryContainer = Color(0xFFFEF3C7),
    onSecondaryContainer = Color(0xFF451A03),
    background = Color(0xFFF4F7FA),
    onBackground = Color(0xFF0F172A),
    surface = Color.White,
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFEDF2F7),
    onSurfaceVariant = Color(0xFF5B6575),
    error = Color(0xFFE11D48),
    outline = Color(0xFFD5DCE4),
    outlineVariant = Color(0xFFE5EAF0),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF2DD4BF),
    onPrimary = Color(0xFF042F2E),
    primaryContainer = Color(0xFF134E4A),
    onPrimaryContainer = Color(0xFFCCFBF1),
    secondary = Color(0xFFFBBF24),
    secondaryContainer = Color(0xFF3B2A0A),
    onSecondaryContainer = Color(0xFFFEF3C7),
    background = Color(0xFF0B1120),
    onBackground = Color(0xFFE2E8F0),
    surface = Color(0xFF131B2E),
    onSurface = Color(0xFFE2E8F0),
    surfaceVariant = Color(0xFF1C2640),
    onSurfaceVariant = Color(0xFF94A3B8),
    error = Color(0xFFFB7185),
    outline = Color(0xFF2A3550),
    outlineVariant = Color(0xFF222C45),
)

@Composable
fun DrSendTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors,
        content = content,
    )
}
