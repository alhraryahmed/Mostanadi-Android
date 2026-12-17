package ly.mostanadi.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
        assertEquals("طرابلس-ليبيا", extracted["العنوان"])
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

        assertEquals("123456789012", extracted["الرقم الوطني"])
        assertTrue(extracted["رقم الهاتف"]?.contains("+218") == true)
        assertEquals("Tripoli,Libya", extracted["العنوان"])
    }

    @Test
    fun extractsPassportNumberFromLibyanPassportMrzBeforeNationalId() {
        val extracted = DocumentReader.fields(
            """
            STATE OF LIBYA PASSPORT
            P<LBYALHRARY<<AHMED<<<<<<<<<<<<<<<<<<<<
            L12345678<1LBY9001012M3001019<<<<<<<<<<<<
            NATIONAL ID: 123456789012
            """.trimIndent()
        ).associate { it.label to it.value }

        assertEquals("L12345678", extracted["رقم الجواز"])
        assertEquals("123456789012", extracted["الرقم الوطني"])
    }

    @Test
    fun extractsPrintedPassportNumberFromEnglishLabel() {
        val extracted = DocumentReader.fields(
            """
            PASSPORT NO: L98765432
            NATIONAL ID: 123456789012
            """.trimIndent()
        ).associate { it.label to it.value }

        assertEquals("L98765432", extracted["رقم الجواز"])
        assertEquals("123456789012", extracted["الرقم الوطني"])
    }

    @Test
    fun nationalIdAloneIsNeverMisclassifiedAsPassportNumber() {
        val extracted = DocumentReader.fields("الرقم الوطني: 123456789012")
        assertEquals("123456789012", extracted.single().value)
        assertFalse(extracted.any { it.label == "رقم الجواز" })
    }

    @Test
    fun rejectsPassportNumberWhenMrzCheckDigitIsInvalid() {
        val extracted = DocumentReader.fields(
            """
            STATE OF LIBYA PASSPORT
            P<LBYALHRARY<<AHMED<<<<<<<<<<<<<<<<<<<<
            L12345678<8LBY9001012M3001019<<<<<<<<<<<<
            """.trimIndent()
        )
        assertFalse(extracted.any { it.label == "رقم الجواز" })
    }
}
