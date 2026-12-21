package ly.mostanadi.app.ui.screens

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import ly.mostanadi.app.data.model.DocumentCategory
import ly.mostanadi.app.data.model.DocumentRow
import ly.mostanadi.app.data.model.PersonRow
import ly.mostanadi.app.ui.components.MsBadge
import ly.mostanadi.app.ui.components.MsEmptyState
import ly.mostanadi.app.ui.components.MsInsetDivider
import ly.mostanadi.app.ui.components.MsSurfaceGroup
import ly.mostanadi.app.ui.components.formatBytes
import ly.mostanadi.app.ui.components.formatDateShort
import ly.mostanadi.app.ui.components.icon
import ly.mostanadi.app.ui.theme.MsTheme

@Composable
fun DocumentsScreen(
    documents: List<DocumentRow>,
    people: List<PersonRow>,
    selectedCategory: DocumentCategory?,
    onSelectCategory: (DocumentCategory?) -> Unit,
    onQuickScan: () -> Unit,
    onOpenDocument: (DocumentRow) -> Unit,
    onRescanDocument: (DocumentRow) -> Unit,
    onRenameDocument: (DocumentRow, String) -> Unit,
    onRecategorizeDocument: (DocumentRow, DocumentCategory) -> Unit,
    onMoveDocument: (DocumentRow, Long) -> Unit,
    onDeleteDocument: (DocumentRow) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = MsTheme.colors
    var query by remember { mutableStateOf("") }
    var sortByName by remember { mutableStateOf(false) }
    var renamingDoc by remember { mutableStateOf<DocumentRow?>(null) }
    var renameText by remember { mutableStateOf("") }
    var categoryDoc by remember { mutableStateOf<DocumentRow?>(null) }
    var moveDoc by remember { mutableStateOf<DocumentRow?>(null) }
    var deleteDoc by remember { mutableStateOf<DocumentRow?>(null) }

    val counts = remember(documents) {
        documents.groupingBy { it.category }.eachCount()
    }

    val filtered = remember(documents, selectedCategory, query, sortByName) {
        val base = documents.filter { doc ->
            val matchesCat = selectedCategory == null || doc.category == selectedCategory
            val matchesQuery = query.isBlank() ||
                ArabicSearch.normalize(doc.title).contains(ArabicSearch.normalize(query)) ||
                ArabicSearch.normalize(doc.personName).contains(ArabicSearch.normalize(query)) ||
                ArabicSearch.normalize(doc.category.titleAr).contains(ArabicSearch.normalize(query))
            matchesCat && matchesQuery
        }
        if (sortByName) base.sortedBy { it.title } else base.sortedByDescending { it.createdAt }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header
        item {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "الوثائق",
                        style = MaterialTheme.typography.headlineMedium,
                        color = palette.ink,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${documents.size} وثيقة منظمة ومشفّرة",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.inkSecondary
                    )
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = palette.surface,
                    border = BorderStroke(1.dp, palette.hairline),
                    modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable { sortByName = !sortByName }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Rounded.SwapVert, null, tint = palette.inkSecondary, modifier = Modifier.size(16.dp))
                        Text(
                            text = if (sortByName) "الاسم" else "الأحدث",
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.inkSecondary
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = palette.ink,
                    modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onQuickScan)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            Icons.Rounded.DocumentScanner,
                            null,
                            tint = if (palette.isDark) Color(0xFF0D1117) else Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "مسح",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (palette.isDark) Color(0xFF0D1117) else Color.White
                        )
                    }
                }
            }
        }

        // Search
        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                placeholder = { Text("ابحث بالوثيقة أو الشخص أو التصنيف", color = palette.inkTertiary) },
                leadingIcon = { Icon(Icons.Rounded.Search, null, tint = palette.inkSecondary) },
                trailingIcon = if (query.isNotEmpty()) {
                    {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Rounded.Close, "مسح", tint = palette.inkSecondary, modifier = Modifier.size(18.dp))
                        }
                    }
                } else null,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = palette.surface,
                    unfocusedContainerColor = palette.surfaceMuted,
                    focusedBorderColor = palette.accent,
                    unfocusedBorderColor = Color.Transparent
                )
            )
        }

        // Category folder filter strip
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    CategoryChip(
                        label = "الكل (${documents.size})",
                        selected = selectedCategory == null,
                        onClick = { onSelectCategory(null) }
                    )
                }
                items(DocumentCategory.entries, key = { it.storageKey }) { cat ->
                    val count = counts[cat] ?: 0
                    if (count > 0 || selectedCategory == cat) {
                        CategoryChip(
                            label = "${cat.shortAr} ($count)",
                            selected = selectedCategory == cat,
                            onClick = { onSelectCategory(if (selectedCategory == cat) null else cat) }
                        )
                    }
                }
            }
        }

        // Grouped documents list
        item {
            if (filtered.isEmpty()) {
                MsSurfaceGroup {
                    MsEmptyState(
                        icon = Icons.Rounded.FolderOpen,
                        title = if (documents.isEmpty()) "لا توجد وثائق محفوظة" else "لا توجد وثائق مطابقة",
                        subtitle = if (documents.isEmpty()) "امسح مستنداً بالكاميرا أو اختر صورة/PDF لتصنيفه وحفظه مشفّراً." else "جرّب مجلداً آخر أو امسح كلمة البحث.",
                        actionLabel = if (documents.isEmpty()) "مسح مستند" else null,
                        onAction = if (documents.isEmpty()) onQuickScan else null
                    )
                }
            } else {
                MsSurfaceGroup {
                    filtered.forEachIndexed { index, doc ->
                        DocumentListRow(
                            doc = doc,
                            canMove = people.size > 1,
                            onOpen = { onOpenDocument(doc) },
                            onRescan = { onRescanDocument(doc) },
                            onRename = { renameText = doc.title; renamingDoc = doc },
                            onChangeCategory = { categoryDoc = doc },
                            onMove = { moveDoc = doc },
                            onDelete = { deleteDoc = doc }
                        )
                        if (index < filtered.lastIndex) MsInsetDivider(startInset = 68.dp)
                    }
                }
            }
        }
    }

    // Rename dialog
    renamingDoc?.let { target ->
        AlertDialog(
            onDismissRequest = { renamingDoc = null },
            title = { Text("إعادة تسمية الوثيقة") },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    singleLine = true,
                    label = { Text("اسم الوثيقة") },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (renameText.isNotBlank()) {
                        onRenameDocument(target, renameText.trim())
                        renamingDoc = null
                    }
                }) { Text("حفظ", color = palette.accent, fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = { TextButton(onClick = { renamingDoc = null }) { Text("إلغاء", color = palette.inkSecondary) } },
            containerColor = palette.surface,
            shape = RoundedCornerShape(22.dp)
        )
    }

    // Category picker dialog
    categoryDoc?.let { target ->
        AlertDialog(
            onDismissRequest = { categoryDoc = null },
            title = { Text("تغيير تصنيف الوثيقة") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    DocumentCategory.entries.forEach { cat ->
                        val selected = target.category == cat
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) palette.accentSoft else Color.Transparent,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    onRecategorizeDocument(target, cat)
                                    categoryDoc = null
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(cat.icon(), null, tint = if (selected) palette.accent else palette.inkSecondary, modifier = Modifier.size(18.dp))
                                Text(
                                    text = cat.titleAr,
                                    color = if (selected) palette.accent else palette.ink,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { categoryDoc = null }) { Text("إغلاق", color = palette.inkSecondary) } },
            containerColor = palette.surface,
            shape = RoundedCornerShape(22.dp)
        )
    }

    // Move document to another person
    moveDoc?.let { target ->
        AlertDialog(
            onDismissRequest = { moveDoc = null },
            title = { Text("نقل الوثيقة إلى شخص آخر") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    people.filter { it.id != target.personId && !it.unreadable }.forEach { person ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color.Transparent,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    onMoveDocument(target, person.id)
                                    moveDoc = null
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(person.name, style = MaterialTheme.typography.bodyLarge, color = palette.ink)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { moveDoc = null }) { Text("إلغاء", color = palette.inkSecondary) } },
            containerColor = palette.surface,
            shape = RoundedCornerShape(22.dp)
        )
    }

    // Delete confirmation
    deleteDoc?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteDoc = null },
            title = { Text("حذف الوثيقة؟") },
            text = {
                Text(
                    if (target.isEncryptedLocal)
                        "ستُحذف النسخة المشفّرة لـ «${target.title}» من خزنة مُستندي. لن تُحذف البيانات المستخرجة التي حفظتها مسبقاً."
                    else
                        "سيُحذف مرجع الوثيقة من التطبيق دون حذف النسخة الأصلية من جهازك."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteDocument(target)
                    deleteDoc = null
                }) { Text("حذف", color = palette.danger, fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = { TextButton(onClick = { deleteDoc = null }) { Text("إلغاء", color = palette.inkSecondary) } },
            containerColor = palette.surface,
            shape = RoundedCornerShape(22.dp)
        )
    }
}

