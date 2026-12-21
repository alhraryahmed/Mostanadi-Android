package ly.mostanadi.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Screenshot
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ly.mostanadi.app.BuildConfig
import ly.mostanadi.app.data.model.AutoLockTimeout
import ly.mostanadi.app.data.model.ThemeMode
import ly.mostanadi.app.ui.components.MsInsetDivider
import ly.mostanadi.app.ui.components.MsSurfaceGroup
import ly.mostanadi.app.ui.components.formatBytes
import ly.mostanadi.app.ui.theme.MsTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    biometricEnabled: Boolean,
    biometricAvailable: Boolean,
    biometricMessage: String,
    autoLockTimeout: AutoLockTimeout,
    secureScreenEnabled: Boolean,
    themeMode: ThemeMode,
    storageBytes: Long,
    onDismiss: () -> Unit,
    onToggleBiometric: (Boolean) -> Unit,
    onSelectAutoLock: (AutoLockTimeout) -> Unit,
    onToggleSecureScreen: (Boolean) -> Unit,
    onSelectTheme: (ThemeMode) -> Unit,
    onClearCache: () -> Unit
) {
    val palette = MsTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.background,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "الإعدادات",
                    style = MaterialTheme.typography.headlineSmall,
                    color = palette.ink,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, "إغلاق", tint = palette.inkSecondary)
                }
            }

            // Security section
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("الأمان والخصوصية", style = MaterialTheme.typography.labelLarge, color = palette.inkSecondary)
                MsSurfaceGroup {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(Icons.Rounded.Fingerprint, null, tint = palette.accent, modifier = Modifier.size(22.dp))
                        Column(Modifier.weight(1f)) {
                            Text("قفل بالبصمة أو رمز الجهاز", style = MaterialTheme.typography.titleSmall, color = palette.ink)
                            Text(
                                if (biometricEnabled) "مفعّل لحماية بياناتك." else "اطلب التحقق عند فتح التطبيق.",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.inkSecondary
                            )
                        }
                        Switch(checked = biometricEnabled, onCheckedChange = onToggleBiometric)
                    }
                    if (!biometricAvailable) {
                        Text(
                            text = "لا توجد بصمة أو رمز قفل مفعّل على الجهاز حالياً.",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.warning,
                            modifier = Modifier.padding(start = 50.dp, end = 16.dp, bottom = 10.dp)
                        )
                    }
                    if (biometricMessage.isNotBlank()) {
                        Text(
                            text = biometricMessage,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (biometricMessage.startsWith("تم")) palette.success else palette.danger,
                            modifier = Modifier.padding(start = 50.dp, end = 16.dp, bottom = 10.dp)
                        )
                    }

                    if (biometricEnabled) {
                        MsInsetDivider(startInset = 50.dp)
                        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Icon(Icons.Rounded.Timer, null, tint = palette.inkSecondary, modifier = Modifier.size(20.dp))
                                Text("مهلة القفل التلقائي", style = MaterialTheme.typography.titleSmall, color = palette.ink)
                            }
                            Spacer(Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                AutoLockTimeout.entries.forEach { option ->
                                    val selected = option == autoLockTimeout
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (selected) palette.accentSoft else palette.surfaceMuted,
                                        border = if (selected) BorderStroke(1.dp, palette.accent) else null,
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable { onSelectAutoLock(option) }
                                    ) {
                                        Text(
                                            text = option.titleAr,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (selected) palette.accent else palette.inkSecondary,
                                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp, horizontal = 4.dp),
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }

                    MsInsetDivider(startInset = 50.dp)
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(Icons.Rounded.Screenshot, null, tint = palette.inkSecondary, modifier = Modifier.size(22.dp))
                        Column(Modifier.weight(1f)) {
                            Text("منع لقطات الشاشة", style = MaterialTheme.typography.titleSmall, color = palette.ink)
                            Text("إخفاء التطبيق من معاينة التطبيقات الأخيرة.", style = MaterialTheme.typography.bodySmall, color = palette.inkSecondary)
                        }
                        Switch(checked = secureScreenEnabled, onCheckedChange = onToggleSecureScreen)
                    }
                }
            }

            // Appearance section
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("المظهر", style = MaterialTheme.typography.labelLarge, color = palette.inkSecondary)
                MsSurfaceGroup {
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Icon(Icons.Rounded.Palette, null, tint = palette.inkSecondary, modifier = Modifier.size(20.dp))
                            Text("نمط الألوان", style = MaterialTheme.typography.titleSmall, color = palette.ink)
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ThemeMode.entries.forEach { mode ->
                                val selected = mode == themeMode
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (selected) palette.ink else palette.surfaceMuted,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { onSelectTheme(mode) }
                                ) {
                                    Text(
                                        text = mode.titleAr,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (selected) (if (palette.isDark) Color(0xFF0D1117) else Color.White) else palette.inkSecondary,
                                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp, horizontal = 8.dp),
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Storage & maintenance
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("التخزين المحلي", style = MaterialTheme.typography.labelLarge, color = palette.inkSecondary)
                MsSurfaceGroup {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(Icons.Rounded.CleaningServices, null, tint = palette.inkSecondary, modifier = Modifier.size(20.dp))
                        Column(Modifier.weight(1f)) {
                            Text("حجم الوثائق المشفّرة", style = MaterialTheme.typography.titleSmall, color = palette.ink)
                            Text(
                                formatBytes(storageBytes),
                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                color = palette.inkSecondary
                            )
                        }
                        TextButton(onClick = onClearCache) {
                            Text("مسح المؤقت", color = palette.accent)
                        }
                    }
                }
            }

            // Privacy statement
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = palette.accentSoft,
                border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.2f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(Icons.Rounded.Lock, null, tint = palette.accent, modifier = Modifier.size(18.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("خصوصية كاملة دون إنترنت", style = MaterialTheme.typography.labelLarge, color = palette.accent)
                        Text(
                            "لا يطلب مُستندي صلاحية الإنترنت. تُشفّر البيانات والمرفقات محلياً بمفتاح Android Keystore داخل جهازك فقط.",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.inkSecondary
                        )
                        Text(
                            "الإصدار ${BuildConfig.VERSION_NAME}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            color = palette.inkTertiary
                        )
                    }
                }
            }
        }
    }
}
