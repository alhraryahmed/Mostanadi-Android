package ly.mostanadi.app.data.files

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import ly.mostanadi.app.core.crypto.VaultCipher
import ly.mostanadi.app.data.model.DocumentRow
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

data class StoredAttachment(
    val storagePath: String,
    val displayName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val sha256: String
)

/**
 * Manages encrypted app-private attachment storage and ephemeral FileProvider previews.
 * Files are encrypted with AES-256-GCM at rest inside filesDir/vault_docs/.
 * Decrypted preview copies exist only temporarily inside cacheDir/preview/ and are wiped automatically.
 */
object DocumentVaultManager {
    private const val VAULT_DIR_NAME = "vault_docs"
    private const val PREVIEW_DIR_NAME = "preview"
    private const val CAPTURE_DIR_NAME = "captures"
    const val MAX_FILE_BYTES: Long = 35L * 1024L * 1024L // 35 MB

    private fun vaultDir(context: Context): File =
        File(context.applicationContext.filesDir, VAULT_DIR_NAME).apply { mkdirs() }

    private fun previewDir(context: Context): File =
        File(context.applicationContext.cacheDir, PREVIEW_DIR_NAME).apply { mkdirs() }

    private fun captureDir(context: Context): File =
        File(context.applicationContext.cacheDir, CAPTURE_DIR_NAME).apply { mkdirs() }

    fun authority(context: Context): String = "${context.applicationContext.packageName}.fileprovider"

    /** Creates an ephemeral file and FileProvider URI for system camera document scanning. */
    fun createCameraCaptureTarget(context: Context): Pair<File, Uri> {
        val dir = captureDir(context)
        val file = File(dir, "scan_${UUID.randomUUID()}.jpg")
        val uri = FileProvider.getUriForFile(context, authority(context), file)
        return file to uri
    }

    /** Copies and encrypts a picked or captured document into app-private storage. */
    fun importEncrypted(context: Context, sourceUri: Uri, fallbackName: String = "مستند"): StoredAttachment {
        val resolver = context.contentResolver
        val displayName = sanitizeDisplayName(
            runCatching {
                resolver.query(sourceUri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0 && c.moveToFirst()) c.getString(idx) else null
                }
            }.getOrNull()?.takeIf { it.isNotBlank() } ?: fallbackName
        )
        val mimeType = resolver.getType(sourceUri)?.takeIf { it.isNotBlank() }
            ?: guessMimeType(displayName)

        val dir = vaultDir(context)
        val fileName = "${UUID.randomUUID()}.msv"
        val destFile = File(dir, fileName)

        val (sizeBytes, sha256) = resolver.openInputStream(sourceUri)?.use { input ->
            VaultCipher.encryptFile(input, destFile, MAX_FILE_BYTES)
        } ?: throw IllegalStateException("تعذر قراءة الملف المختار.")

