package ly.mostanadi.app

import android.content.Context
import android.net.Uri
import java.io.File
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SecureStoreInstrumentedTest {
    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    private lateinit var store: SecureStore

    @Before
    fun setUp() {
        context.deleteDatabase("mostanadi_secure.db")
        store = SecureStore(context)
    }

    @After
    fun tearDown() {
        store.close()
        context.deleteDatabase("mostanadi_secure.db")
    }

    @Test
    fun keystoreAesGcmRoundTripsWithoutStoringPlaintext() {
        store.addPerson("تهيئة خزنة الاختبار")
        val plainText = "0912345678"
        val encrypted = VaultCipher.seal(plainText)

        assertFalse(encrypted.contains(plainText))
        assertEquals(plainText, VaultCipher.open(encrypted))
    }

    @Test
    fun recordsRemainScopedToTheirOwnerAndDeleteWithPerson() {
        store.addPerson("شخص اختبار أول")
        val first = store.people().single()
        store.addRecord(first.id, "رقم الهاتف", "0912345678")

        store.addPerson("شخص اختبار ثان")
        val second = store.people().first { it.name == "شخص اختبار ثان" }

        assertEquals(1, store.records(first.id).size)
        assertTrue(store.records(second.id).isEmpty())

        store.deletePerson(first.id)

        assertTrue(store.people().none { it.id == first.id })
        assertTrue(store.records(second.id).isEmpty())
    }

    @Test
    fun peopleAndRecordsCanBeUpdatedAndDocumentsAreListedByOwner() {
        store.addPerson("اسم قبل التعديل")
        val person = store.people().single()
        store.updatePerson(person.id, "اسم بعد التعديل")
        assertEquals("اسم بعد التعديل", store.people().single().name)

        store.addRecord(person.id, "رقم الهاتف", "0911111111")
        val record = store.records(person.id).single()
        store.updateRecord(record.id, "رقم الهاتف", "0922222222")
        assertEquals("0922222222", store.records(person.id).single().value)

        store.addRecord(person.id, "مرفق: بطاقة اختبار.pdf", "content://ly.mostanadi.test/document/1")
        val document = store.documents().single()
        assertEquals(person.id, document.personId)
        assertEquals("اسم بعد التعديل", document.personName)
        assertEquals("مرفق: بطاقة اختبار.pdf", document.label)

        store.renameDocument(document.id, "بطاقة الهوية بعد التعديل.pdf")
        assertEquals("مرفق: بطاقة الهوية بعد التعديل.pdf", store.documents().single().label)
        store.deleteRecord(document.id)
        assertTrue(store.documents().isEmpty())
    }

    @Test
    fun storedPersonNameIsEncryptedAtRest() {
        val marker = "اسم-اختبار-غير-حقيقي-123"
        store.addPerson(marker)
        store.close()
        val databaseBytes = context.getDatabasePath("mostanadi_secure.db").readBytes()
        val databaseText = String(databaseBytes, Charsets.ISO_8859_1)

        assertFalse(databaseText.contains(marker))
        store = SecureStore(context)
        assertEquals(marker, store.people().single().name)
    }
    @Test
    fun corruptedCiphertextIsReportedAndOriginalRowIsNotDeleted() {
        store.addPerson("شخص اختبار")
        val person = store.people().single()
        store.addRecord(person.id, "ملاحظة", "قيمة اختبار")
        val recordId = store.records(person.id).single().id

        store.writableDatabase.execSQL(
            "UPDATE records SET value=? WHERE id=?",
            arrayOf("not-valid-ciphertext", recordId)
        )

        val rows = store.records(person.id)
        assertEquals(1, rows.size)
        assertTrue(rows.single().unreadable)
        assertEquals("تعذر فك تشفير هذا السجل", rows.single().label)
    }


    @Test
    fun importedAttachmentsAreEncryptedAndCanBeOpenedThroughPrivateProvider() {
        store.addPerson("مالك المرفق")
        val person = store.people().single()
        val marker = "PRIVATE-ATTACHMENT-CONTENT-123456"
        val source = File(context.cacheDir, "mostanadi-source-test.txt")
        source.writeText(marker)
        try {
            val recordId = store.addEncryptedAttachment(
                person.id, "وثيقة اختبار.txt", Uri.fromFile(source)
            )
            val storedUri = store.documentUri(recordId) ?: error("Missing encrypted attachment URI")
            assertEquals("mostanadi-encrypted", storedUri.scheme)

            val encrypted = File(
                File(context.filesDir, "encrypted-attachments"),
                "${storedUri.host}.enc"
            )
            assertTrue(encrypted.isFile)
            assertFalse(String(encrypted.readBytes(), Charsets.ISO_8859_1).contains(marker))

            val previewUri = store.openAttachmentUri(storedUri)
            assertEquals("content", previewUri.scheme)
            val restored = context.contentResolver.openInputStream(previewUri)?.use { it.readBytes() }
                ?: error("Could not read decrypted preview")
            assertArrayEquals(marker.toByteArray(), restored)

            store.deleteRecord(recordId)
            assertFalse(encrypted.exists())
        } finally {
            source.delete()
        }
    }
}
