package ly.mostanadi.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ly.mostanadi.app.R
import ly.mostanadi.app.data.model.DocumentCategory
import ly.mostanadi.app.data.model.DocumentRow
import ly.mostanadi.app.data.model.PersonRow
import ly.mostanadi.app.data.model.VaultSummary
import ly.mostanadi.app.ui.components.MsBadge
import ly.mostanadi.app.ui.components.MsEmptyState
import ly.mostanadi.app.ui.components.MsInsetDivider
import ly.mostanadi.app.ui.components.MsPersonAvatar
import ly.mostanadi.app.ui.components.MsSectionHeader
import ly.mostanadi.app.ui.components.MsSurfaceGroup
import ly.mostanadi.app.ui.components.formatDateShort
import ly.mostanadi.app.ui.components.icon
import ly.mostanadi.app.ui.theme.MsTheme

@Composable
fun HomeScreen(
    summary: VaultSummary,
    recentPeople: List<PersonRow>,
    recentDocuments: List<DocumentRow>,
    biometricEnabled: Boolean,
    onQuickScan: () -> Unit,
    onAddPerson: () -> Unit,
    onQuickSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenPeople: () -> Unit,
    onOpenPerson: (PersonRow) -> Unit,
    onOpenDocuments: (DocumentCategory?) -> Unit,
    onOpenDocumentFile: (DocumentRow) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = MsTheme.colors

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        // Minimal editorial header
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_mostanadi),
                    contentDescription = "شعار مُستندي",
                    modifier = Modifier.size(34.dp)
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "مُستندي",
                        style = MaterialTheme.typography.headlineSmall,
                        color = palette.ink,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (biometricEnabled) "خزنة محمية بالبصمة" else "خزنة محلية مشفّرة",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.inkSecondary
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = palette.surface,
                    border = BorderStroke(1.dp, palette.hairline),
                    modifier = Modifier.size(40.dp).clip(CircleShape).clickable(onClick = onQuickSearch)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = "بحث سريع",
                            tint = palette.ink,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                Surface(
                    shape = CircleShape,
                    color = palette.surface,
                    border = BorderStroke(1.dp, palette.hairline),
                    modifier = Modifier.size(40.dp).clip(CircleShape).clickable(onClick = onOpenSettings)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "الإعدادات",
                            tint = palette.ink,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        // Tactile Archival Folio Pass (single dark anchor — restrained gold line)
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = palette.folioSurface,
                border = BorderStroke(1.dp, palette.folioBorder)
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .height(3.dp)
                                .width(28.dp)
                                .clip(CircleShape)
                                .background(palette.accentOnDark)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "ملخص الخزنة",
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.folioMuted,
                            modifier = Modifier.weight(1f)
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color.White.copy(alpha = 0.08f))
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = palette.accentOnDark,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = "دون إنترنت",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.folioInk
                            )
                        }
                    }

                    Spacer(Modifier.height(18.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        FolioStat("الأشخاص", summary.peopleCount, Modifier.weight(1f))
                        Box(
                            Modifier
                                .width(1.dp)
                                .height(36.dp)
                                .align(Alignment.CenterVertically)
                                .background(Color.White.copy(alpha = 0.12f))
                        )
                        FolioStat("الوثائق", summary.documentCount, Modifier.weight(1f))
                        Box(
                            Modifier
                                .width(1.dp)
                                .height(36.dp)
                                .align(Alignment.CenterVertically)
                                .background(Color.White.copy(alpha = 0.12f))
                        )
                        FolioStat("البيانات", summary.fieldCount, Modifier.weight(1f))
                    }
                }
            }
        }

        // Direct action strip
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).clickable(onClick = onQuickScan),
                    shape = RoundedCornerShape(18.dp),
                    color = palette.accentSoft,
                    border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.25f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DocumentScanner,
                            contentDescription = null,
                            tint = palette.accent,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "مسح مستند",
                            style = MaterialTheme.typography.labelLarge,
                            color = palette.accent,
                            maxLines = 1
                        )
                    }
                }
                Surface(
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).clickable(onClick = onAddPerson),
                    shape = RoundedCornerShape(18.dp),
                    color = palette.surface,
                    border = BorderStroke(1.dp, palette.hairline)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PersonAdd,
                            contentDescription = null,
                            tint = palette.ink,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "شخص جديد",
                            style = MaterialTheme.typography.labelLarge,
                            color = palette.ink,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        // Quick people shelf
        if (recentPeople.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    MsSectionHeader(
                        title = "الأشخاص",
                        actionLabel = "الكل",
                        onAction = onOpenPeople
                    )
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(recentPeople, key = { "shelf-${it.id}" }) { person ->
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = palette.surface,
                                border = BorderStroke(1.dp, palette.hairline),
                                modifier = Modifier
                                    .width(104.dp)
                                    .clip(RoundedCornerShape(18.dp))
                                    .clickable { onOpenPerson(person) }
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    MsPersonAvatar(name = person.name, size = 44.dp)
                                    Text(
                                        text = person.name,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = palette.ink,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Quick folders strip
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                MsSectionHeader(
                    title = "المجلدات",
                    actionLabel = "استعراض",
                    onAction = { onOpenDocuments(null) }
                )
                val folders = listOf(
                    DocumentCategory.PASSPORT,
                    DocumentCategory.IDENTITY,
                    DocumentCategory.BIRTH_CERT,
                    DocumentCategory.CERTIFICATE,
                    DocumentCategory.CONTRACT,
                    DocumentCategory.FINANCIAL
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(folders, key = { it.storageKey }) { cat ->
                        val count = summary.categoryCounts[cat] ?: 0
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = palette.surface,
                            border = BorderStroke(1.dp, palette.hairline),
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { onOpenDocuments(cat) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = cat.icon(),
                                    contentDescription = null,
                                    tint = palette.accent,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = cat.shortAr,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = palette.ink
                                )
                                if (count > 0) {
                                    Text(
                                        text = count.toString(),
                                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                        color = palette.inkSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Recent documents grouped list
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                MsSectionHeader(
                    title = "أحدث الوثائق",
                    actionLabel = if (recentDocuments.isNotEmpty()) "الكل" else null,
                    onAction = { onOpenDocuments(null) }
                )
                if (recentDocuments.isEmpty()) {
                    MsSurfaceGroup {
                        MsEmptyState(
                            icon = Icons.Rounded.DocumentScanner,
                            title = "خزنتك جاهزة",
                            subtitle = "ابدأ بإضافة شخص ثم امسح جواز سفر أو مستند لاستخراج بياناته تلقائياً.",
                            actionLabel = if (recentPeople.isEmpty()) "إضافة شخص" else "مسح مستند",
                            onAction = if (recentPeople.isEmpty()) onAddPerson else onQuickScan
                        )
                    }
                } else {
                    MsSurfaceGroup {
                        recentDocuments.forEachIndexed { index, doc ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenDocumentFile(doc) }
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(palette.surfaceMuted),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = doc.category.icon(),
                                        contentDescription = null,
                                        tint = palette.ink,
                                        modifier = Modifier.size(20.dp)
                                    )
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
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = doc.personName,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = palette.inkSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (doc.linkedFieldCount > 0) {
                                            MsBadge(
                                                text = "${doc.linkedFieldCount} بيانات",
                                                color = palette.success,
                                                backgroundColor = palette.successSoft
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
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                                    contentDescription = null,
                                    tint = palette.inkTertiary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            if (index < recentDocuments.lastIndex) MsInsetDivider(startInset = 66.dp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FolioStat(label: String, value: Int, modifier: Modifier = Modifier) {
    val palette = MsTheme.colors
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = value.toString(),
            style = MaterialTheme.typography.headlineMedium.copy(fontFeatureSettings = "tnum"),
            color = palette.folioInk,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = palette.folioMuted
        )
    }
}
