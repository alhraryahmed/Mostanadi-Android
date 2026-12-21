package ly.mostanadi.app.ui.components

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.PersistableBundle
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.ChildCare
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Flight
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.School
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import ly.mostanadi.app.data.model.DocumentCategory
import ly.mostanadi.app.ui.theme.MsTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

enum class NavTab(
    val route: String,
    val label: String,
    val icon: ImageVector,
    val selectedIcon: ImageVector
) {
    HOME("home", "الرئيسية", Icons.Outlined.Home, Icons.Rounded.Home),
    PEOPLE("people", "الأشخاص", Icons.Outlined.People, Icons.Rounded.People),
    DOCUMENTS("documents", "الوثائق", Icons.Outlined.Description, Icons.Rounded.Description)
}

fun DocumentCategory.icon(): ImageVector = when (this) {
    DocumentCategory.PASSPORT -> Icons.Rounded.Flight
    DocumentCategory.IDENTITY -> Icons.Rounded.Badge
    DocumentCategory.BIRTH_CERT -> Icons.Rounded.ChildCare
    DocumentCategory.CERTIFICATE -> Icons.Rounded.School
    DocumentCategory.LICENSE -> Icons.Rounded.DirectionsCar
    DocumentCategory.CONTRACT -> Icons.Rounded.Gavel
    DocumentCategory.FINANCIAL -> Icons.Rounded.AccountBalance
    DocumentCategory.GENERAL -> Icons.Rounded.Description
}

/** Tactile grouped surface with hairline border; zero heavy card clutter. */
@Composable
fun MsSurfaceGroup(
    modifier: Modifier = Modifier,
    containerColor: Color = MsTheme.colors.surface,
    content: @Composable ColumnScope.() -> Unit
) {
    val palette = MsTheme.colors
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = containerColor,
        border = BorderStroke(1.dp, palette.hairline),
        tonalElevation = 0.dp
    ) {
        Column(content = content)
    }
}

@Composable
fun MsInsetDivider(startInset: Dp = 60.dp) {
    HorizontalDivider(
        modifier = Modifier.padding(start = startInset, end = 16.dp),
        thickness = 0.8.dp,
        color = MsTheme.colors.hairline
    )
}

/** Floating pill dock navigation bar suited for 2027 tactile mobile UI. */
@Composable
fun MsFloatingNavBar(
    selectedTab: NavTab,
    onSelect: (NavTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = MsTheme.colors
    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(
                    elevation = if (palette.isDark) 0.dp else 14.dp,
                    shape = RoundedCornerShape(30.dp),
                    ambientColor = Color.Black.copy(alpha = 0.08f),
                    spotColor = Color.Black.copy(alpha = 0.12f)
                ),
            shape = RoundedCornerShape(30.dp),
            color = palette.navSurface,
            border = BorderStroke(1.dp, palette.navBorder)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                NavTab.entries.forEach { tab ->
                    val selected = tab == selectedTab
                    val bgColor by animateColorAsState(
                        targetValue = if (selected) palette.accentSoft else Color.Transparent,
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        label = "nav-bg"
                    )
                    val contentColor by animateColorAsState(
                        targetValue = if (selected) palette.accent else palette.inkSecondary,
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        label = "nav-fg"
                    )
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(RoundedCornerShape(24.dp))
                            .background(bgColor)
                            .clickable(
                                role = Role.Tab,
                                onClick = { onSelect(tab) }
                            )
                            .semantics { contentDescription = tab.label },
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (selected) tab.selectedIcon else tab.icon,
                            contentDescription = null,
                            tint = contentColor,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelLarge,
                            color = contentColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun MsSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    val palette = MsTheme.colors
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = palette.ink,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f)
        )
        if (actionLabel != null && onAction != null) {
            Text(
                text = actionLabel,
                style = MaterialTheme.typography.labelLarge,
                color = palette.accent,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onAction)
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            )
        }
    }
}

@Composable
fun MsBadge(
    text: String,
    color: Color,
    backgroundColor: Color,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(backgroundColor)
            .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(12.dp)
            )
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            maxLines = 1
        )
    }
}

