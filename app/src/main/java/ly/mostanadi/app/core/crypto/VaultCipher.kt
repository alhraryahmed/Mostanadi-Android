package ly.mostanadi.app.core.crypto

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class VaultReadException(message: String, cause: Throwable? = null) : IllegalStateException(message, cause)

/**
 * Local encryption powered by Android Keystore AES-256-GCM.
 *
 * - Text values support v1 legacy payloads (no AAD) and v2 payloads with AAD context binding.
 * - Binary attachments use authenticated 64 KB chunked AES-GCM with sequential chunk index AAD
 *   to prevent truncation, reordering, or tampering while keeping memory usage low.
 */
object VaultCipher {
    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val ALIAS = "mostanadi_local_v1"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_BITS = 128
    private const val V2_PREFIX = "v2:"
    private const val FILE_MAGIC = "MSVD"
    private const val FILE_VERSION: Byte = 1
    private const val CHUNK_SIZE = 64 * 1024

    private fun key(createIfMissing: Boolean): SecretKey {
        val ks = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        if (!createIfMissing) {
            throw VaultReadException("مفتاح التشفير غير موجود؛ أوقفت القراءة دون إنشاء مفتاح بديل.")
        }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        gen.init(
            KeyGenParameterSpec.Builder(
                ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setKeySize(256)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return gen.generateKey()
    }

    fun ensureKey() {
        key(createIfMissing = true)
    }

    fun seal(value: String, aad: String? = null): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key(createIfMissing = false))
        if (!aad.isNullOrEmpty()) {
            cipher.updateAAD(aad.toByteArray(Charsets.UTF_8))
        }
        val encrypted = cipher.doFinal(value.toByteArray(Charsets.UTF_8))
        val combined = ByteBuffer.allocate(4 + cipher.iv.size + encrypted.size)
            .putInt(cipher.iv.size)
            .put(cipher.iv)
            .put(encrypted)
            .array()
        val encoded = Base64.encodeToString(combined, Base64.NO_WRAP)
        return if (!aad.isNullOrEmpty()) "$V2_PREFIX$encoded" else encoded
    }

