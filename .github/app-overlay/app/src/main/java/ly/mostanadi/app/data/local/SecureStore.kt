package ly.mostanadi.app

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.DataInputStream
import java.nio.ByteBuffer
import java.util.UUID
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

internal class VaultReadException(message: String, cause: Throwable? = null) : IllegalStateException(message, cause)

/** Encrypts personal text with an AES-GCM key protected by Android Keystore. */
internal object VaultCipher {
    private const val ALIAS = "mostanadi_local_v1"
    private fun key(createIfMissing: Boolean): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        if (!createIfMissing) {
            throw VaultReadException("مفتاح التشفير غير موجود؛ أوقفنا القراءة دون إنشاء مفتاح بديل.")
        }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(KeyGenParameterSpec.Builder(
            ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        ).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setRandomizedEncryptionRequired(true).build())
        return gen.generateKey()
    }
    fun ensureKey() {
        key(createIfMissing = true)
    }

    fun seal(value: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key(createIfMissing = false))
        val encrypted = cipher.doFinal(value.toByteArray(Charsets.UTF_8))
        val combined = ByteBuffer.allocate(4 + cipher.iv.size + encrypted.size)
            .putInt(cipher.iv.size).put(cipher.iv).put(encrypted).array()
        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }
    fun encryptFile(context: Context, source: Uri, target: File) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key(createIfMissing = false))
        context.contentResolver.openInputStream(source)?.use { input ->
            FileOutputStream(target).use { output ->
                output.write(cipher.iv)
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    cipher.update(buffer, 0, count)?.let(output::write)
                }
                cipher.doFinal().let(output::write)
                output.fd.sync()
            }
        } ?: throw IllegalStateException("تعذر قراءة الملف المصدر.")
    }

    fun decryptFile(source: File, target: File) {
        DataInputStream(FileInputStream(source)).use { input ->
            val iv = ByteArray(12)
            input.readFully(iv)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key(createIfMissing = false), GCMParameterSpec(128, iv))
            FileOutputStream(target).use { output ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    cipher.update(buffer, 0, count)?.let(output::write)
                }
                cipher.doFinal().let(output::write)
                output.fd.sync()
            }
        }
    }

    fun open(value: String): String {
        try {
            val bytes = Base64.decode(value, Base64.NO_WRAP)
            if (bytes.size < 4 + 12 + 16) throw IllegalArgumentException("Encrypted payload is too short")
            val buffer = ByteBuffer.wrap(bytes)
            val ivSize = buffer.int
            if (ivSize !in 12..16 || buffer.remaining() < ivSize + 16) {
                throw IllegalArgumentException("Invalid AES-GCM payload")
            }
            val iv = ByteArray(ivSize).also { buffer.get(it) }
            val encrypted = ByteArray(buffer.remaining()).also { buffer.get(it) }
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key(createIfMissing = false), GCMParameterSpec(128, iv))
            return String(cipher.doFinal(encrypted), Charsets.UTF_8)
        } catch (e: Exception) {
            throw VaultReadException(
                "تعذر فك تشفير البيانات المحفوظة. لم يتم استبدالها أو حذفها.",
                e
            )
        }
    }
}

internal class SecureStore(context: Context) : SQLiteOpenHelper(context.applicationContext, "mostanadi_secure.db", null, 2) {
    private val appContext = context.applicationContext
    private val encryptedAttachmentDirectory = File(appContext.filesDir, "encrypted-attachments")
    private val attachmentPreviewDirectory = File(appContext.cacheDir, "attachment-previews")

    init {
        cleanupAttachmentPreviews()
    }

