package br.com.antoniorafael.instatheft.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import br.com.antoniorafael.instatheft.data.ThemeMode
import androidx.compose.foundation.shape.RoundedCornerShape

object Brand {
    val Violet = Color(0xFF7C3AED)
    val Pink = Color(0xFFEC4899)
    val Orange = Color(0xFFF59E0B)
    val Ink = Color(0xFF0F0B1A)

    /** Cabeçalho do Sobre: tons escuros da marca para o texto branco e dourado ter contraste. */
    val heroGradient = Brush.verticalGradient(listOf(Color(0xFF5B21B6), Color(0xFF9D174D), Color(0xFF4A1030)))

    val gradient: Brush
        get() = Brush.linearGradient(listOf(Violet, Pink, Orange), start = Offset.Zero, end = Offset.Infinite)

    val horizontalGradient: Brush
        get() = Brush.horizontalGradient(listOf(Violet, Pink, Orange))
}

private val DarkColors = darkColorScheme(
    primary = Color(0xFFC4A1FF),
    onPrimary = Color(0xFF2A0A5E),
    primaryContainer = Color(0xFF4C1D95),
    onPrimaryContainer = Color(0xFFEBDDFF),
    secondary = Color(0xFFFF8CC6),
    onSecondary = Color(0xFF4A0B2B),
    secondaryContainer = Color(0xFF6B1D45),
    onSecondaryContainer = Color(0xFFFFD8EA),
    tertiary = Color(0xFFFFC266),
    onTertiary = Color(0xFF452B00),
    background = Brand.Ink,
    onBackground = Color(0xFFEDE7F6),
    surface = Brand.Ink,
    onSurface = Color(0xFFEDE7F6),
    surfaceVariant = Color(0xFF2A2240),
    onSurfaceVariant = Color(0xFFC9BEDD),
    surfaceContainerLowest = Color(0xFF0B0814),
    surfaceContainerLow = Color(0xFF151024),
    surfaceContainer = Color(0xFF1A142B),
    surfaceContainerHigh = Color(0xFF221A36),
    surfaceContainerHighest = Color(0xFF2B2242),
    outline = Color(0xFF8D82A3),
    outlineVariant = Color(0xFF3A3050),
    error = Color(0xFFFFB4AB),
    errorContainer = Color(0xFF5C1A1A),
    onErrorContainer = Color(0xFFFFDAD6),
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF6D28D9),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFEDE1FF),
    onPrimaryContainer = Color(0xFF2A0A5E),
    secondary = Color(0xFFBE185D),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFD8EA),
    onSecondaryContainer = Color(0xFF4A0B2B),
    tertiary = Color(0xFFB45309),
    background = Color(0xFFFBF8FF),
    onBackground = Color(0xFF1B1626),
    surface = Color(0xFFFBF8FF),
    onSurface = Color(0xFF1B1626),
    surfaceVariant = Color(0xFFECE5F6),
    onSurfaceVariant = Color(0xFF4B4459),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF7F2FF),
    surfaceContainer = Color(0xFFF2ECFB),
    surfaceContainerHigh = Color(0xFFECE5F6),
    surfaceContainerHighest = Color(0xFFE6DFF0),
    outline = Color(0xFF7B7389),
    outlineVariant = Color(0xFFD5CCE2),
)

private val AppTypography = Typography().run {
    copy(
        displaySmall = displaySmall.copy(fontWeight = FontWeight.Black, letterSpacing = (-1).sp),
        headlineMedium = headlineMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
        headlineSmall = headlineSmall.copy(fontWeight = FontWeight.Bold),
        titleLarge = titleLarge.copy(fontWeight = FontWeight.Bold),
        titleMedium = titleMedium.copy(fontWeight = FontWeight.SemiBold),
        labelLarge = labelLarge.copy(fontWeight = FontWeight.SemiBold),
    )
}

val MonoStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 12.sp)

private val AppShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun InstatheftTheme(mode: ThemeMode = ThemeMode.SYSTEM, content: @Composable () -> Unit) {
    val dark = when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }
    MaterialTheme(
        colorScheme = if (dark) DarkColors else LightColors,
        typography = AppTypography,
        shapes = AppShapes,
        content = content,
    )
}
