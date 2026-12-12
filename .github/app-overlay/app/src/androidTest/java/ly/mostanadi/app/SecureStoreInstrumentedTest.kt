package ly.mostanadi.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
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

}
