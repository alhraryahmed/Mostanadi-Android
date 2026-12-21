package ly.mostanadi.app.data.model

import android.net.Uri

enum class DocumentCategory(val storageKey: String, val titleAr: String, val shortAr: String) {
    PASSPORT("passport", "جوازات السفر", "جواز"),
    IDENTITY("identity", "الهوية الوطنية", "هوية"),
    BIRTH_CERT("birth_cert", "شهادات الميلاد", "ميلاد"),
    CERTIFICATE("certificate", "شهادات ومؤهلات", "شهادة"),
    LICENSE("license", "رخص وتصاريح", "رخصة"),
    CONTRACT("contract", "عقود ومستندات رسمية", "عقد"),
    FINANCIAL("financial", "فواتير ومالية", "مالي"),
    GENERAL("general", "مستندات عامة", "عام");

    companion object {
        fun fromKey(key: String?): DocumentCategory =
            entries.firstOrNull { it.storageKey.equals(key, ignoreCase = true) } ?: GENERAL
    }
}

enum class ThemeMode(val key: String, val titleAr: String) {
    SYSTEM("system", "حسب النظام"),
    LIGHT("light", "فاتح"),
    DARK("dark", "داكن");

    companion object {
        fun fromKey(key: String?): ThemeMode =
            entries.firstOrNull { it.key == key } ?: SYSTEM
    }
}

enum class AutoLockTimeout(val key: String, val titleAr: String, val millis: Long) {
    IMMEDIATE("immediate", "فوراً", 0L),
    THIRTY_SEC("30s", "30 ثانية", 30_000L),
    ONE_MIN("1m", "دقيقة", 60_000L),
    FIVE_MIN("5m", "5 دقائق", 300_000L);

    companion object {
        fun fromKey(key: String?): AutoLockTimeout =
            entries.firstOrNull { it.key == key } ?: IMMEDIATE
    }
}

data class PersonRow(
    val id: Long,
    val name: String,
    val recordCount: Int = 0,
    val documentCount: Int = 0,
    val updatedAt: Long = 0L,
    val unreadable: Boolean = false
)

data class DataRow(
    val id: Long,
    val personId: Long,
    val label: String,
    val value: String,
    val sourceDocumentId: Long? = null,
    val sourceDocumentName: String? = null,
    val needsReview: Boolean = false,
    val createdAt: Long = 0L,
    val unreadable: Boolean = false
)

data class DocumentRow(
    val id: Long,
    val personId: Long,
    val personName: String,
    val title: String,
    val mimeType: String,
    val category: DocumentCategory,
    val storagePath: String? = null,
    val legacyUri: Uri? = null,
    val sha256: String? = null,
    val sizeBytes: Long = 0L,
    val createdAt: Long = 0L,
    val linkedFieldCount: Int = 0,
    val unreadable: Boolean = false
) {
    val isEncryptedLocal: Boolean get() = !storagePath.isNullOrBlank()
    val isPdf: Boolean get() = mimeType.contains("pdf", ignoreCase = true) || title.lowercase().endsWith(".pdf")
}

data class ExtractedField(
    val id: String = java.util.UUID.randomUUID().toString(),
    val label: String,
    val value: String,
    val verified: Boolean = false,
    val needsReview: Boolean = false,
    val duplicate: Boolean = false,
    val selected: Boolean = true
)

data class ScanProgress(
    val message: String,
    val currentPage: Int = 0,
    val totalPages: Int = 0
)

data class ExtractionResult(
    val personId: Long,
    val documentId: Long,
    val fileName: String,
    val category: DocumentCategory,
    val fields: List<ExtractedField>,
    val rawText: String,
    val warning: String? = null
)

data class VaultSummary(
    val peopleCount: Int = 0,
    val fieldCount: Int = 0,
    val documentCount: Int = 0,
    val totalStorageBytes: Long = 0L,
    val categoryCounts: Map<DocumentCategory, Int> = emptyMap()
)

data class PendingDeleteRecord(
    val row: DataRow
)