@Composable
private fun CategoryChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val palette = MsTheme.colors
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) palette.ink else palette.surface,
        border = BorderStroke(1.dp, if (selected) palette.ink else palette.hairline),
        modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
            color = if (selected) (if (palette.isDark) Color(0xFF0D1117) else Color.White) else palette.inkSecondary,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
        )
    }
}

@Composable
private fun DocumentListRow(
    doc: DocumentRow,
    canMove: Boolean,
    onOpen: () -> Unit,
    onRescan: () -> Unit,
    onRename: () -> Unit,
    onChangeCategory: () -> Unit,
    onMove: () -> Unit,
    onDelete: () -> Unit
) {
    val palette = MsTheme.colors
    var menuOpen by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
            .padding(start = 14.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(13.dp))
                .background(palette.surfaceMuted),
            contentAlignment = Alignment.Center
        ) {
            Icon(doc.category.icon(), null, tint = palette.ink, modifier = Modifier.size(21.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = doc.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (doc.unreadable) palette.danger else palette.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (doc.isEncryptedLocal) {
                    Icon(Icons.Rounded.Lock, "مشفّر محلياً", tint = palette.success, modifier = Modifier.size(12.dp))
                }
            }
            Text(
                text = buildString {
                    append(doc.personName)
                    if (doc.isPdf) append(" · PDF")
                    if (doc.sizeBytes > 0) append(" · ${formatBytes(doc.sizeBytes)}")
                    val d = formatDateShort(doc.createdAt)
                    if (d.isNotBlank()) append(" · $d")
                },
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                color = palette.inkSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 2.dp)) {
                MsBadge(text = doc.category.shortAr, color = palette.accent, backgroundColor = palette.accentSoft)
                if (doc.linkedFieldCount > 0) {
                    MsBadge(text = "${doc.linkedFieldCount} بيانات", color = palette.success, backgroundColor = palette.successSoft)
                }
            }
        }
        Box {
            IconButton(onClick = { menuOpen = true }) {
                Icon(Icons.Rounded.MoreVert, "خيارات الوثيقة", tint = palette.inkSecondary, modifier = Modifier.size(20.dp))
            }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }, containerColor = palette.surface) {
                DropdownMenuItem(
                    text = { Text("فتح الوثيقة") },
                    leadingIcon = { Icon(Icons.Rounded.FolderOpen, null, modifier = Modifier.size(18.dp)) },
                    onClick = { menuOpen = false; onOpen() }
                )
                DropdownMenuItem(
                    text = { Text("إعادة قراءة واستخراج البيانات") },
                    leadingIcon = { Icon(Icons.Rounded.DocumentScanner, null, tint = palette.accent, modifier = Modifier.size(18.dp)) },
                    onClick = { menuOpen = false; onRescan() }
                )
                DropdownMenuItem(
                    text = { Text("تغيير التصنيف") },
                    leadingIcon = { Icon(Icons.Rounded.Category, null, modifier = Modifier.size(18.dp)) },
                    onClick = { menuOpen = false; onChangeCategory() }
                )
                DropdownMenuItem(
                    text = { Text("إعادة التسمية") },
                    leadingIcon = { Icon(Icons.Rounded.Edit, null, modifier = Modifier.size(18.dp)) },
                    onClick = { menuOpen = false; onRename() }
                )
                if (canMove) {
                    DropdownMenuItem(
                        text = { Text("نقل إلى شخص آخر") },
                        leadingIcon = { Icon(Icons.Rounded.DriveFileMove, null, modifier = Modifier.size(18.dp)) },
                        onClick = { menuOpen = false; onMove() }
                    )
                }
                DropdownMenuItem(
                    text = { Text("حذف الوثيقة", color = palette.danger) },
                    leadingIcon = { Icon(Icons.Rounded.DeleteOutline, null, tint = palette.danger, modifier = Modifier.size(18.dp)) },
                    onClick = { menuOpen = false; onDelete() }
                )
            }
        }
    }
}
