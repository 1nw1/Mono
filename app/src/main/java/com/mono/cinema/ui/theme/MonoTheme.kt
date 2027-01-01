package com.mono.cinema.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import com.mono.cinema.core.model.AccentTheme
import com.mono.cinema.core.model.AppLanguage
import com.mono.cinema.core.util.LocalMonoStrings
import com.mono.cinema.core.util.monoStringsFor

object MonoColors {
    val Background = Color(0xFF09090D)
    val Surface = Color(0xFF13131B)
    val SurfaceElevated = Color(0xFF1C1C27)
    val GlassCard = Color(0x18FFFFFF)
    val GlassBorder = Color(0x22FFFFFF)
    val TextPrimary = Color(0xFFFFFFFF)
    val TextSecondary = Color(0xB8FFFFFF)
    val TextMuted = Color(0x7AFFFFFF)
    val Success = Color(0xFF22C55E)
    val Warning = Color(0xFFF59E0B)
    val Error = Color(0xFFEF4444)
    val ImdbGold = Color(0xFFF5C518)
    val TmdbTeal = Color(0xFF01B4E4)
}

private val MonoTypography = Typography(
    displaySmall = TextStyle(fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.5).sp),
    headlineMedium = TextStyle(fontSize = 24.sp, fontWeight = FontWeight.Bold),
    headlineSmall = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold),
    titleLarge = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.Bold),
    titleMedium = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Normal, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Normal, lineHeight = 19.sp),
    labelLarge = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
    labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 10.sp, fontWeight = FontWeight.Medium)
)

@Composable
fun MonoTheme(
    language: AppLanguage = AppLanguage.ARABIC,
    accentTheme: AccentTheme = AccentTheme.CINEMA_BLUE,
    content: @Composable () -> Unit
) {
    val accent = Color(accentTheme.primaryArgb)
    val colorScheme = darkColorScheme(
        primary = accent,
        onPrimary = Color.White,
        secondary = accent.copy(alpha = 0.85f),
        background = MonoColors.Background,
        onBackground = MonoColors.TextPrimary,
        surface = MonoColors.Surface,
        onSurface = MonoColors.TextPrimary,
        surfaceVariant = MonoColors.SurfaceElevated,
        onSurfaceVariant = MonoColors.TextSecondary,
        error = MonoColors.Error
    )
    val layoutDirection = if (language.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
    val strings = monoStringsFor(language)

    CompositionLocalProvider(
        LocalLayoutDirection provides layoutDirection,
        LocalMonoStrings provides strings
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = MonoTypography,
            content = content
        )
    }
}
