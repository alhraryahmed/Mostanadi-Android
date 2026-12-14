package ly.mostanadi.app.ui.design

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.material3.Typography
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import ly.mostanadi.app.R

/** Design tokens for the Mostanadi visual identity. */
object MsColors {
    val Primary = Color(0xFF2459A6)
    val PrimaryContainer = Color(0xFFEAF1FB)
    val Title = Color(0xFF163A70)
    val TextPrimary = Color(0xFF151B26)
    val TextSecondary = Color(0xFF5F6B7C)
    val Background = Color(0xFFF5F7FA)
    val Border = Color(0xFFE8EDF5)
    val LogoGold = Color(0xFFC6A533)
    val Surface = Color(0xFFFFFFFF)
    val Error = Color(0xFFB3261E)
    val CardShadow = Color(0x142459A6)
}

object MsSpacing {
    val Xs: Dp = 4.dp
    val Sm: Dp = 8.dp
    val Md: Dp = 12.dp
    val Lg: Dp = 16.dp
    val Xl: Dp = 24.dp
    val Xxl: Dp = 32.dp
}

object MsDimens {
    /** Minimum recommended touch target. */
    val MinTouch: Dp = 48.dp
    val CardRadius: Dp = 22.dp
    val CardElevation: Dp = 3.dp
    val CardBorderWidth: Dp = 0.5.dp
}

/** Bundled IBM Plex Sans Arabic; no network font loading. */
val MsArabicFontFamily = FontFamily(
    Font(R.font.ibm_plex_sans_arabic_regular, FontWeight.Normal),
    Font(R.font.ibm_plex_sans_arabic_medium, FontWeight.Medium),
    Font(R.font.ibm_plex_sans_arabic_semibold, FontWeight.SemiBold),
    Font(R.font.ibm_plex_sans_arabic_bold, FontWeight.Bold),
)

val MsTypography = Typography(defaultFontFamily = MsArabicFontFamily)
