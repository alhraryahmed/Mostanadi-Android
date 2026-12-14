package ly.mostanadi.app.ui.design

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * رموز التصميم المعتمدة لمُستندي (مأخوذة من لوحة الألوان في دليل المشروع).
 * ملف إضافي بحت: لا يغيّر أي سلوك قائم، ولا يستبدل ألوان MainActivity.kt.
 */
object MsColors {
    val Primary = Color(0xFF2459A6)
    val PrimaryContainer = Color(0xFFEAF1FB)
    val TextPrimary = Color(0xFF151B26)
    val TextSecondary = Color(0xFF697586)
    val Background = Color(0xFFF5F7FA)
    val Border = Color(0xFFE5EAF1)
    val LogoGold = Color(0xFFC6A533)
    val Surface = Color(0xFFFFFFFF)
    val Error = Color(0xFFB3261E)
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
    /** الحد الأدنى الموصى به لحجم اللمس (إمكانية الوصول). */
    val MinTouch: Dp = 48.dp
    val CardRadius: Dp = 16.dp
    val CardElevation: Dp = 1.dp
}