        return StoredAttachment(
            storagePath = fileName,
            displayName = displayName,
            mimeType = mimeType,
            sizeBytes = sizeBytes,
            sha256 = sha256
        )
    }

    /** Decrypts an encrypted vault file into a temporary cache file and returns its FileProvider URI. */
    fun preparePreviewUri(context: Context, doc: DocumentRow): Pair<Uri, String> {
        if (!doc.storagePath.isNullOrBlank()) {
            val encryptedFile = resolveVaultFile(context, doc.storagePath)
                ?: throw IllegalStateException("ملف الوثيقة غير موجود داخل الخزنة.")
            val safeName = sanitizeFileName(ensureExtension(doc.title, doc.mimeType))
            val previewFile = File(previewDir(context), "${doc.id}_$safeName")
            FileOutputStream(previewFile).buffered().use { out ->
                VaultCipher.decryptFile(encryptedFile, out)
            }
            val uri = FileProvider.getUriForFile(context, authority(context), previewFile)
            return uri to doc.mimeType.ifBlank { guessMimeType(safeName) }
        }
        val legacy = doc.legacyUri
            ?: throw IllegalStateException("لا يتوفر مرجع صالح لهذه الوثيقة.")
        val type = context.contentResolver.getType(legacy) ?: doc.mimeType.ifBlank { "*/*" }
        context.contentResolver.openFileDescriptor(legacy, "r")?.use { }
            ?: throw IllegalStateException("لم يعد الملف متاحاً في موقعه الأصلي.")
        return legacy to type
    }

    /** Decrypts an encrypted vault file temporarily so local OCR can inspect it cleanly. */
    fun decryptToTempFile(context: Context, storagePath: String, extension: String): File {
        val encryptedFile = resolveVaultFile(context, storagePath)
            ?: throw IllegalStateException("ملف الوثيقة غير موجود داخل الخزنة.")
        val ext = extension.trimStart('.').takeIf { it.isNotBlank() } ?: "bin"
        val temp = File(previewDir(context), "ocr_${UUID.randomUUID()}.$ext")
        FileOutputStream(temp).buffered().use { out ->
            VaultCipher.decryptFile(encryptedFile, out)
        }
        return temp
    }

    /** Builds a safe read-only ACTION_VIEW intent for previewing a document. */
    fun buildViewIntent(context: Context, uri: Uri, mimeType: String, title: String): Intent =
        Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            clipData = android.content.ClipData.newUri(context.contentResolver, title, uri)
        }

    /** Deletes an encrypted attachment strictly within vault_docs/ (prevents path traversal). */
    fun deleteEncryptedFile(context: Context, storagePath: String?) {
        if (storagePath.isNullOrBlank()) return
        val file = resolveVaultFile(context, storagePath) ?: return
        runCatching { file.delete() }
    }

    /** Removes all temporary decrypted preview copies and stale camera captures. */
    fun clearEphemeralFiles(context: Context) {
        runCatching {
            previewDir(context).listFiles()?.forEach { it.deleteRecursively() }
        }
        runCatching {
            captureDir(context).listFiles()?.forEach { it.deleteRecursively() }
        }
    }

    /** Computes total size in bytes of encrypted files stored inside vault_docs/. */
    fun totalVaultSizeBytes(context: Context): Long =
        runCatching {
            vaultDir(context).listFiles()?.filter { it.isFile }?.sumOf { it.length() } ?: 0L
        }.getOrDefault(0L)

    fun extensionFor(title: String, mimeType: String): String {
        val lowerTitle = title.lowercase()
        return when {
            mimeType.contains("pdf", ignoreCase = true) || lowerTitle.endsWith(".pdf") -> "pdf"
            mimeType.contains("png", ignoreCase = true) || lowerTitle.endsWith(".png") -> "png"
            mimeType.contains("webp", ignoreCase = true) || lowerTitle.endsWith(".webp") -> "webp"
            else -> "jpg"
        }
    }

    private fun resolveVaultFile(context: Context, storagePath: String): File? {
        val base = vaultDir(context).canonicalFile
        val target = File(base, storagePath).canonicalFile
        if (target.parentFile != base) return null
        return target.takeIf { it.exists() && it.isFile }
    }

    fun sanitizeDisplayName(raw: String): String {
        val cleaned = raw
            .replace(Regex("[\\u0000-\\u001F\\u007F]"), "")
            .replace("/", " ")
            .replace("\\", " ")
            .trim()
        return cleaned.take(120).ifBlank { "مستند" }
    }

    private fun sanitizeFileName(raw: String): String {
        val cleaned = raw.replace(Regex("[^A-Za-z0-9._\\-\\u0600-\\u06FF ]"), "_").trim()
        return cleaned.take(80).ifBlank { "document" }
    }

    private fun ensureExtension(title: String, mimeType: String): String {
        val ext = extensionFor(title, mimeType)
        return if (title.lowercase().endsWith(".$ext")) title else "$title.$ext"
    }

    private fun guessMimeType(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
        "pdf" -> "application/pdf"
        "png" -> "image/png"
        "webp" -> "image/webp"
        "jpg", "jpeg" -> "image/jpeg"
        else -> "application/octet-stream"
    }
}