    fun cleanupAttachmentPreviews() {
        attachmentPreviewDirectory.listFiles()?.forEach(File::delete)
    }

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        // Create the vault key only for a genuinely new database. Never replace a missing key.
        VaultCipher.ensureKey()
        db.execSQL("CREATE TABLE people(id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL)")
        db.execSQL("CREATE TABLE records(id INTEGER PRIMARY KEY AUTOINCREMENT, person_id INTEGER NOT NULL, label TEXT NOT NULL, value TEXT NOT NULL, source_document_id INTEGER, needs_review INTEGER NOT NULL DEFAULT 0, FOREIGN KEY(person_id) REFERENCES people(id) ON DELETE CASCADE)")
    }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE records ADD COLUMN source_document_id INTEGER")
            db.execSQL("ALTER TABLE records ADD COLUMN needs_review INTEGER NOT NULL DEFAULT 0")
        }
    }
    fun people(): List<PersonRow> {
        val out = mutableListOf<PersonRow>()
        readableDatabase.rawQuery("SELECT id,name FROM people ORDER BY id DESC", null).use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                val decoded = runCatching { VaultCipher.open(c.getString(1)) }
                out += decoded.fold(
                    onSuccess = { PersonRow(id, it) },
                    onFailure = { PersonRow(id, "تعذرت قراءة بيانات هذا الشخص (يمكن حذف السجل)", true) }
                )
            }
        }
        return out
    }
    fun addPerson(name: String) {
        writableDatabase.insertOrThrow("people", null, ContentValues().apply {
            put("name", VaultCipher.seal(name.trim()))
        })
    }
    fun updatePerson(id: Long, name: String) {
        writableDatabase.update("people", ContentValues().apply {
            put("name", VaultCipher.seal(name.trim()))
        }, "id=?", arrayOf(id.toString()))
    }
    fun recordCount(): Int {
        var count = 0
        readableDatabase.rawQuery("SELECT label FROM records", null).use { c ->
            while (c.moveToNext()) {
                val label = runCatching { VaultCipher.open(c.getString(0)) }.getOrNull().orEmpty()
                if (!label.startsWith("مرفق:")) count++
            }
        }
        return count
    }
    fun documents(): List<DocumentRow> {
        val out = mutableListOf<DocumentRow>()
        readableDatabase.rawQuery(
            "SELECT r.id,r.person_id,p.name,r.label,r.value FROM records r INNER JOIN people p ON p.id=r.person_id ORDER BY r.id DESC",
            null
        ).use { c ->
            while (c.moveToNext()) {
                val label = runCatching { VaultCipher.open(c.getString(3)) }.getOrNull().orEmpty()
                if (label.startsWith("مرفق:")) {
                    val personName = runCatching { VaultCipher.open(c.getString(2)) }.getOrDefault("شخص")
                    val uri = runCatching { Uri.parse(VaultCipher.open(c.getString(4))) }.getOrNull()
                    if (uri != null) out += DocumentRow(c.getLong(0), c.getLong(1), personName, label, uri)
                }
            }
        }
        return out
    }
    private fun attachmentUris(personId: Long? = null): Set<Uri> {
        val out = linkedSetOf<Uri>()
        val sql = if (personId == null) "SELECT label,value FROM records" else "SELECT label,value FROM records WHERE person_id=?"
        val args = if (personId == null) null else arrayOf(personId.toString())
        readableDatabase.rawQuery(sql, args).use { c ->
            while (c.moveToNext()) {
                val label = runCatching { VaultCipher.open(c.getString(0)) }.getOrNull().orEmpty()
                if (label.startsWith("مرفق:")) {
                    runCatching { Uri.parse(VaultCipher.open(c.getString(1))) }.getOrNull()?.let(out::add)
                }
            }
        }
        return out
    }

    private fun releaseUnusedAttachmentPermissions(candidates: Set<Uri>) {
        if (candidates.isEmpty()) return
        val stillUsed = attachmentUris()
        candidates.filterNot { it in stillUsed }.forEach { uri ->
            if (uri.scheme == "mostanadi-encrypted") {
                val id = uri.host.orEmpty()
                if (runCatching { UUID.fromString(id) }.isSuccess) {
                    File(encryptedAttachmentDirectory, "$id.enc").delete()
                    File(attachmentPreviewDirectory, "$id.tmp").delete()
                    attachmentPreviewDirectory.listFiles()
                        ?.filter { it.name.startsWith("$id.") }?.forEach(File::delete)
                }
            } else {
                runCatching {
                    appContext.contentResolver.releasePersistableUriPermission(
                        uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                }
            }
        }
    }

    fun deletePerson(id: Long) {
        val attachments = attachmentUris(id)
        writableDatabase.beginTransaction()
        try {
            writableDatabase.delete("records", "person_id=?", arrayOf(id.toString()))
            writableDatabase.delete("people", "id=?", arrayOf(id.toString()))
            writableDatabase.setTransactionSuccessful()
        } finally { writableDatabase.endTransaction() }
        releaseUnusedAttachmentPermissions(attachments)
    }

    fun records(personId: Long): List<DataRow> {
        val out = mutableListOf<DataRow>()
        readableDatabase.rawQuery("SELECT id,label,value,source_document_id,needs_review FROM records WHERE person_id=? ORDER BY id DESC", arrayOf(personId.toString())).use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                val label = runCatching { VaultCipher.open(c.getString(1)) }
                val value = runCatching { VaultCipher.open(c.getString(2)) }
                out += if (label.isSuccess && value.isSuccess) {
                    DataRow(id, label.getOrThrow(), value.getOrThrow(), sourceDocumentId = if (c.isNull(3)) null else c.getLong(3), needsReview = c.getInt(4) != 0)
                } else {
                    DataRow(id, "تعذر فك تشفير هذا السجل", "البيانات الأصلية لم تُحذف.", true, if (c.isNull(3)) null else c.getLong(3), c.getInt(4) != 0)
                }
            }
        }
        return out
    }
    fun addRecord(personId: Long, label: String, value: String): Long =
        writableDatabase.insertOrThrow("records", null, ContentValues().apply {
            put("person_id", personId); put("label", VaultCipher.seal(label.trim())); put("value", VaultCipher.seal(value.trim()))
        })

    fun addEncryptedAttachment(personId: Long, displayName: String, source: Uri): Long {
        require(displayName.isNotBlank()) { "Attachment name cannot be blank" }
        if (!encryptedAttachmentDirectory.exists() && !encryptedAttachmentDirectory.mkdirs()) {
            throw IllegalStateException("تعذر إنشاء مساحة تخزين المرفقات المشفرة.")
        }
        val id = UUID.randomUUID().toString()
        val encryptedFile = File(encryptedAttachmentDirectory, "$id.enc")
        val temporaryFile = File(encryptedAttachmentDirectory, "$id.tmp")
        try {
            VaultCipher.encryptFile(appContext, source, temporaryFile)
            if (!temporaryFile.renameTo(encryptedFile)) {
                throw IllegalStateException("تعذر حفظ المرفق المشفر.")
            }
            val storedUri = Uri.Builder()
                .scheme("mostanadi-encrypted")
                .authority(id)
                .appendPath(displayName)
                .build()
                .toString()
            return writableDatabase.insertOrThrow("records", null, ContentValues().apply {
                put("person_id", personId)
                put("label", VaultCipher.seal("مرفق: $displayName"))
                put("value", VaultCipher.seal(storedUri))
            })
        } catch (error: Exception) {
            temporaryFile.delete()
            encryptedFile.delete()
            throw error
        }
    }

    fun openAttachmentUri(storedUri: Uri): Uri {
        if (storedUri.scheme != "mostanadi-encrypted") return storedUri
        val id = storedUri.host ?: throw IllegalArgumentException("مرجع المرفق المشفر غير صالح.")
        require(runCatching { UUID.fromString(id) }.isSuccess) { "مرجع المرفق المشفر غير صالح." }
        val encryptedFile = File(encryptedAttachmentDirectory, "$id.enc")
        require(encryptedFile.isFile) { "ملف المرفق المشفر غير موجود." }
        if (!attachmentPreviewDirectory.exists() && !attachmentPreviewDirectory.mkdirs()) {
            throw IllegalStateException("تعذر تجهيز معاينة المرفق.")
        }
        val displayName = storedUri.lastPathSegment.orEmpty()
        val extension = displayName.substringAfterLast('.', "").lowercase()
            .filter(Char::isLetterOrDigit).take(10)
        val preview = File(attachmentPreviewDirectory, id + if (extension.isBlank()) ".bin" else ".$extension")
        val temporary = File(attachmentPreviewDirectory, "$id.tmp")
        try {
            VaultCipher.decryptFile(encryptedFile, temporary)
            if (!temporary.renameTo(preview)) throw IllegalStateException("تعذر تجهيز الملف للعرض.")
            return FileProvider.getUriForFile(
                appContext, "${appContext.packageName}.fileprovider", preview
            )
        } catch (error: Exception) {
            temporary.delete()
            preview.delete()
            throw IllegalStateException("تعذر فك تشفير المرفق. بقيت النسخة المشفرة محفوظة.", error)
        }
    }

    fun attachmentMimeType(uri: Uri, displayName: String): String {
        if (uri.scheme != "mostanadi-encrypted") return appContext.contentResolver.getType(uri) ?: "*/*"
        val extension = displayName.substringAfterLast('.', "").lowercase()
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension) ?: "*/*"
    }

    fun addExtractedRecord(personId: Long, label: String, value: String, sourceDocumentId: Long): Boolean {
        val cleanLabel = label.trim()
        val cleanValue = value.trim()
        if (cleanLabel.isBlank() || cleanValue.isBlank()) return false
        val duplicateId = readableDatabase.rawQuery("SELECT id,label,value FROM records WHERE person_id=?", arrayOf(personId.toString())).use { c ->
            var foundId: Long? = null
            while (c.moveToNext() && foundId == null) {
                val existingLabel = runCatching { VaultCipher.open(c.getString(1)) }.getOrNull()
                val existingValue = runCatching { VaultCipher.open(c.getString(2)) }.getOrNull()
                if (existingLabel == cleanLabel && existingValue == cleanValue) foundId = c.getLong(0)
            }
            foundId
        }
        if (duplicateId != null) {
            writableDatabase.update("records", ContentValues().apply { put("source_document_id", sourceDocumentId) },
                "id=? AND source_document_id IS NULL", arrayOf(duplicateId.toString()))
            return false
        }
        writableDatabase.insertOrThrow("records", null, ContentValues().apply {
            put("person_id", personId); put("label", VaultCipher.seal(cleanLabel)); put("value", VaultCipher.seal(cleanValue))
            put("source_document_id", sourceDocumentId); put("needs_review", 0)
        })
        return true
    }

    fun documentUri(documentRecordId: Long): Uri? = readableDatabase.rawQuery(
        "SELECT value FROM records WHERE id=?", arrayOf(documentRecordId.toString())
    ).use { c -> if (c.moveToFirst()) runCatching { Uri.parse(VaultCipher.open(c.getString(0))) }.getOrNull() else null }
    fun updateRecord(id: Long, label: String, value: String) {
        writableDatabase.update("records", ContentValues().apply {
            put("label", VaultCipher.seal(label.trim()))
            put("value", VaultCipher.seal(value.trim()))
        }, "id=?", arrayOf(id.toString()))
    }
    fun renameDocument(id: Long, name: String) {
        val cleanName = name.trim().removePrefix("مرفق:").trim()
        require(cleanName.isNotBlank()) { "Document name cannot be blank" }
        writableDatabase.update("records", ContentValues().apply {
            put("label", VaultCipher.seal("مرفق: $cleanName"))
        }, "id=?", arrayOf(id.toString()))
    }
    fun deleteRecord(id: Long) {
        val attachment = readableDatabase.rawQuery(
            "SELECT label,value FROM records WHERE id=?", arrayOf(id.toString())
        ).use { c ->
            if (c.moveToFirst()) {
                val label = runCatching { VaultCipher.open(c.getString(0)) }.getOrNull().orEmpty()
                if (label.startsWith("مرفق:")) runCatching { Uri.parse(VaultCipher.open(c.getString(1))) }.getOrNull() else null
            } else null
        }
        writableDatabase.update("records", ContentValues().apply { putNull("source_document_id") },
            "source_document_id=?", arrayOf(id.toString()))
        writableDatabase.delete("records", "id=?", arrayOf(id.toString()))
        if (attachment != null) releaseUnusedAttachmentPermissions(setOf(attachment))
    }
}
