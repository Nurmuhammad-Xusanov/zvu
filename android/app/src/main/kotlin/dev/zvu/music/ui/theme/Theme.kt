package dev.zvu.music.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import dev.zvu.music.data.ThemeMode

// Exact palette from zvu src/theme.rs (Vantablack & White)
private val VantablackColors = darkColorScheme(
    primary = Color(0xFFFFFFFF),
    onPrimary = Color(0xFF000000),
    primaryContainer = Color(0xFF1A1A1A),
    onPrimaryContainer = Color(0xFFFFFFFF),
    secondary = Color(0xFFCECECE),
    onSecondary = Color(0xFF000000),
    secondaryContainer = Color(0xFF1A1A1A),
    onSecondaryContainer = Color(0xFFFFFFFF),
    background = Color(0xFF000000),
    onBackground = Color(0xFFFFFFFF),
    surface = Color(0xFF090909),
    onSurface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFF141414),
    onSurfaceVariant = Color(0xFF8C8C8C),
    outline = Color(0xFF2E2E2E),
    outlineVariant = Color(0xFF1E1E1E),
    error = Color(0xFFFF6B6B),
    onError = Color(0xFF000000),
)

val DreamPearl = Color(0xFFC8D8FF)
val LocalDreamcore = compositionLocalOf { false }

private val DreamcoreColors = darkColorScheme(
    primary = Color(0xFFFFFFFF),
    onPrimary = Color(0xFF050608),
    primaryContainer = Color(0xFF141720),
    onPrimaryContainer = Color(0xFFFFFFFF),
    secondary = Color(0xFFDDE5F8),
    onSecondary = Color(0xFF050608),
    secondaryContainer = Color(0xFF12151D),
    onSecondaryContainer = Color(0xFFFFFFFF),
    background = Color(0xFF000000),
    onBackground = Color(0xFFFFFFFF),
    surface = Color(0xFF06070A),
    onSurface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFF0F1117),
    onSurfaceVariant = Color(0xFF8C94A4),
    outline = Color(0xFF282D3A),
    outlineVariant = Color(0xFF191D26),
    error = Color(0xFFFF7A8A),
    onError = Color(0xFF000000),
)

private val WhiteColors = lightColorScheme(
    primary = Color(0xFF000000),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE4E4E4),
    onPrimaryContainer = Color(0xFF000000),
    secondary = Color(0xFF2A2A2A),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE4E4E4),
    onSecondaryContainer = Color(0xFF000000),
    background = Color(0xFFFFFFFF),
    onBackground = Color(0xFF000000),
    surface = Color(0xFFF5F5F5),
    onSurface = Color(0xFF000000),
    surfaceVariant = Color(0xFFECECEC),
    onSurfaceVariant = Color(0xFF6B6B6B),
    outline = Color(0xFFD2D2D2),
    outlineVariant = Color(0xFFE6E6E6),
    error = Color(0xFFC62828),
    onError = Color(0xFFFFFFFF),
)

private val ZvuTypography = Typography(
    headlineSmall = TextStyle(
        fontSize = 22.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.4).sp,
    ),
    titleLarge = TextStyle(
        fontSize = 20.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.3).sp,
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = (-0.1).sp,
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        fontWeight = FontWeight.Normal,
    ),
    bodySmall = TextStyle(
        fontSize = 12.sp,
        fontWeight = FontWeight.Normal,
    ),
    labelSmall = TextStyle(
        fontSize = 11.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.2.sp,
    ),
)

@Composable
fun ZvuTheme(
    mode: ThemeMode,
    content: @Composable () -> Unit,
) {
    val isDreamcore = mode == ThemeMode.DREAMCORE
    val isDark = when (mode) {
        ThemeMode.ADAPTIVE -> isSystemInDarkTheme()
        ThemeMode.VANTABLACK, ThemeMode.DREAMCORE -> true
        ThemeMode.WHITE -> false
    }
    val colors = when {
        isDreamcore -> DreamcoreColors
        isDark -> VantablackColors
        else -> WhiteColors
    }

    CompositionLocalProvider(LocalDreamcore provides isDreamcore) {
        MaterialTheme(
            colorScheme = colors,
            typography = ZvuTypography,
            content = content,
        )
    }
}
