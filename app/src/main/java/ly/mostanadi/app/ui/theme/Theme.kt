package ly.mostanadi.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ly.mostanadi.app.data.model.ThemeMode

@Immutable
data class MsPalette(
    val background: Color,
    val surface: Color,
    val surfaceMuted: Color,
    val surfaceElevated: Color,
    val ink: Color,
    val inkSecondary: Color,
    val inkTertiary: Color,
    val hairline: Color,
    val accent: Color,
    val accentSoft: Color,
    val accentOnDark: Color,
    val folioSurface: Color,
    val folioBorder: Color,
    val folioInk: Color,
    val folioMuted: Color,
    val success: Color,
    val successSoft: Color,
    val warning: Color,
    val warningSoft: Color,
    val danger: Color,
    val dangerSoft: Color,
    val navSurface: Color,
    val navBorder: Color,
    val isDark: Boolean
)

val LightMsPalette = MsPalette(
    background = Color(0xFFF6F5F2),
    surface = Color(0xFFFFFFFF),
    surfaceMuted = Color(0xFFEFEDE8),
    surfaceElevated = Color(0xFFFFFFFF),
    ink = Color(0xFF141920),
    inkSecondary = Color(0xFF5D6673),
    inkTertiary = Color(0xFF8C94A0),
    hairline = Color(0xFFE6E2DA),
    accent = Color(0xFF9F7A1C),
    accentSoft = Color(0xFFF8F1DC),
    accentOnDark = Color(0xFFD8B754),
    folioSurface = Color(0xFF161D26),
    folioBorder = Color(0xFF283240),
    folioInk = Color(0xFFF5F3EE),
    folioMuted = Color(0xFF9BA5B4),
    success = Color(0xFF1C6B4B),
    successSoft = Color(0xFFE9F4EE),
    warning = Color(0xFF9A5B13),
    warningSoft = Color(0xFFFDF3E5),
    danger = Color(0xFFA93232),
    dangerSoft = Color(0xFFFAEAEA),
    navSurface = Color(0xFAFFFFFF),
    navBorder = Color(0xFFE2DDD3),
    isDark = false
)

val DarkMsPalette = MsPalette(
    background = Color(0xFF0D1117),
    surface = Color(0xFF151B23),
    surfaceMuted = Color(0xFF1E2631),
    surfaceElevated = Color(0xFF1B232E),
    ink = Color(0xFFECE9E2),
    inkSecondary = Color(0xFF9AA3B0),
    inkTertiary = Color(0xFF6B7482),
    hairline = Color(0xFF252E3A),
    accent = Color(0xFFD8B754),
    accentSoft = Color(0xFF292213),
    accentOnDark = Color(0xFFD8B754),
    folioSurface = Color(0xFF1A222D),
    folioBorder = Color(0xFF2C3747),
    folioInk = Color(0xFFF2EFE9),
    folioMuted = Color(0xFF98A3B3),
    success = Color(0xFF4CC38A),
    successSoft = Color(0xFF132B20),
    warning = Color(0xFFE6A54B),
    warningSoft = Color(0xFF2D2212),
    danger = Color(0xFFEC6E6E),
    dangerSoft = Color(0xFF321919),
    navSurface = Color(0xF0151B23),
    navBorder = Color(0xFF2A3442),
    isDark = true
)

val LocalMsPalette = staticCompositionLocalOf { LightMsPalette }

object MsTheme {
    val colors: MsPalette
        @Composable get() = LocalMsPalette.current
}

object MsSpacing {
    val Xs = 4.dp
    val Sm = 8.dp
    val Md = 12.dp
    val Lg = 16.dp
    val Xl = 22.dp
    val Xxl = 28.dp
}

private val MostanadiTypography = Typography(
    headlineLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        lineHeight = 34.sp
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 30.sp
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 19.sp,
        lineHeight = 26.sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 17.sp,
        lineHeight = 24.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 22.sp
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 19.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 23.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 21.sp
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 18.sp
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 18.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp
    )
)

private val MostanadiShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(26.dp)
)

@Composable
fun MostanadiTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val palette = if (isDark) DarkMsPalette else LightMsPalette

    val colorScheme = if (isDark) {
        darkColorScheme(
            primary = palette.accent,
            onPrimary = Color(0xFF141920),
            primaryContainer = palette.accentSoft,
            onPrimaryContainer = palette.accent,
            secondary = palette.ink,
            onSecondary = palette.background,
            secondaryContainer = palette.surfaceMuted,
            onSecondaryContainer = palette.ink,
            background = palette.background,
            onBackground = palette.ink,
            surface = palette.surface,
            onSurface = palette.ink,
            surfaceVariant = palette.surfaceMuted,
            onSurfaceVariant = palette.inkSecondary,
            outline = palette.hairline,
            outlineVariant = palette.hairline,
            error = palette.danger,
            onError = Color.White,
            errorContainer = palette.dangerSoft,
            onErrorContainer = palette.danger
        )
    } else {
        lightColorScheme(
            primary = palette.ink,
            onPrimary = Color.White,
            primaryContainer = palette.accentSoft,
            onPrimaryContainer = palette.accent,
            secondary = palette.accent,
            onSecondary = Color.White,
            secondaryContainer = palette.surfaceMuted,
            onSecondaryContainer = palette.ink,
            background = palette.background,
            onBackground = palette.ink,
            surface = palette.surface,
            onSurface = palette.ink,
            surfaceVariant = palette.surfaceMuted,
            onSurfaceVariant = palette.inkSecondary,
            outline = palette.hairline,
            outlineVariant = palette.hairline,
            error = palette.danger,
            onError = Color.White,
            errorContainer = palette.dangerSoft,
            onErrorContainer = palette.danger
        )
    }

    CompositionLocalProvider(
        LocalMsPalette provides palette,
        LocalLayoutDirection provides LayoutDirection.Rtl
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = MostanadiTypography,
            shapes = MostanadiShapes,
            content = content
        )
    }
}
