package ly.mostanadi.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ly.mostanadi.app.core.search.ArabicSearch
import ly.mostanadi.app.data.model.DataRow
import ly.mostanadi.app.data.model.DocumentRow
import ly.mostanadi.app.data.model.PersonRow
import ly.mostanadi.app.ui.components.MsBadge
import ly.mostanadi.app.ui.components.MsEmptyState
import ly.mostanadi.app.ui.components.MsInsetDivider
import ly.mostanadi.app.ui.components.MsPersonAvatar
import ly.mostanadi.app.ui.components.MsSurfaceGroup
import ly.mostanadi.app.ui.components.MsValueText
import ly.mostanadi.app.ui.components.VoiceWaveform
import ly.mostanadi.app.ui.components.formatBytes
import ly.mostanadi.app.ui.components.formatDateShort
import ly.mostanadi.app.ui.components.icon
import ly.mostanadi.app.ui.theme.MsTheme

@Composable
fun PersonDetailScreen(
    person: PersonRow,
    records: List<DataRow>,
    documents: List<DocumentRow>,
    searchQuery: String,
    voiceResultIds: Set<Long>?,
    voiceListening: Boolean,
    voiceStatus: String,
    onSearchChange: (String) -> Unit,
    onVoiceSearch: () -> Unit,
    onBack: () -> Unit,
    onAddRecord: () -> Unit,
    onScanDocument: () -> Unit,
    onCopyRecord: (DataRow) -> Unit,
    onEditRecord: (DataRow) -> Unit,
    onDeleteRecord: (DataRow) -> Unit,
    onOpenDocument: (DocumentRow) -> Unit,
    onRescanDocument: (DocumentRow) -> Unit,
    onDeleteDocument: (DocumentRow) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = MsTheme.colors
    var activeTab by remember { mutableStateOf("records") } // "records" | "documents"
    var showAllRecords by remember { mutableStateOf(false) }

    val quickQueries = listOf("الرقم الوطني", "رقم الهاتف", "رقم الجواز", "العنوان", "تاريخ الميلاد")

    val visibleRecords = remember(records, searchQuery, voiceResultIds, showAllRecords) {
        when {
            searchQuery.isBlank() && showAllRecords -> records
            searchQuery.isBlank() -> emptyList()
            voiceResultIds != null -> records.filter { it.id in voiceResultIds }
            else -> records
                .filter { it.unreadable || ArabicSearch.matches(searchQuery, it.label, it.value) }
                .sortedByDescending { ArabicSearch.score(searchQuery, it.label, it.value) }
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header bar
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "رجوع",
                        tint = palette.ink
                    )
                }
                MsPersonAvatar(name = person.name, size = 40.dp)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = person.name,
                        style = MaterialTheme.typography.titleLarge,
                        color = palette.ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${records.size} بيان · ${documents.size} وثيقة",
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = palette.inkSecondary
                    )
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = palette.accentSoft,
                    modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onScanDocument)
                ) {
                    Box(Modifier.padding(10.dp)) {
                        Icon(Icons.Rounded.DocumentScanner, "مسح مستند", tint = palette.accent, modifier = Modifier.size(20.dp))
                    }
                }
                Spacer(Modifier.width(6.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = palette.ink,
                    modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onAddRecord)
                ) {
                    Box(Modifier.padding(10.dp)) {
                        Icon(
                            Icons.Rounded.Add,
                            "إضافة بيان",
                            tint = if (palette.isDark) Color(0xFF0D1117) else Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        // Segmented toggle: البيانات | الوثائق
        item {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = palette.surfaceMuted,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(Modifier.padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    SegmentTab(
                        label = "البيانات (${records.size})",
                        selected = activeTab == "records",
                        onClick = { activeTab = "records" },
                        modifier = Modifier.weight(1f)
                    )
                    SegmentTab(
                        label = "الوثائق (${documents.size})",
                        selected = activeTab == "documents",
                        onClick = { activeTab = "documents" },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        if (activeTab == "records") {
            // Smart search bar + voice trigger
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { onSearchChange(it) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        placeholder = { Text("اسأل: رقم التلفون، الباسبور، العنوان…", color = palette.inkTertiary) },
                        leadingIcon = { Icon(Icons.Rounded.Search, null, tint = palette.inkSecondary) },
                        trailingIcon = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { onSearchChange("") }) {
                                        Icon(Icons.Rounded.Close, "مسح", tint = palette.inkSecondary, modifier = Modifier.size(18.dp))
                                    }
                                }
                                IconButton(onClick = onVoiceSearch) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(if (voiceListening) palette.accent else palette.accentSoft),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Mic,
                                            contentDescription = "بحث صوتي",
                                            tint = if (voiceListening) Color.White else palette.accent,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        },
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = palette.surface,
                            unfocusedContainerColor = palette.surface,
                            focusedBorderColor = palette.accent,
                            unfocusedBorderColor = palette.hairline
                        )
                    )

                    AnimatedVisibility(visible = voiceListening || voiceStatus.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = palette.accentSoft,
                            border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.25f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                VoiceWaveform(
                                    isListening = voiceListening,
                                    description = voiceStatus.ifBlank { "جارٍ الاستماع" },
                                    barCount = 7,
                                    maxBarHeight = 20.dp
                                )
                                Text(
                                    text = voiceStatus.ifBlank { "جارٍ الاستماع…" },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.accent,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    // Quick field query pills + Show All toggle
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LazyRow(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(quickQueries) { q ->
                                val active = searchQuery == q
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (active) palette.ink else palette.surface,
                                    border = BorderStroke(1.dp, if (active) palette.ink else palette.hairline),
                                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable {
                                        onSearchChange(if (active) "" else q)
                                    }
                                ) {
                                    Text(
                                        text = q,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (active) (if (palette.isDark) Color(0xFF0D1117) else Color.White) else palette.inkSecondary,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.width(6.dp))
                        TextButton(
                            onClick = {
                                showAllRecords = !showAllRecords
                                if (searchQuery.isNotEmpty()) onSearchChange("")
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = if (showAllRecords) "إخفاء" else "عرض الكل",
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.accent
                            )
                        }
                    }
                }
            }

            // Records list
            item {
                if (searchQuery.isBlank() && !showAllRecords) {
                    MsSurfaceGroup {
                        MsEmptyState(
                            icon = Icons.Rounded.Lock,
                            title = "البيانات مخفية للخصوصية",
                            subtitle = "اكتب سؤالك أو استخدم الميكروفون، أو اضغط «عرض الكل» لاستعراض كافة الحقول.",
                            actionLabel = if (records.isEmpty()) "إضافة بيان" else "عرض الكل",
                            onAction = if (records.isEmpty()) onAddRecord else { { showAllRecords = true } }
                        )
                    }
                } else if (visibleRecords.isEmpty()) {
                    MsSurfaceGroup {
                        MsEmptyState(
                            icon = Icons.Rounded.Search,
                            title = if (records.isEmpty()) "لا توجد بيانات بعد" else "لم نعثر على إجابة",
                            subtitle = if (records.isEmpty()) "أضف بياناً يدوياً أو امسح مستنداً لاستخراج بياناته." else "جرّب صياغة أخرى أو تصفح كل البيانات.",
                            actionLabel = if (records.isEmpty()) "مسح مستند" else null,
                            onAction = if (records.isEmpty()) onScanDocument else null
                        )
                    }
                } else {
                    MsSurfaceGroup {
                        visibleRecords.forEachIndexed { index, row ->
                            RecordItemRow(
                                row = row,
                                onCopy = { onCopyRecord(row) },
                                onEdit = { onEditRecord(row) },
                                onDelete = { onDeleteRecord(row) }
                            )
                            if (index < visibleRecords.lastIndex) MsInsetDivider(startInset = 16.dp)
                        }
                    }
                }
            }
        } else {
            // Person's documents tab
            item {
                if (documents.isEmpty()) {
                    MsSurfaceGroup {
                        MsEmptyState(
                            icon = Icons.Rounded.Description,
                            title = "لا توجد وثائق مرفقة",
                            subtitle = "امسح جوازاً أو شهادة أو اختر ملف PDF لحفظه مشفّراً داخل هذا الملف.",
                            actionLabel = "مسح مستند",
                            onAction = onScanDocument
                        )
                    }
                } else {
                    MsSurfaceGroup {
                        documents.forEachIndexed { index, doc ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenDocument(doc) }
                                    .padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(palette.surfaceMuted),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(doc.category.icon(), null, tint = palette.ink, modifier = Modifier.size(20.dp))
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(
                                        text = doc.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = palette.ink,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        MsBadge(
                                            text = doc.category.shortAr,
                                            color = palette.accent,
                                            backgroundColor = palette.accentSoft
                                        )
                                        if (doc.sizeBytes > 0) {
                                            Text(
                                                text = formatBytes(doc.sizeBytes),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = palette.inkSecondary
                                            )
                                        }
                                        val date = formatDateShort(doc.createdAt)
                                        if (date.isNotBlank()) {
                                            Text(
                                                text = date,
                                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                                color = palette.inkTertiary
                                            )
                                        }
                                    }
                                }
                                IconButton(onClick = { onRescanDocument(doc) }) {
                                    Icon(Icons.Rounded.DocumentScanner, "استخراج البيانات", tint = palette.accent, modifier = Modifier.size(19.dp))
                                }
                                IconButton(onClick = { onOpenDocument(doc) }) {
                                    Icon(Icons.Rounded.FolderOpen, "فتح", tint = palette.inkSecondary, modifier = Modifier.size(19.dp))
                                }
                                IconButton(onClick = { onDeleteDocument(doc) }) {
                                    Icon(Icons.Rounded.DeleteOutline, "حذف", tint = palette.danger, modifier = Modifier.size(19.dp))
                                }
                            }
                            if (index < documents.lastIndex) MsInsetDivider(startInset = 66.dp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SegmentTab(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = MsTheme.colors
    Surface(
        modifier = modifier.clip(RoundedCornerShape(10.dp)).clickable(onClick = onClick),
        shape = RoundedCornerShape(10.dp),
        color = if (selected) palette.surface else Color.Transparent,
        border = if (selected) BorderStroke(0.8.dp, palette.hairline) else null
    ) {
        Box(
            modifier = Modifier.padding(vertical = 9.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) palette.ink else palette.inkSecondary,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun RecordItemRow(
    row: DataRow,
    onCopy: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val palette = MsTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 6.dp, top = 12.dp, bottom = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = row.label,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (row.unreadable) palette.danger else palette.inkSecondary
                    )
                    if (row.needsReview && !row.unreadable) {
                        MsBadge(
                            text = "للمراجعة",
                            color = palette.warning,
                            backgroundColor = palette.warningSoft,
                            icon = Icons.Rounded.WarningAmber
                        )
                    }
                }
                MsValueText(
                    text = row.value,
                    color = if (row.unreadable) palette.danger else palette.ink,
                    maxLines = 4,
                    bold = true
                )
                if (!row.sourceDocumentName.isNullOrBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(top = 2.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Description,
                            null,
                            tint = palette.inkTertiary,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = "المصدر: ${row.sourceDocumentName}",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.inkTertiary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            if (!row.unreadable) {
                IconButton(onClick = onCopy) {
                    Icon(Icons.Rounded.ContentCopy, "نسخ", tint = palette.accent, modifier = Modifier.size(19.dp))
                }
                IconButton(onClick = onEdit) {
                    Icon(Icons.Rounded.Edit, "تعديل", tint = palette.inkSecondary, modifier = Modifier.size(19.dp))
                }
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Rounded.DeleteOutline, "حذف", tint = palette.inkTertiary, modifier = Modifier.size(19.dp))
            }
        }
    }
}
