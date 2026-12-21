package ly.mostanadi.app.ui.screens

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PeopleOutline
import androidx.compose.material.icons.rounded.Search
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
import ly.mostanadi.app.data.model.PersonRow
import ly.mostanadi.app.ui.components.MsEmptyState
import ly.mostanadi.app.ui.components.MsInsetDivider
import ly.mostanadi.app.ui.components.MsPersonAvatar
import ly.mostanadi.app.ui.components.MsSurfaceGroup
import ly.mostanadi.app.ui.theme.MsTheme

@Composable
fun PeopleScreen(
    people: List<PersonRow>,
    onOpenPerson: (PersonRow) -> Unit,
    onAddPerson: () -> Unit,
    onEditPerson: (PersonRow) -> Unit,
    onDeletePerson: (PersonRow) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = MsTheme.colors
    var query by remember { mutableStateOf("") }
    var pendingDelete by remember { mutableStateOf<PersonRow?>(null) }

    val filtered = remember(people, query) {
        if (query.isBlank()) people
        else {
            val nq = ArabicSearch.normalize(query)
            people.filter { ArabicSearch.normalize(it.name).contains(nq) }
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "الأشخاص",
                        style = MaterialTheme.typography.headlineMedium,
                        color = palette.ink,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${people.size} ملف مستقل ومعزول",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.inkSecondary
                    )
                }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = palette.ink,
                    modifier = Modifier.clip(RoundedCornerShape(14.dp)).clickable(onClick = onAddPerson)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            tint = if (palette.isDark) Color(0xFF0D1117) else Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "إضافة",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (palette.isDark) Color(0xFF0D1117) else Color.White
                        )
                    }
                }
            }
        }

        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                placeholder = { Text("ابحث بالاسم", color = palette.inkTertiary) },
                leadingIcon = { Icon(Icons.Rounded.Search, null, tint = palette.inkSecondary) },
                trailingIcon = if (query.isNotEmpty()) {
                    {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Rounded.Close, "مسح البحث", tint = palette.inkSecondary, modifier = Modifier.size(18.dp))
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

        item {
            if (filtered.isEmpty()) {
                MsSurfaceGroup {
                    MsEmptyState(
                        icon = Icons.Rounded.PeopleOutline,
                        title = if (people.isEmpty()) "لا توجد ملفات أشخاص" else "لم يُعثر على نتائج",
                        subtitle = if (people.isEmpty()) "أضف أول شخص لحفظ بياناته ووثائقه بشكل منفصل ومشفّر." else "جرّب اسماً آخر أو امسح كلمة البحث.",
                        actionLabel = if (people.isEmpty()) "إضافة شخص" else null,
                        onAction = if (people.isEmpty()) onAddPerson else null
                    )
                }
            } else {
                MsSurfaceGroup {
                    filtered.forEachIndexed { index, person ->
                        PersonRowItem(
                            person = person,
                            onOpen = { onOpenPerson(person) },
                            onEdit = { onEditPerson(person) },
                            onDelete = { pendingDelete = person }
                        )
                        if (index < filtered.lastIndex) MsInsetDivider(startInset = 70.dp)
                    }
                }
            }
        }
    }

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("حذف ملف ${target.name}؟") },
            text = {
                Text("سيُحذف هذا الشخص وجميع بياناته ووثائقه المشفّرة نهائياً من الجهاز. لا يمكن التراجع عن ذلك.")
            },
            confirmButton = {
                TextButton(onClick = {
                    onDeletePerson(target)
                    pendingDelete = null
                }) {
                    Text("حذف نهائي", color = palette.danger, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text("إلغاء", color = palette.inkSecondary)
                }
            },
            containerColor = palette.surface,
            shape = RoundedCornerShape(22.dp)
        )
    }
}

@Composable
private fun PersonRowItem(
    person: PersonRow,
    onOpen: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val palette = MsTheme.colors
    var menuOpen by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
            .padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        MsPersonAvatar(name = person.name, size = 44.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = person.name,
                style = MaterialTheme.typography.titleMedium,
                color = if (person.unreadable) palette.danger else palette.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = if (person.unreadable) {
                    "تعذر فك تشفير الاسم"
                } else {
                    "${person.recordCount} بيان · ${person.documentCount} وثيقة"
                },
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                color = if (person.unreadable) palette.danger else palette.inkSecondary
            )
        }
        Box {
            IconButton(onClick = { menuOpen = true }) {
                Icon(Icons.Rounded.MoreVert, "خيارات", tint = palette.inkSecondary, modifier = Modifier.size(20.dp))
            }
            DropdownMenu(
                expanded = menuOpen,
                onDismissRequest = { menuOpen = false },
                containerColor = palette.surface
            ) {
                if (!person.unreadable) {
                    DropdownMenuItem(
                        text = { Text("تعديل الاسم") },
                        leadingIcon = { Icon(Icons.Rounded.Edit, null, modifier = Modifier.size(18.dp)) },
                        onClick = { menuOpen = false; onEdit() }
                    )
                }
                DropdownMenuItem(
                    text = { Text("حذف الملف", color = palette.danger) },
                    leadingIcon = { Icon(Icons.Rounded.DeleteOutline, null, tint = palette.danger, modifier = Modifier.size(18.dp)) },
                    onClick = { menuOpen = false; onDelete() }
                )
            }
        }
    }
}
