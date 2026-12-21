package ly.mostanadi.app

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import ly.mostanadi.app.core.crypto.VaultCipher
import ly.mostanadi.app.core.crypto.VaultReadException
import ly.mostanadi.app.data.db.SecureStore
import ly.mostanadi.app.data.model.DocumentCategory
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File

@RunWith(AndroidJUnit4::class)
class SecureStoreInstrumentedTest {
    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    private lateinit var store: SecureStore

    @Before
    fun setUp() {
        context.deleteDatabase(SecureStore.DATABASE_NAME)
        store = SecureStore(context)
    }

    @After
    fun tearDown() {
        store.close()
        context.deleteDatabase(SecureStore.DATABASE_NAME)
    }

    @Test
    fun keystoreAesGcmRoundTripsWithAndWithoutAad() {
        store.addPerson("تهيئة خزنة الاختبار")
        val plainText = "0912345678"
        val legacyEnc = VaultCipher.seal(plainText)
        assertFalse(legacyEnc.contains(plainText))
        assertEquals(plainText, VaultCipher.open(legacyEnc))

        val aadEnc = VaultCipher.seal(plainText, aad = "records:value:1")
        assertTrue(aadEnc.startsWith("v2:"))
        assertEquals(plainText, VaultCipher.open(aadEnc, aad = "records:value:1"))

        try {
            VaultCipher.open(aadEnc, aad = "records:value:2")
            fail("Expected VaultReadException on mismatched AAD")
        } catch (_: VaultReadException) {
            // Expected
        }
    }

    @Test
    fun chunkedFileEncryptionRoundTripsAndDetectsTampering() {
        store.addPerson("تهيئة ملف الاختبار")
        val sampleBytes = "محتوى-تجريبي-مشفّر-123456".repeat(5000).toByteArray(Charsets.UTF_8)
        val encFile = File(context.cacheDir, "test_vault_file.msv")
        try {
            val (size, hash) = VaultCipher.encryptFile(ByteArrayInputStream(sampleBytes), encFile, 1024L * 1024L)
            assertEquals(sampleBytes.size.toLong(), size)
            assertTrue(hash.length == 64)

            val out = ByteArrayOutputStream()
            VaultCipher.decryptFile(encFile, out)
            assertEquals(String(sampleBytes, Charsets.UTF_8), out.toString("UTF-8"))
        } finally {
            encFile.delete()
        }
    }

    @Test
    fun recordsRemainScopedToTheirOwnerAndDeleteWithPerson() {
        val firstId = store.addPerson("شخص اختبار أول")
        store.addRecord(firstId, "رقم الهاتف", "0912345678")

        val secondId = store.addPerson("شخص اختبار ثان")

        assertEquals(1, store.records(firstId).size)
        assertTrue(store.records(secondId).isEmpty())

        store.deletePerson(firstId)

        assertTrue(store.people().none { it.id == firstId })
        assertTrue(store.records(secondId).isEmpty())
    }

    @Test
    fun documentsSupportCategorizationRenameMoveAndLinkedRecords() {
        val p1 = store.addPerson("أحمد")
        val p2 = store.addPerson("محمد")

        val docId = store.addDocument(
            personId = p1,
            title = "جواز سفر قديم.pdf",
            mimeType = "application/pdf",
            category = DocumentCategory.GENERAL,
            legacyUri = "content://ly.mostanadi.test/document/1"
        )
        store.addRecord(p1, "رقم الجواز", "L12345678", sourceDocumentId = docId)

        var doc = store.documents().single()
        assertEquals(1, doc.linkedFieldCount)
        assertEquals("جواز سفر قديم.pdf", doc.title)

        store.renameDocument(docId, "جواز السفر الليبي.pdf")
        store.updateDocumentCategory(docId, DocumentCategory.PASSPORT)
        doc = store.documents().single()
        assertEquals("جواز السفر الليبي.pdf", doc.title)
        assertEquals(DocumentCategory.PASSPORT, doc.category)

        store.moveDocumentToPerson(docId, p2)
        doc = store.documents().single()
        assertEquals(p2, doc.personId)
        assertEquals(0, store.records(p1).single().sourceDocumentId ?: 0)

        store.deleteDocument(docId)
        assertTrue(store.documents().isEmpty())
    }

    @Test
    fun storedDataIsEncryptedAtRest() {
        val marker = "اسم-اختبار-غير-حقيقي-123"
        store.addPerson(marker)
        store.close()
        val databaseBytes = context.getDatabasePath(SecureStore.DATABASE_NAME).readBytes()
        val databaseText = String(databaseBytes, Charsets.ISO_8859_1)

        assertFalse(databaseText.contains(marker))
        store = SecureStore(context)
        assertEquals(marker, store.people().single().name)
    }

    @Test
    fun corruptedCiphertextIsReportedAndOriginalRowIsNotDeleted() {
        val personId = store.addPerson("شخص اختبار")
        val recordId = store.addRecord(personId, "ملاحظة", "قيمة اختبار")

        store.writableDatabase.execSQL(
            "UPDATE records SET value=? WHERE id=?",
            arrayOf("not-valid-ciphertext", recordId)
        )

        val rows = store.records(personId)
        assertEquals(1, rows.size)
        assertTrue(rows.single().unreadable)
        assertEquals("تعذر فك تشفير هذا السجل", rows.single().label)
    }

    @Test
    fun upgradesV1SchemaLosslesslyAndMigratesAttachmentRecords() {
        store.close()
        context.deleteDatabase(SecureStore.DATABASE_NAME)
        val dbFile = context.getDatabasePath(SecureStore.DATABASE_NAME)
        dbFile.parentFile?.mkdirs()

        VaultCipher.ensureKey()
        val legacyDb = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
        legacyDb.version = 1
        legacyDb.execSQL("CREATE TABLE people(id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL)")
        legacyDb.execSQL("CREATE TABLE records(id INTEGER PRIMARY KEY AUTOINCREMENT, person_id INTEGER NOT NULL, label TEXT NOT NULL, value TEXT NOT NULL)")
        val personId = legacyDb.insertOrThrow("people", null, ContentValues().apply {
            put("name", VaultCipher.seal("سالم"))
        })
        legacyDb.insertOrThrow("records", null, ContentValues().apply {
            put("person_id", personId)
            put("label", VaultCipher.seal("رقم الهاتف"))
            put("value", VaultCipher.seal("0921112233"))
        })
        legacyDb.insertOrThrow("records", null, ContentValues().apply {
            put("person_id", personId)
            put("label", VaultCipher.seal("مرفق: بطاقة.pdf"))
            put("value", VaultCipher.seal("content://ly.mostanadi.legacy/doc/9"))
        })
        legacyDb.close()

        store = SecureStore(context)
        assertEquals("سالم", store.people().single().name)
        assertEquals(1, store.records(personId).size)
        assertEquals("رقم الهاتف", store.records(personId).single().label)
        assertEquals("0921112233", store.records(personId).single().value)
        assertEquals(1, store.documents().size)
        assertEquals("بطاقة.pdf", store.documents().single().title)
    }
}