    fun open(value: String, aad: String? = null): String {
        try {
            val isV2 = value.startsWith(V2_PREFIX)
            val payload = if (isV2) value.removePrefix(V2_PREFIX) else value
            val bytes = Base64.decode(payload, Base64.NO_WRAP)
            if (bytes.size < 4 + 12 + 16) throw IllegalArgumentException("Encrypted payload is too short")
            val buffer = ByteBuffer.wrap(bytes)
            val ivSize = buffer.int
            if (ivSize !in 12..16 || buffer.remaining() < ivSize + 16) {
                throw IllegalArgumentException("Invalid AES-GCM payload")
            }
            val iv = ByteArray(ivSize).also { buffer.get(it) }
            val encrypted = ByteArray(buffer.remaining()).also { buffer.get(it) }
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key(createIfMissing = false), GCMParameterSpec(GCM_TAG_BITS, iv))
            if (isV2 && !aad.isNullOrEmpty()) {
                cipher.updateAAD(aad.toByteArray(Charsets.UTF_8))
            }
            return String(cipher.doFinal(encrypted), Charsets.UTF_8)
        } catch (e: VaultReadException) {
            throw e
        } catch (e: Exception) {
            throw VaultReadException(
                "تعذر فك تشفير البيانات المحفوظة. لم يتم استبدالها أو حذفها.",
                e
            )
        }
    }

    /**
     * Encrypts a binary stream into an authenticated chunked AES-GCM file.
     * Writes to a sibling temporary file and atomically renames on success.
     */
    fun encryptFile(input: InputStream, destination: File, maxBytes: Long): Pair<Long, String> {
        ensureKey()
        val secret = key(createIfMissing = false)
        val digest = java.security.MessageDigest.getInstance("SHA-256")
        val tempFile = File(destination.parentFile, "${destination.name}.tmp")
        var totalPlainBytes = 0L
        var chunkIndex = 0
        try {
            FileOutputStream(tempFile).buffered().use { rawOut ->
                DataOutputStream(rawOut).use { out ->
                    out.writeBytes(FILE_MAGIC)
                    out.writeByte(FILE_VERSION.toInt())
                    out.writeInt(CHUNK_SIZE)
                    val buffer = ByteArray(CHUNK_SIZE)
                    while (true) {
                        val read = readFully(input, buffer)
                        if (read <= 0) break
                        totalPlainBytes += read
                        if (totalPlainBytes > maxBytes) {
                            throw IllegalArgumentException("حجم الملف يتجاوز الحد المسموح (${maxBytes / (1024 * 1024)} ميجابايت).")
                        }
                        digest.update(buffer, 0, read)
                        val cipher = Cipher.getInstance(TRANSFORMATION)
                        cipher.init(Cipher.ENCRYPT_MODE, secret)
                        val aad = chunkAad(chunkIndex, isFinal = false)
                        cipher.updateAAD(aad)
                        val encrypted = cipher.doFinal(buffer, 0, read)
                        out.writeByte(cipher.iv.size)
                        out.write(cipher.iv)
                        out.writeInt(encrypted.size)
                        out.write(encrypted)
                        chunkIndex++
                    }
                    // Authenticated end-of-stream marker prevents silent truncation.
                    val endCipher = Cipher.getInstance(TRANSFORMATION)
                    endCipher.init(Cipher.ENCRYPT_MODE, secret)
                    endCipher.updateAAD(chunkAad(chunkIndex, isFinal = true))
                    val endTag = endCipher.doFinal(ByteArray(0))
                    out.writeByte(endCipher.iv.size)
                    out.write(endCipher.iv)
                    out.writeInt(endTag.size)
                    out.write(endTag)
                    out.flush()
                }
            }
            if (!tempFile.renameTo(destination)) {
                tempFile.copyTo(destination, overwrite = true)
                tempFile.delete()
            }
            val hexHash = digest.digest().joinToString("") { "%02x".format(it) }
            return totalPlainBytes to hexHash
        } catch (e: Exception) {
            tempFile.delete()
            throw e
        }
    }

    /** Decrypts an authenticated chunked AES-GCM file into [output], verifying order and completeness. */
    fun decryptFile(source: File, output: OutputStream) {
        val secret = key(createIfMissing = false)
        try {
            FileInputStream(source).buffered().use { rawIn ->
                DataInputStream(rawIn).use { input ->
                    val magicBytes = ByteArray(4)
                    input.readFully(magicBytes)
                    if (String(magicBytes, Charsets.US_ASCII) != FILE_MAGIC) {
                        throw IllegalArgumentException("تنسيق ملف الخزنة غير صالح")
                    }
                    val version = input.readByte()
                    if (version != FILE_VERSION) {
                        throw IllegalArgumentException("إصدار ملف الخزنة غير مدعوم")
                    }
                    val chunkSize = input.readInt()
                    if (chunkSize !in 1024..(1024 * 1024)) {
                        throw IllegalArgumentException("حجم قطعة التشفير غير صالح")
                    }
                    var chunkIndex = 0
                    while (true) {
                        val ivLen = input.readUnsignedByte()
                        if (ivLen !in 12..16) throw IllegalArgumentException("Invalid IV length")
                        val iv = ByteArray(ivLen).also { input.readFully(it) }
                        val cipherLen = input.readInt()
                        if (cipherLen < 16 || cipherLen > chunkSize + 64) {
                            throw IllegalArgumentException("Invalid chunk length")
                        }
                        val encrypted = ByteArray(cipherLen).also { input.readFully(it) }
                        val cipher = Cipher.getInstance(TRANSFORMATION)
                        cipher.init(Cipher.DECRYPT_MODE, secret, GCMParameterSpec(GCM_TAG_BITS, iv))
                        if (cipherLen == 16) {
                            // Verify final marker
                            cipher.updateAAD(chunkAad(chunkIndex, isFinal = true))
                            cipher.doFinal(encrypted)
                            break
                        } else {
                            cipher.updateAAD(chunkAad(chunkIndex, isFinal = false))
                            val plain = cipher.doFinal(encrypted)
                            output.write(plain)
                            chunkIndex++
                        }
                    }
                    output.flush()
                }
            }
        } catch (e: VaultReadException) {
            throw e
        } catch (e: Exception) {
            throw VaultReadException("تعذر فك تشفير الملف المرفق. قد يكون تالفاً أو تغير مفتاح التشفير.", e)
        }
    }

    private fun readFully(input: InputStream, buffer: ByteArray): Int {
        var offset = 0
        while (offset < buffer.size) {
            val n = input.read(buffer, offset, buffer.size - offset)
            if (n == -1) break
            offset += n
        }
        return offset
    }

    private fun chunkAad(index: Int, isFinal: Boolean): ByteArray =
        ByteBuffer.allocate(9)
            .put(FILE_MAGIC.toByteArray(Charsets.US_ASCII))
            .putInt(index)
            .put(if (isFinal) 1.toByte() else 0.toByte())
            .array()
}