/** Deterministic tasteful archival monogram avatar. */
@Composable
fun MsPersonAvatar(
    name: String,
    size: Dp = 44.dp,
    modifier: Modifier = Modifier
) {
    val isDark = MsTheme.colors.isDark
    val tones = if (isDark) {
        listOf(
            Color(0xFF282213) to Color(0xFFD8B754),
            Color(0xFF1A2833) to Color(0xFF7CB4DA),
            Color(0xFF1B2B24) to Color(0xFF6BC49B),
            Color(0xFF2B2028) to Color(0xFFD194BA),
            Color(0xFF2A241E) to Color(0xFFD6A87D)
        )
    } else {
        listOf(
            Color(0xFFF6EFD9) to Color(0xFF8C6A16),
            Color(0xFFE7EFF5) to Color(0xFF2E5978),
            Color(0xFFE7F2EC) to Color(0xFF24654A),
            Color(0xFFF3EAF0) to Color(0xFF754364),
            Color(0xFFF4ECE4) to Color(0xFF7C5532)
        )
    }
    val (bg, fg) = tones[abs(name.hashCode()) % tones.size]
    val initials = name.trim()
        .split(Regex("\\s+"))
        .filter { it.isNotBlank() }
        .take(2)
        .mapNotNull { it.firstOrNull()?.toString() }
        .joinToString("")
        .ifBlank { "؟" }

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(bg)
            .border(1.dp, fg.copy(alpha = 0.14f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = initials,
            style = if (size >= 48.dp) MaterialTheme.typography.titleMedium else MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = fg,
            maxLines = 1
        )
    }
}

@Composable
fun MsEmptyState(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    val palette = MsTheme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(palette.surfaceMuted),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = palette.inkSecondary,
                modifier = Modifier.size(24.dp)
            )
        }
        Spacer(Modifier.height(2.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = palette.ink,
            textAlign = TextAlign.Center
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = palette.inkSecondary,
            textAlign = TextAlign.Center
        )
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(6.dp))
            Button(
                onClick = onAction,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = palette.ink,
                    contentColor = if (palette.isDark) Color(0xFF0D1117) else Color.White
                ),
                modifier = Modifier.heightIn(min = 44.dp)
            ) {
                Text(actionLabel, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

/** Displays numeric IDs, phone numbers, dates, and codes strictly LTR with tabular figures. */
@Composable
fun MsValueText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = MsTheme.colors.ink,
    maxLines: Int = 2,
    bold: Boolean = false
) {
    val looksCodeOrNumber = text.any { it.isDigit() } &&
        text.none { it in '\u0600'..'\u06FF' } &&
        text.length <= 42
    val style = MaterialTheme.typography.bodyLarge.copy(
        fontFeatureSettings = "tnum",
        fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Medium
    )
    if (looksCodeOrNumber) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Text(
                text = text,
                modifier = modifier,
                color = color,
                style = style,
                maxLines = maxLines,
                overflow = TextOverflow.Ellipsis
            )
        }
    } else {
        Text(
            text = text,
            modifier = modifier,
            color = color,
            style = style,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** Copies text to clipboard and marks sensitive values hidden on Android 13+ previews. */
fun copyToClipboard(context: Context, label: String, value: String, isSensitive: Boolean) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val clip = ClipData.newPlainText(label, value)
    if (isSensitive && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        clip.description.extras = PersistableBundle().apply {
            putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
        }
    }
    clipboard.setPrimaryClip(clip)
}

fun formatBytes(bytes: Long): String = when {
    bytes <= 0L -> "0 ك.ب"
    bytes < 1024L -> "$bytes بايت"
    bytes < 1024L * 1024L -> "${bytes / 1024L} ك.ب"
    else -> String.format(Locale.US, "%.1f م.ب", bytes.toDouble() / (1024.0 * 1024.0))
}

fun formatDateShort(millis: Long): String {
    if (millis <= 0L) return ""
    val formatter = SimpleDateFormat("yyyy/MM/dd", Locale.US)
    return formatter.format(Date(millis))
}
