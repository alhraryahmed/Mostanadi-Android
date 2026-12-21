package ly.mostanadi.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ly.mostanadi.app.data.model.DocumentCategory
import ly.mostanadi.app.data.model.ExtractedField
import ly.mostanadi.app.data.model.ExtractionResult
import ly.mostanadi.app.ui.components.MsBadge
import ly.mostanadi.app.ui.theme.MsTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExtractionReviewSheet(
    result: ExtractionResult,
    onDismiss: () -> Unit,
    onConfirm: (category: DocumentCategory, selectedFields: List<ExtractedField>, saveRawText: Boolean) -> Unit
) {
    val palette = MsTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var category by remember(result) { mutableStateOf(result.category) }
    val editableFields = remember(result) {
        mutableStateListOf<ExtractedField>().apply {
            addAll(result.fields)
        }
    }
    var saveRawText by remember(result) { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.background,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "مراجعة البيانات المستخرجة",
                        style = MaterialTheme.typography.headlineSmall,
                        color = palette.ink,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = result.fileName,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.inkSecondary,
                        maxLines = 1
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, "إغلاق", tint = palette.inkSecondary)
                }
            }

            // Category selector
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("تصنيف الوثيقة", style = MaterialTheme.typography.labelMedium, color = palette.inkSecondary)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(DocumentCategory.entries, key = { it.storageKey }) { cat ->
                        val selected = category == cat
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) palette.accentSoft else palette.surface,
                            border = BorderStroke(1.dp, if (selected) palette.accent else palette.hairline),
                            modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { category = cat }
                        ) {
                            Text(
                                text = cat.shortAr,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) palette.accent else palette.inkSecondary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                            )
                        }
                    }
                }
            }

            // Warning banner if OCR reported anything
            if (!result.warning.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = palette.warningSoft,
                    border = BorderStroke(1.dp, palette.warning.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.WarningAmber, null, tint = palette.warning, modifier = Modifier.size(18.dp))
                        Text(result.warning, style = MaterialTheme.typography.bodySmall, color = palette.warning)
                    }
                }
            }

            // Scrollable extracted fields editor
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (editableFields.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = palette.surface,
                        border = BorderStroke(1.dp, palette.hairline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (result.rawText.isBlank()) {
                                "لم يُعثر على نص مقروء. يمكنك إضافة الحقول يدوياً أدناه."
                            } else {
                                "لم يتم التعرف على حقول محددة تلقائياً. يمكنك إضافة الحقول يدوياً أو تفعيل حفظ النص الكامل."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.inkSecondary,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                } else {
                    editableFields.forEachIndexed { index, field ->
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = palette.surface,
                            border = BorderStroke(
                                1.dp,
                                if (field.selected) palette.hairline else palette.hairline.copy(alpha = 0.5f)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(
                                        checked = field.selected,
                                        onCheckedChange = { checked ->
                                            editableFields[index] = field.copy(selected = checked)
                                        },
                                        colors = CheckboxDefaults.colors(checkedColor = palette.accent),
                                        modifier = Modifier.size(28.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    if (field.verified) {
                                        MsBadge(
                                            text = "مُتحقق",
                                            color = palette.success,
                                            backgroundColor = palette.successSoft,
                                            icon = Icons.Rounded.CheckCircle
                                        )
                                    } else if (field.needsReview) {
                                        MsBadge(
                                            text = "راجع القيمة",
                                            color = palette.warning,
                                            backgroundColor = palette.warningSoft,
                                            icon = Icons.Rounded.WarningAmber
                                        )
                                    }
                                    if (field.duplicate) {
                                        Spacer(Modifier.width(6.dp))
                                        MsBadge(
                                            text = "موجود مسبقاً",
                                            color = palette.inkSecondary,
                                            backgroundColor = palette.surfaceMuted
                                        )
                                    }
                                    Spacer(Modifier.weight(1f))
                                    IconButton(
                                        onClick = { editableFields.removeAt(index) },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(Icons.Rounded.DeleteOutline, "إزالة", tint = palette.inkTertiary, modifier = Modifier.size(18.dp))
                                    }
                                }
                                OutlinedTextField(
                                    value = field.label,
                                    onValueChange = { editableFields[index] = field.copy(label = it) },
                                    singleLine = true,
                                    label = { Text("نوع البيان") },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = palette.accent,
                                        unfocusedBorderColor = palette.hairline
                                    )
                                )
                                OutlinedTextField(
                                    value = field.value,
                                    onValueChange = { editableFields[index] = field.copy(value = it) },
                                    singleLine = true,
                                    label = { Text("القيمة") },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = palette.accent,
                                        unfocusedBorderColor = palette.hairline
                                    )
                                )
                            }
                        }
                    }
                }

                TextButton(
                    onClick = {
                        editableFields += ExtractedField(
                            label = "",
                            value = "",
                            selected = true,
                            needsReview = false
                        )
                    },
                    modifier = Modifier.align(Alignment.Start)
                ) {
                    Icon(Icons.Rounded.Add, null, tint = palette.accent, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("إضافة حقل يدوياً", color = palette.accent)
                }

                if (result.rawText.isNotBlank()) {
                    HorizontalDivider(color = palette.hairline)
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("حفظ النص الخام كملاحظة", style = MaterialTheme.typography.labelLarge, color = palette.ink)
                            Text("اختياري — يُفضّل حفظ البيانات المفيدة فقط.", style = MaterialTheme.typography.labelSmall, color = palette.inkSecondary)
                        }
                        Switch(checked = saveRawText, onCheckedChange = { saveRawText = it })
                    }
                }
            }

            // Action buttons
            val validSelected = editableFields.filter { it.selected && it.label.isNotBlank() && it.value.isNotBlank() }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(0.4f).height(50.dp),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, palette.hairline)
                ) {
                    Text("تخطي", color = palette.inkSecondary)
                }
                Button(
                    onClick = { onConfirm(category, validSelected, saveRawText) },
                    enabled = validSelected.isNotEmpty() || saveRawText || category != result.category,
                    modifier = Modifier.weight(0.6f).height(50.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.ink,
                        contentColor = if (palette.isDark) Color(0xFF0D1117) else Color.White
                    )
                ) {
                    Text(
                        text = if (validSelected.isNotEmpty()) "حفظ (${validSelected.size}) بيانات" else "حفظ التصنيف",
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}
