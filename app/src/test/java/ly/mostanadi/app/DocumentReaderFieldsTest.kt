package ly.mostanadi.app

import ly.mostanadi.app.data.model.DocumentCategory
import ly.mostanadi.app.data.ocr.DocumentParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DocumentReaderFieldsTest {
    @Test
    fun extractsPhoneNationalIdAndAddressPreservingSpaces() {
        val extracted = DocumentParser.extractFields(
            """
            الاسم الكامل: أحمد محمد علي
            الرقم الوطني: ١١٩٩٠١٢٣٤٥٦٧
            رقم الهاتف: ٠٩١٢٣٤٥٦٧٨
            العنوان: طرابلس - ليبيا
            """.trimIndent()
        ).associateBy { it.label }

        assertEquals("أحمد محمد علي", extracted["الاسم"]?.value)
        assertEquals("119901234567", extracted["الرقم الوطني"]?.value)
        assertTrue(extracted["الرقم الوطني"]?.verified == true)
        assertEquals("0912345678", extracted["رقم الهاتف"]?.value)
        assertEquals("طرابلس - ليبيا", extracted["العنوان"]?.value)
    }

    @Test
    fun extractsEnglishPhoneAndNationalIdLabels() {
        val extracted = DocumentParser.extractFields(
            """
            National ID: 119901234567
            Phone: +218 91 234 5678
            Address: Tripoli, Libya
            Email: ahmed.test@example.ly
            """.trimIndent()
        ).associateBy { it.label }

        assertEquals("119901234567", extracted["الرقم الوطني"]?.value)
        assertEquals("+218912345678", extracted["رقم الهاتف"]?.value)
        assertEquals("Tripoli, Libya", extracted["العنوان"]?.value)
        assertEquals("ahmed.test@example.ly", extracted["البريد الإلكتروني"]?.value)
    }

    @Test
    fun parsesLibyanPassportMrzAndValidatesCheckDigits() {
        val rawPass = "L12345678"
        val passCheck = DocumentParser.mrzCheckDigit(rawPass)
        val rawDob = "900115"
        val dobCheck = DocumentParser.mrzCheckDigit(rawDob)
        val rawExp = "300520"
        val expCheck = DocumentParser.mrzCheckDigit(rawExp)

        val line1 = "P<LBYALHRARY<<AHMED<MOHAMED<<<<<<<<<<<<<<<<<"
        val line2 = "$rawPass${passCheck}LBY$rawDob${dobCheck}M$rawExp${expCheck}119901234567<<00"

        val (category, fields) = DocumentParser.parse("STATE OF LIBYA PASSPORT\n$line1\n$line2")
        val map = fields.associateBy { it.label }

        assertEquals(DocumentCategory.PASSPORT, category)
        assertEquals("L12345678", map["رقم الجواز"]?.value)
        assertTrue(map["رقم الجواز"]?.verified == true)
        assertEquals("AHMED MOHAMED ALHRARY", map["الاسم بالإنجليزية"]?.value)
        assertEquals("ليبيا", map["الجنسية"]?.value)
        assertEquals("1990/01/15", map["تاريخ الميلاد"]?.value)
        assertTrue(map["تاريخ الميلاد"]?.verified == true)
        assertEquals("ذكر", map["الجنس"]?.value)
        assertEquals("2030/05/20", map["تاريخ الانتهاء"]?.value)
        assertTrue(map["تاريخ الانتهاء"]?.verified == true)
        assertEquals("119901234567", map["الرقم الوطني"]?.value)
    }

    @Test
    fun extractsPrintedPassportNumberFromEnglishLabel() {
        val extracted = DocumentParser.extractFields(
            """
            PASSPORT NO: L98765432
            NATIONAL ID: 119901234567
            """.trimIndent()
        ).associateBy { it.label }

        assertEquals("L98765432", extracted["رقم الجواز"]?.value)
        assertEquals("119901234567", extracted["الرقم الوطني"]?.value)
    }

    @Test
    fun nationalIdAloneIsNeverMisclassifiedAsPassportNumber() {
        val extracted = DocumentParser.extractFields("الرقم الوطني: 119901234567")
        assertEquals("119901234567", extracted.single().value)
        assertFalse(extracted.any { it.label == "رقم الجواز" })
    }

    @Test
    fun classifiesCommonLibyanDocumentTypes() {
        assertEquals(DocumentCategory.BIRTH_CERT, DocumentParser.classify("شهادة ميلاد رقم القيد 123"))
        assertEquals(DocumentCategory.LICENSE, DocumentParser.classify("رخصة قيادة خاصة"))
        assertEquals(DocumentCategory.CONTRACT, DocumentParser.classify("عقد إيجار شقة سكنية"))
        assertEquals(DocumentCategory.FINANCIAL, DocumentParser.classify("فاتورة ضريبية المبلغ الإجمالي: 450 د.ل"))
        assertEquals(DocumentCategory.CERTIFICATE, DocumentParser.classify("شهادة تخرج بكالوريوس"))
    }

    @Test
    fun validatesLibyanNationalIdStructure() {
        assertTrue(DocumentParser.isValidLibyanNationalId("119901234567"))
        assertTrue(DocumentParser.isValidLibyanNationalId("220011234567"))
        assertFalse(DocumentParser.isValidLibyanNationalId("319901234567"))
        assertFalse(DocumentParser.isValidLibyanNationalId("118001234567"))
        assertFalse(DocumentParser.isValidLibyanNationalId("12345"))
    }
}
