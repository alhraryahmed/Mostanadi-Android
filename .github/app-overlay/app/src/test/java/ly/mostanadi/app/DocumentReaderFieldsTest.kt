package ly.mostanadi.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DocumentReaderFieldsTest {
    @Test
    fun extractsPhoneNationalIdAndAddressWithArabicIndicDigits() {
        val extracted = DocumentReader.fields(
            """
            الرقم الوطني: ١٢٣٤٥٦٧٨٩٠١٢
            رقم الهاتف: ٠٩١٢٣٤٥٦٧٨
            العنوان: طرابلس - ليبيا
            """.trimIndent()
        ).associate { it.label to it.value }

        assertEquals("123456789012", extracted["الرقم الوطني"])
        assertEquals("0912345678", extracted["رقم الهاتف"])
        assertEquals("طرابلس - ليبيا", extracted["العنوان"])
    }

    @Test
    fun extractsEnglishPhoneAndNationalIdLabels() {
        val extracted = DocumentReader.fields(
            """
            National ID: 123456789012
            Phone: +218 91 234 5678
            Address: Tripoli, Libya
            """.trimIndent()
        ).associate { it.label to it.value }

        assertTrue(extracted["الرقم الوطني"] == "123456789012")
        assertTrue(extracted["رقم الهاتف"]?.contains("+218") == true)
        assertEquals("Tripoli, Libya", extracted["العنوان"])
    }
}
