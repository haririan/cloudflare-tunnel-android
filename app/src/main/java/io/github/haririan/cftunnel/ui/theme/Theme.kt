package io.github.haririan.cftunnel.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object Brand {
    val Orange = Color(0xFFF6821F)
    val Amber = Color(0xFFFBAD41)
    val Ember = Color(0xFFE5531A)
    val Mint = Color(0xFF2BD9A4)
    val Sky = Color(0xFF5AA9FF)
    val Rose = Color(0xFFFF5C6C)
    val Violet = Color(0xFF9B7BFF)
}

@Immutable
data class Extra(
    val bg: Color,
    val card: Color,
    val cardHi: Color,
    val stroke: Color,
    val textDim: Color,
    val textFaint: Color,
    val glow: Float,
    val isDark: Boolean,
    val console: Color,
)

val LocalExtra = staticCompositionLocalOf {
    Extra(Color.Black, Color.DarkGray, Color.Gray, Color.Gray, Color.LightGray, Color.Gray, 1f, true, Color.Black)
}

private val DarkExtra = Extra(
    bg = Color(0xFF0B0F17), card = Color(0xFF131A27), cardHi = Color(0xFF1A2333), stroke = Color(0x1FFFFFFF),
    textDim = Color(0xFFB4BED2), textFaint = Color(0xFF6E7A92), glow = 1f, isDark = true, console = Color(0xFF080B11),
)
private val LightExtra = Extra(
    bg = Color(0xFFF5F6FA), card = Color(0xFFFFFFFF), cardHi = Color(0xFFF0F2F7), stroke = Color(0x14000000),
    textDim = Color(0xFF4A5468), textFaint = Color(0xFF8A93A6), glow = 0.55f, isDark = false, console = Color(0xFF101521),
)

private val DarkScheme = darkColorScheme(
    primary = Brand.Orange, onPrimary = Color.White, secondary = Brand.Mint, onSecondary = Color(0xFF00281C),
    tertiary = Brand.Sky, background = DarkExtra.bg, onBackground = Color(0xFFEFF2F8),
    surface = DarkExtra.card, onSurface = Color(0xFFEFF2F8), surfaceVariant = DarkExtra.cardHi,
    onSurfaceVariant = DarkExtra.textDim, outline = Color(0x33FFFFFF), error = Brand.Rose,
    surfaceContainerHigh = Color(0xFF1B2434), surfaceContainer = Color(0xFF151C29), surfaceContainerLow = Color(0xFF111723),
)
private val LightScheme = lightColorScheme(
    primary = Color(0xFFE8700F), onPrimary = Color.White, secondary = Color(0xFF0FA47A), tertiary = Color(0xFF2F7DE1),
    background = LightExtra.bg, onBackground = Color(0xFF111522), surface = Color.White, onSurface = Color(0xFF111522),
    surfaceVariant = LightExtra.cardHi, onSurfaceVariant = LightExtra.textDim, outline = Color(0x22000000), error = Color(0xFFD93A4A),
    surfaceContainerHigh = Color(0xFFFFFFFF), surfaceContainer = Color(0xFFF8F9FC), surfaceContainerLow = Color(0xFFF2F4F8),
)

val Mono = FontFamily.Monospace

private val AppTypography = Typography(
    displaySmall = TextStyle(fontWeight = FontWeight.Bold, fontSize = 32.sp, letterSpacing = (-0.8).sp),
    headlineMedium = TextStyle(fontWeight = FontWeight.Bold, fontSize = 28.sp, letterSpacing = (-0.6).sp),
    headlineSmall = TextStyle(fontWeight = FontWeight.Bold, fontSize = 22.sp, letterSpacing = (-0.3).sp),
    titleLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 19.sp, letterSpacing = (-0.2).sp),
    titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 16.sp),
    titleSmall = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 14.sp),
    bodyLarge = TextStyle(fontSize = 15.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 17.sp),
    labelLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 14.sp),
    labelMedium = TextStyle(fontWeight = FontWeight.Medium, fontSize = 12.sp, letterSpacing = 0.2.sp),
    labelSmall = TextStyle(fontWeight = FontWeight.Medium, fontSize = 11.sp, letterSpacing = 0.4.sp),
)

@Composable
fun CfTheme(theme: String, content: @Composable () -> Unit) {
    val dark = when (theme) { "light" -> false; "system" -> isSystemInDarkTheme(); else -> true }
    CompositionLocalProvider(LocalExtra provides if (dark) DarkExtra else LightExtra) {
        MaterialTheme(
            colorScheme = if (dark) DarkScheme else LightScheme,
            typography = AppTypography,
            shapes = Shapes(
                small = RoundedCornerShape(10.dp), medium = RoundedCornerShape(16.dp), large = RoundedCornerShape(24.dp),
            ),
            content = {
                androidx.compose.runtime.CompositionLocalProvider(
                    androidx.compose.material3.LocalContentColor provides MaterialTheme.colorScheme.onBackground,
                    content = content,
                )
            },
        )
    }
}
