package ly.mostanadi.app.data.db

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.net.Uri
import ly.mostanadi.app.core.crypto.VaultCipher
import ly.mostanadi.app.core.search.ArabicSearch
import ly.mostanadi.app.data.files.DocumentVaultManager
import ly.mostanadi.app.data.model.DataRow
import ly.mostanadi.app.data.model.DocumentCategory
import ly.mostanadi.app.data.model.DocumentRow
import ly.mostanadi.app.data.model.PersonRow
import ly.mostanadi.app.data.model.VaultSummary

/**
 * Encrypted local SQLite vault (schema v2).
 *
 * - All personal text values are encrypted with Android Keystore AES-256-GCM.
 * - New writes bind AAD context to prevent cross-row ciphertext swapping while staying
 *   100% compatible with legacy v1 rows.
 * - Schema v2 separates categorized document metadata from structured personal fields
 *   and tracks source document lineage for extracted fields.
 */
class SecureStore(context: Context) :
    SQLiteOpenHelper(context.applicationContext, DATABASE_NAME, null, DATABASE_VERSION) {

    private val appContext = context.applicationContext

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        VaultCipher.ensureKey()
        db.execSQL(
            """
            CREATE TABLE people(
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL,
                updated_at INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE documents(
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                person_id INTEGER NOT NULL,
                title TEXT NOT NULL,
                mime_type TEXT NOT NULL,
                category TEXT NOT NULL,
                storage_path TEXT,
                legacy_uri TEXT,
                sha256 TEXT,
                size_bytes INTEGER NOT NULL DEFAULT 0,
                created_at INTEGER NOT NULL DEFAULT 0,
                FOREIGN KEY(person_id) REFERENCES people(id) ON DELETE CASCADE
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE records(
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                person_id INTEGER NOT NULL,
                label TEXT NOT NULL,
                value TEXT NOT NULL,
                source_doc_id INTEGER,
                needs_review INTEGER NOT NULL DEFAULT 0,
                created_at INTEGER NOT NULL DEFAULT 0,
                FOREIGN KEY(person_id) REFERENCES people(id) ON DELETE CASCADE,
                FOREIGN KEY(source_doc_id) REFERENCES documents(id) ON DELETE SET NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_records_person ON records(person_id)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_documents_person ON documents(person_id)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_documents_category ON documents(category)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            upgradeV1ToV2(db)
        }
    }

    private fun upgradeV1ToV2(db: SQLiteDatabase) {
        db.beginTransaction()
        try {
            if (!hasColumn(db, "people", "updated_at")) {
                db.execSQL("ALTER TABLE people ADD COLUMN updated_at INTEGER NOT NULL DEFAULT 0")
            }
            if (!hasColumn(db, "records", "source_doc_id")) {
                db.execSQL("ALTER TABLE records ADD COLUMN source_doc_id INTEGER")
            }
            if (!hasColumn(db, "records", "needs_review")) {
                db.execSQL("ALTER TABLE records ADD COLUMN needs_review INTEGER NOT NULL DEFAULT 0")
            }
            if (!hasColumn(db, "records", "created_at")) {
                db.execSQL("ALTER TABLE records ADD COLUMN created_at INTEGER NOT NULL DEFAULT 0")
            }
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS documents(
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    person_id INTEGER NOT NULL,
                    title TEXT NOT NULL,
                    mime_type TEXT NOT NULL,
                    category TEXT NOT NULL,
                    storage_path TEXT,
                    legacy_uri TEXT,
                    sha256 TEXT,
                    size_bytes INTEGER NOT NULL DEFAULT 0,
                    created_at INTEGER NOT NULL DEFAULT 0,
                    FOREIGN KEY(person_id) REFERENCES people(id) ON DELETE CASCADE
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_records_person ON records(person_id)")
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_documents_person ON documents(person_id)")
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_documents_category ON documents(category)")

            // Losslessly migrate legacy "مرفق:" rows into the dedicated documents table.
            val legacyIdsToDelete = mutableListOf<Long>()
            val now = System.currentTimeMillis()
            db.rawQuery("SELECT id, person_id, label, value FROM records", null).use { c ->
                while (c.moveToNext()) {
                    val rowId = c.getLong(0)
                    val personId = c.getLong(1)
                    val label = runCatching { VaultCipher.open(c.getString(2)) }.getOrNull().orEmpty()
                    if (label.startsWith(LEGACY_ATTACHMENT_PREFIX)) {
                        val rawUri = runCatching { VaultCipher.open(c.getString(3)) }.getOrNull()
                        if (!rawUri.isNullOrBlank()) {
                            val title = label.removePrefix(LEGACY_ATTACHMENT_PREFIX).trim().ifBlank { "مستند" }
                            val mime = if (title.lowercase().endsWith(".pdf")) "application/pdf" else "image/*"
                            val values = ContentValues().apply {
                                put("person_id", personId)
                                put("title", VaultCipher.seal(title, aad = aadDocTitle(personId)))
                                put("mime_type", mime)
                                put("category", DocumentCategory.GENERAL.storageKey)
                                put("legacy_uri", VaultCipher.seal(rawUri, aad = aadDocUri(personId)))
                                put("created_at", now)
                            }
                            db.insertOrThrow("documents", null, values)
                            legacyIdsToDelete += rowId
                        }
                    }
                }
            }
            legacyIdsToDelete.forEach { id ->
                db.delete("records", "id=?", arrayOf(id.toString()))
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    private fun hasColumn(db: SQLiteDatabase, table: String, column: String): Boolean {
        db.rawQuery("PRAGMA table_info($table)", null).use { c ->
            while (c.moveToNext()) {
                if (c.getString(1) == column) return true
            }
        }
        return false
    }

    // ---- People ----

    fun people(): List<PersonRow> {
        val db = readableDatabase
        val recordCounts = mutableMapOf<Long, Int>()
        val docCounts = mutableMapOf<Long, Int>()

        db.rawQuery("SELECT person_id, COUNT(*) FROM records GROUP BY person_id", null).use { c ->
            while (c.moveToNext()) recordCounts[c.getLong(0)] = c.getInt(1)
        }
        db.rawQuery("SELECT person_id, COUNT(*) FROM documents GROUP BY person_id", null).use { c ->
            while (c.moveToNext()) docCounts[c.getLong(0)] = c.getInt(1)
        }

        val out = mutableListOf<PersonRow>()
        db.rawQuery("SELECT id, name, updated_at FROM people ORDER BY updated_at DESC, id DESC", null).use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                val updatedAt = c.getLong(2)
                val decoded = runCatching { VaultCipher.open(c.getString(1), aad = AAD_PERSON_NAME) }
                out += decoded.fold(
                    onSuccess = {
                        PersonRow(
                            id = id,
                            name = it,
                            recordCount = recordCounts[id] ?: 0,
                            documentCount = docCounts[id] ?: 0,
                            updatedAt = updatedAt
                        )
                    },
                    onFailure = {
                        PersonRow(
                            id = id,
                            name = "تعذرت قراءة بيانات هذا الملف",
                            recordCount = recordCounts[id] ?: 0,
                            documentCount = docCounts[id] ?: 0,
                            updatedAt = updatedAt,
                            unreadable = true
                        )
                    }
                )
            }
        }
        return out
    }

    fun addPerson(name: String): Long {
        val clean = name.trim().take(MAX_NAME_LENGTH)
        require(clean.isNotBlank()) { "الاسم مطلوب" }
        val now = System.currentTimeMillis()
        return writableDatabase.insertOrThrow("people", null, ContentValues().apply {
            put("name", VaultCipher.seal(clean, aad = AAD_PERSON_NAME))
            put("updated_at", now)
        })
    }

    fun updatePerson(id: Long, name: String) {
        val clean = name.trim().take(MAX_NAME_LENGTH)
        require(clean.isNotBlank()) { "الاسم مطلوب" }
        writableDatabase.update("people", ContentValues().apply {
            put("name", VaultCipher.seal(clean, aad = AAD_PERSON_NAME))
            put("updated_at", System.currentTimeMillis())
        }, "id=?", arrayOf(id.toString()))
    }

    fun deletePerson(id: Long) {
        val docs = documentsForPerson(id)
        writableDatabase.beginTransaction()
        try {
            writableDatabase.delete("records", "person_id=?", arrayOf(id.toString()))
            writableDatabase.delete("documents", "person_id=?", arrayOf(id.toString()))
            writableDatabase.delete("people", "id=?", arrayOf(id.toString()))
            writableDatabase.setTransactionSuccessful()
        } finally {
            writableDatabase.endTransaction()
        }
        docs.forEach { doc ->
            DocumentVaultManager.deleteEncryptedFile(appContext, doc.storagePath)
        }
        releaseUnusedLegacyUris(docs.mapNotNull { it.legacyUri }.toSet())
    }

    // ---- Structured Records ----

    fun recordCount(): Int = readableDatabase.rawQuery("SELECT COUNT(*) FROM records", null).use { c ->
        if (c.moveToFirst()) c.getInt(0) else 0
    }

    fun records(personId: Long): List<DataRow> {
        val docTitles = mutableMapOf<Long, String>()
        readableDatabase.rawQuery(
            "SELECT id, title FROM documents WHERE person_id=?",
            arrayOf(personId.toString())
        ).use { c ->
            while (c.moveToNext()) {
                val dId = c.getLong(0)
                val title = runCatching { VaultCipher.open(c.getString(1), aad = aadDocTitle(personId)) }.getOrNull()
                if (!title.isNullOrBlank()) docTitles[dId] = title
            }
        }

        val out = mutableListOf<DataRow>()
        readableDatabase.rawQuery(
            "SELECT id, label, value, source_doc_id, needs_review, created_at FROM records WHERE person_id=? ORDER BY id DESC",
            arrayOf(personId.toString())
        ).use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                val sourceDocId = if (c.isNull(3)) null else c.getLong(3)
                val needsReview = c.getInt(4) == 1
                val createdAt = c.getLong(5)
                val label = runCatching { VaultCipher.open(c.getString(1), aad = aadRecordLabel(personId)) }
                val value = runCatching { VaultCipher.open(c.getString(2), aad = aadRecordValue(personId)) }
                out += if (label.isSuccess && value.isSuccess) {
                    DataRow(
                        id = id,
                        personId = personId,
                        label = label.getOrThrow(),
                        value = value.getOrThrow(),
                        sourceDocumentId = sourceDocId,
                        sourceDocumentName = sourceDocId?.let { docTitles[it] },
                        needsReview = needsReview,
                        createdAt = createdAt
                    )
                } else {
                    DataRow(
                        id = id,
                        personId = personId,
                        label = "تعذر فك تشفير هذا السجل",
                        value = "البيانات الأصلية محفوظة ولم تُحذف.",
                        sourceDocumentId = sourceDocId,
                        needsReview = true,
                        createdAt = createdAt,
                        unreadable = true
                    )
                }
            }
        }
        return out
    }

    fun addRecord(
        personId: Long,
        label: String,
        value: String,
        sourceDocumentId: Long? = null,
        needsReview: Boolean = false
    ): Long {
        val cleanLabel = label.trim().take(MAX_LABEL_LENGTH)
        val cleanValue = value.trim().take(MAX_VALUE_LENGTH)
        require(cleanLabel.isNotBlank() && cleanValue.isNotBlank()) { "نوع البيان والقيمة مطلوبان" }
        val now = System.currentTimeMillis()
        val id = writableDatabase.insertOrThrow("records", null, ContentValues().apply {
            put("person_id", personId)
            put("label", VaultCipher.seal(cleanLabel, aad = aadRecordLabel(personId)))
            put("value", VaultCipher.seal(cleanValue, aad = aadRecordValue(personId)))
            if (sourceDocumentId != null) put("source_doc_id", sourceDocumentId)
            put("needs_review", if (needsReview) 1 else 0)
            put("created_at", now)
        })
        touchPerson(personId, now)
        return id
    }

    fun updateRecord(id: Long, label: String, value: String, needsReview: Boolean = false) {
        val personId = findRecordOwner(id) ?: throw IllegalArgumentException("السجل غير موجود")
        val cleanLabel = label.trim().take(MAX_LABEL_LENGTH)
        val cleanValue = value.trim().take(MAX_VALUE_LENGTH)
        require(cleanLabel.isNotBlank() && cleanValue.isNotBlank()) { "نوع البيان والقيمة مطلوبان" }
        writableDatabase.update("records", ContentValues().apply {
            put("label", VaultCipher.seal(cleanLabel, aad = aadRecordLabel(personId)))
            put("value", VaultCipher.seal(cleanValue, aad = aadRecordValue(personId)))
            put("needs_review", if (needsReview) 1 else 0)
        }, "id=?", arrayOf(id.toString()))
        touchPerson(personId)
    }

    fun deleteRecord(id: Long) {
        writableDatabase.delete("records", "id=?", arrayOf(id.toString()))
    }

    fun hasDuplicateRecord(personId: Long, label: String, value: String): Boolean {
        val nLabel = ArabicSearch.normalize(label)
        val nValue = ArabicSearch.normalize(value)
        return records(personId).any { !it.unreadable &&
            ArabicSearch.normalize(it.label) == nLabel &&
            ArabicSearch.normalize(it.value) == nValue
        }
    }

    // ---- Documents ----

    fun documents(): List<DocumentRow> {
        val db = readableDatabase
        val linkedCounts = mutableMapOf<Long, Int>()
        db.rawQuery(
            "SELECT source_doc_id, COUNT(*) FROM records WHERE source_doc_id IS NOT NULL GROUP BY source_doc_id",
            null
        ).use { c ->
            while (c.moveToNext()) linkedCounts[c.getLong(0)] = c.getInt(1)
        }

        val out = mutableListOf<DocumentRow>()
        db.rawQuery(
            """
            SELECT d.id, d.person_id, p.name, d.title, d.mime_type, d.category,
                   d.storage_path, d.legacy_uri, d.sha256, d.size_bytes, d.created_at
            FROM documents d
            INNER JOIN people p ON p.id = d.person_id
            ORDER BY d.created_at DESC, d.id DESC
            """.trimIndent(),
            null
        ).use { c ->
            while (c.moveToNext()) {
                out += readDocumentRow(c, linkedCounts)
            }
        }
        return out
    }

    fun documentsForPerson(personId: Long): List<DocumentRow> {
        val db = readableDatabase
        val linkedCounts = mutableMapOf<Long, Int>()
        db.rawQuery(
            "SELECT source_doc_id, COUNT(*) FROM records WHERE person_id=? AND source_doc_id IS NOT NULL GROUP BY source_doc_id",
            arrayOf(personId.toString())
        ).use { c ->
            while (c.moveToNext()) linkedCounts[c.getLong(0)] = c.getInt(1)
        }

        val out = mutableListOf<DocumentRow>()
        db.rawQuery(
            """
            SELECT d.id, d.person_id, p.name, d.title, d.mime_type, d.category,
                   d.storage_path, d.legacy_uri, d.sha256, d.size_bytes, d.created_at
            FROM documents d
            INNER JOIN people p ON p.id = d.person_id
            WHERE d.person_id=?
            ORDER BY d.created_at DESC, d.id DESC
            """.trimIndent(),
            arrayOf(personId.toString())
        ).use { c ->
            while (c.moveToNext()) {
                out += readDocumentRow(c, linkedCounts)
            }
        }
        return out
    }

    fun findDocumentByHash(personId: Long, sha256: String): DocumentRow? {
        if (sha256.isBlank()) return null
        return documentsForPerson(personId).firstOrNull { it.sha256 == sha256 }
    }

    fun addDocument(
        personId: Long,
        title: String,
        mimeType: String,
        category: DocumentCategory,
        storagePath: String? = null,
        legacyUri: String? = null,
        sha256: String? = null,
        sizeBytes: Long = 0L
    ): Long {
        val cleanTitle = DocumentVaultManager.sanitizeDisplayName(title)
        val now = System.currentTimeMillis()
        val id = writableDatabase.insertOrThrow("documents", null, ContentValues().apply {
            put("person_id", personId)
            put("title", VaultCipher.seal(cleanTitle, aad = aadDocTitle(personId)))
            put("mime_type", mimeType.ifBlank { "application/octet-stream" })
            put("category", category.storageKey)
            if (!storagePath.isNullOrBlank()) put("storage_path", storagePath)
            if (!legacyUri.isNullOrBlank()) put("legacy_uri", VaultCipher.seal(legacyUri, aad = aadDocUri(personId)))
            if (!sha256.isNullOrBlank()) put("sha256", sha256)
            put("size_bytes", sizeBytes)
            put("created_at", now)
        })
        touchPerson(personId, now)
        return id
    }

    fun renameDocument(id: Long, name: String) {
        val ownerId = findDocumentOwner(id) ?: throw IllegalArgumentException("الوثيقة غير موجودة")
        val cleanName = DocumentVaultManager.sanitizeDisplayName(name.removePrefix(LEGACY_ATTACHMENT_PREFIX))
        require(cleanName.isNotBlank()) { "اسم الوثيقة مطلوب" }
        writableDatabase.update("documents", ContentValues().apply {
            put("title", VaultCipher.seal(cleanName, aad = aadDocTitle(ownerId)))
        }, "id=?", arrayOf(id.toString()))
        touchPerson(ownerId)
    }

    fun updateDocumentCategory(id: Long, category: DocumentCategory) {
        writableDatabase.update("documents", ContentValues().apply {
            put("category", category.storageKey)
        }, "id=?", arrayOf(id.toString()))
    }

    fun moveDocumentToPerson(docId: Long, targetPersonId: Long) {
        val current = readableDatabase.rawQuery(
            "SELECT person_id, title, legacy_uri FROM documents WHERE id=?",
            arrayOf(docId.toString())
        ).use { c ->
            if (!c.moveToFirst()) return
            Triple(c.getLong(0), c.getString(1), c.getString(2))
        }
        val (oldOwnerId, encTitle, encLegacyUri) = current
        if (oldOwnerId == targetPersonId) return
        val plainTitle = VaultCipher.open(encTitle, aad = aadDocTitle(oldOwnerId))
        val plainLegacy = encLegacyUri?.let { VaultCipher.open(it, aad = aadDocUri(oldOwnerId)) }

        writableDatabase.beginTransaction()
        try {
            writableDatabase.update("documents", ContentValues().apply {
                put("person_id", targetPersonId)
                put("title", VaultCipher.seal(plainTitle, aad = aadDocTitle(targetPersonId)))
                if (plainLegacy != null) put("legacy_uri", VaultCipher.seal(plainLegacy, aad = aadDocUri(targetPersonId)))
            }, "id=?", arrayOf(docId.toString()))
            // Detach old person's records so cross-person isolation is strictly preserved.
            writableDatabase.update("records", ContentValues().apply {
                putNull("source_doc_id")
            }, "source_doc_id=? AND person_id=?", arrayOf(docId.toString(), oldOwnerId.toString()))
            writableDatabase.setTransactionSuccessful()
        } finally {
            writableDatabase.endTransaction()
        }
        touchPerson(oldOwnerId)
        touchPerson(targetPersonId)
    }

    fun deleteDocument(id: Long) {
        val doc = readableDatabase.rawQuery(
            "SELECT person_id, storage_path, legacy_uri FROM documents WHERE id=?",
            arrayOf(id.toString())
        ).use { c ->
            if (!c.moveToFirst()) return
            val ownerId = c.getLong(0)
            val storagePath = c.getString(1)
            val legacyUri = c.getString(2)?.let {
                runCatching { Uri.parse(VaultCipher.open(it, aad = aadDocUri(ownerId))) }.getOrNull()
            }
            storagePath to legacyUri
        }
        writableDatabase.delete("documents", "id=?", arrayOf(id.toString()))
        DocumentVaultManager.deleteEncryptedFile(appContext, doc.first)
        doc.second?.let { releaseUnusedLegacyUris(setOf(it)) }
    }

    fun vaultSummary(): VaultSummary {
        val db = readableDatabase
        val peopleCount = db.rawQuery("SELECT COUNT(*) FROM people", null).use { if (it.moveToFirst()) it.getInt(0) else 0 }
        val fieldCount = db.rawQuery("SELECT COUNT(*) FROM records", null).use { if (it.moveToFirst()) it.getInt(0) else 0 }
        val catCounts = mutableMapOf<DocumentCategory, Int>()
        var docCount = 0
        db.rawQuery("SELECT category, COUNT(*) FROM documents GROUP BY category", null).use { c ->
            while (c.moveToNext()) {
                val cat = DocumentCategory.fromKey(c.getString(0))
                val count = c.getInt(1)
                catCounts[cat] = (catCounts[cat] ?: 0) + count
                docCount += count
            }
        }
        return VaultSummary(
            peopleCount = peopleCount,
            fieldCount = fieldCount,
            documentCount = docCount,
            totalStorageBytes = DocumentVaultManager.totalVaultSizeBytes(appContext),
            categoryCounts = catCounts
        )
    }

    // ---- Internal Helpers ----

    private fun readDocumentRow(c: android.database.Cursor, linkedCounts: Map<Long, Int>): DocumentRow {
        val id = c.getLong(0)
        val personId = c.getLong(1)
        val personName = runCatching { VaultCipher.open(c.getString(2), aad = AAD_PERSON_NAME) }.getOrDefault("شخص")
        val titleRes = runCatching { VaultCipher.open(c.getString(3), aad = aadDocTitle(personId)) }
        val mimeType = c.getString(4).orEmpty()
        val category = DocumentCategory.fromKey(c.getString(5))
        val storagePath = c.getString(6)
        val legacyUri = c.getString(7)?.let {
            runCatching { Uri.parse(VaultCipher.open(it, aad = aadDocUri(personId))) }.getOrNull()
        }
        val sha256 = c.getString(8)
        val sizeBytes = c.getLong(9)
        val createdAt = c.getLong(10)

        return DocumentRow(
            id = id,
            personId = personId,
            personName = personName,
            title = titleRes.getOrDefault("وثيقة غير مقروءة"),
            mimeType = mimeType,
            category = category,
            storagePath = storagePath,
            legacyUri = legacyUri,
            sha256 = sha256,
            sizeBytes = sizeBytes,
            createdAt = createdAt,
            linkedFieldCount = linkedCounts[id] ?: 0,
            unreadable = titleRes.isFailure
        )
    }

    private fun findRecordOwner(recordId: Long): Long? =
        readableDatabase.rawQuery("SELECT person_id FROM records WHERE id=?", arrayOf(recordId.toString())).use { c ->
            if (c.moveToFirst()) c.getLong(0) else null
        }

    private fun findDocumentOwner(docId: Long): Long? =
        readableDatabase.rawQuery("SELECT person_id FROM documents WHERE id=?", arrayOf(docId.toString())).use { c ->
            if (c.moveToFirst()) c.getLong(0) else null
        }

    private fun touchPerson(personId: Long, now: Long = System.currentTimeMillis()) {
        writableDatabase.update("people", ContentValues().apply {
            put("updated_at", now)
        }, "id=?", arrayOf(personId.toString()))
    }

    private fun releaseUnusedLegacyUris(candidates: Set<Uri>) {
        if (candidates.isEmpty()) return
        val stillUsed = mutableSetOf<Uri>()
        readableDatabase.rawQuery("SELECT person_id, legacy_uri FROM documents WHERE legacy_uri IS NOT NULL", null).use { c ->
            while (c.moveToNext()) {
                val pId = c.getLong(0)
                runCatching { Uri.parse(VaultCipher.open(c.getString(1), aad = aadDocUri(pId))) }
                    .getOrNull()?.let(stillUsed::add)
            }
        }
        candidates.filterNot { it in stillUsed }.forEach { uri ->
            runCatching {
                appContext.contentResolver.releasePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
        }
    }

    companion object {
        const val DATABASE_NAME = "mostanadi_secure.db"
        const val DATABASE_VERSION = 2
        const val LEGACY_ATTACHMENT_PREFIX = "مرفق:"
        private const val MAX_NAME_LENGTH = 120
        private const val MAX_LABEL_LENGTH = 120
        private const val MAX_VALUE_LENGTH = 50_000

        private const val AAD_PERSON_NAME = "people:name"
        private fun aadRecordLabel(personId: Long) = "records:label:$personId"
        private fun aadRecordValue(personId: Long) = "records:value:$personId"
        private fun aadDocTitle(personId: Long) = "documents:title:$personId"
        private fun aadDocUri(personId: Long) = "documents:uri:$personId"
    }
}
